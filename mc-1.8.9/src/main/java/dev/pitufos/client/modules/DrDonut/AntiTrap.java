package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.ArmorStandEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;

/** Takes the entities out of the client that traps use to catch the crosshair or to freeze the game. */
public final class AntiTrap extends Module {
    private final BoolSetting stands = add(new BoolSetting("Armor Stands", true));
    private final BoolSetting carts = add(new BoolSetting("Chest Minecarts", true));

    public AntiTrap() {
        super("AntiTrap", "Removes armor stands and chest minecarts on your screen, so you can click through them. They come back when the area loads again.",
            Category.DRDONUT, "Player");
    }

    @Override public void onTick() {
        if (mc.world == null) return;
        List<Entity> all = mc.world.entities;
        for (int i = all.size() - 1; i >= 0; i--) {
            Entity e = all.get(i);
            if ((stands.on() && e instanceof ArmorStandEntity || carts.on() && e instanceof ChestMinecartEntity)
                && e != mc.getCamera() && (mc.player == null || e != mc.player.vehicle)) mc.world.removeEntity(e.getNetworkId());
        }
    }
}
