package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.pitufos.client.modules.DrDonut.FakeStats;
import dev.pitufos.client.modules.visual.CustomCrosshair;
import dev.pitufos.client.modules.visual.Disguise;
import dev.pitufos.client.modules.visual.NoBlindness;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Render Optimizer "No Scoreboard", "No Title" and "No Hotbar Text": only the drawing is skipped, the data stays. */
@Mixin(Hud.class)
public class HudMixin {
    @Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void pitufos$noScoreboard(CallbackInfo ci) {
        if (RenderOptimizer.on(m -> m.noScoreboard)) ci.cancel();
    }

    /** Title and subtitle. */
    @Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true)
    private void pitufos$noTitle(CallbackInfo ci) {
        if (RenderOptimizer.on(m -> m.noTitle)) ci.cancel();
    }

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void pitufos$noItemName(CallbackInfo ci) {
        if (RenderOptimizer.on(m -> m.noHotbarText)) ci.cancel();
    }

    /** Custom Crosshair. The attack indicator is drawn by later calls and stays. */
    @WrapWithCondition(method = "extractCrosshair", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private boolean pitufos$crosshair(GuiGraphicsExtractor c, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height) { return !CustomCrosshair.draw(c); }

    /** No Nausea: the purple portal overlay and the green one shown when Distortion Effects is turned down. */
    @Inject(method = {"extractPortalOverlay", "extractConfusionOverlay"}, at = @At("HEAD"), cancellable = true)
    private void pitufos$noNausea(CallbackInfo ci) {
        if (NoBlindness.nausea()) ci.cancel();
    }

    /** Name Protect: names in the scoreboard, titles and the action bar. Disguise: your name in the scoreboard. FakeRole: the role before it. */
    @ModifyExpressionValue(method = "lambda$displayScoreboardSidebar$1", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/scores/PlayerTeam;formatNameForTeam(Lnet/minecraft/world/scores/Team;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent pitufos$censorScore(MutableComponent name) { return (MutableComponent) NameProtect.censor(Disguise.rename(Friends.rename(FakeRole.show(FakeRole.Place.SCOREBOARD, FakeStats.line(name))))); }

    @ModifyExpressionValue(method = "lambda$displayScoreboardSidebar$1", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/scores/PlayerScoreEntry;formatValue(Lnet/minecraft/network/chat/numbers/NumberFormat;)Lnet/minecraft/network/chat/MutableComponent;"))
    private MutableComponent pitufos$fakeScore(MutableComponent score) { return FakeStats.score(score); }

    @ModifyExpressionValue(method = "displayScoreboardSidebar", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/scores/Objective;getDisplayName()Lnet/minecraft/network/chat/Component;"))
    private Component pitufos$censorObjective(Component name) { return NameProtect.censor(Disguise.rename(FakeRole.show(FakeRole.Place.SCOREBOARD, name))); }

    @ModifyExpressionValue(method = "extractTitle", at = {
        @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Hud;title:Lnet/minecraft/network/chat/Component;"),
        @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Hud;subtitle:Lnet/minecraft/network/chat/Component;")})
    private Component pitufos$censorTitle(Component text) { return NameProtect.censor(FakeRole.show(FakeRole.Place.OTHER, text)); }

    @ModifyExpressionValue(method = "extractOverlayMessage", at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/gui/Hud;overlayMessageString:Lnet/minecraft/network/chat/Component;"))
    private Component pitufos$censorActionBar(Component text) { return NameProtect.censor(FakeRole.show(FakeRole.Place.OTHER, text)); }
}
