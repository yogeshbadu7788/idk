package com.smpcore.managers;

import com.smpcore.Settings;
import com.smpcore.SMPCorePlugin;
import com.smpcore.util.Util;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Combat tagging: timer, display (boss bar / action bar), punishments
 * (combat log kill, announce), riptide + elytra restrictions while tagged.
 */
public class CombatManager implements Listener {

    private final SMPCorePlugin plugin;
    private final Settings s;
    private final Map<UUID, Long> taggedUntil = new HashMap<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Map<UUID, Boolean> wasTagged = new HashMap<>();

    public CombatManager(SMPCorePlugin plugin, Settings settings) {
        this.plugin = plugin;
        this.s = settings;
        new BukkitRunnable() {
            @Override
            public void run() {
                tickDisplay();
            }
        }.runTaskTimer(plugin, 10L, 10L);
    }

    public boolean isTagged(Player player) {
        long until = taggedUntil.getOrDefault(player.getUniqueId(), 0L);
        return System.currentTimeMillis() < until;
    }

    public void tag(Player player) {
        boolean fresh = !isTagged(player);
        taggedUntil.put(player.getUniqueId(), System.currentTimeMillis() + s.combatTagTime * 1000L);
        if (fresh && "message".equals(s.combatDisplay)) {
            player.sendMessage(Util.color("&c[SMP-Core] Combat tagged for " + s.combatTagTime + "s!"));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = resolveAttacker(event);
        if (attacker == null || attacker.equals(victim)) return;
        if (event.getDamage() < s.combatMinDamage) return;
        tag(attacker);
        tag(victim);
    }

    private Player resolveAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p) return p;
        if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    @EventHandler
    public void onRiptide(PlayerRiptideEvent event) {
        if (s.combatBanRiptide && isTagged(event.getPlayer())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Util.color("&c[SMP-Core] Riptide is disabled during combat."));
            return;
        }
        if (s.cooldownRiptide > 0) {
            event.getPlayer().setCooldown(Material.TRIDENT, s.cooldownRiptide * 20);
        }
    }

    @EventHandler
    public void onGlide(EntityToggleGlideEvent event) {
        if (!s.combatBanElytra) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.isGliding() && isTagged(player)) {
            event.setCancelled(true);
            player.sendMessage(Util.color("&c[SMP-Core] Elytra is disabled during combat."));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        BossBar bar = bars.remove(id);
        if (bar != null) player.hideBossBar(bar);
        taggedUntil.remove(id);
        wasTagged.remove(id);
    }

    /**
     * Combat-log punishment. Must be called by GameListeners' quit handler,
     * which runs before this class clears the tag map.
     */
    public void handleCombatLog(Player player) {
        if (!isTagged(player)) return;
        String punishment = s.combatPunishment;
        taggedUntil.remove(player.getUniqueId());

        if ("kill".equals(punishment)) {
            // drop the loot where they logged out, then wipe the inventory
            var contents = player.getInventory().getContents();
            for (var item : contents) {
                if (item != null && item.getType() != Material.AIR) {
                    player.getWorld().dropItemNaturally(player.getLocation(), item.clone());
                }
            }
            player.getInventory().clear();
            Bukkit.broadcastMessage(Util.color("&c[SMP-Core] " + player.getName()
                    + " combat logged and lost their loot!"));
        } else if ("announce".equals(punishment)) {
            Bukkit.broadcastMessage(Util.color("&e[SMP-Core] " + player.getName()
                    + " fled from combat!"));
        }
    }

    private void tickDisplay() {
        long now = System.currentTimeMillis();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            long until = taggedUntil.getOrDefault(id, 0L);
            boolean tagged = now < until;

            if (!tagged) {
                if (Boolean.TRUE.equals(wasTagged.remove(id))) {
                    BossBar bar = bars.remove(id);
                    if (bar != null) player.hideBossBar(bar);
                }
                continue;
            }
            wasTagged.put(id, true);

            long remainingMs = until - now;
            float progress = Math.max(0f, Math.min(1f,
                    remainingMs / (float) Math.max(1000L, s.combatTagTime * 1000L)));
            String secs = String.valueOf(Math.max(1, remainingMs / 1000));

            switch (s.combatDisplay) {
                case "bossbar" -> {
                    BossBar bar = bars.get(id);
                    Component name = Util.component("&c&lCombat &7" + secs + "s");
                    if (bar == null) {
                        bar = BossBar.bossBar(name, progress, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
                        bars.put(id, bar);
                    }
                    bar.name(name);
                    bar.progress(progress);
                    player.showBossBar(bar);
                }
                case "actionbar", "cooldown" -> {
                    BossBar bar = bars.remove(id);
                    if (bar != null) player.hideBossBar(bar);
                    player.sendActionBar(Util.component("&c&lCombat &7" + secs + "s"));
                }
                default -> {
                    BossBar bar = bars.remove(id);
                    if (bar != null) player.hideBossBar(bar);
                }
            }
        }
    }
}
