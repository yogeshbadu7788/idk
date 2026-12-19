package com.smpcore.managers;

import com.smpcore.Settings;
import com.smpcore.SMPCorePlugin;
import com.smpcore.util.Util;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Physical altars: a name hologram + floating reward item.
 * Players right-click the stand and pay the recipe to receive the reward.
 */
public class AltarManager {

    private final SMPCorePlugin plugin;
    private final Settings s;
    private final Map<String, ArmorStand> stands = new HashMap<>();
    private final Map<String, ItemDisplay> displays = new HashMap<>();

    public AltarManager(SMPCorePlugin plugin, Settings settings) {
        this.plugin = plugin;
        this.s = settings;
    }

    public void spawnAll() {
        for (Settings.Altar altar : s.altars.values()) {
            if (altar.enabled && altar.location != null) spawn(altar);
        }
    }

    public void spawn(Settings.Altar altar) {
        if (altar.location == null || altar.location.getWorld() == null) return;
        despawn(altar);
        String key = altar.name.toLowerCase(Locale.ROOT);
        Location loc = altar.location;

        ArmorStand stand = loc.getWorld().spawn(loc.clone().add(0, 0.2, 0), ArmorStand.class, a -> {
            a.setMarker(true);
            a.setGravity(false);
            a.setVisible(false);
            a.setPersistent(false);
            a.setCustomNameVisible(true);
            a.customName(Util.component("&6" + altar.name + " &7(right-click)"));
        });
        stands.put(key, stand);
        altar.displayId = stand.getUniqueId();

        if (altar.reward != null) {
            ItemDisplay display = loc.getWorld().spawn(loc.clone().add(0, 1.4, 0), ItemDisplay.class, d -> {
                d.setItemStack(altar.reward.clone());
                d.setPersistent(false);
            });
            displays.put(key, display);
            altar.hologramId = display.getUniqueId();
        }
    }

    public void despawn(Settings.Altar altar) {
        String key = altar.name.toLowerCase(Locale.ROOT);
        ArmorStand stand = stands.remove(key);
        if (stand != null) stand.remove();
        ItemDisplay display = displays.remove(key);
        if (display != null) display.remove();
        altar.displayId = null;
        altar.hologramId = null;
    }

    public void removeAll() {
        for (ArmorStand stand : stands.values()) stand.remove();
        for (ItemDisplay display : displays.values()) display.remove();
        stands.clear();
        displays.clear();
    }

    /** Returns the altar belonging to this entity, or null. */
    public Settings.Altar byEntity(Entity entity) {
        for (Map.Entry<String, ArmorStand> e : stands.entrySet()) {
            if (e.getValue().equals(entity)) {
                return s.altars.get(e.getKey());
            }
        }
        return null;
    }

    public boolean isAltarEntity(Entity entity) {
        return byEntity(entity) != null;
    }

    public void interact(Player player, Settings.Altar altar) {
        if (!altar.enabled || altar.location == null) {
            player.sendMessage(Util.color("&c[SMP-Core] This altar is disabled."));
            return;
        }

        if (altar.recipe == null || altar.recipe.isEmpty()) {
            player.sendMessage(Util.color("&c[SMP-Core] This altar has no recipe yet. "
                    + "Shift-click it in the settings menu to set one."));
            return;
        }

        // check recipe
        Map<Material, Integer> needed = new HashMap<>();
        for (ItemStack need : altar.recipe) {
            if (need == null || need.getType() == Material.AIR) continue;
            needed.merge(need.getType(), need.getAmount(), Integer::sum);
        }
        boolean hasAll = true;
        for (var entry : needed.entrySet()) {
            if (count(player, entry.getKey()) < entry.getValue()) {
                hasAll = false;
                player.sendMessage(Util.color("&c[SMP-Core] You need &f" + entry.getValue() + " "
                        + entry.getKey().name().replace("_", " ") + "&c."));
                break;
            }
        }
        if (!hasAll) return;

        if (altar.consume) {
            for (var entry : needed.entrySet()) remove(player, entry.getKey(), entry.getValue());
        }

        Location loc = altar.location.clone().add(0.5, 0.2, 0.5);
        loc.getWorld().strikeLightningEffect(loc);
        loc.getWorld().playSound(loc, org.bukkit.Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.0f);
        loc.getWorld().spawnParticle(Particle.FLASH, loc, 1);

        if (altar.reward != null) {
            player.getInventory().addItem(altar.reward.clone());
        }
        player.sendMessage(Util.color("&a[SMP-Core] The altar of &f" + altar.name + "&a grants you its reward!"));
    }

    private int count(Player player, Material mat) {
        int total = 0;
        for (ItemStack it : player.getInventory().getContents()) {
            if (it != null && it.getType() == mat) total += it.getAmount();
        }
        return total;
    }

    private void remove(Player player, Material mat, int amount) {
        int left = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType() != mat) continue;
            int take = Math.min(left, it.getAmount());
            left -= take;
            int leftAmt = it.getAmount() - take;
            if (leftAmt <= 0) player.getInventory().setItem(i, null);
            else {
                ItemStack upd = it.clone();
                upd.setAmount(leftAmt);
                player.getInventory().setItem(i, upd);
            }
        }
    }
}
