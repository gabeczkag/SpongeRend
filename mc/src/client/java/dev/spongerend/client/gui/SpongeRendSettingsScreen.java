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
import dev.spongerend.client.SpongeRendClient;
import dev.spongerend.client.RenderScaleManager;
import dev.spongerend.config.Config;
import dev.spongerend.controller.PerfController;

import static dev.spongerend.client.gui.Widgets.ACCENT;
import static dev.spongerend.client.gui.Widgets.TEXT;

/**
 * SpongeRend settings screen, fully hand-drawn (own widgets, no vanilla
 * widgets): FPS target, meshing budgets, render-scale floor, vanilla render
 * and simulation distances, plus mode/Skip/HUD toggles. Values apply live;
 * config is saved on close.
 */
public class SpongeRendSettingsScreen extends Screen {
    private static final int COLUMN_X = 20;
    private static final int COLUMN2_X = 200;
    private static final int ROW_H = 30;
    private static final int W = 160;

    private final Screen parent;
    private final Config config = SpongeRendClient.CONFIG;

    public SpongeRendSettingsScreen(Screen parent) {
        super(Component.translatable("gui.spongerend.settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        var mc = Minecraft.getInstance();
        int row = 0;

        // Left column: SpongeRend core.
        addRenderableWidget(new Widgets.Slider(COLUMN_X, y(row++), W,
                Component.translatable("gui.spongerend.targetFps"),
                unit -> config.targetFps = lerp(unit, 15, 240),
                unit -> Component.literal(lerp(unit, 15, 240) + " fps")));
        addRenderableWidget(new Widgets.Slider(COLUMN_X, y(row++), W,
                Component.translatable("gui.spongerend.maxBudget"),
                unit -> config.maxBudget = lerp(unit, 1, 64),
                unit -> Component.literal(lerp(unit, 1, 64) + "/tick")));
        addRenderableWidget(new Widgets.Slider(COLUMN_X, y(row++), W,
                Component.translatable("gui.spongerend.minBudget"),
                unit -> config.minBudget = lerp(unit, 1, 24),
                unit -> Component.literal(lerp(unit, 1, 24) + "/tick")));
        addRenderableWidget(new Widgets.Slider(COLUMN_X, y(row++), W,
                Component.translatable("gui.spongerend.renderScale"),
                unit -> config.renderScalePct = lerp(unit, 25, 100),
                unit -> Component.literal(lerp(unit, 25, 100) + "%")));

        // Right column: resources (vanilla distances) + mode.
        var distance = mc.options.renderDistance();
        var simulation = mc.options.simulationDistance();
        Widgets.Slider renderDistanceSlider = new Widgets.Slider(COLUMN2_X, y(row), W,
                Component.translatable("gui.spongerend.renderDistance"),
                unit -> distance.set(lerp(unit, 2, 32)),
                unit -> Component.literal(lerp(unit, 2, 32) + " chunks"));
        renderDistanceSlider.setUnit(toUnit(distance.get(), 2, 32));
        addRenderableWidget(renderDistanceSlider);

        Widgets.Slider simulationSlider = new Widgets.Slider(COLUMN2_X, y(row + 1), W,
                Component.translatable("gui.spongerend.simulationDistance"),
                unit -> simulation.set(lerp(unit, 5, 33)),
                unit -> Component.literal(lerp(unit, 5, 33) + " chunks"));
        simulationSlider.setUnit(toUnit(simulation.get(), 5, 33));
        addRenderableWidget(simulationSlider);

        addRenderableWidget(new Widgets.Toggle(COLUMN2_X, y(row + 2), W,
                Component.translatable("gui.spongerend.mode"),
                SpongeRendClient.CONTROLLER.mode() == PerfController.Mode.FULL_USAGE,
                full -> {
                    SpongeRendClient.CONTROLLER.setMode(full ? PerfController.Mode.FULL_USAGE : PerfController.Mode.FPS_MODE);
                    config.mode = SpongeRendClient.CONTROLLER.mode().name();
                }));

        // Bottom rows.
        addRenderableWidget(new Widgets.Toggle(COLUMN_X, y(row), W,
                Component.translatable("gui.spongerend.skipProcessor"), config.skipProcessor,
                v -> config.skipProcessor = v));
        addRenderableWidget(new Widgets.Toggle(COLUMN_X, y(row + 1), W,
                Component.translatable("gui.spongerend.hud"), config.hud, v -> config.hud = v));
        addRenderableWidget(new Widgets.Toggle(COLUMN_X, y(row + 2), W,
                Component.translatable("gui.spongerend.lowQuality"), config.lowQuality,
                v -> {
                    config.lowQuality = v;
                    RenderScaleManager.setLowQuality(v, config.lowQualityScalePct);
                }));
        addRenderableWidget(new Widgets.Slider(COLUMN_X, y(row + 3), W,
                Component.translatable("gui.spongerend.lowQualityScale"),
                unit -> {
                    int pct = lerp(unit, 25, 100);
                    config.lowQualityScalePct = pct;
                    RenderScaleManager.setLowQuality(config.lowQuality, pct);
                },
                unit -> Component.literal(lerp(unit, 25, 100) + "%")));
        addRenderableWidget(new Widgets.Toggle(COLUMN_X, y(row + 4), W,
                Component.translatable("gui.spongerend.spongeMotion"), config.temporalBlend,
                v -> config.temporalBlend = v));

        addRenderableWidget(new Widgets.Button(COLUMN2_X, y(row + 3), W,
                Component.translatable("gui.spongerend.resources"),
                () -> openScreen(new ResourceSettingsScreen(this))));
        addRenderableWidget(new Widgets.Button(COLUMN2_X, y(row + 1), W,
                Component.translatable("gui.spongerend.editHud"),
                () -> {
                    openScreen(null);
                    HudLayout.toggleEditMode();
                }));

        addRenderableWidget(new Widgets.Button(this.width / 2 - 60, this.height - 30, 120,
                Component.translatable("gui.spongerend.done"), this::onClose));
    }

    private int y(int row) {
        return 40 + row * ROW_H;
    }

    private static int lerp(double unit, int min, int max) {
        return (int) Math.round(min + Math.max(0.0, Math.min(1.0, unit)) * (max - min));
    }

    private static double toUnit(int value, int min, int max) {
        return Math.max(0.0, Math.min(1.0, (value - min) / (double) (max - min)));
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
        int gw = this.width;
        int gh = this.height;
        gui.fill(0, 0, gw, gh, 0xB0000000);
        gui.centered(font, this.title, gw / 2, 16, 0xFFFFFFFF);
        gui.text(font, Component.translatable("gui.spongerend.coreSection"), COLUMN_X, 30, ACCENT);
        gui.text(font, Component.translatable("gui.spongerend.resourcesSection"), COLUMN2_X, 30, ACCENT);
        gui.text(font, Component.translatable("gui.spongerend.hint", "O", "G", "V"),
                COLUMN_X, gh - 14, TEXT);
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
