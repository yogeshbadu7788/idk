package com.smpcore.managers;

import com.smpcore.Settings;
import com.smpcore.SMPCorePlugin;
import com.smpcore.util.Util;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Rituals: craft (or /ritual) an item and a timed particle ceremony runs
 * at that location, then lightning strikes and the item drops.
 */
public class RitualManager {

    private final SMPCorePlugin plugin;
    private final Settings s;
    private final List<Settings.Ritual> active = new ArrayList<>();
    private BukkitRunnable task;
    private double angle = 0;

    public RitualManager(SMPCorePlugin plugin, Settings settings) {
        this.plugin = plugin;
        this.s = settings;
    }

    public void startRitual(Location location, ItemStack item, Player starter) {
        Settings.Ritual r = new Settings.Ritual();
        r.location = location.clone();
        r.item = item.clone();
        r.endTime = System.currentTimeMillis() + s.ritualDuration * 1000L;
        r.color = s.ritualColor;

        Location holoLoc = location.clone().add(0, 1.6, 0);
        ArmorStand stand = location.getWorld().spawn(holoLoc, ArmorStand.class, a -> {
            a.setMarker(true);
            a.setGravity(false);
            a.setVisible(false);
            a.setPersistent(false);
            a.setCustomNameVisible(true);
            a.customName(hologramText(r));
        });
        r.hologramId = stand.getUniqueId();

        // effects at start
        location.getWorld().strikeLightningEffect(location.clone().add(0.5, 0, 0.5));
        location.getWorld().playSound(location, org.bukkit.Sound.BLOCK_BEACON_ACTIVATE, 1.0f, 1.0f);

        active.add(r);
        if (starter != null) {
            starter.sendMessage(Util.color("&6[SMP-Core] Ritual started for &f" + item.getType().name() + "&6!"));
        }
        startTask();
    }

    private Component hologramText(Settings.Ritual r) {
        long remaining = Math.max(0, r.endTime - System.currentTimeMillis()) / 1000L;
        String mm = remaining / 60 + ":" + String.format("%02d", remaining % 60);
        return Util.component("&b" + r.item.getType().name().replace("_", " ") + " &7" + mm);
    }

    private void startTask() {
        if (task != null) return;
        task = new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        };
        task.runTaskTimer(plugin, 5L, 5L);
    }

    private void tick() {
        angle += 0.45;
        long now = System.currentTimeMillis();
        Iterator<Settings.Ritual> it = active.iterator();
        while (it.hasNext()) {
            Settings.Ritual r = it.next();
            if (now >= r.endTime) {
                finish(r);
                it.remove();
                continue;
            }

            // particle circle
            double radius = s.ritualRadius;
            Color color = parseColor(r.color);
            for (double a = 0; a < Math.PI * 2; a += Math.PI / 8) {
                double x = r.location.getX() + 0.5 + Math.cos(a + angle) * radius;
                double z = r.location.getZ() + 0.5 + Math.sin(a + angle) * radius;
                Location p = new Location(r.location.getWorld(), x, r.location.getY() + 0.2, z);
                r.location.getWorld().spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(color, 1.2f));
            }

            // hologram countdown
            Entity stand = findEntity(r.hologramId);
            if (stand instanceof ArmorStand as) as.customName(hologramText(r));

            // boss bars
            long remaining = Math.max(0, r.endTime - now);
            float progress = (float) remaining / (float) Math.max(1L, (r.endTime - (r.endTime - s.ritualDuration * 1000L)));
            progress = Math.max(0f, Math.min(1f, progress));
            Component name = Util.component("&6Ritual &7(" + r.location.getBlockX() + ", "
                    + r.location.getBlockY() + ", " + r.location.getBlockZ() + ") &f" + (remaining / 1000) + "s");
            for (Player p : r.location.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(r.location) > 64 * 64) continue;
                BossBar bar = r.bars.get(p.getUniqueId());
                if (bar == null) {
                    bar = BossBar.bossBar(name, progress, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10);
                    r.bars.put(p.getUniqueId(), bar);
                    r.shown.add(p.getUniqueId());
                }
                bar.name(name);
                bar.progress(progress);
                p.showBossBar(bar);
            }
        }
        if (active.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private void finish(Settings.Ritual r) {
        Location loc = r.location.clone().add(0.5, 0.2, 0.5);
        loc.getWorld().strikeLightningEffect(loc);
        loc.getWorld().playSound(loc, org.bukkit.Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.6f);
        loc.getWorld().dropItemNaturally(loc, r.item.clone());

        Entity stand = findEntity(r.hologramId);
        if (stand != null) stand.remove();

        for (var entry : r.bars.entrySet()) {
            Player p = findPlayer(entry.getKey());
            if (p != null) p.hideBossBar(entry.getValue());
        }
        r.bars.clear();
        r.shown.clear();
    }

    public void removeAll() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Settings.Ritual r : active) {
            Entity stand = findEntity(r.hologramId);
            if (stand != null) stand.remove();
            for (var entry : r.bars.entrySet()) {
                Player p = findPlayer(entry.getKey());
                if (p != null) p.hideBossBar(entry.getValue());
            }
        }
        active.clear();
    }

    private Entity findEntity(UUID id) {
        if (id == null) return null;
        for (var world : plugin.getServer().getWorlds()) {
            Entity e = world.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    private Player findPlayer(UUID id) {
        return plugin.getServer().getPlayer(id);
    }

    private Color parseColor(String name) {
        switch (name.toUpperCase(java.util.Locale.ROOT)) {
            case "RED": return Color.RED;
            case "YELLOW": return Color.YELLOW;
            case "GREEN": case "LIME": return Color.LIME;
            case "BLUE": return Color.BLUE;
            case "PURPLE": return Color.PURPLE;
            case "AQUA": case "CYAN": return Color.AQUA;
            case "WHITE": return Color.WHITE;
            case "PINK": return Color.fromRGB(0xFF80C0);
            case "GRAY": return Color.GRAY;
            default: return Color.ORANGE;
        }
    }
}
