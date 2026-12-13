package fr.ffaroles;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;

/** Règles du FFA : morts, kills, respawn, protections. */
public class FFAListener implements Listener {
    private final FFARoles plugin;

    public FFAListener(FFARoles plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------- connexion

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.joinMessage(Msg.c("<dark_gray>[<green>+<dark_gray>] <gray>" + e.getPlayer().getName()));
        plugin.ffa().join(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        e.quitMessage(Msg.c("<dark_gray>[<red>-<dark_gray>] <gray>" + p.getName()));
        plugin.abilities().cleanup(p);
        plugin.ffa().forget(p);
        plugin.board().remove(p);
        plugin.stats().get(p).streak = 0;
        plugin.stats().save();
    }

    // ---------------------------------------------------------- mort / respawn

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        Player k = v.getKiller();
        e.getDrops().clear();
        e.setDroppedExp(0);
        plugin.abilities().cleanup(v);

        StatsManager.Stats vs = plugin.stats().get(v);
        vs.deaths++;
        vs.streak = 0;

        if (k != null && !k.equals(v)) {
            StatsManager.Stats ks = plugin.stats().get(k);
            ks.kills++;
            ks.streak++;
            ks.best = Math.max(ks.best, ks.streak);
            Role kr = plugin.ffa().roleOf(k);
            e.deathMessage(Msg.c("<red>☠ <white>" + v.getName() + " <gray>← <green>" + k.getName()
                    + (kr != null ? " <dark_gray>(" + kr.name() + ")" : "")));

            double hearts = plugin.getConfig().getDouble("kill-heal-hearts", 3);
            AttributeInstance mh = k.getAttribute(Attribute.MAX_HEALTH);
            double max = mh != null ? mh.getValue() : 20;
            k.setHealth(Math.min(max, k.getHealth() + hearts * 2));

            int every = plugin.getConfig().getInt("killstreak-announce-every", 5);
            if (every > 0 && ks.streak % every == 0) {
                Bukkit.broadcast(Msg.c("<gold>🔥 " + k.getName() + " est à <yellow>" + ks.streak + " kills <gold>d'affilée !"));
            }
        } else {
            e.deathMessage(Msg.c("<red>☠ <white>" + v.getName() + " <gray>est mort"));
        }
        // Respawn instantané (pas d'écran de mort)
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (v.isOnline() && v.isDead()) v.spigot().respawn();
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        e.setRespawnLocation(plugin.ffa().spawn());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) plugin.ffa().giveKit(p);
        });
    }

    // ---------------------------------------------------------- dégâts

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) return;
        if (e.getEntity() instanceof Player p && plugin.ffa().isProtected(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        Player attacker = null;
        Entity d = e.getDamager();
        if (d instanceof Player pd) attacker = pd;
        else if (d instanceof Projectile pr && pr.getShooter() instanceof Player ps) attacker = ps;

        if (attacker != null) {
            plugin.ffa().unprotect(attacker);
            plugin.abilities().breakInvisibility(attacker);
        }
        if (e.getEntity() instanceof Player v) {
            double back = plugin.abilities().consumeCounter(v);
            if (back >= 0 && attacker != null && !attacker.equals(v)) {
                e.setCancelled(true);
                attacker.damage(back, v);
            }
        }
    }

    // ---------------------------------------------------------- créatures invoquées

    @EventHandler
    public void onTarget(EntityTargetLivingEntityEvent e) {
        if (plugin.abilities().isOwnedBy(e.getEntity(), e.getTarget())) e.setCancelled(true);
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        if (plugin.abilities().isSummon(e.getEntity())) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) {
        if (plugin.getConfig().getBoolean("natural-mob-spawn", false)) return;
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.NATURAL) e.setCancelled(true);
    }

    // ---------------------------------------------------------- flèches

    @EventHandler
    public void onShoot(EntityShootBowEvent e) {
        if (e.getProjectile() instanceof AbstractArrow ar) ar.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent e) {
        if (e.getEntity() instanceof AbstractArrow ar) Bukkit.getScheduler().runTaskLater(plugin, ar::remove, 40L);
    }

    // ---------------------------------------------------------- règles du monde

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        e.setCancelled(true);
        if (e.getEntity() instanceof Player p) p.setFoodLevel(20);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    // ---------------------------------------------------------- inventaires

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (top.getHolder() instanceof RoleMenu menu) {
            e.setCancelled(true);
            if (e.getClickedInventory() == top && e.getWhoClicked() instanceof Player p) {
                Role r = menu.roleAt(e.getSlot());
                if (r != null) {
                    p.closeInventory();
                    plugin.ffa().setRole(p, r);
                }
            }
            return;
        }
        if (e.getWhoClicked().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof RoleMenu
                || e.getWhoClicked().getGameMode() != GameMode.CREATIVE) {
            e.setCancelled(true);
        }
    }
}
