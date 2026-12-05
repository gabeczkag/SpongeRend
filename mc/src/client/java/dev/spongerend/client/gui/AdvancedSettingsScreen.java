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

import dev.spongerend.client.RenderScaleManager;
import dev.spongerend.client.SpongeRendClient;
import dev.spongerend.config.Config;

import static dev.spongerend.client.gui.Widgets.ACCENT;
import static dev.spongerend.client.gui.Widgets.TEXT;

/**
 * Advanced knobs that do not fit the three main cards: how far the relief
 * ladder may go, the lowest adaptive render distance, the ShaderGuard floor,
 * streaming prefetch, and the delta/light/profiler switches. Two compact
 * columns keep it inside the 427×240 GUI-scaled viewport.
 */
public class AdvancedSettingsScreen extends Screen {
    private static final int ROW_H = 24;
    private static final int CARD_HEADER = 18;
    private static final int CARD_PAD = 10;

    private final Screen parent;
    private final Config config = SpongeRendClient.CONFIG;
    private int x;
    private int w;
    private int topY;
    private int cardH;

    public AdvancedSettingsScreen(Screen parent) {
        super(Component.translatable("gui.spongerend.advanced.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        w = Math.min(380, this.width - 40);
        x = (this.width - w) / 2;
        topY = 38;
        cardH = CARD_HEADER + 4 * ROW_H + 2;
        int slotW = (w - 3 * CARD_PAD) / 2;
        int lx = x + CARD_PAD;
        int rx = lx + slotW + CARD_PAD;
        int ly = topY + CARD_HEADER;
        int reliefMax = RenderScaleManager.supported() ? 5 : 4;

        // Left column: relief and prefetch.
        Widgets.Slider relief = new Widgets.Slider(lx, ly, slotW,
                Component.translatable("gui.spongerend.advanced.relief"),
                unit -> config.maxSkipLevel = lerp(unit, 0, reliefMax),
                unit -> {
                    int v = lerp(unit, 0, reliefMax);
                    return Component.literal(v == 0 ? "OFF" : v + " / " + reliefMax);
                });
        relief.setUnit(toUnit(Math.min(config.maxSkipLevel, reliefMax), 0, reliefMax));
        addRenderableWidget(relief);

        Widgets.Slider minRd = new Widgets.Slider(lx, row(ly, 1), slotW,
                Component.translatable("gui.spongerend.advanced.minRenderDistance"),
                unit -> config.minRenderDistance = lerp(unit, 2, 16),
                unit -> Component.translatable("gui.spongerend.chunks", lerp(unit, 2, 16)));
        minRd.setUnit(toUnit(config.minRenderDistance, 2, 16));
        addRenderableWidget(minRd);

        Widgets.Slider shaderFps = new Widgets.Slider(lx, row(ly, 2), slotW,
                Component.translatable("gui.spongerend.advanced.shaderMinFps"),
                unit -> config.shaderMinFps = lerp(unit, 15, 90),
                unit -> Component.literal(lerp(unit, 15, 90) + " FPS"));
        shaderFps.setUnit(toUnit(config.shaderMinFps, 15, 90));
        addRenderableWidget(shaderFps);

        Widgets.Slider prefetch = new Widgets.Slider(lx, row(ly, 3), slotW,
                Component.translatable("gui.spongerend.advanced.prefetchDistance"),
                unit -> config.prefetchDistance = lerp(unit, 1, 8),
                unit -> Component.translatable("gui.spongerend.chunks", lerp(unit, 1, 8)));
        prefetch.setUnit(toUnit(config.prefetchDistance, 1, 8));
        addRenderableWidget(prefetch);

        // Right column: toggles.
        addRenderableWidget(new Widgets.Toggle(rx, ly, slotW,
                Component.translatable("gui.spongerend.advanced.deltaUpdates"), config.deltaUpdates,
                v -> config.deltaUpdates = v));
        addRenderableWidget(new Widgets.Toggle(rx, row(ly, 1), slotW,
                Component.translatable("gui.spongerend.advanced.lightBatching"), config.lightBatching,
                v -> config.lightBatching = v));
        addRenderableWidget(new Widgets.Toggle(rx, row(ly, 2), slotW,
                Component.translatable("gui.spongerend.advanced.profiler"), config.profiler,
                v -> config.profiler = v));
        addRenderableWidget(new Widgets.Toggle(rx, row(ly, 3), slotW,
                Component.translatable("gui.spongerend.advanced.prefetch"), config.chunkPrefetch,
                v -> config.chunkPrefetch = v));

        int doneY = Math.max(topY + cardH + 2, this.height - 36);
        addRenderableWidget(new Widgets.Button(this.width / 2 - 50, doneY, 100,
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
        gui.fill(0, 0, this.width, this.height, 0xD00C1118);
        gui.fill(0, 0, this.width, 2, ACCENT);
        gui.centered(font, this.title, this.width / 2, 12, 0xFFFFFFFF);
        gui.centered(font, Component.translatable("gui.spongerend.advanced.subtitle"),
                this.width / 2, 25, TEXT);

        gui.fill(x - 12, topY, x + w + 12, topY + cardH, 0x70101822);
        gui.fill(x - 12, topY, x + w + 12, topY + 1, 0x506BC1E3);
        gui.fill(x - 12, topY + cardH - 1, x + w + 12, topY + cardH, 0x306BC1E3);
        gui.text(font, Component.translatable("gui.spongerend.advanced.section"),
                x, topY + 5, ACCENT);

        gui.centered(font, Component.translatable("gui.spongerend.advanced.hint"),
                this.width / 2, this.height - 12, 0xFF8FA3B8);
    }

    private void openScreen(Screen screen) {
        //? if >=26.1 {
        this.minecraft.setScreenAndShow(screen);
        //?} else {
        //this.minecraft.setScreen(screen);
        //?}
    }
}
