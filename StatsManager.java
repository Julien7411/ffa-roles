package fr.ffaroles;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Statistiques des joueurs (kills, morts, série) + dernier rôle choisi, sauvegardées dans stats.yml. */
public class StatsManager {
    public static class Stats {
        public String name = "?";
        public String role;
        public int kills, deaths, streak, best;
    }

    private final FFARoles plugin;
    private final File file;
    private final Map<UUID, Stats> map = new HashMap<>();

    public StatsManager(FFARoles plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("players");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                UUID u = UUID.fromString(key);
                ConfigurationSection s = sec.getConfigurationSection(key);
                if (s == null) continue;
                Stats st = new Stats();
                st.name = s.getString("name", "?");
                st.role = s.getString("role");
                st.kills = s.getInt("kills");
                st.deaths = s.getInt("deaths");
                st.best = s.getInt("best");
                map.put(u, st);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Stats> e : map.entrySet()) {
            String p = "players." + e.getKey() + ".";
            Stats s = e.getValue();
            y.set(p + "name", s.name);
            y.set(p + "role", s.role);
            y.set(p + "kills", s.kills);
            y.set(p + "deaths", s.deaths);
            y.set(p + "best", s.best);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Impossible de sauvegarder stats.yml : " + ex.getMessage());
        }
    }

    public Stats get(UUID id) {
        return map.computeIfAbsent(id, k -> new Stats());
    }

    public Stats get(Player p) {
        Stats s = get(p.getUniqueId());
        s.name = p.getName();
        return s;
    }

    public List<Stats> top(int n) {
        List<Stats> l = new ArrayList<>(map.values());
        l.sort((a, b) -> Integer.compare(b.kills, a.kills));
        return l.subList(0, Math.min(n, l.size()));
    }
}
