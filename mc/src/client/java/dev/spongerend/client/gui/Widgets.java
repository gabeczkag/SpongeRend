package dev.spongerend.client.gui;

//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?}
//? if <26.1 {
//import net.minecraft.client.gui.GuiGraphics;
//?}
//? if >=1.21.9 {
import net.minecraft.client.input.MouseButtonEvent;
//?}

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * SpongeRend's own widget kit — hand-drawn, flat panels, track + knob
 * sliders, no vanilla textures. One visual language with the HUD. Version
 * differences (26.x extractor pipeline vs legacy render pipeline) live in
 * the {@link Draw} adapters; everything else is shared.
 */
final class Widgets {
    private Widgets() {
    }

    // SpongeRend palette (same as the HUD).
    static final int TRACK = 0xFF1A2530;
    static final int KNOB = 0xFFC9D4E4;
    static final int ACCENT = 0xFF6BC1E3;
    static final int GREEN = 0xFF7EE36B;
    static final int RED = 0xFFE36B6B;
    static final int TEXT = 0xFFC9D4E4;


    /** Text with shadow off, routed through the per-version API. */
    static <G> void text(G gui, Font font, Component s, int x, int y, int color) {
        of2(gui).text(font, s, x, y, color);
    }

    /** Centered text, routed through the per-version API. */
    static <G> void centered(G gui, Font font, Component c, int cx, int y, int color) {
        of2(gui).centered(font, c, cx, y, color);
    }

    @SuppressWarnings("unchecked")
    private static <G> Draw of2(G gui) {
        //? if >=26.1 {
        return of((GuiGraphicsExtractor) gui);
        //?} else {
        //return of((GuiGraphics) gui);
        //?}
    }

    /** Minimal drawing surface both Minecraft pipelines can provide. */
    interface Draw {
        void fill(int x1, int y1, int x2, int y2, int color);
        void text(Font font, Component s, int x, int y, int color);
        void centered(Font font, Component c, int cx, int y, int color);
    }

    //? if >=26.1 {
    static Draw of(GuiGraphicsExtractor gui) {
        return new Draw() {
            @Override public void fill(int x1, int y1, int x2, int y2, int c) { gui.fill(x1, y1, x2, y2, c); }
            @Override public void text(Font f, Component s, int x, int y, int c) { gui.text(f, s, x, y, c); }
            @Override public void centered(Font f, Component s, int cx, int y, int c) { gui.centeredText(f, s, cx, y, c); }
        };
    }
    //?} else {
    //static Draw of(GuiGraphics gui) {
    //    return new Draw() {
    //        @Override public void fill(int x1, int y1, int x2, int y2, int c) { gui.fill(x1, y1, x2, y2, c); }
    //        @Override public void text(Font f, Component s, int x, int y, int c) { gui.drawString(f, s, x, y, c, false); }
    //        @Override public void centered(Font f, Component s, int cx, int y, int c) { gui.drawCenteredString(f, s, cx, y, c); }
    //    };
    //}
    //?}

    /** Own-styled slider: label + live value on top, track + knob below. */
    static class Slider extends AbstractWidget {
        private final Component label;
        private final DoubleConsumer apply;
        private final DoubleFunction<Component> message;
        private boolean dragging;
        private double value;

        /** value in 0..1 */
        Slider(int x, int y, int w, Component label,
               DoubleConsumer apply, DoubleFunction<Component> message) {
            super(x, y, w, 24, Component.empty());
            this.label = label;
            this.apply = apply;
            this.message = message;
            this.value = 0.5;
            refresh();
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            // SpongeRend widgets skip vanilla narration for now.
        }

        private void refresh() {
            setMessage(message.apply(value));
        }

        private void updateFrom(double mouseX) {
            int pad = 8;
            value = Math.max(0.0, Math.min(1.0, (mouseX - getX() - pad) / (double) (width - 2 * pad)));
            apply.accept(value);
            refresh();
        }

        //? if >=1.21.9 {
        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (!active) {
                return;
            }
            dragging = true;
            updateFrom(event.x());
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            if (dragging) {
                updateFrom(event.x());
            }
        }

        @Override
        public void onRelease(MouseButtonEvent event) {
            dragging = false;
        }
        //?} else {
        //@Override
        //public void onClick(double mouseX, double mouseY) {
        //    if (!active) {
        //        return;
        //    }
        //    dragging = true;
        //    updateFrom(mouseX);
        //}
        //
        //@Override
        //protected void onDrag(double mouseX, double mouseY, double dx, double dy) {
        //    if (dragging) {
        //        updateFrom(mouseX);
        //    }
        //}
        //
        //@Override
        //public void onRelease(double mouseX, double mouseY) {
        //    dragging = false;
        //}
        //?}

        void setUnit(double unit) {
            value = Math.max(0.0, Math.min(1.0, unit));
            refresh();
        }

        //? if >=26.1 {
        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float delta) {
            paint(of(gui), mouseX, mouseY);
        }
        //?} else {
        //@Override
        //protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float delta) {
        //    paint(of(gui), mouseX, mouseY);
        //}
        //?}

        private void paint(Draw gui, int mouseX, int mouseY) {
            var font = Minecraft.getInstance().font;
            int trackY = getY() + height - 8;
            int pad = 8;
            int trackW = width - 2 * pad;
            int knobX = getX() + pad + (int) (value * (trackW - 4));

            // Text row: label left, value right — the value drops to its own
            // row when the two would overlap (auto text hitboxes).
            Component valueText = message.apply(value);
            int labelW = font.width(label);
            int valueW = font.width(valueText);
            int labelColor = active ? TEXT : 0xFF647080;
            int valueColor = active ? ACCENT : 0xFF647080;
            gui.text(font, label, getX(), getY() + 2, labelColor);
            boolean fits = labelW + valueW + 10 <= width;
            int valueY = fits ? getY() + 2 : getY() + 2 + font.lineHeight + 1;
            if (!fits && valueY + font.lineHeight > trackY - 2) {
                valueY = getY() + 2;
            }
            gui.text(font, valueText, getX() + width - valueW, valueY, valueColor);

            // Track + progress + knob.
            gui.fill(getX() + pad, trackY, getX() + pad + trackW, trackY + 4, TRACK);
            gui.fill(getX() + pad, trackY, knobX, trackY + 4, active ? ACCENT : 0xFF33404D);
            gui.fill(knobX - 2, trackY - 3, knobX + 2, trackY + 7, active ? KNOB : 0xFF647080);
        }
    }

    /** Own-styled action button (borderless, hover highlight). */
    static class Button extends AbstractWidget {
        private final Runnable onPress;

        Button(int x, int y, int w, Component label, Runnable onPress) {
            super(x, y, w, 20, Component.empty());
            this.onPress = onPress;
            setMessage(label);
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            // SpongeRend widgets skip vanilla narration for now.
        }

        //? if >=1.21.9 {
        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (!active) {
                return;
            }
            playButtonClickSound(Minecraft.getInstance().getSoundManager());
            onPress.run();
        }
        //?} else {
        //@Override
        //public void onClick(double mouseX, double mouseY) {
        //    if (!active) {
        //        return;
        //    }
        //    playDownSound(Minecraft.getInstance().getSoundManager());
        //    onPress.run();
        //}
        //?}

        //? if >=26.1 {
        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float delta) {
            paint(of(gui), mouseX, mouseY);
        }
        //?} else {
        //@Override
        //protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float delta) {
        //    paint(of(gui), mouseX, mouseY);
        //}
        //?}

        private void paint(Draw gui, int mouseX, int mouseY) {
            var font = Minecraft.getInstance().font;
            boolean hover = mouseX >= getX() && mouseX < getX() + width && mouseY >= getY() && mouseY < getY() + height;
            gui.fill(getX(), getY(), getX() + width, getY() + height, hover ? 0xFF16222E : TRACK);
            gui.centered(font, getMessage(), getX() + width / 2, getY() + 6, hover ? 0xFFFFFFFF : TEXT);
        }
    }

    /** Own-styled on/off toggle. */
    static class Toggle extends AbstractWidget {
        private final Component label;
        private final Consumer<Boolean> apply;
        private boolean state;

        Toggle(int x, int y, int w, Component label, boolean initial, Consumer<Boolean> apply) {
            super(x, y, w, 20, Component.empty());
            this.label = label;
            this.apply = apply;
            this.state = initial;
        }

        @Override
        public void updateWidgetNarration(NarrationElementOutput output) {
            // SpongeRend widgets skip vanilla narration for now.
        }

        //? if >=1.21.9 {
        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (!active) {
                return;
            }
            state = !state;
            playButtonClickSound(Minecraft.getInstance().getSoundManager());
            apply.accept(state);
        }
        //?} else {
        //@Override
        //public void onClick(double mouseX, double mouseY) {
        //    if (!active) {
        //        return;
        //    }
        //    state = !state;
        //    playDownSound(Minecraft.getInstance().getSoundManager());
        //    apply.accept(state);
        //}
        //?}

        //? if >=26.1 {
        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float delta) {
            paint(of(gui));
        }
        //?} else {
        //@Override
        //protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float delta) {
        //    paint(of(gui));
        //}
        //?}

        private void paint(Draw gui) {
            var font = Minecraft.getInstance().font;
            gui.fill(getX(), getY(), getX() + width, getY() + height, TRACK);
            gui.text(font, label, getX() + 6, getY() + 6, active ? TEXT : 0xFF647080);
            Component stateText = Component.literal(state ? "ON" : "OFF");
            int stateWidth = font.width(stateText);
            int stateColor = !active ? 0xFF647080 : state ? GREEN : RED;
            gui.fill(getX() + width - stateWidth - 10, getY() + 3, getX() + width - 4, getY() + height - 3,
                    !active ? 0x30404040 : state ? 0x407EE36B : 0x40E36B6B);
            gui.centered(font, stateText, getX() + width - stateWidth / 2 - 7, getY() + 6, stateColor);
        }
    }
}
