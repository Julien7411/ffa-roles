package fr.julien.ffaroles;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.*;

public class FFARoles extends JavaPlugin implements Listener, CommandExecutor {

    private final Map<UUID, String> playerRoles = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final String MENU_TITLE = ChatColor.DARK_GRAY + "Choisis ton Role FFA";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("role") != null) {
            getCommand("role").setExecutor(this);
        }
        getLogger().info("FFARoles v1.0.0 active avec succes !");
    }

    private String msg(String path) {
        String prefix = getConfig().getString("messages.prefix", "&8[&6FFA&8] &r");
        String text = getConfig().getString("messages." + path, "");
        return ChatColor.translateAlternateColorCodes('&', prefix + text);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Commande reservee aux joueurs.");
            return true;
        }
        openRoleMenu(player);
        return true;
    }

    public void openRoleMenu(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, MENU_TITLE);

        inv.setItem(11, createItem(Material.IRON_SWORD, ChatColor.RED + "Guerrier",
                List.of(ChatColor.GRAY + "Epee en fer + Plastron", ChatColor.YELLOW + "Capacite : Force I (5s)")));

        inv.setItem(13, createItem(Material.FEATHER, ChatColor.AQUA + "Assassin",
                List.of(ChatColor.GRAY + "Vitesse permanente + Epee pierre", ChatColor.YELLOW + "Capacite : Dash rapide")));

        inv.setItem(15, createItem(Material.SHIELD, ChatColor.GOLD + "Tank",
                List.of(ChatColor.GRAY + "Armure complete en fer", ChatColor.YELLOW + "Capacite : Resistance II (5s)")));

        player.openInventory(inv);
    }

    private ItemStack createItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!e.getView().getTitle().equals(MENU_TITLE)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getCurrentItem() == null) return;

        Material type = e.getCurrentItem().getType();
        if (type == Material.IRON_SWORD) {
            applyRole(player, "Guerrier");
        } else if (type == Material.FEATHER) {
            applyRole(player, "Assassin");
        } else if (type == Material.SHIELD) {
            applyRole(player, "Tank");
        }
        player.closeInventory();
    }

    public void applyRole(Player player, String role) {
        playerRoles.put(player.getUniqueId(), role);
        player.getInventory().clear();
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }

        ItemStack abilityItem = createItem(Material.BLAZE_POWDER, ChatColor.GOLD + "Capacite Speciale (Clic Droit)",
                List.of(ChatColor.GRAY + "Active le pouvoir du role " + role));

        switch (role) {
            case "Guerrier" -> {
                player.getInventory().addItem(new ItemStack(Material.IRON_SWORD), abilityItem);
                player.getInventory().setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
            }
            case "Assassin" -> {
                player.getInventory().addItem(new ItemStack(Material.STONE_SWORD), abilityItem);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, Integer.MAX_VALUE, 0));
            }
            case "Tank" -> {
                player.getInventory().addItem(new ItemStack(Material.WOODEN_SWORD), abilityItem);
                player.getInventory().setHelmet(new ItemStack(Material.IRON_HELMET));
                player.getInventory().setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
                player.getInventory().setLeggings(new ItemStack(Material.IRON_LEGGINGS));
                player.getInventory().setBoots(new ItemStack(Material.IRON_BOOTS));
            }
        }
        player.sendMessage(msg("role-selected").replace("%role%", role));
        updateScoreboard(player);
    }

    @EventHandler
    public void onAbilityUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = e.getPlayer();
        ItemStack item = e.getItem();
        if (item == null || item.getType() != Material.BLAZE_POWDER) return;

        String role = playerRoles.get(player.getUniqueId());
        if (role == null) return;

        long now = System.currentTimeMillis();
        long expire = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < expire) {
            long left = (expire - now) / 1000 + 1;
            player.sendMessage(msg("cooldown").replace("%time%", String.valueOf(left)));
            return;
        }

        cooldowns.put(player.getUniqueId(), now + 15_000L);
        switch (role) {
            case "Guerrier" -> player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 100, 0));
            case "Assassin" -> player.setVelocity(player.getLocation().getDirection().multiply(1.5).setY(0.4));
            case "Tank" -> player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 1));
        }
        player.sendMessage(msg("ability-used"));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        kills.putIfAbsent(e.getPlayer().getUniqueId(), 0);
        updateScoreboard(e.getPlayer());
        openRoleMenu(e.getPlayer());
    }

    @EventHandler
    public void onKill(PlayerDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer != null) {
            kills.put(killer.getUniqueId(), kills.getOrDefault(killer.getUniqueId(), 0) + 1);
            updateScoreboard(killer);
        }
    }

    private void updateScoreboard(Player player) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = board.registerNewObjective("ffa", "dummy", ChatColor.GOLD + "" + ChatColor.BOLD + "FFA ROLES");
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        String role = playerRoles.getOrDefault(player.getUniqueId(), "Aucun");
        int k = kills.getOrDefault(player.getUniqueId(), 0);

        obj.getScore(ChatColor.GRAY + "----------------").setScore(4);
        obj.getScore(ChatColor.WHITE + "Role: " + ChatColor.YELLOW + role).setScore(3);
        obj.getScore(ChatColor.WHITE + "Kills: " + ChatColor.GREEN + k).setScore(2);
        obj.getScore(ChatColor.GRAY + "---------------- ").setScore(1);

        player.setScoreboard(board);
    }
}
