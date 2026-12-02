package dev.spongerend.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//? if >=26.1 {
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
//?}
//? if <26.1 {
//import net.minecraft.client.gui.GuiGraphics;
//import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
//?}
//? if <1.21.9 {
//import net.minecraft.resources.ResourceLocation;
//?}

import dev.spongerend.SpongeRend;
import dev.spongerend.controller.PerfController;
import dev.spongerend.nativebridge.NativeBridge;
import dev.spongerend.optim.DeltaStats;

/**
 * Debug overlay: text panel (mode, FPS, 1% low, frame time, budget, skip
 * state, resources in MB) and the FPS "heartbeat" graph — two independent,
 * draggable widgets with automatic text-collision handling.
 */
public final class HudOverlay {
    private static final TextLayout texts = new TextLayout();
    private static final double[] GRAPH_SAMPLES = new double[64];

    private HudOverlay() {
    }

    public static void register() {
        //? if >=26.1 {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(SpongeRend.MOD_ID, "overlay"),
                HudOverlay::extract);
        //?} else {
        //HudRenderCallback.EVENT.register((graphics, tickCounter) -> extract(graphics));
        //?}
    }

    //? if >=26.1 {
    private static void extract(GuiGraphicsExtractor gui, DeltaTracker deltaTracker) {
        draw(gui);
    }

    private static void draw(GuiGraphicsExtractor gui) {
    //?} else {
    //private static void extract(GuiGraphics gui) {
    //    draw(gui);
    //}
    //
    //private static void draw(GuiGraphics gui) {
    //?}
        Minecraft mc = Minecraft.getInstance();
        SpongeShades.paint(gui, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        if (!SpongeRendClient.CONFIG.hud) {
            return;
        }
        Font font = mc.font;

        PerfController controller = SpongeRendClient.CONTROLLER;
        PerfController.Mode mode = controller.mode();
        double fps = controller.currentFps();
        double low1 = fps > 0 ? controller.low1Fps() : 0.0;
        double frameMs = fps > 0 ? 1000.0 / fps : 0.0;
        int budget = controller.budget();
        int granted = RenderThrottle.grantedLastTick();
        double targetMs = 1000.0 / SpongeRendClient.CONFIG.targetFps;
        boolean cpuBound = frameMs > targetMs * 1.15;
        double target = SpongeRendClient.CONFIG.targetFps;

        boolean nativeOn = NativeBridge.isAvailable();
        double scale = RenderScaleManager.effectiveScale();
        int editColor = 0xFFE36BC1;

        // --- text panel ---------------------------------------------------
        //? if >=26.1 {
        int px = clampX(HudLayout.Widget.PANEL, mc);
        int py = clampY(HudLayout.Widget.PANEL, mc);
        //?} else {
        //int px = HudLayout.x(HudLayout.Widget.PANEL);
        //int py = HudLayout.y(HudLayout.Widget.PANEL);
        //?}
        int accent = mode == PerfController.Mode.FULL_USAGE ? 0xFF7EE36B : 0xFF6BC1E3;
        String state;
        if (SpongeRendClient.SKIPPER.isActive()) {
            state = String.format("SKIP x%d (scale %d%%)", SpongeRendClient.SKIPPER.level(), (int) (scale * 100));
        } else if (mode == PerfController.Mode.FULL_USAGE) {
            state = "max throughput";
        } else {
            state = "target " + SpongeRendClient.CONFIG.targetFps + " fps";
        }
        if (SpongeRendClient.CONFIG.adaptiveRenderDistance && mode == PerfController.Mode.FPS_MODE) {
            state += "  rd " + mc.options.renderDistance().get();
        }
        if (RenderScaleManager.lowQualityActive()) {
            state += "  LQ " + Math.round(RenderScaleManager.effectiveScale() * 100) + "%";
        }

        boolean ramOver = SpongeRendClient.CONFIG.maxRamMb > 0
                && ResourceMonitor.ramUsedMb() > SpongeRendClient.CONFIG.maxRamMb;
        boolean gpuOver = SpongeRendClient.CONFIG.maxGpuPct > 0
                && ResourceMonitor.gpuUtilPct() > SpongeRendClient.CONFIG.maxGpuPct;
        boolean vramOver = SpongeRendClient.CONFIG.maxVramPct > 0
                && ResourceMonitor.vramUsedPct() > SpongeRendClient.CONFIG.maxVramPct;
        boolean nvidia = ResourceMonitor.isNvidiaAvailable();

        texts.beginFrame();
        gui.fill(px, py, px + HudLayout.Widget.PANEL.width, py + HudLayout.Widget.PANEL.height, 0x900A0E14);
        drawText(gui, font, "SpongeRend", px + 4, py + 4, 0xFFFFFFFF);
        drawText(gui, font, modeText(mode), px + 4, py + 15, accent);
        drawText(gui, font, state, px + 4, py + 26, SpongeRendClient.SKIPPER.isActive() ? 0xFFE3C46B : 0xFF8FA3B8);
        drawText(gui, font, String.format("fps %d  low1 %d", Math.round(fps), Math.round(low1)), px + 4, py + 37,
                cpuBound ? 0xFFE36B6B : 0xFFC9D4E4);
        drawText(gui, font, String.format("frame %.1f ms %s", frameMs, cpuBound ? "CPU-BOUND" : ""), px + 4, py + 48,
                cpuBound ? 0xFFE3C46B : 0xFFC9D4E4);
        drawText(gui, font, String.format("chunks %d/%d per tick", granted, budget), px + 4, py + 59, 0xFFC9D4E4);
        drawText(gui, font, String.format("ram %d%% (%d/%d MB)", ResourceMonitor.ramUsedPct(),
                ResourceMonitor.ramUsedMb(), ResourceMonitor.ramMaxMb()), px + 4, py + 70,
                ramOver ? 0xFFE36B6B : 0xFF8FA3B8);
        drawText(gui, font, String.format("dQ %d  dF %d  LQ %d",
                DeltaStats.deltaQueue, DeltaStats.deltaFlushed, DeltaStats.lightQueue), px + 4, py + 81,
                0xFF8FA3B8);
        if (nvidia) {
            drawText(gui, font, String.format("gpu %d%%  vram %d%% (%d/%d MB)",
                    ResourceMonitor.gpuUtilPct(), ResourceMonitor.vramUsedPct(),
                    ResourceMonitor.vramUsedMb(), ResourceMonitor.vramTotalMb()), px + 4, py + 92,
                    gpuOver || vramOver ? 0xFFE36B6B : 0xFF8FA3B8);
        }

        // --- FPS heartbeat graph ------------------------------------------
        //? if >=26.1 {
        int gx = clampX(HudLayout.Widget.GRAPH, mc);
        int gy = clampY(HudLayout.Widget.GRAPH, mc);
        //?} else {
        //int gx = HudLayout.x(HudLayout.Widget.GRAPH);
        //int gy = HudLayout.y(HudLayout.Widget.GRAPH);
        //?}
        int graphTop = gy + 4;
        int graphH = 26;
        int graphBottom = graphTop + graphH;

        gui.fill(gx, gy, gx + HudLayout.Widget.GRAPH.width, gy + HudLayout.Widget.GRAPH.height, 0x900A0E14);
        int sampleCount = controller.recentFrameTimesInto(GRAPH_SAMPLES, 64);
        int barW = 2;
        double fpsMax = 120.0;
        int targetY = (int) (graphBottom - target / fpsMax * graphH);
        //? if >=26.1 {
        gui.verticalLine(gx + 4, graphTop, graphBottom, 0x40C9D4E4);
        gui.horizontalLine(gx + 4, gx + 4 + sampleCount * barW, targetY, 0x606BC1E3);
        //?} else {
        //gui.vLine(gx + 4, graphTop, graphBottom, 0x40C9D4E4);
        //gui.hLine(gx + 4, gx + 4 + sampleCount * barW, targetY, 0x606BC1E3);
        //?}
        for (int i = 0; i < sampleCount; i++) {
            double s = GRAPH_SAMPLES[i];
            int h = (int) Math.min(graphH, Math.max(1, s / fpsMax * graphH));
            int color = s >= target ? 0xFF7EE36B : s >= target * 0.7 ? 0xFFE3C46B : 0xFFE36B6B;
            //? if >=26.1 {
            gui.verticalLine(gx + 4 + i * barW, graphBottom - h, graphBottom, color);
            //?} else {
            //gui.vLine(gx + 4 + i * barW, graphBottom - h, graphBottom, color);
            //?}
        }
        drawText(gui, font, String.format("%d fps", Math.round(fps)), gx + 10 + sampleCount * barW, graphTop, 0xFFC9D4E4);
        drawText(gui, font, "target " + (int) target, gx + 10 + sampleCount * barW, graphTop + 11, 0xFF6BC1E3);

        // --- edit mode overlays -------------------------------------------
        if (HudLayout.isEditMode()) {
            gui.fill(px, py, px + 1, py + HudLayout.Widget.PANEL.height, editColor);
            gui.fill(px + HudLayout.Widget.PANEL.width - 1, py, px + HudLayout.Widget.PANEL.width, py + HudLayout.Widget.PANEL.height, editColor);
            gui.fill(px, py, px + HudLayout.Widget.PANEL.width, py + 1, editColor);
            gui.fill(px, py + HudLayout.Widget.PANEL.height - 1, px + HudLayout.Widget.PANEL.width, py + HudLayout.Widget.PANEL.height, editColor);
            gui.fill(gx, gy, gx + 1, gy + HudLayout.Widget.GRAPH.height, editColor);
            gui.fill(gx + HudLayout.Widget.GRAPH.width - 1, gy, gx + HudLayout.Widget.GRAPH.width, gy + HudLayout.Widget.GRAPH.height, editColor);
            gui.fill(gx, gy, gx + HudLayout.Widget.GRAPH.width, gy + 1, editColor);
            gui.fill(gx, gy + HudLayout.Widget.GRAPH.height - 1, gx + HudLayout.Widget.GRAPH.width, gy + HudLayout.Widget.GRAPH.height, editColor);
            drawText(gui, font, "EDIT MODE (G): drag widgets", px + 4, py + HudLayout.Widget.PANEL.height + 2, editColor);
        }
    }

    /** Flat fill routed through the per-version API (used by SpongeShades). */
    static void fillRect(Object gui, int x1, int y1, int x2, int y2, int color) {
        //? if >=26.1 {
        ((GuiGraphicsExtractor) gui).fill(x1, y1, x2, y2, color);
        //?} else {
        //((GuiGraphics) gui).fill(x1, y1, x2, y2, color);
        //?}
    }

    /** Draw with automatic text-collision avoidance (version-agnostic). */
    private static void drawText(Object gui, Font font, String text, int x, int y, int color) {
        long p = texts.placePacked(font, text, x, y);
        int tx = (int) (p >> 32);
        int ty = (int) p;
        //? if >=26.1 {
        ((GuiGraphicsExtractor) gui).text(font, text, tx, ty, color);
        //?} else {
        //((GuiGraphics) gui).drawString(font, text, tx, ty, color, false);
        //?}
    }

    //? if >=26.1 {
    private static int clampX(HudLayout.Widget w, Minecraft mc) {
        return Math.max(0, Math.min(HudLayout.x(w), mc.getWindow().getGuiScaledWidth() - w.width));
    }

    private static int clampY(HudLayout.Widget w, Minecraft mc) {
        return Math.max(0, Math.min(HudLayout.y(w), mc.getWindow().getGuiScaledHeight() - w.height));
    }
    //?}

    private static String modeText(PerfController.Mode mode) {
        return switch (mode) {
            case FULL_USAGE -> "FULL USAGE";
            case FPS_MODE -> "FPS MODE";
        };
    }
}
