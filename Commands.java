package fr.ffaroles;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /role, /stats, /top, /ffa */
public class Commands implements CommandExecutor, TabCompleter {
    private final FFARoles plugin;

    public Commands(FFARoles plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        switch (c.getName().toLowerCase(Locale.ROOT)) {
            case "role" -> {
                if (!(s instanceof Player p)) {
                    s.sendMessage("Commande réservée aux joueurs.");
                    return true;
                }
                if (a.length == 0) {
                    new RoleMenu(plugin, p).open();
                    return true;
                }
                Role r = plugin.roles().get(a[0]);
                if (r == null) {
                    p.sendMessage(Msg.c("<red>Rôle inconnu. Fais <white>/role <red>pour voir la liste."));
                } else {
                    plugin.ffa().setRole(p, r);
                }
            }
            case "stats" -> {
                Player target = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : (s instanceof Player p2 ? p2 : null);
                if (target == null) {
                    s.sendMessage(Msg.c("<red>Joueur introuvable."));
                    return true;
                }
                StatsManager.Stats st = plugin.stats().get(target);
                double kd = st.deaths == 0 ? st.kills : (double) st.kills / st.deaths;
                s.sendMessage(Msg.c("<gold>Stats de <white>" + target.getName()));
                s.sendMessage(Msg.c("<gray>Kills : <green>" + st.kills + " <gray>| Morts : <red>" + st.deaths
                        + " <gray>| K/D : <yellow>" + String.format(Locale.ROOT, "%.2f", kd)));
                s.sendMessage(Msg.c("<gray>Série actuelle : <gold>" + st.streak + " <gray>| Meilleure : <gold>" + st.best));
            }
            case "top" -> {
                s.sendMessage(Msg.c("<gold>Top kills"));
                int i = 1;
                for (StatsManager.Stats st : plugin.stats().top(10)) {
                    s.sendMessage(Msg.c("<yellow>" + i++ + ". <white>" + st.name + " <gray>- <green>" + st.kills));
                }
            }
            case "ffa" -> {
                if (a.length == 0) {
                    s.sendMessage(Msg.c("<gray>/ffa setspawn | reload"));
                    return true;
                }
                switch (a[0].toLowerCase(Locale.ROOT)) {
                    case "setspawn" -> {
                        if (s instanceof Player p) {
                            plugin.ffa().setSpawn(p.getLocation());
                            p.sendMessage(Msg.c("<green>Spawn du FFA défini ici."));
                        }
                    }
                    case "reload" -> {
                        plugin.reloadConfig();
                        plugin.roles().load();
                        s.sendMessage(Msg.c("<green>Configuration et rôles rechargés. "
                                + "<gray>(Les joueurs récupèrent leur kit au prochain respawn.)"));
                    }
                    default -> s.sendMessage(Msg.c("<gray>/ffa setspawn | reload"));
                }
            }
            default -> {
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length != 1) return out;
        String prefix = a[0].toLowerCase(Locale.ROOT);
        List<String> pool = new ArrayList<>();
        switch (c.getName().toLowerCase(Locale.ROOT)) {
            case "role" -> pool.addAll(plugin.roles().ids());
            case "ffa" -> pool.addAll(List.of("setspawn", "reload"));
            case "stats" -> Bukkit.getOnlinePlayers().forEach(p -> pool.add(p.getName()));
            default -> {
            }
        }
        for (String x : pool) if (x.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(x);
        return out;
    }
}
