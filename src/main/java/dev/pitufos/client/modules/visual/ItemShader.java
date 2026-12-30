package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.config.GuiSettings;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.ItemGlint;
import dev.pitufos.client.render.ItemOutline;
import dev.pitufos.client.render.SwordTrail;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/** Replaces the vanilla enchantment glint with a clean accent-coloured shader. */
public final class ItemShader extends Module {
    private static final Item[] SHOWN = {Items.NETHERITE_SWORD, Items.TOTEM_OF_UNDYING, Items.DIAMOND_CHESTPLATE, Items.BOW};
    private static ItemShader instance;

    private final BoolSetting itemGlint = add(new BoolSetting("Item Glint", true)
        .desc("Custom animated glint on enchanted items."));
    private final BoolSetting allItems = add(new BoolSetting("All Items", true)
        .desc("Also on items without an enchantment, in hands and on the ground."));
    private final BoolSetting useAccent = add(new BoolSetting("Use Accent", true)
        .desc("Follow the theme's Accent colour. Turn off to pick your own."));
    private final ColorSetting color = add(new ColorSetting("Color", "#FF3FA4")
        .desc("Glint colour when Use Accent is off."));
    private final NumberSetting intensity = add(new NumberSetting("Intensity", 80, 10, 100, 5).suffix("%")
        .desc("Brightness of the glint."));
    private final NumberSetting speed = add(new NumberSetting("Speed", 100, 20, 200, 10).suffix("%")
        .desc("How fast the glint flows across the item."));

    private final BoolSetting trail = add(new BoolSetting("Sword Trail", true)
        .desc("A smooth ribbon behind your sword when you swing."));
    private final BoolSetting outline = add(new BoolSetting("Item Outline", true)
        .desc("A thin line around the item, hidden behind what covers it."));

    /** Where the item that is being drawn right now is shown. */
    public static ItemDisplayContext context = ItemDisplayContext.NONE;

    private final SwordTrail ribbon = new SwordTrail();
    private final Matrix4f matrix = new Matrix4f();

    public ItemShader() {
        super("Item Shader", "A flowing glow in your colour on items, armour, shields and tridents.", Category.VISUAL, "Appearance");
        instance = this;
    }

    @Override public void onEnable() { update(); }
    @Override public void onPreTick() { update(); }

    private void update() {
        ItemGlint.update(rgb(), intensity.flt() / 100, speed.flt() / 100);
    }

    private int rgb() { return useAccent.on() ? GuiSettings.accent(GuiSettings.THEME.index()) : color.argb(); }

    /** Mixin hook: whether an item without an enchantment glows too. */
    public static boolean everyItem(ItemDisplayContext shown) { return customGlint() && instance.allItems.on() && shown != ItemDisplayContext.GUI; }

    private static boolean outlined(boolean foil) {
        return instance.isEnabled() && instance.outline.on() && (foil || instance.allItems.on()) && context != ItemDisplayContext.GUI;
    }

    /** Mixin hook: after an item made of quads. */
    public static void outline(PoseStack pose, SubmitNodeCollector out, List<BakedQuad> quads, boolean foil) {
        if (outlined(foil)) ItemOutline.quads(pose, out, quads, instance.rgb());
    }

    /** Mixin hook: after a shield or a trident. */
    public static void outline(PoseStack pose, SubmitNodeCollector out, Model<?> model, boolean foil) {
        if (outlined(foil)) ItemOutline.model(pose, out, model, instance.rgb());
    }

    /** For the knives of CS Knife, which are neither. */
    static void outline(PoseStack pose, SubmitNodeCollector out, boolean foil, CosmeticModel mesh, Function<PoseStack.Pose, float[]> corners) {
        if (instance.isEnabled() && instance.outline.on() && (foil || instance.allItems.on())) ItemOutline.mesh(pose, out, corners, mesh::silhouette, () -> mesh.edgeCount() * 2, instance.rgb());
    }

    /** Mixin hook: before vanilla draws an item in first person. */
    public static void trail(PoseStack pose, ItemStack stack, boolean left, SubmitNodeCollector out) {
        ItemShader m = instance;
        if (!m.isEnabled() || !m.trail.on() || CsKnife.hasTrail() || !stack.is(ItemTags.SWORDS) || left != (mc.player.getMainArm() == HumanoidArm.LEFT)) return;
        SwordTrail.vanillaBlade(m.matrix, pose, left);
        float side = left ? -1 : 1;
        m.ribbon.draw(out, m.matrix, side * -0.15f, -0.15f, side * 0.45f, 0.45f, mc.player.swinging, 180_000_000L, m.rgb(), 0.7f);
    }

    public static boolean customGlint() {
        return instance != null && instance.isEnabled() && instance.itemGlint.on();
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    /** The real items through the real shader; with the module off they show the vanilla glint. */
    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Preview.scene(c, x, y, w, () -> {
            for (int i = 0; i < SHOWN.length; i++) {
                ItemStack stack = new ItemStack(SHOWN[i]);
                stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                var pose = c.pose();
                pose.pushMatrix();
                pose.translate(x + w * (i + 0.5f) / SHOWN.length, y + Preview.MIDDLE);
                pose.scale(2.5f, 2.5f);
                c.fakeItem(stack, -8, -8);
                pose.popMatrix();
            }
        });
    }
}
