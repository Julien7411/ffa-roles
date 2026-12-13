package fr.ffaroles;

import org.bukkit.Material;

import java.util.List;

/** Un rôle jouable : vie, kit de départ et deux compétences. */
public record Role(String id, String name, String inspiration, double health,
                   List<String> kit, Ability a1, Ability a2, Material icon) {
}
