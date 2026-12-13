package fr.ffaroles;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Une compétence telle que définie dans roles.yml. */
public record Ability(String type, String name, int cooldown, Map<String, Object> params) {

    public double d(String key, double def) {
        return params.get(key) instanceof Number n ? n.doubleValue() : def;
    }

    public int i(String key, int def) {
        return params.get(key) instanceof Number n ? n.intValue() : def;
    }

    public boolean b(String key, boolean def) {
        return params.get(key) instanceof Boolean x ? x : def;
    }

    public String s(String key, String def) {
        Object o = params.get(key);
        return o == null ? def : String.valueOf(o);
    }

    public List<String> list(String key) {
        List<String> out = new ArrayList<>();
        if (params.get(key) instanceof List<?> l) {
            for (Object o : l) out.add(String.valueOf(o));
        }
        return out;
    }
}
