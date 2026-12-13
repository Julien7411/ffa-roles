package fr.ffaroles;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** Menu (coffre) de choix du rôle. */
public class RoleMenu implements InventoryHolder {
    private final Player viewer;
    private final List<Role> list;
    private final Inventory inv;

    public RoleMenu(FFARoles plugin, Player viewer) {
        this.viewer = viewer;
        this.list = new ArrayList<>(plugin.roles().all());
        int size = Math.min(54, Math.max(9, ((list.size() + 8) / 9) * 9));
        this.inv = Bukkit.createInventory(this, size, Msg.c("<dark_gray>Choisis ton rôle"));
        String current = plugin.stats().get(viewer).role;
        for (int i = 0; i < list.size() && i < size; i++) {
            Role r = list.get(i);
            inv.setItem(i, icon(r, r.id().equals(current)));
        }
    }

    private ItemStack icon(Role r, boolean selected) {
        ItemStack it = new ItemStack(r.icon());
        ItemMeta m = it.getItemMeta();
        if (m == null) return it;
        m.displayName(Msg.c((selected ? "<green>✔ " : "<gold>") + r.name()));
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.c("<gray>Univers : <white>" + r.inspiration()));
        lore.add(Msg.c("<gray>Vie : <red>" + (int) (r.health() / 2) + " ❤"));
        if (r.a1() != null) lore.add(Msg.c("<yellow>▸ " + r.a1().name() + " <dark_gray>(" + r.a1().cooldown() + "s)"));
        if (r.a2() != null) lore.add(Msg.c("<yellow>▸ " + r.a2().name() + " <dark_gray>(" + r.a2().cooldown() + "s)"));
        lore.add(Component.empty());
        lore.add(Msg.c(selected ? "<green>Rôle actuel" : "<aqua>Clique pour choisir"));
        m.lore(lore);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        if (selected) m.setEnchantmentGlintOverride(true);
        it.setItemMeta(m);
        return it;
    }

    public Role roleAt(int slot) {
        return slot >= 0 && slot < list.size() ? list.get(slot) : null;
    }

    public void open() {
        viewer.openInventory(inv);
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
