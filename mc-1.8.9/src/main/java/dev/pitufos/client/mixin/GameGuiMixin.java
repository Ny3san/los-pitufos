package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.DrDonut.FakeStats;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.visual.CustomCrosshair;
import dev.pitufos.client.modules.visual.Disguise;
import dev.pitufos.client.modules.visual.NoBlindness;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GameGui;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameGui.class)
abstract class GameGuiMixin {
    @ModifyExpressionValue(method = "render(F)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GameGui;hasCrosshair()Z"))
    private boolean pitufos$hud(boolean crosshair) {
        PitufosClient.modules().renderHud();
        crosshair &= !CustomCrosshair.draw();
        // the state the game had just set for its crosshair and bars
        Minecraft.getInstance().getTextureManager().bind(GuiElement.ICONS_LOCATION);
        GlStateManager.color4f(1, 1, 1, 1);
        GlStateManager.enableBlend();
        return crosshair;
    }

    @ModifyExpressionValue(method = "renderScoreboardObjective", at = @At(value = "INVOKE", target = "Lnet/minecraft/scoreboard/team/Team;getMemberDisplayName(Lnet/minecraft/scoreboard/team/AbstractTeam;Ljava/lang/String;)Ljava/lang/String;"))
    private String pitufos$line(String line) { return pitufos$rename(FakeStats.line(line)); }

    /** The number on the right of the line before. */
    @WrapOperation(method = "renderScoreboardObjective", at = @At(value = "INVOKE", remap = false, target = "Ljava/lang/StringBuilder;append(I)Ljava/lang/StringBuilder;"))
    private StringBuilder pitufos$score(StringBuilder text, int score, Operation<StringBuilder> append) { return text.append(FakeStats.score(score)); }

    @ModifyExpressionValue(method = "renderScoreboardObjective", at = @At(value = "INVOKE", target = "Lnet/minecraft/scoreboard/ScoreboardObjective;getDisplayName()Ljava/lang/String;"))
    private String pitufos$rename(String line) { return NameProtect.censor(Disguise.rename(Friends.rename(FakeRole.show(FakeRole.Place.SCOREBOARD, line)))); }

    @ModifyExpressionValue(method = "render(F)V", at = {
        @At(value = "FIELD", target = "Lnet/minecraft/client/gui/GameGui;overlayMessage:Ljava/lang/String;"),
        @At(value = "FIELD", target = "Lnet/minecraft/client/gui/GameGui;title:Ljava/lang/String;"),
        @At(value = "FIELD", target = "Lnet/minecraft/client/gui/GameGui;subtitle:Ljava/lang/String;")})
    private String pitufos$censorTitle(String text) { return NameProtect.censor(FakeRole.show(FakeRole.Place.OTHER, text)); }

    @ModifyExpressionValue(method = "renderBossBars", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/BossBar;name:Ljava/lang/String;"))
    private String pitufos$censorBoss(String text) { return NameProtect.censor(FakeRole.show(FakeRole.Place.OTHER, text)); }

    @Inject(method = "renderScoreboardObjective", at = @At("HEAD"), cancellable = true)
    private void pitufos$noScoreboard(CallbackInfo ci) { if (RenderOptimizer.on(m -> m.noScoreboard)) ci.cancel(); }

    @Inject(method = "renderSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void pitufos$noHotbarText(CallbackInfo ci) { if (RenderOptimizer.on(m -> m.noHotbarText)) ci.cancel(); }

    @Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true)
    private void pitufos$noPortal(CallbackInfo ci) { if (NoBlindness.nausea()) ci.cancel(); }

    /** The first read asks whether there is a title at all. */
    @ModifyExpressionValue(method = "render(F)V", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/GameGui;titleTime:I", ordinal = 0))
    private int pitufos$noTitle(int ticks) { return RenderOptimizer.on(m -> m.noTitle) ? 0 : ticks; }

    /** The item that jumps when it arrives in the hotbar. */
    @ModifyExpressionValue(method = "renderItemSlot", at = @At(value = "FIELD", target = "Lnet/minecraft/item/ItemStack;popAnimationTime:I"))
    private int pitufos$noPop(int ticks) { return RenderOptimizer.on(m -> m.noAnimation) ? 0 : ticks; }
}
