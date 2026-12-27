package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.FinderPanel;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;

/** Position, angle and size of the items in the player's own hands. */
public final class ViewModel extends Module {
    /** Where vanilla holds an item in front of the camera, for the right hand. */
    private static final float HAND_X = 0.56f, HAND_Y = -0.52f, HAND_Z = -0.72f;
    private static ViewModel instance;

    private final NumberSetting x = offset("Position X", "Moves the hands apart, or together below 0.");
    private final NumberSetting y = offset("Position Y", "Moves the items up or down.");
    private final NumberSetting z = offset("Position Z", "Moves the items towards you, or away below 0.");
    private final NumberSetting pitch = angle("Pitch", "Tilts the items forwards or backwards.");
    private final NumberSetting yaw = angle("Yaw", "Turns the items inwards or outwards.");
    private final NumberSetting roll = angle("Roll", "Tilts the items sideways.");
    private final NumberSetting size = add(new NumberSetting("Item Size", 1, 0.1, 2, 0.05).suffix("x").desc("Size of the item in your main hand."));
    private final NumberSetting offhandSize = add(new NumberSetting("Offhand Size", 1, 0.1, 2, 0.05).suffix("x").desc("Size of the item in your offhand, such as a totem."));
    private final NumberSetting swing = add(new NumberSetting("Swing Speed", 1, 0.2, 3, 0.1).suffix("x")
        .desc("Speed of the swing you see. Your attacks stay as fast as before."));

    private final Quaternionf rotation = new Quaternionf();

    public ViewModel() {
        super("ViewModel", "Moves, turns and resizes the items in your hands. The left hand mirrors the right.", Category.VISUAL, "Appearance");
        instance = this;
    }

    private NumberSetting offset(String name, String description) { return add(new NumberSetting(name, 0, -1, 1, 0.01).desc(description)); }
    private NumberSetting angle(String name, String description) { return add(new NumberSetting(name, 0, -180, 180, 1).suffix("°").desc(description)); }

    /** Mixin hook: before vanilla draws the item of one hand. */
    public static void apply(PoseStack pose, boolean mainHand, boolean right) { if (instance.isEnabled()) instance.transform(pose, mainHand, right); }

    private void transform(PoseStack pose, boolean mainHand, boolean right) {
        float side = right ? 1 : -1, scale = mainHand ? size.flt() : offhandSize.flt(), handX = side * HAND_X;
        pose.translate(handX + side * x.flt(), HAND_Y + y.flt(), HAND_Z + z.flt());
        pose.mulPose(rotation.rotationXYZ((float) Math.toRadians(pitch.dbl()), side * (float) Math.toRadians(yaw.dbl()), side * (float) Math.toRadians(roll.dbl())));
        pose.scale(scale, scale, scale);
        pose.translate(-handX, -HAND_Y, -HAND_Z);
    }

    /** Mixin hook: ticks the swing of the player's own arm takes on the screen. */
    public static int swingTicks(int ticks) { return instance.isEnabled() ? Math.max(1, Math.round(ticks / instance.swing.flt())) : ticks; }

    /** Flat, so pitch and yaw only make the item narrower. */
    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        if (mc.player == null) return;
        Preview.scene(c, x, y, w, () -> {
            for (int side = -1; side <= 1; side += 2) {
                boolean main = side == 1;
                ItemStack held = main ? mc.player.getMainHandItem() : mc.player.getOffhandItem();
                float scale = 3 * (main ? size : offhandSize).flt() * (1 + 0.6f * z.flt());
                var pose = c.pose();
                pose.pushMatrix();
                pose.translate(x + w / 2f + side * (w * 0.29f + this.x.flt() * 50), y + Preview.MIDDLE + 14 - this.y.flt() * 50);
                pose.rotate(side * -(float) Math.toRadians(roll.dbl()));
                pose.scale(scale * flat(yaw), scale * flat(pitch));
                c.fakeItem(held.isEmpty() ? FinderPanel.icon(main ? Items.DIAMOND_SWORD : Items.TOTEM_OF_UNDYING) : held, -8, -8);
                pose.popMatrix();
            }
            Preview.crosshair(c, x + w / 2, y + Preview.MIDDLE);
        });
    }

    private static float flat(NumberSetting angle) { return Math.max(0.08f, (float) Math.abs(Math.cos(Math.toRadians(angle.dbl())))); }
}
