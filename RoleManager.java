package fr.ffaroles;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

/** Charge les rôles depuis roles.yml. */
public class RoleManager {
    private final FFARoles plugin;
    private final Map<String, Role> roles = new LinkedHashMap<>();
    private final Random rnd = new Random();

    public RoleManager(FFARoles plugin) {
        this.plugin = plugin;
    }

    public void load() {
        roles.clear();
        File f = new File(plugin.getDataFolder(), "roles.yml");
        if (!f.exists()) plugin.saveResource("roles.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection sec = y.getConfigurationSection("roles");
        if (sec == null) {
            plugin.getLogger().warning("roles.yml : section 'roles' introuvable.");
            return;
        }
        for (String id : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(id);
            if (s == null) continue;
            try {
                List<String> kit = s.getStringList("kit");
                Material icon = null;
                String iconName = s.getString("icone");
                if (iconName != null) icon = Material.matchMaterial(iconName);
                if (icon == null && !kit.isEmpty()) icon = Material.matchMaterial(kit.get(0).split(":")[0]);
                if (icon == null) icon = Material.PAPER;
                roles.put(id.toLowerCase(Locale.ROOT), new Role(
                        id.toLowerCase(Locale.ROOT),
                        s.getString("nom", id),
                        s.getString("inspiration", ""),
                        s.getDouble("vie", 20),
                        kit,
                        ability(s.getConfigurationSection("competence_1")),
                        ability(s.getConfigurationSection("competence_2")),
                        icon));
            } catch (Exception ex) {
                plugin.getLogger().warning("Rôle '" + id + "' ignoré : " + ex.getMessage());
            }
        }
        plugin.getLogger().info(roles.size() + " rôle(s) chargé(s).");
    }

    private Ability ability(ConfigurationSection s) {
        if (s == null) return null;
        Map<String, Object> m = s.getValues(false);
        String type = String.valueOf(m.getOrDefault("type", "")).toUpperCase(Locale.ROOT);
        String name = String.valueOf(m.getOrDefault("nom", "Compétence"));
        int cd = m.get("cooldown") instanceof Number n ? n.intValue() : 10;
        return new Ability(type, name, cd, m);
    }

    public Role get(String id) {
        return id == null ? null : roles.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<Role> all() {
        return roles.values();
    }

    public Set<String> ids() {
        return roles.keySet();
    }

    public Role random() {
        if (roles.isEmpty()) return null;
        List<Role> l = new ArrayList<>(roles.values());
        return l.get(rnd.nextInt(l.size()));
    }
}
