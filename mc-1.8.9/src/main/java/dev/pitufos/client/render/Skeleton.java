package dev.pitufos.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.PlayerRenderer;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.render.model.entity.PlayerModel;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.UseAction;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector3f;
import org.lwjgl.util.vector.Vector4f;

/** Bones of a player in the pose vanilla draws: the player's own model is posed and its joints are read back. */
public final class Skeleton {
    private static final float PIXEL = 1 / 16f;
    private static final Vector3f X = new Vector3f(1, 0, 0), Y = new Vector3f(0, 1, 0), Z = new Vector3f(0, 0, 1), MOVE = new Vector3f();
    private static final Matrix4f POSE = new Matrix4f(), PART = new Matrix4f();
    private static final Vector4f FROM = new Vector4f(), TO = new Vector4f();

    private static float turn(float from, float to) { return from + MathHelper.wrapDegrees(to - from) * EspDraw.partial(); }

    /** Between {@code Render3D.begin} and {@code end}. shortcut: nothing for a player in a bed; add the bed's turn if someone misses it. */
    public static void draw(PlayerEntity p, int color) {
        if (p.isSleeping() || !((EntityRenderer<?>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer renderer)) return;
        PlayerModel model = renderer.getModel();
        ItemStack held = p.inventory.getSelectedItem();
        UseAction use = held != null && p.getItemUseTimer() > 0 ? held.getUseAction() : UseAction.NONE;
        // LivingEntityRenderer.render and PlayerRenderer.setModelStatus set the same for the next player they draw
        model.attackAnimationProgress = p.getAttackAnimationProgress(EspDraw.partial());
        model.riding = p.isRiding();
        model.isBaby = false;
        model.sneaking = p.isSneaking();
        model.itemInLeftHand = 0;
        model.itemInRightHand = held == null ? 0 : use == UseAction.BLOCK ? 3 : 1;
        model.aimingBow = use == UseAction.BOW;
        float body = turn(p.lastBodyYaw, p.bodyYaw), head = turn(p.lastHeadYaw, p.headYaw);
        float speed = Math.min(1, p.lastWalkAnimationSpeed + (p.walkAnimationSpeed - p.lastWalkAnimationSpeed) * EspDraw.partial());
        model.setupAnimation(p.walkAnimationProgress - p.walkAnimationSpeed * (1 - EspDraw.partial()), speed, p.ticks + EspDraw.partial(),
            head - body, p.lastPitch + (p.pitch - p.lastPitch) * EspDraw.partial(), PIXEL, p);

        double x = EspDraw.x(p), y = EspDraw.y(p) - (p.isSneaking() ? 0.125 : 0), z = EspDraw.z(p);
        POSE.setIdentity();
        POSE.rotate((float) Math.toRadians(180 - body), Y);
        MOVE.set(-0.9375f, -0.9375f, 0.9375f);
        POSE.scale(MOVE);
        MOVE.set(0, -1.5078125f + (p.isSneaking() ? 0.2f : 0), 0);
        POSE.translate(MOVE);
        bone(x, y, z, model.head, 0, -8, color);
        bone(x, y, z, model.body, 0, 12, color);
        bone(x, y, z, model.rightArm, -1, 10, color);
        bone(x, y, z, model.leftArm, 1, 10, color);
        bone(x, y, z, model.rightLeg, 0, 12, color);
        bone(x, y, z, model.leftLeg, 0, 12, color);
        joints(x, y, z, model.rightArm, model.leftArm, color);
        joints(x, y, z, model.rightLeg, model.leftLeg, color);
    }

    private static void point(Matrix4f pose, float px, float py, float pz, Vector4f out) {
        out.set(px * PIXEL, py * PIXEL, pz * PIXEL, 1);
        Matrix4f.transform(pose, out, out);
    }

    private static void joints(double x, double y, double z, ModelPart a, ModelPart b, int color) {
        point(POSE, a.x, a.y, a.z, FROM);
        point(POSE, b.x, b.y, b.z, TO);
        Render3D.line(x + FROM.x, y + FROM.y, z + FROM.z, x + TO.x, y + TO.y, z + TO.z, color);
    }

    /** From the joint of {@code part} to a point in its own turned space, in pixels of the model. */
    private static void bone(double x, double y, double z, ModelPart part, float endX, float endY, int color) {
        PART.load(POSE);
        MOVE.set(part.x * PIXEL, part.y * PIXEL, part.z * PIXEL);
        PART.translate(MOVE);
        PART.rotate(part.rotationZ, Z);
        PART.rotate(part.rotationY, Y);
        PART.rotate(part.rotationX, X);
        point(PART, 0, 0, 0, FROM);
        point(PART, endX, endY, 0, TO);
        Render3D.line(x + FROM.x, y + FROM.y, z + FROM.z, x + TO.x, y + TO.y, z + TO.z, color);
    }

    private Skeleton() {}
}
