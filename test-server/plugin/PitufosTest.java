import java.util.List;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionType;

public class PitufosTest extends JavaPlugin implements Listener {
    static final List<String> WARPS = List.of("crystal", "cart", "spear", "uhc", "pot", "sword");
    // bedrock at -64, 40 of dirt; arenas 81x81, 200 blocks apart
    static final int BOTTOM = -64, TOP = -24, RADIUS = 40, GAP = 200;

    @Override public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        if (getServer().getPluginManager().getPlugin("Vulcan") != null) // Grim has grim.exempt, Vulcan only this event
            getServer().getPluginManager().registerEvents(new Listener() {
                @EventHandler public void flag(me.frep.vulcan.api.event.VulcanFlagEvent e) {
                    if (bot(e.getPlayer().getName())) e.setCancelled(true);
                }
            }, this);
    }

    static boolean bot(String name) {
        return name.matches("(?i)(" + String.join("|", WARPS) + ")_\\d");
    }

    Location warp(int i, int offset) {
        return new Location(Bukkit.getWorlds().get(0), i * GAP + 0.5 + offset, TOP + 1, 0.5 + (offset == 0 ? 0 : 6));
    }

    @EventHandler(priority = EventPriority.LOWEST) public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (bot(p.getName())) {
            p.addAttachment(this, "grim.exempt", true);
            int i = WARPS.indexOf(p.getName().split("_")[0].toLowerCase());
            int n = p.getName().charAt(p.getName().length() - 1) - '0';
            Bukkit.getScheduler().runTaskLater(this, () -> send(p, i, (n - 2) * 5 + (i == 0 ? 5 : 0)), 20);
        } else {
            p.setOp(true); // localhost only server: whoever joins is the owner
            Bukkit.getScheduler().runTaskLater(this, () -> {
                send(p, 0, 0);
                p.sendMessage("/warp " + String.join(" | ", WARPS) + "   -   /reload refaz o chao");
            }, 20);
        }
    }

    void send(Player p, int i, int offset) {
        if (!p.isOnline()) return;
        p.setGameMode(GameMode.SURVIVAL);
        p.teleport(warp(i, offset));
        kit(p, WARPS.get(i));
        p.setHealth(p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(20);
    }

    @Override public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        int i = a.length == 1 ? WARPS.indexOf(a[0].toLowerCase()) : -1;
        if (!(s instanceof Player p) || i < 0) { s.sendMessage("/warp " + String.join(" | ", WARPS)); return true; }
        send(p, i, 0);
        return true;
    }

    static ItemStack item(Material m, int amount, Object... enchants) {
        ItemStack s = new ItemStack(m, amount);
        for (int i = 0; i < enchants.length; i += 2) s.addUnsafeEnchantment((Enchantment) enchants[i], (int) enchants[i + 1]);
        if (m.getMaxDurability() > 0) s.editMeta(meta -> meta.setUnbreakable(true));
        return s;
    }

    static ItemStack heal() {
        ItemStack s = new ItemStack(Material.SPLASH_POTION);
        s.editMeta(PotionMeta.class, m -> m.setBasePotionType(PotionType.STRONG_HEALING));
        return s;
    }

    void kit(Player p, String warp) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        String tier = warp.equals("uhc") || warp.equals("sword") ? "DIAMOND_" : "NETHERITE_";
        inv.setHelmet(item(Material.valueOf(tier + "HELMET"), 1, Enchantment.PROTECTION, 4, Enchantment.RESPIRATION, 3, Enchantment.AQUA_AFFINITY, 1));
        inv.setChestplate(item(Material.valueOf(tier + "CHESTPLATE"), 1, Enchantment.PROTECTION, 4));
        inv.setLeggings(item(Material.valueOf(tier + "LEGGINGS"), 1, Enchantment.BLAST_PROTECTION, 4, Enchantment.SWIFT_SNEAK, 3));
        inv.setBoots(item(Material.valueOf(tier + "BOOTS"), 1, Enchantment.PROTECTION, 4, Enchantment.FEATHER_FALLING, 4, Enchantment.DEPTH_STRIDER, 3, Enchantment.SOUL_SPEED, 3));
        ItemStack sword = item(Material.valueOf(tier + "SWORD"), 1, Enchantment.SHARPNESS, 5, Enchantment.SWEEPING_EDGE, 3);
        ItemStack axe = item(Material.valueOf(tier + "AXE"), 1, Enchantment.SHARPNESS, 5, Enchantment.EFFICIENCY, 5);
        ItemStack gapple = item(Material.GOLDEN_APPLE, 64), pearl = item(Material.ENDER_PEARL, 16);
        ItemStack[] hot = switch (warp) {
            case "crystal" -> new ItemStack[]{sword, item(Material.END_CRYSTAL, 64), item(Material.OBSIDIAN, 64), item(Material.RESPAWN_ANCHOR, 64), item(Material.GLOWSTONE, 64), gapple, pearl, item(Material.TOTEM_OF_UNDYING, 1), item(Material.NETHERITE_PICKAXE, 1, Enchantment.EFFICIENCY, 5)};
            case "cart" -> new ItemStack[]{sword, item(Material.BOW, 1, Enchantment.FLAME, 1, Enchantment.INFINITY, 1), item(Material.RAIL, 64), item(Material.TNT_MINECART, 1), item(Material.CROSSBOW, 1, Enchantment.QUICK_CHARGE, 3), gapple, pearl, axe, item(Material.FLINT_AND_STEEL, 1)};
            case "spear" -> new ItemStack[]{item(Material.NETHERITE_SPEAR, 1, Enchantment.LUNGE, 3, Enchantment.SHARPNESS, 5), item(Material.MACE, 1, Enchantment.DENSITY, 5, Enchantment.WIND_BURST, 3), item(Material.MACE, 1, Enchantment.BREACH, 4), sword, axe, gapple, pearl, item(Material.WIND_CHARGE, 64), item(Material.ELYTRA, 1)};
            case "uhc" -> new ItemStack[]{sword, axe, item(Material.BOW, 1, Enchantment.POWER, 3), item(Material.LAVA_BUCKET, 1), item(Material.WATER_BUCKET, 1), item(Material.COBWEB, 64), item(Material.OAK_PLANKS, 64), gapple, item(Material.CROSSBOW, 1)};
            case "pot" -> new ItemStack[]{sword, heal(), heal(), heal(), heal(), heal(), heal(), gapple, pearl};
            default -> new ItemStack[]{sword};
        };
        for (int i = 0; i < hot.length; i++) inv.setItem(i, hot[i]);
        inv.setItemInOffHand(item(Material.TOTEM_OF_UNDYING, 1));
        if (warp.equals("pot")) for (int i = 9; i < 36; i++) inv.setItem(i, heal());
        if (warp.equals("crystal")) for (int i = 9; i < 27; i++) inv.setItem(i, item(Material.TOTEM_OF_UNDYING, 1));
        inv.setItem(35, item(Material.ARROW, 64));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true) public void immortal(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        double max = p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        if (e.getFinalDamage() < p.getHealth()) return;
        p.setHealth(max); // knockback and hurt stay, only death goes
        if (e.getFinalDamage() >= max) e.setCancelled(true);
    }

    @EventHandler public void food(FoodLevelChangeEvent e) { e.setCancelled(true); }

    @EventHandler public void command(PlayerCommandPreprocessEvent e) {
        if (!e.getMessage().equalsIgnoreCase("/reload")) return;
        e.setCancelled(true); // vanilla/Bukkit reload breaks plugins; here it only rebuilds the floor
        regenerate(e.getPlayer());
    }

    @EventHandler public void console(ServerCommandEvent e) {
        if (!e.getCommand().equalsIgnoreCase("reload")) return;
        e.setCancelled(true);
        regenerate(e.getSender());
    }

    void regenerate(CommandSender by) {
        World w = Bukkit.getWorlds().get(0);
        int changed = 0;
        for (int i = 0; i < WARPS.size(); i++) {
            int cx = i * GAP;
            for (int x = cx - RADIUS; x <= cx + RADIUS; x++)
                for (int z = -RADIUS; z <= RADIUS; z++)
                    for (int y = BOTTOM; y <= TOP + 40; y++) {
                        Material want = y == BOTTOM ? Material.BEDROCK : y <= TOP ? Material.DIRT : Material.AIR;
                        Block b = w.getBlockAt(x, y, z);
                        if (b.getType() != want) { b.setType(want, false); changed++; }
                    }
            w.getNearbyEntities(new Location(w, cx, TOP, 0), RADIUS, 60, RADIUS, en -> !(en instanceof Player)).forEach(org.bukkit.entity.Entity::remove);
        }
        by.sendMessage("Chao refeito: " + changed + " blocos.");
    }
}
