package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.render.SwordTrail;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelType;

/** You in small on a seat of cosmetics.json. Separate models because the collector runs setupAnim again when it draws. */
final class MiniMe extends PlayerModel {
    private static final MiniMe WIDE = new MiniMe(false), SLIM = new MiniMe(true);
    static final String NAME = "Mini-Me";
    private static final CosmeticModel SEAT = CosmeticModel.of(NAME);
    private static final float SIZE = 0.36f;
    /** In pixels of the player: from the neck to the middle of the seat, and from the top of the seat to the shoulder. */
    private static final float ASIDE = 7.2f, HIGH = 1.5f;
    private static final float[] VIEW = new float[16];

    private MiniMe(boolean slim) {
        super(Minecraft.getInstance().getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
    }

    @Override public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        head.xScale = head.yScale = head.zScale = 1.22f;
        head.y = body.y = body.z = body.xRot = 0;
        leftArm.y = rightArm.y = 2;
        // the legs dangle one after the other, the head looks around a little
        float swing = (float) (Cosmetics.petTicks(state) * 0.09 % (4 * Math.PI)); // the head needs two turns of the legs
        sit(leftLeg, 2, 0.1f * (float) Math.sin(swing));
        sit(rightLeg, -2, 0.1f * (float) Math.sin(swing + 2.2f));
        head.zRot += 0.05f * (float) Math.sin(swing * 0.5f);
    }

    private static void sit(ModelPart leg, float x, float dangle) {
        leg.x = x;
        leg.y = 12;
        leg.z = 0;
        leg.xRot = -1.37f + 0.17f * leg.xRot + dangle;
        leg.yRot = -x * 0.045f;
        leg.zRot = 0;
    }

    static void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, boolean left, double away, float size, Integer color) {
        CosmeticModel seat = SEAT.from(away);
        MiniMe pet = s.skin.model() == PlayerModelType.SLIM ? SLIM : WIDE;
        float aside = ASIDE + 8 * SIZE * Math.max(0, size - 1); // a larger one must not reach into the head
        pose.translate((left ? aside : -aside) / 16, 0, 0);
        pose.scale(size, size, size);
        pose.pushPose();
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(SwordTrail.WHITE), (p, v) -> {
            seat.pose(null, 0);
            seat.shade(p.pose().get(VIEW));
            ModelVertices.draw(seat, p, v, light, false);
        });
        pose.popPose();
        // a sitting leg is 4 pixels thick, its middle 12 below the neck
        pose.translate(0, -(HIGH + 14 * SIZE) / 16, 0);
        pose.scale(SIZE, SIZE, SIZE);
        out.submitModel(pet, s, pose, RenderTypes.entityCutout(s.skin.body().texturePath()), light, OverlayTexture.NO_OVERLAY, color == null ? -1 : color, null, s.outlineColor, null);
    }
}
