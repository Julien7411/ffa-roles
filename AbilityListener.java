package fr.ffaroles;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** Clic droit sur les objets de compétence (barre d'inventaire). */
public class AbilityListener implements Listener {
    private final FFARoles plugin;

    public AbilityListener(FFARoles plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action ac = e.getAction();
        if (ac != Action.RIGHT_CLICK_AIR && ac != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack it = e.getItem();
        if (it == null || !it.hasItemMeta()) return;
        String tag = it.getItemMeta().getPersistentDataContainer().get(plugin.ffa().itemKey(), PersistentDataType.STRING);
        if (tag == null) return;
        e.setCancelled(true);

        Player p = e.getPlayer();
        switch (tag) {
            case "menu" -> new RoleMenu(plugin, p).open();
            case "a1", "a2" -> {
                Role r = plugin.ffa().roleOf(p);
                if (r != null) plugin.abilities().cast(p, r, tag.equals("a1") ? 1 : 2);
            }
            default -> {
            }
        }
    }
}
