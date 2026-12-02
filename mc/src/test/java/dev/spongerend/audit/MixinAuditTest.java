package dev.spongerend.audit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Static mixin audit: every compiled mixin in this node is checked against
 * the Minecraft classes on the test classpath. It catches stale target names,
 * changed method descriptors and missing @Shadow/@Accessor members without
 * launching the game. Runs as part of :version:test / build.
 */
class MixinAuditTest {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";

    @Test
    void everyMixinTargetExistsWithMatchingDescriptor() throws Exception {
        Path dir = Path.of("build/classes/java/client/dev/spongerend/client/mixin");
        if (!Files.isDirectory(dir)) {
            fail("mixin classes not found at " + dir.toAbsolutePath());
        }
        Path config = Path.of("build/resources/client/spongerend.client.mixins.json");
        if (!Files.isRegularFile(config)) {
            fail("mixin config not found at " + config.toAbsolutePath());
        }
        List<String> failures = new ArrayList<>();
        List<String> audited = new ArrayList<>();
        String json = Files.readString(config);
        int client = json.indexOf("\"client\"");
        int open = json.indexOf('[', client);
        int close = json.indexOf(']', open);
        if (client < 0 || open < 0 || close < 0) {
            fail("cannot parse client mixin list: " + config);
        }
        Matcher matcher = Pattern.compile("\"([A-Za-z0-9_$]+)\"").matcher(json.substring(open + 1, close));
        while (matcher.find()) {
            Path path = dir.resolve(matcher.group(1) + ".class");
            if (!Files.isRegularFile(path)) {
                failures.add("configured mixin class missing: " + path);
                continue;
            }
            audit(path, failures, audited);
        }
        assertTrue(audited.size() >= 2, "Mixin audit scanned too few classes: " + audited);
        assertTrue(failures.isEmpty(), () -> "Mixin audit failed:\n" + String.join("\n", failures));
    }

    private void audit(Path path, List<String> failures, List<String> audited) {
        try {
            byte[] bytes = Files.readAllBytes(path);
            ClassNode mixin = read(bytes);
            AnnotationNode ann = annotation(mixin.visibleAnnotations, MIXIN);
            if (ann == null) {
                ann = annotation(mixin.invisibleAnnotations, MIXIN);
            }
            if (ann == null) {
                return;
            }
            List<String> targets = mixinTargets(ann);
            if (targets.isEmpty()) {
                failures.add(mixin.name + ": no @Mixin target");
                return;
            }
            audited.add(mixin.name + "->" + targets);
            for (String targetName : targets) {
                ClassNode target = readTarget(targetName);
                if (target == null) {
                    failures.add(mixin.name + ": target class not found: " + targetName);
                    continue;
                }
                for (MethodNode method : mixin.methods) {
                    auditMethod(mixin.name, targetName, target, method, failures);
                    auditAccessor(mixin.name, targetName, target, method, failures);
                    auditShadowMethod(mixin.name, targetName, target, method, failures);
                }
                for (FieldNode field : mixin.fields) {
                    auditShadowField(mixin.name, targetName, target, field, failures);
                }
            }
        } catch (Throwable t) {
            failures.add(path.getFileName() + ": " + t);
        }
    }

    private void auditMethod(String mixin, String targetName, ClassNode target,
                             MethodNode method, List<String> failures) {
        AnnotationNode inject = annotation(method.visibleAnnotations, INJECT);
        if (inject == null) {
            inject = annotation(method.invisibleAnnotations, INJECT);
        }
        if (inject == null) {
            return;
        }
        List<String> names = stringList(inject, "method");
        if (names.isEmpty()) {
            failures.add(mixin + ": @Inject on " + method.name + " has no method name");
            return;
        }
        Type[] expectedArgs = stripCallback(Type.getArgumentTypes(method.desc));
        for (String spec : names) {
            String name = spec;
            Type[] explicit = null;
            int paren = spec.indexOf('(');
            if (paren > 0) {
                name = spec.substring(0, paren);
                explicit = Type.getArgumentTypes(spec.substring(paren));
            }
            MethodNode matched = null;
            List<String> actual = new ArrayList<>();
            for (MethodNode candidate : target.methods) {
                if (!candidate.name.equals(name)) {
                    continue;
                }
                Type[] args = Type.getArgumentTypes(candidate.desc);
                actual.add(candidate.desc);
                if (explicit != null ? java.util.Arrays.equals(explicit, args)
                        : java.util.Arrays.equals(expectedArgs, args)) {
                    matched = candidate;
                    break;
                }
            }
            if (matched == null) {
                failures.add(mixin + " @Inject " + name + " expected args "
                        + java.util.Arrays.toString(expectedArgs)
                        + " but " + targetName + " has " + actual);
                continue;
            }
            Type[] mixinArgs = Type.getArgumentTypes(method.desc);
            Type callback = mixinArgs.length == 0 ? null : mixinArgs[mixinArgs.length - 1];
            boolean targetReturnsVoid = Type.getReturnType(matched.desc).getSort() == Type.VOID;
            boolean hasReturnable = callback != null && callback.getDescriptor().startsWith(
                    "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable");
            if (targetReturnsVoid && hasReturnable) {
                failures.add(mixin + " @Inject " + name + ": target is void, use CallbackInfo");
            } else if (!targetReturnsVoid && !hasReturnable) {
                failures.add(mixin + " @Inject " + name + ": target returns "
                        + Type.getReturnType(matched.desc) + ", use CallbackInfoReturnable");
            }
        }
    }

    private void auditAccessor(String mixin, String targetName, ClassNode target,
                               MethodNode method, List<String> failures) {
        AnnotationNode accessor = annotation(method.visibleAnnotations, ACCESSOR);
        if (accessor == null) {
            accessor = annotation(method.invisibleAnnotations, ACCESSOR);
        }
        if (accessor == null) {
            return;
        }
        String field = annotationString(accessor, "value");
        if (field == null || field.isBlank()) {
            field = method.name;
        }
        if (targetField(target, field) == null) {
            failures.add(mixin + ": @Accessor field missing in " + targetName + ": " + field);
        }
    }

    private void auditShadowMethod(String mixin, String targetName, ClassNode target,
                                   MethodNode method, List<String> failures) {
        AnnotationNode shadow = annotation(method.visibleAnnotations, SHADOW);
        if (shadow == null) {
            shadow = annotation(method.invisibleAnnotations, SHADOW);
        }
        if (shadow != null && targetMethod(target, method.name, method.desc) == null) {
            failures.add(mixin + ": @Shadow method missing in " + targetName + ": "
                    + method.name + method.desc);
        }
    }

    private void auditShadowField(String mixin, String targetName, ClassNode target,
                                  FieldNode field, List<String> failures) {
        AnnotationNode shadow = annotation(field.visibleAnnotations, SHADOW);
        if (shadow == null) {
            shadow = annotation(field.invisibleAnnotations, SHADOW);
        }
        if (shadow != null && targetField(target, field.name) == null) {
            failures.add(mixin + ": @Shadow field missing in " + targetName + ": " + field.name);
        }
    }

    private static MethodNode targetMethod(ClassNode target, String name, String desc) {
        for (MethodNode method : target.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        return null;
    }

    private static FieldNode targetField(ClassNode target, String name) {
        for (FieldNode field : target.fields) {
            if (field.name.equals(name)) {
                return field;
            }
        }
        return null;
    }

    private static Type[] stripCallback(Type[] args) {
        if (args.length == 0) {
            return args;
        }
        Type last = args[args.length - 1];
        if (last.getDescriptor().startsWith(
                "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo")) {
            Type[] out = new Type[args.length - 1];
            System.arraycopy(args, 0, out, 0, out.length);
            return out;
        }
        return args;
    }

    private static List<String> mixinTargets(AnnotationNode ann) {
        List<String> out = new ArrayList<>();
        Object value = value(ann, "value");
        Object targets = value(ann, "targets");
        collectTargets(value, out);
        collectTargets(targets, out);
        return out;
    }

    private static void collectTargets(Object value, List<String> out) {
        if (value == null) {
            return;
        }
        if (value instanceof Type type) {
            out.add(type.getInternalName());
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                collectTargets(item, out);
            }
        } else if (value instanceof String string) {
            out.add(string.replace('.', '/'));
        }
    }

    private static List<String> stringList(AnnotationNode ann, String key) {
        List<String> out = new ArrayList<>();
        Object value = value(ann, key);
        if (value instanceof String s) {
            out.add(s);
        } else if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof String s) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    private static String annotationString(AnnotationNode ann, String key) {
        Object value = value(ann, key);
        return value instanceof String s ? s : null;
    }

    private static Object value(AnnotationNode ann, String key) {
        if (ann == null || ann.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < ann.values.size(); i += 2) {
            if (key.equals(ann.values.get(i))) {
                return ann.values.get(i + 1);
            }
        }
        return null;
    }

    private static AnnotationNode annotation(List<AnnotationNode> annotations, String desc) {
        if (annotations == null) {
            return null;
        }
        for (AnnotationNode ann : annotations) {
            if (desc.equals(ann.desc)) {
                return ann;
            }
        }
        return null;
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static ClassNode readTarget(String internalName) throws Exception {
        try (InputStream in = MixinAuditTest.class.getClassLoader()
                .getResourceAsStream(internalName + ".class")) {
            if (in == null) {
                return null;
            }
            return read(in.readAllBytes());
        }
    }
}
