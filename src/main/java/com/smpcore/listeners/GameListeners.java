package com.smpcore.listeners;

import com.smpcore.Settings;
import com.smpcore.SMPCorePlugin;
import com.smpcore.managers.AltarManager;
import com.smpcore.managers.CombatManager;
import com.smpcore.managers.RitualManager;
import com.smpcore.util.Util;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;

import java.io.File;
import java.lang.reflect.Method;
import java.util.*;

/**
 * All gameplay event handlers for SMP Core.
 */
public class GameListeners implements Listener {

    private final SMPCorePlugin plugin;
    private final Settings s;
    private final RitualManager rituals;
    private final AltarManager altars;
    private final CombatManager combat;

    private final Map<UUID, Long> lastMove = new HashMap<>();
    private final Map<UUID, Long> lastAttack = new HashMap<>();
    private final Map<UUID, Long> lastSwitchTime = new HashMap<>();
    private final Map<UUID, ItemStack> lastSwitchItem = new HashMap<>();
    private final Map<String, UUID> waterOwners = new HashMap<>();
    private final Map<UUID, BossBar> healthBars = new HashMap<>();

    public GameListeners(SMPCorePlugin plugin, Settings settings, RitualManager rituals,
                         AltarManager altars, CombatManager combat) {
        this.plugin = plugin;
        this.s = settings;
        this.rituals = rituals;
        this.altars = altars;
        this.combat = combat;
        new org.bukkit.scheduler.BukkitRunnable() {
            @Override
            public void run() {
                tickHealthBar();
            }
        }.runTaskTimer(plugin, 10L, 10L);
    }

    // =====================================================================
    //  Joins, quits, movement
    // =====================================================================

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        lastMove.put(id, System.currentTimeMillis());

        if (s.customSpawn != null && s.customSpawn.getWorld() != null) {
            player.teleport(s.customSpawn);
        }

        if (!player.hasPlayedBefore() && s.firstJoinKit != null) {
            ItemStack[] kit = s.kits.get(s.firstJoinKit);
            if (kit != null) {
                for (ItemStack item : kit) {
                    if (item != null && item.getType() != Material.AIR) {
                        player.getInventory().addItem(item.clone());
                    }
                }
                player.sendMessage(Util.color("&a[SMP-Core] You received the &f" + s.firstJoinKit + "&a kit!"));
            }
        }

        // vanish bookkeeping
        for (UUID vanished : s.vanished) {
            Player other = Bukkit.getPlayer(vanished);
            if (other != null && !other.equals(player)) player.hidePlayer(plugin, other);
        }
        if (s.vanished.contains(id)) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(player)) other.hidePlayer(plugin, player);
            }
        }

        applyLocator(player);
        applyDurability(player);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        lastMove.remove(id);
        lastAttack.remove(id);
        lastSwitchTime.remove(id);
        lastSwitchItem.remove(id);
        BossBar hb = healthBars.remove(id);
        if (hb != null) player.hideBossBar(hb);

        combat.handleCombatLog(player);

        if (s.vanished.remove(id)) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(player)) other.showPlayer(plugin, player);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null) return;
        Location from = event.getFrom();
        if (from.getBlockX() != to.getBlockX() || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()) {
            lastMove.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
        }
    }

    public boolean isAfk(Player player) {
        long last = lastMove.getOrDefault(player.getUniqueId(), System.currentTimeMillis());
        return System.currentTimeMillis() - last > 60_000L;
    }

    // =====================================================================
    //  Spawns / respawns / deaths
    // =====================================================================

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (s.respawnSpawn != null && s.respawnSpawn.getWorld() != null) {
            event.setRespawnLocation(s.respawnSpawn);
        }
        if (s.deathSpectate && !s.deathBan) {
            player.setGameMode(GameMode.SPECTATOR);
            player.sendMessage(Util.color("&7[SMP-Core] You are spectating for 15 seconds."));
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && player.getGameMode() == GameMode.SPECTATOR) {
                    player.setGameMode(GameMode.SURVIVAL);
                    player.sendMessage(Util.color("&a[SMP-Core] You may play again."));
                }
            }, 15L * 20L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (s.deathBan) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) return;
                int minutes = plugin.getConfig().getInt("death-ban-minutes", 60);
                Date until = new Date(System.currentTimeMillis() + minutes * 60_000L);
                Bukkit.getBanList(BanList.Type.NAME).addBan(player.getName(),
                        "Death banned by SMP-Core", until, "SMP-Core");
                player.kick(Util.component("&cYou died and are death banned for " + minutes + " minutes."));
            }, 2L);
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null) return;

        try {
            Sound sound = Sound.valueOf(s.killSound);
            event.getEntity().getWorld().playSound(event.getEntity().getLocation(),
                    sound, 1.0f, s.killSoundPitch);
        } catch (IllegalArgumentException ignored) {
        }

        if (s.wardenHeart && event.getEntity().getType() == EntityType.WARDEN) {
            event.getDrops().add(wardenHeart());
        }
    }

    private ItemStack wardenHeart() {
        return Util.item(Material.PLAYER_HEAD, "&cWarden Heart",
                "&7Consume to gain two hearts",
                "&7of absorption.");
    }

    // =====================================================================
    //  Damage rules
    // =====================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        Player victim = event.getEntity() instanceof Player p ? p : null;
        Player attacker = resolveAttacker(event);

        boolean preStartSafe = !s.startState && event.getEntity().getWorld().getWorldBorder().getSize() <= s.startBeforeSize;

        if (victim != null) {
            if (preStartSafe) {
                event.setCancelled(true);
                return;
            }
            if (attacker != null) {
                long now = System.currentTimeMillis();

                if (!s.pvpEnabled) {
                    event.setCancelled(true);
                    return;
                }
                if (now < s.graceUntil) {
                    event.setCancelled(true);
                    return;
                }
                if (s.afkProtection && (isAfk(victim) || isAfk(attacker))) {
                    event.setCancelled(true);
                    return;
                }
                if (s.nakedProtection && isNaked(victim) && !attackedRecently(victim, now)) {
                    event.setCancelled(true);
                    return;
                }
                if (checkSwapBans(attacker, victim)) {
                    event.setCancelled(true);
                    return;
                }
                lastAttack.put(attacker.getUniqueId(), now);
            }
        }

        // villager protection
        if (s.banKillingVillagers && attacker != null && event.getEntity() instanceof Villager villager
                && villager.getProfession() != Villager.Profession.NONE) {
            event.setCancelled(true);
            return;
        }

        // crystal damage
        if (s.banCrystalPvp && event.getDamager() instanceof EnderCrystal) {
            event.setCancelled(true);
            return;
        }

        // shield block follow-ups (reached only when the hit is not cancelled)
        if (victim != null && victim.isBlocking()) {
            if (s.shieldSkipDamageTick || s.shieldInstantBlock) {
                plugin.getServer().getScheduler().runTask(plugin,
                        () -> victim.setCooldown(Material.SHIELD, 0));
            } else if (s.cooldownShield > 0) {
                plugin.getServer().getScheduler().runTask(plugin,
                        () -> victim.setCooldown(Material.SHIELD, s.cooldownShield * 20));
            }
        }

        // damage limits + global modification
        double damage = event.getDamage();
        Double limit = null;

        if (attacker != null) {
            ItemStack held = attacker.getInventory().getItemInMainHand();
            if (held.getType() == Material.MACE) {
                limit = s.damageLimitMace;
                if (s.cooldownMace > 0) attacker.setCooldown(Material.MACE, s.cooldownMace * 20);
            } else if (held.getType().name().contains("SPEAR")) {
                limit = s.damageLimitSpear;
                if (s.cooldownSpear > 0) attacker.setCooldown(held.getType(), s.cooldownSpear * 20);
            }
        }
        if (attacker != null || victim != null) damage *= s.damageModification;

        Entity damager = event.getDamager();
        if (damager instanceof TNTPrimed) limit = s.damageLimitTnt;
        else if (damager != null && damager.getType() == EntityType.TNT_MINECART) limit = s.damageLimitMinecart;
        else if (damager instanceof EnderCrystal) limit = s.damageLimitCrystal;
        else if (damager instanceof AbstractArrow) limit = s.damageLimitArrow;

        if (limit != null && limit >= 0 && damage > limit) damage = limit;
        event.setDamage(damage);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        boolean preStartSafe = !s.startState
                && player.getWorld().getWorldBorder().getSize() <= s.startBeforeSize;
        if (preStartSafe) {
            event.setCancelled(true);
            return;
        }
        if (s.afkProtection && isAfk(player)) {
            event.setCancelled(true);
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && s.damageLimitFall >= 0 && event.getDamage() > s.damageLimitFall) {
            event.setDamage(s.damageLimitFall);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getFoodLevel() >= player.getFoodLevel()) return;
        boolean preStartSafe = !s.startState
                && player.getWorld().getWorldBorder().getSize() <= s.startBeforeSize;
        if (preStartSafe || (s.afkProtection && isAfk(player))) {
            event.setCancelled(true);
        }
    }

    private Player resolveAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p) return p;
        if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        if (event.getDamager() instanceof ProjectileSource src && src instanceof Player p) return p;
        return null;
    }

    private boolean isNaked(Player player) {
        var eq = player.getInventory().getArmorContents();
        for (ItemStack piece : eq) {
            if (piece != null && piece.getType() != Material.AIR) return false;
        }
        return true;
    }

    private boolean attackedRecently(Player player, long now) {
        long last = lastAttack.getOrDefault(player.getUniqueId(), 0L);
        return now - last < 10_000L;
    }

    private boolean checkSwapBans(Player attacker, Player victim) {
        if (!s.banBreachSwapping && !s.banAttributeSwapping) return false;
        Long t = lastSwitchTime.get(attacker.getUniqueId());
        if (t == null || System.currentTimeMillis() - t > 150) return false;

        ItemStack recent = lastSwitchItem.get(attacker.getUniqueId());
        ItemStack current = attacker.getInventory().getItemInMainHand();
        boolean breach = hasBreach(recent) || hasBreach(current);

        if (s.banBreachSwapping && breach) {
            victim.sendMessage(Util.color("&c[SMP-Core] Breach swapping is disabled."));
            return true;
        }
        if (s.banAttributeSwapping) {
            victim.sendMessage(Util.color("&c[SMP-Core] Attribute swapping is disabled."));
            return true;
        }
        return false;
    }

    private boolean hasBreach(ItemStack item) {
        if (item == null) return false;
        return item.getEnchantmentLevel(Enchantment.BREACH) > 0
                || item.getEnchantmentLevel(Enchantment.DENSITY) > 0;
    }

    @EventHandler
    public void onItemHeldChange(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        lastSwitchTime.put(player.getUniqueId(), System.currentTimeMillis());
        lastSwitchItem.put(player.getUniqueId(), player.getInventory().getItem(event.getNewSlot()));
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        lastSwitchTime.put(player.getUniqueId(), System.currentTimeMillis());
        lastSwitchItem.put(player.getUniqueId(), player.getInventory().getItemInOffHand());
    }

    // =====================================================================
    //  Interactions
    // =====================================================================

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack hand = event.getItem();

        // shield raise sound fix
        if (s.shieldSoundFix && event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                && hand != null && hand.getType() == Material.SHIELD
                && event.getHand() == EquipmentSlot.HAND) {
            player.playSound(player.getLocation(), Sound.ITEM_SHIELD_BLOCK, 0.8f, 1.6f);
        }

        if (hand == null || hand.getType() == Material.AIR) return;
        if (event.getHand() == null) return;
        Material mat = hand.getType();

        // explicitly banned items: remove on use
        if (s.bannedItems.contains(mat)) {
            event.setCancelled(true);
            if (event.getHand() == EquipmentSlot.HAND) {
                player.getInventory().setItemInMainHand(null);
            } else {
                player.getInventory().setItemInOffHand(null);
            }
            player.sendMessage(Util.color("&c[SMP-Core] " + mat.name().replace("_", " ")
                    + " is banned on this server and was removed from you."));
            return;
        }
        if (s.maceBanned && mat == Material.MACE) {
            event.setCancelled(true);
            player.sendMessage(Util.color("&c[SMP-Core] The mace is banned."));
            return;
        }
        if (s.banNetherite && mat.name().contains("NETHERITE")) {
            event.setCancelled(true);
            player.sendMessage(Util.color("&c[SMP-Core] Netherite is banned."));
            return;
        }
        if (s.banCrystalPvp && mat == Material.END_CRYSTAL) {
            event.setCancelled(true);
            player.sendMessage(Util.color("&c[SMP-Core] Crystal PvP is disabled."));
            return;
        }
        if (s.disableWalls && mat == Material.TRIAL_KEY) {
            event.setCancelled(true);
            return;
        }

        // item-use cooldowns
        if (event.getHand() == EquipmentSlot.HAND
                && (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                || event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK)) {
            if (mat == Material.ENDER_PEARL && s.cooldownPearl > 0) {
                player.setCooldown(mat, s.cooldownPearl * 20);
            } else if (mat == Material.WIND_CHARGE && s.cooldownWindCharge > 0) {
                player.setCooldown(mat, s.cooldownWindCharge * 20);
            } else if (mat == Material.SHIELD && s.shieldInstantBlock) {
                // instant block: clear any shield cooldown so it can raise again
                plugin.getServer().getScheduler().runTask(plugin,
                        () -> player.setCooldown(Material.SHIELD, 0));
            }
        }

        // golden head / warden heart: heads are not food, so consume them on use
        if (mat == Material.PLAYER_HEAD
                && (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                || event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK)) {
            ItemMeta hm = hand.getItemMeta();
            if (hm != null && hm.displayName() != null) {
                if (Util.component("&6Golden Head").equals(hm.displayName())) {
                    event.setCancelled(true);
                    applyGoldenHead(player);
                    consumeHeld(player, event.getHand());
                    return;
                }
                if (Util.component("&cWarden Heart").equals(hm.displayName())) {
                    event.setCancelled(true);
                    player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 60 * 20, 0));
                    player.sendMessage(Util.color("&c[SMP-Core] The warden's heart empowers you!"));
                    consumeHeld(player, event.getHand());
                    return;
                }
            }
        }

        Block clicked = event.getClickedBlock();
        if (clicked != null) {
            // bed bombing
            if (s.banBedBombing && clicked.getType().name().endsWith("_BED")) {
                World.Environment env = clicked.getWorld().getEnvironment();
                if (env == World.Environment.NETHER || env == World.Environment.THE_END) {
                    event.setCancelled(true);
                    player.sendMessage(Util.color("&c[SMP-Core] Bed bombing is disabled."));
                    return;
                }
            }
            // combat shulker restock ban
            if (s.combatBanRestock && combat.isTagged(player)
                    && clicked.getType().name().contains("SHULKER")) {
                event.setCancelled(true);
                player.sendMessage(Util.color("&c[SMP-Core] Shulker boxes are disabled during combat."));
            }
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Entity clicked = event.getRightClicked();

        Settings.Altar altar = altars.byEntity(clicked);
        if (altar != null) {
            event.setCancelled(true);
            altars.interact(player, altar);
            return;
        }

        if (s.infiniteRestock && clicked.getType() == EntityType.VILLAGER) {
            resetTradesLater(player, 2L);
        }
    }

    private void resetTradesLater(Player player, long delay) {
        if (!s.infiniteRestock) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            Inventory top = player.getOpenInventory().getTopInventory();
            if (top instanceof MerchantInventory merchantInv) {
                resetTrades(merchantInv.getMerchant());
            }
        }, delay);
    }

    private void resetTrades(Merchant merchant) {
        List<MerchantRecipe> recipes = new ArrayList<>(merchant.getRecipes());
        boolean changed = false;
        for (MerchantRecipe recipe : recipes) {
            if (recipe.getUses() != 0) {
                recipe.setUses(0);
                changed = true;
            }
        }
        if (changed) merchant.setRecipes(recipes);
    }

    // =====================================================================
    //  Items: pickup, consume, crafting, anvils, enchanting
    // =====================================================================

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack item = event.getItem().getItemStack();
        Material mat = item.getType();

        if (s.bannedItems.contains(mat)) {
            event.setCancelled(true);
            plugin.getServer().getScheduler().runTask(plugin, () -> event.getItem().remove());
            player.sendMessage(Util.color("&c[SMP-Core] " + mat.name().replace("_", " ")
                    + " is banned on this server."));
            return;
        }

        Integer limit = s.itemLimits.get(mat);
        if (limit != null) {
            int have = countOf(player, mat);
            if (have + item.getAmount() > limit) {
                event.setCancelled(true);
                player.sendMessage(Util.color("&c[SMP-Core] You are only allowed to carry "
                        + limit + " " + mat.name().replace("_", " ") + "."));
            }
        }
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null) return;
        Material mat = item.getType();

        if (s.bannedItems.contains(mat) || (s.maceBanned && mat == Material.MACE)
                || (s.banNetherite && mat.name().contains("NETHERITE"))) {
            event.setCancelled(true);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (player.getInventory().getItemInMainHand().getType() == mat) {
                    player.getInventory().setItemInMainHand(null);
                } else if (player.getInventory().getItemInOffHand().getType() == mat) {
                    player.getInventory().setItemInOffHand(null);
                }
            });
            player.sendMessage(Util.color("&c[SMP-Core] " + mat.name().replace("_", " ")
                    + " is banned on this server."));
            return;
        }

        // golden apple cooldown
        if ((mat == Material.GOLDEN_APPLE || mat == Material.ENCHANTED_GOLDEN_APPLE)
                && s.cooldownGapple > 0) {
            player.setCooldown(mat, s.cooldownGapple * 20);
        }

        ItemMeta meta = item.getItemMeta();

        // potion bans (drink)
        if (meta instanceof PotionMeta potionMeta) {
            PotionType pt = potionMeta.getBasePotionType();
            if (pt != null && isPotionBanned(pt)) {
                event.setCancelled(true);
                player.sendMessage(Util.color("&c[SMP-Core] That potion is banned on this server."));
                return;
            }
        }

        // golden head
        if (mat == Material.PLAYER_HEAD && meta != null
                && Util.component("&6Golden Head").equals(meta.displayName())) {
            applyGoldenHead(player);
        }
        // warden heart
        if (mat == Material.PLAYER_HEAD && meta != null
                && Util.component("&cWarden Heart").equals(meta.displayName())) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 60 * 20, 0));
            player.sendMessage(Util.color("&c[SMP-Core] The warden's heart empowers you!"));
        }
    }

    /** Removes one item from the hand that was just used. */
    private void consumeHeld(Player player, EquipmentSlot slot) {
        int idx = slot == EquipmentSlot.OFF_HAND ? 40 : player.getInventory().getHeldItemSlot();
        ItemStack cur = player.getInventory().getItem(idx);
        if (cur == null || cur.getAmount() <= 1) {
            player.getInventory().setItem(idx, null);
        } else {
            ItemStack next = cur.clone();
            next.setAmount(next.getAmount() - 1);
            player.getInventory().setItem(idx, next);
        }
    }

    private void applyGoldenHead(Player player) {
        if (s.goldenHeadAbsorption > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION,
                    s.goldenHeadAbsorption * 20, 0));
        }
        if (s.goldenHeadRegen > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,
                    s.goldenHeadRegen * 20, 0));
        }
        if (s.goldenHeadSpeedAmp > 0 && s.goldenHeadSpeedDur > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,
                    s.goldenHeadSpeedDur * 20, s.goldenHeadSpeedAmp - 1));
        }
        player.setCooldown(Material.PLAYER_HEAD, s.goldenHeadCooldown * 20);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.6f);
    }

    // ---- potions: shared helpers ----

    private String stripPrefix(String name) {
        if (name.startsWith("STRONG_")) return name.substring(7);
        if (name.startsWith("LONG_")) return name.substring(5);
        return name;
    }

    private boolean isPotionBanned(PotionType pt) {
        String incoming = stripPrefix(pt.name()) + ":" + (pt.name().startsWith("STRONG_") ? 2 : 1);
        for (PotionType banned : s.bannedPotionsT1) {
            if ((stripPrefix(banned.name()) + ":1").equals(incoming)) return true;
        }
        for (PotionType banned : s.bannedPotionsT2) {
            if ((stripPrefix(banned.name()) + ":2").equals(incoming)) return true;
        }
        return false;
    }

    private boolean isEffectBanned(PotionEffectType type, int amplifier) {
        for (PotionType pt : s.bannedPotionsT1) {
            for (PotionEffect pe : pt.getPotionEffects()) {
                if (pe.getType().equals(type) && pe.getAmplifier() == amplifier) return true;
            }
        }
        for (PotionType pt : s.bannedPotionsT2) {
            PotionType base;
            try {
                base = PotionType.valueOf(stripPrefix(pt.name()));
            } catch (IllegalArgumentException ex) {
                base = pt;
            }
            for (PotionEffect pe : base.getPotionEffects()) {
                if (pe.getType().equals(type) && pe.getAmplifier() + 1 == amplifier) return true;
            }
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (event.getNewEffect() == null) return;
        PotionEffect effect = event.getNewEffect();
        if (effect.getAmplifier() < 0) return;
        if (isEffectBanned(effect.getType(), effect.getAmplifier())) {
            event.setCancelled(true);
            if (event.getEntity() instanceof Player player) {
                player.sendMessage(Util.color("&c[SMP-Core] That potion effect is banned on this server."));
            }
        }
    }

    // ---- crafting ----

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        ItemStack[] matrix = event.getInventory().getMatrix();

        // custom recipes take priority
        for (Map.Entry<String, ItemStack[]> entry : s.customRecipes.entrySet()) {
            if (matchesRecipe(matrix, entry.getValue())) {
                event.getInventory().setResult(entry.getValue()[0].clone());
                return;
            }
        }

        ItemStack result = event.getInventory().getResult();
        if (result == null || result.getType() == Material.AIR) return;
        Material mat = result.getType();

        if (s.bannedItems.contains(mat) || (s.maceBanned && mat == Material.MACE)
                || (s.banNetherite && mat.name().contains("NETHERITE"))) {
            event.getInventory().setResult(null);
            return;
        }

        boolean oneTime = (s.maceOneTimeCraft && mat == Material.MACE)
                || s.oneTimeCraftItems.stream().anyMatch(it -> it.getType() == mat);
        if (oneTime && s.craftedOneTime.contains(mat.name())) {
            event.getInventory().setResult(null);
        }
    }

    private boolean matchesRecipe(ItemStack[] matrix, ItemStack[] recipe) {
        if (recipe.length < 2) return false;
        Map<Material, Integer> need = new HashMap<>();
        for (int i = 1; i < recipe.length; i++) {
            if (recipe[i] == null || recipe[i].getType() == Material.AIR) continue;
            need.merge(recipe[i].getType(), recipe[i].getAmount(), Integer::sum);
        }
        Map<Material, Integer> have = new HashMap<>();
        for (ItemStack m : matrix) {
            if (m == null || m.getType() == Material.AIR) continue;
            have.merge(m.getType(), m.getAmount(), Integer::sum);
        }
        return !need.isEmpty() && need.equals(have);
    }

    @EventHandler
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack result = event.getInventory().getResult();
        if (result == null || result.getType() == Material.AIR) return;
        Material mat = result.getType();

        // banned results should never have been craftable; double-check
        if (s.bannedItems.contains(mat) || (s.maceBanned && mat == Material.MACE)) {
            event.setCancelled(true);
            return;
        }

        // ritual trigger
        if (s.ritualItem != null && mat == s.ritualItem.getType()) {
            event.setCancelled(true);
            ItemStack[] matrix = event.getInventory().getMatrix();
            for (int i = 0; i < matrix.length; i++) {
                ItemStack m = matrix[i];
                if (m == null || m.getType() == Material.AIR) continue;
                ItemStack copy = m.clone();
                copy.setAmount(copy.getAmount() - 1);
                event.getInventory().setItem(i, copy.getAmount() <= 0 ? null : copy);
            }
            rituals.startRitual(player.getLocation(), result.clone(), player);
            return;
        }

        // one-time crafts
        boolean oneTime = (s.maceOneTimeCraft && mat == Material.MACE)
                || s.oneTimeCraftItems.stream().anyMatch(it -> it.getType() == mat);
        if (oneTime) {
            if (s.craftedOneTime.contains(mat.name())) {
                event.setCancelled(true);
                player.sendMessage(Util.color("&c[SMP-Core] The only " + mat.name().replace("_", " ")
                        + " on the server has already been crafted."));
                return;
            }
            s.craftedOneTime.add(mat.name());
            Bukkit.broadcastMessage(Util.color("&6[SMP-Core] &f" + player.getName()
                    + " &7has crafted the only &f" + mat.name().replace("_", " ") + "&7 on the server!"));
        }
    }

    // ---- anvil & enchanting ----

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        ItemStack result = event.getResult();
        if (result == null || result.getType() == Material.AIR) return;

        // ignored items bypass enchant limits
        boolean bypass = false;
        for (int i = 0; i <= 1; i++) {
            ItemStack in = event.getInventory().getItem(i);
            if (in != null && s.ignoredItems.stream().anyMatch(it -> it.getType() == in.getType())) {
                bypass = true;
                break;
            }
        }
        if (bypass) return;

        Material mat = result.getType();
        if (s.banNetherite && mat.name().contains("NETHERITE")) {
            event.setResult(null);
            return;
        }
        if (s.maceBanned && mat == Material.MACE) {
            event.setResult(null);
            return;
        }
        if (s.enchantLimits.isEmpty()) return;

        ItemMeta meta = result.getItemMeta();
        if (meta == null) return;
        boolean changed = false;
        for (Enchantment ench : new ArrayList<>(meta.getEnchants().keySet())) {
            Integer limit = s.enchantLimits.get(ench);
            if (limit == null) continue;
            int level = meta.getEnchantLevel(ench);
            if (limit <= 0) {
                meta.removeEnchant(ench);
                changed = true;
            } else if (level > limit) {
                meta.removeEnchant(ench);
                meta.addEnchant(ench, limit, true);
                changed = true;
            }
        }
        if (changed) {
            result = result.clone();
            result.setItemMeta(meta);
            event.setResult(result);
        }
    }

    @EventHandler
    public void onEnchant(EnchantItemEvent event) {
        if (s.enchantLimits.isEmpty()) return;
        if (event.getItem() != null && s.ignoredItems.stream()
                .anyMatch(it -> it.getType() == event.getItem().getType())) return;

        Map<Enchantment, Integer> add = event.getEnchantsToAdd();
        Iterator<Map.Entry<Enchantment, Integer>> itr = add.entrySet().iterator();
        boolean changed = false;
        while (itr.hasNext()) {
            Map.Entry<Enchantment, Integer> e = itr.next();
            Integer limit = s.enchantLimits.get(e.getKey());
            if (limit == null) continue;
            if (limit <= 0) {
                itr.remove();
                changed = true;
            } else if (e.getValue() > limit) {
                e.setValue(limit);
                changed = true;
            }
        }
        if (changed) {
            if (add.isEmpty()) {
                event.setCancelled(true);
            }
            event.getEnchanter().sendMessage(Util.color(
                    "&c[SMP-Core] Blocked by enchant limits."));
        }
    }

    // =====================================================================
    //  Inventory rules (stop-storing, merchant restock)
    // =====================================================================

    @EventHandler
    public void onMerchantClick(InventoryClickEvent event) {
        if (!s.infiniteRestock) return;
        if (!(event.getView().getTopInventory() instanceof MerchantInventory)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        resetTradesLater(player, 1L);
    }

    @EventHandler
    public void onStopStoreClick(InventoryClickEvent event) {
        if (s.stopStoreItems.isEmpty()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof Player) return; // player's own inventory screen
        if (plugin.getMenu() != null && plugin.getMenu().isOpen(player, top)) return; // our settings menus

        ItemStack moving = null;
        if (event.getClickedInventory() == top) {
            if (event.isShiftClick()) return; // taking out is fine
            if (event.getClick() == ClickType.NUMBER_KEY) {
                int button = event.getHotbarButton();
                moving = button >= 0 ? player.getInventory().getItem(button) : null;
            } else if (event.getClick() == ClickType.DOUBLE_CLICK) {
                if (hasStopStoreItem(top)) event.setCancelled(true);
                return;
            } else {
                moving = event.getCursor();
            }
        } else if (event.isShiftClick()) {
            moving = event.getCurrentItem(); // shift into the container
        } else {
            return; // within own inventory
        }

        if (moving != null && moving.getType() != Material.AIR && isStopStore(moving)) {
            event.setCancelled(true);
            player.sendMessage(Util.color("&c[SMP-Core] This item cannot be stored here."));
        }
    }

    @EventHandler
    public void onStopStoreDrag(InventoryDragEvent event) {
        if (s.stopStoreItems.isEmpty()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof Player) return;
        if (plugin.getMenu() != null && plugin.getMenu().isOpen(player, top)) return;
        boolean intoTop = false;
        for (int raw : event.getRawSlots()) {
            if (raw < top.getSize()) {
                intoTop = true;
                break;
            }
        }
        if (!intoTop) return;
        for (ItemStack item : event.getNewItems().values()) {
            if (item != null && isStopStore(item)) {
                event.setCancelled(true);
                player.sendMessage(Util.color("&c[SMP-Core] This item cannot be stored here."));
                return;
            }
        }
    }

    private boolean isStopStore(ItemStack item) {
        return s.stopStoreItems.stream().anyMatch(t -> t.getType() == item.getType());
    }

    private boolean hasStopStoreItem(Inventory inv) {
        for (ItemStack it : inv.getContents()) {
            if (it != null && isStopStore(it)) return true;
        }
        return false;
    }

    // =====================================================================
    //  Buckets (anti-drain), beds, vehicles, explosions
    // =====================================================================

    @EventHandler
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block block = event.getBlock();
        waterOwners.put(blockKey(block), event.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!s.banDraining) return;
        UUID owner = waterOwners.get(blockKey(event.getBlock()));
        if (owner != null && !owner.equals(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Util.color("&c[SMP-Core] Draining is not allowed."));
        }
    }

    private String blockKey(Block block) {
        return block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (!s.onePlayerSleep) return;
        if (event.getBedEnterResult() != PlayerBedEnterEvent.BedEnterResult.OK) return;
        Block bed = event.getBed();
        if (bed.getWorld().getEnvironment() != World.Environment.NORMAL) return;
        bed.getWorld().setTime(0);
        Bukkit.broadcastMessage(Util.color("&e[SMP-Core] Night skipped thanks to &f"
                + event.getPlayer().getName() + "&e!"));
    }

    @EventHandler(ignoreCancelled = true)
    public void onVehicleCreate(VehicleCreateEvent event) {
        if (s.banTntMinecarts && event.getVehicle().getType() == EntityType.TNT_MINECART) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        if (entity == null) return;
        if (s.banCrystalPvp && entity instanceof EnderCrystal) {
            event.setCancelled(true);
            return;
        }
        if (s.banTntMinecarts && entity.getType() == EntityType.TNT_MINECART) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onVehicleMove(VehicleMoveEvent event) {
        if (s.happyGhastSpeed == 1.0) return;
        Vehicle vehicle = event.getVehicle();
        if (!vehicle.getType().name().equals("HAPPY_GHAST")) return;
        List<Entity> passengers = vehicle.getPassengers();
        if (passengers.isEmpty() || !(passengers.get(0) instanceof Player)) return;

        Vector velocity = vehicle.getVelocity();
        if (s.happyGhastSpeed > 1.0) {
            Vector direction = vehicle.getLocation().getDirection().normalize();
            velocity.add(direction.multiply(0.08 * (s.happyGhastSpeed - 1.0)));
        } else {
            velocity.multiply(0.5 + 0.5 * s.happyGhastSpeed);
        }
        vehicle.setVelocity(velocity);
    }

    // =====================================================================
    //  XP clumps + immortal drops
    // =====================================================================

    @EventHandler
    public void onEntitySpawn(EntitySpawnEvent event) {
        if (s.clumps && event.getEntity() instanceof ExperienceOrb orb) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> mergeOrb(orb), 1L);
        }
        if (s.infiniteLifetimeDrops && event.getEntity() instanceof Item item) {
            makeItemImmortal(item);
        }
    }

    private void mergeOrb(ExperienceOrb orb) {
        if (orb == null || !orb.isValid()) return;
        invokeInt(orb, "setPickupDelay", 0);
        for (Entity other : orb.getNearbyEntities(2, 2, 2)) {
            if (!(other instanceof ExperienceOrb neighbor) || neighbor.equals(orb)) continue;
            Integer mine = invokeGet(orb, "getExperience");
            Integer theirs = invokeGet(neighbor, "getExperience");
            if (mine != null && theirs != null && invokeInt(orb, "setExperience", mine + theirs)) {
                neighbor.remove();
            }
        }
    }

    private static final Map<Class<?>, Map<String, Method>> METHOD_CACHE = new HashMap<>();

    private static Method findMethod(Class<?> clazz, String name, Class<?>... params) {
        Map<String, Method> forClass = METHOD_CACHE.computeIfAbsent(clazz, c -> new HashMap<>());
        String key = name + Arrays.toString(params);
        return forClass.computeIfAbsent(key, k -> {
            try {
                Method m = clazz.getMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ex) {
                return null;
            }
        });
    }

    private boolean invokeInt(Object target, String method, int value) {
        Method m = findMethod(target.getClass(), method, int.class);
        if (m == null) return false;
        try {
            m.invoke(target, value);
            return true;
        } catch (ReflectiveOperationException ex) {
            return false;
        }
    }

    private Integer invokeGet(Object target, String method) {
        Method m = findMethod(target.getClass(), method);
        if (m == null) return null;
        try {
            Object result = m.invoke(target);
            return result instanceof Integer i ? i : null;
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }

    private void makeItemImmortal(Item item) {
        invokeBoolean(item, "setUnlimitedLifetime", true);
    }

    private boolean invokeBoolean(Object target, String method, boolean value) {
        Method m = findMethod(target.getClass(), method, boolean.class);
        if (m == null) return false;
        try {
            m.invoke(target, value);
            return true;
        } catch (ReflectiveOperationException ex) {
            return false;
        }
    }

    // =====================================================================
    //  Anti seed-crack / anti minimap / block protection
    // =====================================================================

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!s.seedCrackerProtection) return;
        String message = event.getMessage().toLowerCase(Locale.ROOT);
        if ((message.startsWith("/seed") || message.startsWith("/minecraft:seed"))
                && !event.getPlayer().hasPermission("smpcore.admin")) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Util.color("&c[SMP-Core] The seed is hidden on this server."));
        }
    }

    /**
     * Bukkit has no cancellable plugin-message event, so anti-minimap works by
     * detecting known mini-map mods registering their channels and warning.
     */
    @EventHandler
    public void onChannelRegister(PlayerRegisterChannelEvent event) {
        if (!s.antiMinimap) return;
        String channel = event.getChannel().toLowerCase(Locale.ROOT);
        if (channel.contains("journeymap") || channel.contains("xaero")
                || channel.contains("minimap") || channel.contains("mapmod")) {
            event.getPlayer().sendMessage(Util.color(
                    "&c[SMP-Core] Mini-map mods are not allowed on this server."));
            plugin.getLogger().warning("Anti-mini-map: " + event.getPlayer().getName()
                    + " registered suspicious channel '" + event.getChannel() + "'");
        }
    }

    // =====================================================================
    //  Dimension bans, mace durability, string dupers, health indicator
    // =====================================================================

    /**
     * Blocks travel into banned dimensions (nether portals, end portals,
     * pearls and commands targeting those worlds).
     */
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null || event.getTo().getWorld() == null) return;
        World.Environment env = event.getTo().getWorld().getEnvironment();
        if (env == World.Environment.NETHER && s.dimensionNetherBan) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Util.color(
                    "&c[SMP-Core] The Nether is banned on this server."));
        } else if (env == World.Environment.THE_END && s.dimensionEndBan) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Util.color(
                    "&c[SMP-Core] The End is banned on this server."));
        }
    }

    /** Mace: no durability loss while the toggle is on. */
    @EventHandler(ignoreCancelled = true)
    public void onItemDurability(PlayerItemDamageEvent event) {
        if (s.maceNoDurabilityLoss && event.getItem() != null
                && event.getItem().getType() == Material.MACE) {
            event.setCancelled(true);
        }
    }

    /** Anti string-dupe: block breaking tripwire strings. */
    @EventHandler(ignoreCancelled = true)
    public void onBreakTripwire(BlockBreakEvent event) {
        if (s.disableStringDupers && event.getBlock().getType() == Material.TRIPWIRE) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Util.color(
                    "&c[SMP-Core] Breaking tripwire strings is disabled here."));
        }
    }

    /** Built-in health bar: green boss bar with the player's own health. */
    private void tickHealthBar() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (!s.healthIndicatorBuiltIn) {
                BossBar bar = healthBars.remove(id);
                if (bar != null) player.hideBossBar(bar);
                continue;
            }
            double max = 20.0;
            var inst = player.getAttribute(Attribute.MAX_HEALTH);
            if (inst != null) max = inst.getValue();
            double hp = Math.max(0, player.getHealth());
            float pct = (float) Math.max(0, Math.min(1, hp / max));
            Component name = Util.component("&a&lHealth &7"
                    + String.format(java.util.Locale.ROOT, "%.1f", hp)
                    + "/" + String.format(java.util.Locale.ROOT, "%.0f", max));
            BossBar bar = healthBars.get(id);
            if (bar == null) {
                bar = BossBar.bossBar(name, pct, BossBar.Color.GREEN, BossBar.Overlay.NOTCHED_20);
                healthBars.put(id, bar);
            }
            bar.name(name);
            bar.progress(pct);
            player.showBossBar(bar);
        }
    }

    // =====================================================================
    //  Public helpers (used by GUI + commands)
    // =====================================================================

    public void toggleVanish(Player player) {
        UUID id = player.getUniqueId();
        if (s.vanished.remove(id)) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(player)) other.showPlayer(plugin, player);
            }
            player.sendMessage(Util.color(plugin.getConfig().getString("unvanish-message",
                    "&7You are no longer vanished.")));
        } else {
            s.vanished.add(id);
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(player)) other.hidePlayer(plugin, player);
            }
            player.sendMessage(Util.color(plugin.getConfig().getString("vanish-message",
                    "&7You are now &bvanished&7.")));
        }
    }

    public void applyLocator() {
        for (Player player : Bukkit.getOnlinePlayers()) applyLocator(player);
    }

    public void applyLocator(Player player) {
        Attribute transmit = lookupAttribute("waypoint_transmit_range");
        Attribute receive = lookupAttribute("waypoint_receive_range");
        if (transmit != null) {
            var instance = player.getAttribute(transmit);
            if (instance != null) {
                instance.setBaseValue(s.locatorBar ? instance.getDefaultValue() : 0.0);
            }
        }
        if (receive != null) {
            var instance = player.getAttribute(receive);
            if (instance != null) {
                instance.setBaseValue(s.locatorBar ? instance.getDefaultValue() : 0.0);
            }
        }
    }

    private Attribute lookupAttribute(String key) {
        try {
            return Registry.ATTRIBUTE.get(NamespacedKey.minecraft(key));
        } catch (Throwable t) {
            return null;
        }
    }

    public void applyDurability(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.getType() == Material.AIR) continue;
            // 1.20.5+ removed HIDE_DURABILITY; hide the durability tooltip line
            // via the tooltip_display data component instead.
            if (s.hideDurability) {
                item.setData(DataComponentTypes.TOOLTIP_DISPLAY,
                        TooltipDisplay.tooltipDisplay()
                                .addHiddenComponents(DataComponentTypes.DAMAGE)
                                .build());
            } else {
                item.setData(DataComponentTypes.TOOLTIP_DISPLAY,
                        TooltipDisplay.tooltipDisplay().build());
            }
        }
    }

    public void applyAntiXray(Player notifier) {
        boolean on = s.antiXrayEngine > 0;
        int engine = Math.max(1, s.antiXrayEngine);
        int written = 0;

        File configDir = new File(plugin.getDataFolder().getParentFile(), "Paper/config");
        if (writeXray(new File(configDir, "paper-world-defaults.yml"), on, engine)) written++;
        for (World world : Bukkit.getWorlds()) {
            if (writeXray(new File(world.getWorldFolder(), "paper-world.yml"), on, engine)) written++;
        }

        if (notifier != null) {
            if (written > 0) {
                notifier.sendMessage(Util.color("&a[SMP-Core] Anti-Xray set to engine " + engine
                        + ". &eRestart the server to apply (Paper config comments may be stripped)."));
            } else {
                notifier.sendMessage(Util.color("&e[SMP-Core] Anti-Xray set to engine " + engine
                        + " - add anti-xray.enabled/engine-mode to paper-world.yml manually."));
            }
        }
    }

    private boolean writeXray(File file, boolean on, int engine) {
        if (!file.exists()) return false;
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            yaml.set("anticheat.anti-xray.enabled", on);
            yaml.set("anticheat.anti-xray.engine-mode", engine);
            yaml.save(file);
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("Failed to update " + file.getName() + ": " + ex.getMessage());
            return false;
        }
    }

    public void runStart(Player starter) {
        World world = starter.getWorld();
        WorldBorder border = world.getWorldBorder();
        border.setCenter(world.getSpawnLocation());
        border.setSize(s.startBorderSize);

        s.startState = true;
        s.graceUntil = System.currentTimeMillis() + s.startGracePeriod * 1000L;

        for (String line : plugin.getConfig().getStringList("start-messages")) {
            Bukkit.broadcastMessage(Util.color(line
                    .replace("%size%", String.valueOf(s.startBorderSize))
                    .replace("%grace%", String.valueOf(s.startGracePeriod))));
        }

        if (s.startLaunchGlide) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                Vector launch = player.getLocation().getDirection().normalize().multiply(1.4);
                launch.setY(1.2);
                player.setVelocity(launch);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 30 * 20, 0));
            }
        }
        starter.sendMessage(Util.color("&a[SMP-Core] The SMP has started!"));
    }

    private int countOf(Player player, Material mat) {
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == mat) total += item.getAmount();
        }
        return total;
    }
}
