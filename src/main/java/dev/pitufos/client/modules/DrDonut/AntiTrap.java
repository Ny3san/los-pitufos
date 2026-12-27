package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;

/** Takes the entities out of the client that traps use to catch the crosshair or to freeze the game. */
public final class AntiTrap extends Module {
    private final BoolSetting stands = add(new BoolSetting("Armor Stands", true));
    private final BoolSetting carts = add(new BoolSetting("Chest Minecarts", true));

    public AntiTrap() {
        super("AntiTrap", "Removes armor stands and chest minecarts on your screen, so you can click through them. They come back when the area loads again.",
            Category.DRDONUT, "Player");
    }

    @Override public void onTick() {
        if (mc.level == null) return;
        List<Entity> found = null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(stands.on() && e instanceof ArmorStand || carts.on() && e instanceof MinecartChest)
                || e == mc.getCameraEntity() || mc.player != null && e == mc.player.getVehicle()) continue;
            if (found == null) found = new ArrayList<>();
            found.add(e);
        }
        if (found != null) for (Entity e : found) mc.level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
    }
}
