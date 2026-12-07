package dev.spongerend.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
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
        boolean relief = SpongeRendClient.SKIPPER.isActive();
        String state;
        if (relief) {
            int reliefMax = Math.min(SpongeRendClient.CONFIG.maxSkipLevel,
                    RenderScaleManager.supported() ? 5 : 4);
            int reliefLevel = Math.min(SpongeRendClient.SKIPPER.level(), reliefMax);
            state = tr("hud.spongerend.relief", reliefLevel, reliefMax);
        } else if (mode == PerfController.Mode.FULL_USAGE) {
            state = tr("hud.spongerend.maxPerf");
        } else {
            state = tr("hud.spongerend.target", SpongeRendClient.CONFIG.targetFps);
            if (SpongeRendClient.CONFIG.adaptiveRenderDistance) {
                state += " · " + tr("hud.spongerend.range", mc.options.renderDistance().get());
            }
        }
        if (RenderScaleManager.lowQualityActive()) {
            state += " · " + tr("hud.spongerend.scale", Math.round(RenderScaleManager.effectiveScale() * 100));
        }

        boolean ramOver = SpongeRendClient.CONFIG.maxRamMb > 0
                && ResourceMonitor.ramUsedMb() > SpongeRendClient.CONFIG.maxRamMb;
        boolean gpuOver = SpongeRendClient.CONFIG.maxGpuPct > 0
                && ResourceMonitor.isGpuUtilAvailable()
                && ResourceMonitor.gpuUtilPct() > SpongeRendClient.CONFIG.maxGpuPct;
        boolean vramOver = (SpongeRendClient.CONFIG.maxVramMb > 0
                && ResourceMonitor.vramUsedMb() > SpongeRendClient.CONFIG.maxVramMb)
                || (SpongeRendClient.CONFIG.maxVramPct > 0
                && ResourceMonitor.vramUsedPct() > SpongeRendClient.CONFIG.maxVramPct);
        boolean gpu = ResourceMonitor.isGpuAvailable();

        int panelW = HudLayout.Widget.PANEL.width;
        int panelH = HudLayout.Widget.PANEL.height;
        texts.beginFrame();
        gui.fill(px, py, px + panelW, py + panelH, 0x900A0E14);
        gui.fill(px, py, px + 2, py + panelH, accent);
        drawText(gui, font, "SpongeRend", px + 6, py + 4, 0xFFFFFFFF);
        drawText(gui, font, modeText(mode), px + 6, py + 15, accent);
        drawText(gui, font, state, px + 6, py + 26, relief ? 0xFFE3C46B : 0xFF8FA3B8);

        String fpsText = tr("hud.spongerend.fps", Math.round(fps));
        drawText(gui, font, fpsText, px + 6, py + 37, 0xFFFFFFFF);
        String lowText = tr("hud.spongerend.low1", Math.round(low1));
        drawText(gui, font, lowText, px + panelW - font.width(lowText) - 6, py + 37, 0xFF8FA3B8);

        String frameText = tr("hud.spongerend.frame", String.format("%.1f", frameMs));
        if (cpuBound) {
            frameText += " · " + tr("hud.spongerend.cpu");
        }
        drawText(gui, font, frameText, px + 6, py + 48, cpuBound ? 0xFFE3C46B : 0xFFC9D4E4);
        drawText(gui, font, tr("hud.spongerend.chunks", granted, budget), px + 6, py + 59, 0xFFC9D4E4);
        drawText(gui, font, tr("hud.spongerend.ram", ResourceMonitor.ramUsedPct(),
                ResourceMonitor.ramUsedMb(), ResourceMonitor.ramMaxMb()), px + 6, py + 70,
                ramOver ? 0xFFE36B6B : 0xFF8FA3B8);
        drawText(gui, font, tr("hud.spongerend.queue",
                DeltaStats.deltaQueue, DeltaStats.lightQueue), px + 6, py + 81, 0xFF8FA3B8);
        if (gpu) {
            drawText(gui, font, tr("hud.spongerend.gpu",
                    ResourceMonitor.gpuUtilPct(), ResourceMonitor.vramUsedMb(),
                    ResourceMonitor.vramTotalMb()), px + 6, py + 92,
                    gpuOver || vramOver ? 0xFFE36B6B : 0xFF8FA3B8);
        }

        // --- FPS heartbeat graph ------------------------------------------
        boolean showGraph = SpongeRendClient.CONFIG.hudGraph;
        int gx = 0;
        int gy = 0;
        if (showGraph) {
            //? if >=26.1 {
            gx = clampX(HudLayout.Widget.GRAPH, mc);
            gy = clampY(HudLayout.Widget.GRAPH, mc);
            //?} else {
            //gx = HudLayout.x(HudLayout.Widget.GRAPH);
            //gy = HudLayout.y(HudLayout.Widget.GRAPH);
            //?}
            int graphTop = gy + 4;
            int graphH = 30;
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
            drawText(gui, font, tr("hud.spongerend.fps", Math.round(fps)),
                    gx + 10 + sampleCount * barW, graphTop, 0xFFC9D4E4);
            drawText(gui, font, tr("hud.spongerend.graphTarget", (int) target),
                    gx + 10 + sampleCount * barW, graphTop + 11, 0xFF6BC1E3);
        }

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
            drawText(gui, font, tr("hud.spongerend.edit"), px + 6, py + panelH + 2, editColor);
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
        return tr(mode == PerfController.Mode.FULL_USAGE
                ? "hud.spongerend.mode.full"
                : "hud.spongerend.mode.saver");
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }
}
