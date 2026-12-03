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

import dev.spongerend.client.HudLayout;
import dev.spongerend.client.RenderScaleManager;
import dev.spongerend.client.SpongeRendClient;
import dev.spongerend.config.Config;
import dev.spongerend.controller.PerfController;

import static dev.spongerend.client.gui.Widgets.ACCENT;
import static dev.spongerend.client.gui.Widgets.TEXT;

/**
 * SpongeRend settings screen, fully hand-drawn (own widgets, no vanilla
 * widgets): three compact cards with clear names instead of engine jargon.
 * The layout targets the common 427×240 GUI-scaled viewport (854×480 at
 * scale 2), so it also fits smaller windows. Values apply live; config is
 * saved on close.
 */
public class SpongeRendSettingsScreen extends Screen {
    private static final int GAP = 8;
    private static final int ROW_H = 24;
    private static final int CARD_HEADER = 18;
    private static final int CARD_PAD = 8;

    private final Screen parent;
    private final Config config = SpongeRendClient.CONFIG;

    private int cardW;
    private int leftX;
    private int midX;
    private int rightX;
    private int topY;
    private int cardH;

    public SpongeRendSettingsScreen(Screen parent) {
        super(Component.translatable("gui.spongerend.settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        var mc = Minecraft.getInstance();
        int margin = 10;
        cardW = Math.min(220, Math.max(92, (this.width - 2 * margin - 2 * GAP) / 3));
        leftX = (this.width - (3 * cardW + 2 * GAP)) / 2;
        midX = leftX + cardW + GAP;
        rightX = midX + cardW + GAP;
        topY = 40;
        cardH = CARD_HEADER + 5 * ROW_H + 2;

        int w = cardW - 2 * CARD_PAD;
        int lx = leftX + CARD_PAD;
        int mx = midX + CARD_PAD;
        int rx = rightX + CARD_PAD;
        int ly = topY + CARD_HEADER;
        boolean scaleSupported = RenderScaleManager.supported();

        // Card 1: throughput.
        Widgets.Slider targetFps = new Widgets.Slider(lx, ly, w,
                Component.translatable("gui.spongerend.targetFpsShort"),
                unit -> config.targetFps = lerp(unit, 15, 240),
                unit -> Component.literal(lerp(unit, 15, 240) + " FPS"));
        targetFps.setUnit(toUnit(config.targetFps, 15, 240));
        addRenderableWidget(targetFps);

        Widgets.Slider maxBudget = new Widgets.Slider(lx, row(ly, 1), w,
                Component.translatable("gui.spongerend.maxBudgetShort"),
                unit -> config.maxBudget = lerp(unit, 1, 64),
                unit -> Component.literal(lerp(unit, 1, 64) + "/tick"));
        maxBudget.setUnit(toUnit(config.maxBudget, 1, 64));
        addRenderableWidget(maxBudget);

        Widgets.Slider minBudget = new Widgets.Slider(lx, row(ly, 2), w,
                Component.translatable("gui.spongerend.minBudgetShort"),
                unit -> config.minBudget = lerp(unit, 1, 24),
                unit -> Component.literal(lerp(unit, 1, 24) + "/tick"));
        minBudget.setUnit(toUnit(config.minBudget, 1, 24));
        addRenderableWidget(minBudget);

        addRenderableWidget(new Widgets.Toggle(lx, row(ly, 3), w,
                Component.translatable("gui.spongerend.skipProcessorShort"), config.skipProcessor,
                v -> config.skipProcessor = v));
        addRenderableWidget(new Widgets.Toggle(lx, row(ly, 4), w,
                Component.translatable("gui.spongerend.hudShort"), config.hud, v -> config.hud = v));

        // Card 2: image quality.
        Widgets.Slider renderScale = new Widgets.Slider(mx, ly, w,
                Component.translatable("gui.spongerend.renderScaleShort"),
                unit -> {
                    if (scaleSupported) {
                        config.renderScalePct = lerp(unit, 25, 100);
                    }
                },
                unit -> scaleSupported
                        ? Component.literal(lerp(unit, 25, 100) + "%")
                        : Component.translatable("gui.spongerend.na"));
        renderScale.setUnit(toUnit(config.renderScalePct, 25, 100));
        renderScale.active = scaleSupported;
        addRenderableWidget(renderScale);

        Widgets.Toggle lowQuality = new Widgets.Toggle(mx, row(ly, 1), w,
                Component.translatable("gui.spongerend.lowQualityShort"), config.lowQuality,
                v -> {
                    config.lowQuality = v;
                    if (scaleSupported) {
                        RenderScaleManager.setLowQuality(v, config.lowQualityScalePct);
                    }
                });
        lowQuality.active = scaleSupported;
        addRenderableWidget(lowQuality);

        Widgets.Slider lowQualityScale = new Widgets.Slider(mx, row(ly, 2), w,
                Component.translatable("gui.spongerend.lowQualityScaleShort"),
                unit -> {
                    if (scaleSupported) {
                        int pct = lerp(unit, 25, 100);
                        config.lowQualityScalePct = pct;
                        RenderScaleManager.setLowQuality(config.lowQuality, pct);
                    }
                },
                unit -> scaleSupported
                        ? Component.literal(lerp(unit, 25, 100) + "%")
                        : Component.translatable("gui.spongerend.na"));
        lowQualityScale.setUnit(toUnit(config.lowQualityScalePct, 25, 100));
        lowQualityScale.active = scaleSupported;
        addRenderableWidget(lowQualityScale);

        addRenderableWidget(new Widgets.Toggle(mx, row(ly, 3), w,
                Component.translatable("gui.spongerend.spongeMotionShort"), config.temporalBlend,
                v -> config.temporalBlend = v));
        addRenderableWidget(new Widgets.Toggle(mx, row(ly, 4), w,
                Component.translatable("gui.spongerend.shaderGuardShort"), config.shaderGuard,
                v -> config.shaderGuard = v));

        // Card 3: world + HUD.
        var distance = mc.options.renderDistance();
        Widgets.Slider renderDistance = new Widgets.Slider(rx, ly, w,
                Component.translatable("gui.spongerend.renderDistanceShort"),
                unit -> distance.set(lerp(unit, 2, 32)),
                unit -> Component.translatable("gui.spongerend.chunks", lerp(unit, 2, 32)));
        renderDistance.setUnit(toUnit(distance.get(), 2, 32));
        addRenderableWidget(renderDistance);

        var simulation = mc.options.simulationDistance();
        Widgets.Slider simulationDistance = new Widgets.Slider(rx, row(ly, 1), w,
                Component.translatable("gui.spongerend.simulationDistanceShort"),
                unit -> simulation.set(lerp(unit, 5, 33)),
                unit -> Component.translatable("gui.spongerend.chunks", lerp(unit, 5, 33)));
        simulationDistance.setUnit(toUnit(simulation.get(), 5, 33));
        addRenderableWidget(simulationDistance);

        addRenderableWidget(new Widgets.Toggle(rx, row(ly, 2), w,
                Component.translatable("gui.spongerend.fpsModeShort"),
                SpongeRendClient.CONTROLLER.mode() == PerfController.Mode.FPS_MODE,
                saver -> {
                    SpongeRendClient.CONTROLLER.setMode(saver
                            ? PerfController.Mode.FPS_MODE
                            : PerfController.Mode.FULL_USAGE);
                    config.mode = SpongeRendClient.CONTROLLER.mode().name();
                }));

        addRenderableWidget(new Widgets.Button(rx, row(ly, 3), w,
                Component.translatable("gui.spongerend.editHudShort"),
                () -> {
                    openScreen(null);
                    HudLayout.toggleEditMode();
                }));

        addRenderableWidget(new Widgets.Button(rx, row(ly, 4), w,
                Component.translatable("gui.spongerend.resourcesShort"),
                () -> openScreen(new ResourceSettingsScreen(this))));

        int footerY = Math.max(topY + cardH + 4, this.height - 44);
        addRenderableWidget(new Widgets.Button(this.width / 2 - 120, footerY, 110,
                Component.translatable("gui.spongerend.advanced"),
                () -> openScreen(new AdvancedSettingsScreen(this))));
        addRenderableWidget(new Widgets.Button(this.width / 2 + 10, footerY, 110,
                Component.translatable("gui.spongerend.done"), this::onClose));
    }

    private int row(int start, int index) {
        return start + index * ROW_H;
    }

    private static int lerp(double unit, int min, int max) {
        return (int) Math.round(min + Math.max(0.0, Math.min(1.0, unit)) * (max - min));
    }

    private static double toUnit(int value, int min, int max) {
        return Math.max(0.0, Math.min(1.0, (value - min) / (double) (max - min)));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    @Override
    public void onClose() {
        config.save();
        SpongeRendClient.applyConfigToController();
        openScreen(parent);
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
        int width = this.width;
        int height = this.height;
        gui.fill(0, 0, width, height, 0xD00C1118);
        gui.fill(0, 0, width, 2, ACCENT);

        gui.centered(font, this.title, width / 2, 12, 0xFFFFFFFF);
        gui.centered(font, Component.translatable("gui.spongerend.settings.subtitle"),
                width / 2, 25, TEXT);

        PerfController.Mode mode = SpongeRendClient.CONTROLLER.mode();
        if (width >= 520) {
            String modeName = tr(mode == PerfController.Mode.FULL_USAGE
                    ? "gui.spongerend.modeFull"
                    : "gui.spongerend.modeSaver");
            int modeW = font.width(modeName);
            int badgeX = width - modeW - 26;
            int accent = mode == PerfController.Mode.FULL_USAGE ? 0xFF7EE36B : 0xFF6BC1E3;
            gui.fill(badgeX - 8, 11, badgeX + modeW + 8, 30, 0x50101822);
            gui.text(font, Component.literal(modeName), badgeX, 16, accent);
        }

        card(gui, leftX, topY, cardW, cardH, "gui.spongerend.performanceSection");
        card(gui, midX, topY, cardW, cardH, "gui.spongerend.visualsSection");
        card(gui, rightX, topY, cardW, cardH, "gui.spongerend.worldSection");

        int hintY = height - 12;
        gui.fill(leftX, hintY - 8, rightX + cardW, hintY - 7, 0x30C9D4E4);
        String hint = RenderScaleManager.supported()
                ? tr("gui.spongerend.hint")
                : tr("gui.spongerend.hint.scaleUnsupported");
        gui.centered(font, Component.literal(hint), width / 2, hintY, 0xFF8FA3B8);
    }

    private void card(Widgets.Draw gui, int x, int y, int w, int h, String titleKey) {
        gui.fill(x, y, x + w, y + h, 0x70101822);
        gui.fill(x, y, x + w, y + 1, 0x506BC1E3);
        gui.fill(x, y, x + 1, y + h, 0x306BC1E3);
        gui.fill(x + w - 1, y, x + w, y + h, 0x306BC1E3);
        gui.fill(x, y + h - 1, x + w, y + h, 0x306BC1E3);
        gui.text(font, Component.translatable(titleKey), x + CARD_PAD, y + 5, ACCENT);
    }

    /** Screen opening differs between Minecraft versions. */
    private void openScreen(Screen screen) {
        //? if >=26.1 {
        this.minecraft.setScreenAndShow(screen);
        //?} else {
        //this.minecraft.setScreen(screen);
        //?}
    }
}
