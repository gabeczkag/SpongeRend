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
 * Resource caps page with live MB readouts. RAM cap is set directly in MB
 * (512 .. heap max from the launcher's -Xmx; far left = OFF). GPU and VRAM
 * caps are percent of the card and need NVIDIA (nvidia-smi). Exceeding a cap
 * runs GC (RAM) or escalates Skip Processor (GPU/VRAM).
 */
public class ResourceSettingsScreen extends Screen {
    private static final int X = 20;
    private static final int W = 340;
    private static final int ROW_H = 32;

    private final Screen parent;
    private final Config config = SpongeRendClient.CONFIG;

    public ResourceSettingsScreen(Screen parent) {
        super(Component.translatable("gui.spongerend.resources.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        long heapMaxMb = ResourceMonitor.ramMaxMb();

        if (heapMaxMb > 1024) {
            Widgets.Slider ramSlider = new Widgets.Slider(X, y(0), W,
                    Component.translatable("gui.spongerend.resources.ram"),
                    unit -> config.maxRamMb = lerpRam(unit, (int) heapMaxMb),
                    unit -> ramMessage(unit, (int) heapMaxMb));
            ramSlider.setUnit(toUnit(config.maxRamMb, (int) heapMaxMb));
            addRenderableWidget(ramSlider);
        }

        addRenderableWidget(new Widgets.Slider(X, y(1), W,
                Component.translatable("gui.spongerend.resources.gpu"),
                unit -> config.maxGpuPct = lerpPct(unit),
                unit -> pctMessage(lerpPct(unit))));
        addRenderableWidget(new Widgets.Slider(X, y(2), W,
                Component.translatable("gui.spongerend.resources.vram"),
                unit -> config.maxVramPct = lerpPct(unit),
                unit -> pctMessage(lerpPct(unit))));
    }

    private int y(int row) {
        return 60 + row * ROW_H;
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

    @Override
    public void onClose() {
        config.save();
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
        gui.fill(0, 0, this.width, this.height, 0xB0000000);
        gui.centered(font, this.title, this.width / 2, 16, 0xFFFFFFFF);
        gui.centered(font, Component.translatable("gui.spongerend.resources.ramNote"),
                this.width / 2, 30, TEXT);

        // Live readouts, updated every frame.
        int liveX = X;
        int liveY = y(3) + 4;
        boolean ramOver = config.maxRamMb > 0 && ResourceMonitor.ramUsedMb() > config.maxRamMb;
        gui.text(font, Component.translatable("gui.spongerend.resources.ramLive",
                        ResourceMonitor.ramUsedMb(), ResourceMonitor.ramMaxMb(), ResourceMonitor.ramUsedPct()),
                liveX, liveY, ramOver ? RED : GREEN);

        if (ResourceMonitor.isNvidiaAvailable()) {
            boolean gpuOver = config.maxGpuPct > 0 && ResourceMonitor.gpuUtilPct() > config.maxGpuPct;
            boolean vramOver = config.maxVramPct > 0 && ResourceMonitor.vramUsedPct() > config.maxVramPct;
            gui.text(font, Component.translatable("gui.spongerend.resources.gpuLive",
                            ResourceMonitor.gpuUtilPct()), liveX, liveY + 12,
                    gpuOver ? RED : GREEN);
            gui.text(font, Component.translatable("gui.spongerend.resources.vramLive",
                            ResourceMonitor.vramUsedMb(), ResourceMonitor.vramTotalMb(),
                            ResourceMonitor.vramUsedPct()), liveX, liveY + 24,
                    vramOver ? RED : GREEN);
        } else {
            gui.text(font, Component.translatable("gui.spongerend.resources.nvidiaMissing"),
                    liveX, liveY + 12, ACCENT);
        }
    }
}
