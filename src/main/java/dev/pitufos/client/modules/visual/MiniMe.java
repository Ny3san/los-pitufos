package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.render.SwordTrail;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelType;

/** Separate models because the collector runs setupAnim again when it draws. */
final class MiniMe extends PlayerModel {
    private static final MiniMe WIDE = new MiniMe(false), SLIM = new MiniMe(true);
    private static final PlayerCapeModel CAPE = new PlayerCapeModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_CAPE));
    private static final Model<AvatarRenderState> SEAT = new Model<AvatarRenderState>(seat(), RenderTypes::entityCutout) {};

    private MiniMe(boolean slim) {
        super(Minecraft.getInstance().getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
    }

    private static ModelPart seat() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("seat", CubeListBuilder.create().addBox(-6, 14, -5, 12, 1, 10)
                .addBox(-5, 15, -4, 10, 1, 8), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    @Override public void setupAnim(AvatarRenderState state) {
        super.setupAnim(state);
        head.xScale = head.yScale = head.zScale = 1.22f;
        head.y = body.y = body.z = body.xRot = 0;
        leftArm.y = rightArm.y = 2;
        sit(leftLeg, 2);
        sit(rightLeg, -2);
    }

    private static void sit(ModelPart leg, float x) {
        leg.x = x;
        leg.y = 12;
        leg.z = 0;
        leg.xRot = -1.37f + 0.17f * leg.xRot;
        leg.yRot = -x * 0.045f;
        leg.zRot = 0;
    }

    static PlayerModel submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, boolean left, boolean cape) {
        MiniMe pet = s.skin.model() == PlayerModelType.SLIM ? SLIM : WIDE;
        pet.setupAnim(s);
        pose.translate((left ? 8 : -8) / 16f, -0.36f, 0);
        pose.scale(.36f, .36f, .36f);
        int overlay = OverlayTexture.NO_OVERLAY;
        out.submitModel(SEAT, s, pose, RenderTypes.entityCutout(SwordTrail.WHITE), light, overlay, 0xff714f39, null, 0, null);
        out.submitModel(pet, s, pose, RenderTypes.entityCutout(s.skin.body().texturePath()), light, overlay, s.outlineColor, null);
        if (cape && s.showCape && s.skin.cape() != null && !s.isFallFlying)
            out.submitModel(CAPE, s, pose, RenderTypes.entitySolid(s.skin.cape().texturePath()), light, overlay, s.outlineColor, null);
        return pet;
    }
}
