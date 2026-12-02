# Supported Minecraft versions

All 20 Stonecutter nodes build and pass the static mixin audit. Every jar is
built for its exact Minecraft version; pick the matching file.

| Minecraft | Status | Notes |
|---|---|---|
| 1.20.1 | build + audit | legacy queue throttle |
| 1.20.2 | build + audit | legacy queue throttle |
| 1.20.3 | build + audit | legacy queue throttle |
| 1.20.4 | build + audit | legacy queue throttle |
| 1.21 | build + audit | legacy queue throttle |
| 1.21.1 | build + audit | legacy queue throttle |
| 1.21.2 | build + audit | legacy queue throttle |
| 1.21.3 | build + audit | legacy queue throttle |
| 1.21.4 | build + audit | legacy queue throttle |
| 1.21.5 | build + audit | legacy queue throttle |
| 1.21.6 | build + audit | legacy no-dispatcher path |
| 1.21.7 | build + audit | legacy no-dispatcher path |
| 1.21.8 | build + audit | legacy no-dispatcher path |
| 1.21.9 | build + audit | 4-way keybind split; legacy no-dispatcher |
| 1.21.10 | build + audit | 4-way keybind split |
| 1.21.11 | build + audit | 4-way keybind split |
| 26.1 | build + audit | no 26.2 delta/light — base controller |
| 26.1.2 | build + audit | no 26.2 delta/light — base controller |
| 26.2 | build + audit | full delta/light + benchmark |
| 26.3 | build + audit | InputConstants keys; benchmark/watchdog gated |

## Verification

```bash
cd mc
for v in 1.20.1 1.20.2 1.20.3 1.20.4 1.21 1.21.1 1.21.2 1.21.3 1.21.4 \
         1.21.5 1.21.6 1.21.7 1.21.8 1.21.9 1.21.10 1.21.11 \
         26.1 26.1.2 26.2 26.3; do
  ./gradlew ":$v:build"
done
```

`build` runs `MixinAuditTest`, an ASM audit that checks every active
`@Mixin` target, `@Inject` argument descriptor, `@Shadow` field/method and
`@Accessor` against that version's Minecraft classes. This catches runtime
mixin crashes without launching the client.

Jars: `mc/versions/<version>/build/libs/spongerend-mc<version>-1.3.0.jar`.

Runtime smoke was used to discover the 1.21.9 legacy descriptor and the
integrated-server light crash; after those fixes the static audit is green
for all nodes. Not every one of the 20 has had a full in-game play session.
