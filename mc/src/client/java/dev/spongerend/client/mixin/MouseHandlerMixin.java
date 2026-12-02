package dev.spongerend.client.mixin;

//? if >=1.21.9 {
import net.minecraft.client.input.MouseButtonInfo;
//?}

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.spongerend.client.HudLayout;

/**
 * HUD edit mode mouse hooks: in edit mode (G) a left-click grabs the widget
 * under the cursor, dragging moves it and releasing persists the position.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    // GLFW-compatible values; the constants are stable across Minecraft 1.20–26.3.
    private static final int PRESS = 1;
    private static final int RELEASE = 0;
    private static final int LEFT = 0;
    //? if >=1.21.9 {
    @Inject(at = @At("HEAD"), method = "onButton", cancellable = true)
    private void spongerend$onButton(long window, MouseButtonInfo info, int action, CallbackInfo cir) {
        handleButton(info.button(), action, cir);
    }
    //?} else {
    //@Inject(at = @At("HEAD"), method = "onPress", cancellable = true)
    //private void spongerend$onButton(long window, int button, int action, int mods, CallbackInfo cir) {
    //    handleButton(button, action, cir);
    //}
    //?}

    private void handleButton(int button, int action, CallbackInfo cir) {
        if (action == PRESS && button == LEFT) {
            Minecraft mc = Minecraft.getInstance();
            double scale = mc.getWindow().getGuiScale();
            if (HudLayout.press(mc.mouseHandler.xpos() / scale, mc.mouseHandler.ypos() / scale)) {
                cir.cancel(); // edit mode eats the click instead of the world
            }
        } else if (action == RELEASE) {
            HudLayout.release();
        }
    }

    //? if >=26.3 {
    //@Inject(at = @At("HEAD"), method = "onMove")
    //private void spongerend$onMove(long window, double mouseX, double mouseY,
    //                               double deltaX, double deltaY, CallbackInfo ci) {
    //    handleMove(mouseX, mouseY);
    //}
    //?} else {
    @Inject(at = @At("HEAD"), method = "onMove")
    private void spongerend$onMove(long window, double mouseX, double mouseY, CallbackInfo ci) {
        handleMove(mouseX, mouseY);
    }
    //?}

    private void handleMove(double mouseX, double mouseY) {
        if (!HudLayout.isDragging()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // Mouse coords are window pixels; the HUD draws in GUI-scaled pixels.
        double scale = mc.getWindow().getGuiScale();
        HudLayout.move(mouseX / scale, mouseY / scale,
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }
}
