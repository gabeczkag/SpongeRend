package dev.spongerend.client.gui;

import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?}
//? if <26.1 {
//import net.minecraft.client.gui.GuiGraphics;
//?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import dev.spongerend.client.ResourceMonitor;
import dev.spongerend.client.SpongeRendClient;
import dev.spongerend.config.Config;

import static dev.spongerend.client.gui.Widgets.ACCENT;
import static dev.spongerend.client.gui.Widgets.GREEN;
import static dev.spongerend.client.gui.Widgets.RED;
import static dev.spongerend.client.gui.Widgets.TEXT;

/**
 * Resource caps page with live MB readouts. RAM is capped in MB of heap;
 * GPU utilization is a percentage; GPU memory has a hard MB cap (works on
 * NVIDIA via nvidia-smi and AMD via sysfs, including APU shared memory).
 * Exceeding a cap runs GC (RAM) or escalates the relief ladder (GPU).
 */
public class ResourceSettingsScreen extends Screen {
    private static final int ROW_H = 34;

    private final Screen parent;
    private final Config config = SpongeRendClient.CONFIG;
    private int x;
    private int w;

    public ResourceSettingsScreen(Screen parent) {
        super(Component.translatable("gui.spongerend.resources.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        w = Math.min(380, this.width - 40);
        x = (this.width - w) / 2;
        long heapMaxMb = ResourceMonitor.ramMaxMb();
        int gpuTotalMb = (int) ResourceMonitor.vramTotalMb();

        // Migrate an old percentage-only VRAM cap to the new MB cap once the
        // card's total is known, so opening this page never silently resets it.
        if (config.maxVramMb == 0 && config.maxVramPct > 0 && gpuTotalMb > 0) {
            config.maxVramMb = (int) Math.max(1, (long) gpuTotalMb * config.maxVramPct / 100);
            config.maxVramPct = 0;
        }

        if (heapMaxMb > 1024) {
            Widgets.Slider ramSlider = new Widgets.Slider(x, y(0), w,
                    Component.translatable("gui.spongerend.resources.ram"),
                    unit -> config.maxRamMb = lerpRam(unit, (int) heapMaxMb),
                    unit -> ramMessage(unit, (int) heapMaxMb));
            ramSlider.setUnit(toUnit(config.maxRamMb, (int) heapMaxMb));
            addRenderableWidget(ramSlider);
        }

        Widgets.Slider gpuSlider = new Widgets.Slider(x, y(1), w,
                Component.translatable("gui.spongerend.resources.gpu"),
                unit -> config.maxGpuPct = lerpPct(unit),
                unit -> pctMessage(lerpPct(unit)));
        gpuSlider.setUnit(toPctUnit(config.maxGpuPct));
        gpuSlider.active = ResourceMonitor.isGpuAvailable();
        addRenderableWidget(gpuSlider);

        Widgets.Slider vramSlider = new Widgets.Slider(x, y(2), w,
                Component.translatable("gui.spongerend.resources.vram"),
                unit -> config.maxVramMb = lerpVramMb(unit, gpuTotalMb),
                unit -> gpuTotalMb > 0
                        ? vramMbMessage(unit, gpuTotalMb)
                        : Component.translatable("gui.spongerend.na"));
        vramSlider.setUnit(toVramUnit(config.maxVramMb, gpuTotalMb));
        vramSlider.active = gpuTotalMb > 0;
        addRenderableWidget(vramSlider);

        int buttonY = this.height - 24;
        addRenderableWidget(new Widgets.Button(x + w / 2 - 124, buttonY, 120,
                Component.translatable("gui.spongerend.resources.reset"), () -> {
                    config.maxRamMb = 0;
                    config.maxGpuPct = 0;
                    config.maxVramPct = 0;
                    config.maxVramMb = 0;
                    config.save();
                    openScreen(new ResourceSettingsScreen(parent));
                }));
        addRenderableWidget(new Widgets.Button(x + w / 2 + 4, buttonY, 120,
                Component.translatable("gui.spongerend.done"), this::onClose));
    }

    private int y(int row) {
        return 72 + row * ROW_H;
    }

    /** 0..1 -> MB cap; unit < 0.02 means OFF. */
    private static int lerpRam(double unit, int heapMaxMb) {
        if (unit < 0.02) {
            return 0;
        }
        return (int) Math.round(512 + unit * (heapMaxMb - 512));
    }

    private static Component ramMessage(double unit, int heapMaxMb) {
        int v = lerpRam(unit, heapMaxMb);
        return Component.literal(v == 0 ? "OFF" : v + " MB / " + heapMaxMb + " MB");
    }

    /** 0..1 -> 30..95 percent; unit < 0.02 means OFF. */
    private static int lerpPct(double unit) {
        if (unit < 0.02) {
            return 0;
        }
        return (int) Math.round(30 + unit * 65.0);
    }

    private static Component pctMessage(int v) {
        return Component.literal(v == 0 ? "OFF" : v + "%");
    }

    private static double toUnit(int value, int heapMaxMb) {
        if (value <= 0) {
            return 0.0;
        }
        return Math.max(0.02, Math.min(1.0, (value - 512) / (double) (heapMaxMb - 512)));
    }

    private static double toPctUnit(int value) {
        if (value <= 0) {
            return 0.0;
        }
        return Math.max(0.02, Math.min(1.0, (value - 30) / 65.0));
    }

    /** 0..1 -> MB cap over the card's total; unit < 0.02 means OFF. */
    private static int lerpVramMb(double unit, int totalMb) {
        if (unit < 0.02 || totalMb <= 0) {
            return 0;
        }
        int min = Math.min(256, totalMb);
        if (totalMb <= min) {
            return totalMb;
        }
        return (int) Math.round(min + unit * (totalMb - min));
    }

    private static Component vramMbMessage(double unit, int totalMb) {
        int v = lerpVramMb(unit, totalMb);
        return Component.literal(v == 0 ? "OFF" : v + " MB / " + totalMb + " MB");
    }

    private static double toVramUnit(int value, int totalMb) {
        if (value <= 0 || totalMb <= 0) {
            return 0.0;
        }
        int min = Math.min(256, totalMb);
        if (totalMb <= min) {
            return 1.0;
        }
        return Math.max(0.02, Math.min(1.0, (value - min) / (double) (totalMb - min)));
    }

    @Override
    public void onClose() {
        config.save();
        SpongeRendClient.applyConfigToController();
        openScreen(parent);
    }

    private void openScreen(Screen screen) {
        //? if >=26.1 {
        this.minecraft.setScreenAndShow(screen);
        //?} else {
        //this.minecraft.setScreen(screen);
        //?}
    }

    //? if >=26.1 {
    @Override
    public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float delta) {
        paint(Widgets.of(gui));
        super.extractRenderState(gui, mouseX, mouseY, delta);
    }
    //?} else {
    //@Override
    //public void render(GuiGraphics gui, int mouseX, int mouseY, float delta) {
    //    paint(Widgets.of(gui));
    //    super.render(gui, mouseX, mouseY, delta);
    //}
    //?}

    private void paint(Widgets.Draw gui) {
        gui.fill(0, 0, this.width, this.height, 0xD00C1118);
        gui.fill(0, 0, this.width, 2, ACCENT);
        gui.centered(font, this.title, this.width / 2, 13, 0xFFFFFFFF);
        gui.centered(font, Component.translatable("gui.spongerend.resources.ramNote"),
                this.width / 2, 28, TEXT);

        gui.fill(x - 12, 46, x + w + 12, 176, 0x70101822);
        gui.fill(x - 12, 46, x + w + 12, 47, 0x506BC1E3);
        gui.fill(x - 12, 175, x + w + 12, 176, 0x306BC1E3);
        gui.text(font, Component.translatable("gui.spongerend.resourcesSection"), x, 54, ACCENT);

        // Live readouts, updated every frame.
        int liveX = x;
        int liveY = y(3) + 4;
        boolean ramOver = config.maxRamMb > 0 && ResourceMonitor.ramUsedMb() > config.maxRamMb;
        gui.text(font, Component.translatable("gui.spongerend.resources.ramLive",
                        ResourceMonitor.ramUsedMb(), ResourceMonitor.ramMaxMb(), ResourceMonitor.ramUsedPct()),
                liveX, liveY, ramOver ? RED : GREEN);

        if (ResourceMonitor.isGpuAvailable()) {
            boolean gpuOver = config.maxGpuPct > 0
                    && ResourceMonitor.isGpuUtilAvailable()
                    && ResourceMonitor.gpuUtilPct() > config.maxGpuPct;
            boolean vramOver = (config.maxVramMb > 0
                    && ResourceMonitor.vramUsedMb() > config.maxVramMb)
                    || (config.maxVramPct > 0
                    && ResourceMonitor.vramUsedPct() > config.maxVramPct);
            Component gpuText = ResourceMonitor.isGpuUtilAvailable()
                    ? Component.translatable("gui.spongerend.resources.gpuLive", ResourceMonitor.gpuUtilPct())
                    : Component.translatable("gui.spongerend.resources.gpuUnknown");
            gui.text(font, gpuText, liveX, liveY + 11, gpuOver ? RED : GREEN);
            gui.text(font, Component.translatable("gui.spongerend.resources.vramLive",
                            ResourceMonitor.vramUsedMb(), ResourceMonitor.vramTotalMb(),
                            ResourceMonitor.vramUsedPct()), liveX, liveY + 22,
                    vramOver ? RED : GREEN);
        } else {
            gui.text(font, Component.translatable("gui.spongerend.resources.nvidiaMissing"),
                    liveX, liveY + 11, ACCENT);
        }
        gui.fill(x - 12, this.height - 32, x + w + 12, this.height - 31, 0x30C9D4E4);
    }
}
