package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.combat.AimAssist;
import dev.pitufos.client.modules.visual.FreeLook;
import dev.pitufos.client.modules.visual.Zoom;
import dev.pitufos.client.modules.visual.Freecam;
import dev.pitufos.client.setting.KeybindSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void pitufos$button(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (window != mc.getWindow().handle()) return;
        if (action == GLFW.GLFW_PRESS) KeybindSetting.tapped(button.button());
        if (button.button() != GLFW.GLFW_MOUSE_BUTTON_MIDDLE) return;
        KeybindSetting.middleClickConsumed = false;
        if (action != GLFW.GLFW_PRESS || !button.hasShiftDown() || mc.player == null
                || mc.gui.screen() != null || mc.gui.overlay() != null || !mc.mouseHandler.isMouseGrabbed()
                || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player target)
                || target.getUUID().equals(mc.player.getUUID())) return;
        KeybindSetting.middleClickConsumed = true;
        ci.cancel();
        String name = target.getGameProfile().name();
        String message;
        if (Friends.find(name) != null) message = Friends.removeAndSave(name) ? "Removed " + name + " from Friends" : "Removed, but could not save";
        else {
            message = Friends.addAndSave(name);
            if (message == null) message = "Added " + name + " to Friends";
        }
        mc.player.sendOverlayMessage(Component.literal(message));
    }

    /** Zoom: reached only in the game, with no screen open. */
    @Inject(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ScrollWheelHandler;onMouseScroll(DD)Lorg/joml/Vector2i;"), cancellable = true)
    private void pitufos$zoom(long window, double x, double y, CallbackInfo ci) { if (Zoom.scrolled(y)) ci.cancel(); }

    @ModifyArg(method = "turnPlayer", index = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private double pitufos$slowYaw(double dx) { return Zoom.turn(dx); }

    @ModifyArg(method = "turnPlayer", index = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private double pitufos$slowPitch(double dy) { return Zoom.turn(dy); }

    @WrapWithCondition(method = "turnPlayer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private boolean pitufos$turn(LocalPlayer player, double dx, double dy) {
        Freecam camera = Freecam.active();
        FreeLook view = FreeLook.active();
        if (view != null) {
            view.turn(dx, dy);
            return false;
        }
        if (camera == null) {
            AimAssist.frame(player, dx != 0 || dy != 0);
            return true;
        }
        camera.turn(dx, dy);
        return false;
    }
}
