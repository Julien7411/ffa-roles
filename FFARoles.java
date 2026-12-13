package fr.ffaroles;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class FFARoles extends JavaPlugin {
    private RoleManager roles;
    private StatsManager stats;
    private AbilityManager abilities;
    private FFAManager ffa;
    private Board board;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        roles = new RoleManager(this);
        roles.load();
        stats = new StatsManager(this);
        stats.load();
        abilities = new AbilityManager(this);
        ffa = new FFAManager(this);
        board = new Board(this);

        Bukkit.getPluginManager().registerEvents(new FFAListener(this), this);
        Bukkit.getPluginManager().registerEvents(new AbilityListener(this), this);

        Commands cmd = new Commands(this);
        for (String name : new String[]{"role", "ffa", "stats", "top"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(cmd);
                pc.setTabCompleter(cmd);
            }
        }

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) board.update(p);
        }, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, () -> stats.save(), 6000L, 6000L);

        // En cas de /reload : on remet les joueurs déjà connectés dans la partie.
        for (Player p : Bukkit.getOnlinePlayers()) ffa.join(p);
        getLogger().info("FFARoles activé.");
    }

    @Override
    public void onDisable() {
        if (stats != null) stats.save();
        if (abilities != null) abilities.shutdown();
    }

    public RoleManager roles() { return roles; }
    public StatsManager stats() { return stats; }
    public AbilityManager abilities() { return abilities; }
    public FFAManager ffa() { return ffa; }
    public Board board() { return board; }
}
