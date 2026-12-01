package me.prime.callbot;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public final class InfinitePearl implements Listener {

    private final NamespacedKey key;

    public InfinitePearl(CallBotPlugin plugin) {
        this.key = new NamespacedKey(plugin, "infinite_pearl");
    }

    public ItemStack create() {
        ItemStack it = new ItemStack(Material.ENDER_PEARL);
        it.editMeta(m -> {
            m.displayName(Component.text("Infinite Ender Pearl", NamedTextColor.YELLOW)
                    .decoration(TextDecoration.ITALIC, false));
            m.lore(List.of(Component.text("- By Prime", NamedTextColor.YELLOW)
                    .decoration(TextDecoration.ITALIC, false)));
            m.setEnchantmentGlintOverride(true);
            m.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        });
        return it;
    }

    private boolean is(ItemStack it) {
        return it != null && it.getType() == Material.ENDER_PEARL && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof EnderPearl)) {
            return;
        }
        if (!(e.getEntity().getShooter() instanceof Player player)) {
            return;
        }

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        ItemStack offHand = player.getInventory().getItemInOffHand();

        if (is(mainHand)) {
            mainHand.setAmount(mainHand.getAmount() + 1);
            player.getInventory().setItem(EquipmentSlot.HAND, mainHand);
        } else if (is(offHand)) {
            offHand.setAmount(offHand.getAmount() + 1);
            player.getInventory().setItem(EquipmentSlot.OFF_HAND, offHand);
        }
    }
}
