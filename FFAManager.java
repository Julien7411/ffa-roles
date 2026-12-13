package fr.ffaroles;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Règles du FFA : spawn, kit, protection de spawn, changement de rôle. */
public class FFAManager {
    public static final Material A1 = Material.BLAZE_ROD;
    public static final Material A2 = Material.HEART_OF_THE_SEA;
    public static final Material MENU = Material.NETHER_STAR;

    private final FFARoles plugin;
    private final NamespacedKey itemKey;
    private final Map<UUID, Long> protectedUntil = new HashMap<>();

    public FFAManager(FFARoles plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "ffa_item");
    }

    public NamespacedKey itemKey() {
        return itemKey;
    }

    public Location spawn() {
        FileConfiguration c = plugin.getConfig();
        World w = Bukkit.getWorld(c.getString("spawn.world", ""));
        if (w == null) w = Bukkit.getWorlds().get(0);
        if (!c.contains("spawn.x")) return w.getSpawnLocation().add(0.5, 0, 0.5);
        return new Location(w, c.getDouble("spawn.x"), c.getDouble("spawn.y"), c.getDouble("spawn.z"),
                (float) c.getDouble("spawn.yaw"), (float) c.getDouble("spawn.pitch"));
    }

    public void setSpawn(Location l) {
        FileConfiguration c = plugin.getConfig();
        c.set("spawn.world", l.getWorld().getName());
        c.set("spawn.x", l.getX());
        c.set("spawn.y", l.getY());
        c.set("spawn.z", l.getZ());
        c.set("spawn.yaw", l.getYaw());
        c.set("spawn.pitch", l.getPitch());
        plugin.saveConfig();
    }

    public Role roleOf(Player p) {
        StatsManager.Stats s = plugin.stats().get(p);
        Role r = plugin.roles().get(s.role);
        if (r == null) {
            r = plugin.roles().random();
            if (r != null) s.role = r.id();
        }
        return r;
    }

    public void join(Player p) {
        StatsManager.Stats s = plugin.stats().get(p);
        boolean fresh = plugin.roles().get(s.role) == null;
        try {
            p.setGameMode(GameMode.valueOf(plugin.getConfig().getString("gamemode", "SURVIVAL").toUpperCase()));
        } catch (IllegalArgumentException ignored) {
            p.setGameMode(GameMode.SURVIVAL);
        }
        p.teleport(spawn());
        giveKit(p);
        if (fresh) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) new RoleMenu(plugin, p).open();
            }, 10L);
        }
    }

    public void setRole(Player p, Role r) {
        plugin.stats().get(p).role = r.id();
        if (isProtected(p)) {
            giveKit(p);
            p.sendMessage(Msg.c("<green>Tu joues maintenant : <gold>" + r.name()));
        } else {
            p.sendMessage(Msg.c("<green>Rôle choisi : <gold>" + r.name() + " <gray>(actif à ton prochain respawn)"));
        }
    }

    public void giveKit(Player p) {
        Role r = roleOf(p);
        if (r == null) {
            p.sendMessage(Msg.c("<red>Aucun rôle n'est chargé. Vérifie roles.yml."));
            return;
        }
        plugin.abilities().cleanup(p);
        p.getInventory().clear();
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.setAbsorptionAmount(0);
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        if (mh != null) mh.setBaseValue(r.health());
        p.setHealth(Math.min(r.health(), mh != null ? mh.getValue() : 20));
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setFireTicks(0);
        p.setFallDistance(0);

        int slot = 0;
        for (String entry : r.kit()) {
            ItemStack it = parseItem(entry);
            if (it == null) continue;
            String n = it.getType().name();
            if (n.endsWith("_HELMET")) p.getInventory().setHelmet(it);
            else if (n.endsWith("_CHESTPLATE")) p.getInventory().setChestplate(it);
            else if (n.endsWith("_LEGGINGS")) p.getInventory().setLeggings(it);
            else if (n.endsWith("_BOOTS")) p.getInventory().setBoots(it);
            else if (it.getType() == Material.SHIELD) p.getInventory().setItemInOffHand(it);
            else if (slot < 6) p.getInventory().setItem(slot++, it);
        }
        if (r.a1() != null) p.getInventory().setItem(6, tagged(A1, r.a1(), "a1"));
        if (r.a2() != null) p.getInventory().setItem(7, tagged(A2, r.a2(), "a2"));
        p.getInventory().setItem(8, menuItem());
        p.getInventory().setHeldItemSlot(0);
        protect(p);
    }

    private ItemStack parseItem(String entry) {
        String[] sp = entry.split(":");
        Material m = Material.matchMaterial(sp[0].trim());
        if (m == null || !m.isItem()) return null;
        int amt = 1;
        if (sp.length > 1) {
            try {
                amt = Integer.parseInt(sp[1].trim());
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack it = new ItemStack(m, Math.max(1, Math.min(amt, m.getMaxStackSize())));
        ItemMeta meta = it.getItemMeta();
        if (meta != null && m.getMaxDurability() > 0) {
            meta.setUnbreakable(true);
            it.setItemMeta(meta);
        }
        return it;
    }

    private ItemStack tagged(Material m, Ability a, String tag) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Msg.c("<gold>" + a.name() + " <gray>(clic droit)"));
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.c("<gray>Recharge : <white>" + a.cooldown() + "s"));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, tag);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack menuItem() {
        ItemStack it = new ItemStack(MENU);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Msg.c("<aqua>Choisir mon rôle <gray>(clic droit)"));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "menu");
        it.setItemMeta(meta);
        return it;
    }

    public boolean isProtected(Player p) {
        return protectedUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    public void protect(Player p) {
        int sec = plugin.getConfig().getInt("spawn-protection-seconds", 4);
        if (sec > 0) protectedUntil.put(p.getUniqueId(), System.currentTimeMillis() + sec * 1000L);
    }

    public void unprotect(Player p) {
        protectedUntil.remove(p.getUniqueId());
    }

    public void forget(Player p) {
        protectedUntil.remove(p.getUniqueId());
    }
}
