package com.smpcore.managers;

import com.smpcore.Settings;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionType;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class SettingsManager {

    private final Plugin plugin;
    private final Settings settings;
    private File file;
    private FileConfiguration data;

    public SettingsManager(Plugin plugin, Settings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public void load() {
        file = new File(plugin.getDataFolder(), "data.yml");
        if (!file.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                file.createNewFile();
            } catch (IOException ignored) {
            }
        }
        data = YamlConfiguration.loadConfiguration(file);
        Settings s = settings;

        s.pvpEnabled = data.getBoolean("toggles.pvp", true);
        s.nakedProtection = data.getBoolean("toggles.naked-protection", false);
        s.afkProtection = data.getBoolean("toggles.afk-protection", false);
        s.infiniteRestock = data.getBoolean("toggles.infinite-restock", false);
        s.onePlayerSleep = data.getBoolean("toggles.one-player-sleep", false);
        s.locatorBar = data.getBoolean("toggles.locator-bar", true);

        s.deathSpectate = data.getBoolean("toggles.death-spectate", false);
        s.deathBan = data.getBoolean("toggles.death-ban", false);

        s.dimensionNetherBan = data.getBoolean("toggles.dimension-nether-ban", false);
        s.dimensionEndBan = data.getBoolean("toggles.dimension-end-ban", false);

        s.maceOneTimeCraft = data.getBoolean("toggles.mace-one-time-craft", false);
        s.maceBanned = data.getBoolean("toggles.mace-banned", false);
        s.maceNoDurabilityLoss = data.getBoolean("toggles.mace-no-durability-loss", false);

        s.banTntMinecarts = data.getBoolean("toggles.ban-tnt-minecarts", false);
        s.banBedBombing = data.getBoolean("toggles.ban-bed-bombing", false);
        s.banCrystalPvp = data.getBoolean("toggles.ban-crystal-pvp", false);
        s.banNetherite = data.getBoolean("toggles.ban-netherite", false);
        s.banKillingVillagers = data.getBoolean("toggles.ban-killing-villagers", false);
        s.banDraining = data.getBoolean("toggles.ban-draining", false);
        s.banBreachSwapping = data.getBoolean("toggles.ban-breach-swapping", false);
        s.banAttributeSwapping = data.getBoolean("toggles.ban-attribute-swapping", false);

        s.antiXrayEngine = data.getInt("toggles.anti-xray-engine", 0);

        s.combatTagTime = data.getInt("combat.tag-time", 15);
        s.combatBanRestock = data.getBoolean("combat.ban-restock", false);
        s.combatPunishment = data.getString("combat.punishment", "kill");
        s.combatDisplay = data.getString("combat.display", "bossbar");
        s.combatBanRiptide = data.getBoolean("combat.ban-riptide", false);
        s.combatMinDamage = data.getDouble("combat.min-damage", 0.5);
        s.combatBanElytra = data.getBoolean("combat.ban-elytra", false);

        s.healthIndicatorDisabled = data.getBoolean("toggles.health-indicator-disabled", false);
        s.healthIndicatorBuiltIn = data.getBoolean("toggles.health-indicator-builtin", false);
        s.seedCrackerProtection = data.getBoolean("toggles.seed-cracker", false);
        s.hideDurability = data.getBoolean("toggles.hide-durability", false);
        s.antiMinimap = data.getBoolean("toggles.anti-minimap", false);

        s.cooldownSpear = data.getInt("cooldowns.spear", 0);
        s.cooldownMace = data.getInt("cooldowns.mace", 0);
        s.cooldownShield = data.getInt("cooldowns.shield", 0);
        s.cooldownPearl = data.getInt("cooldowns.pearl", 0);
        s.cooldownWindCharge = data.getInt("cooldowns.wind-charge", 0);
        s.cooldownRiptide = data.getInt("cooldowns.riptide", 0);
        s.cooldownGapple = data.getInt("cooldowns.gapple", 0);

        s.damageLimitSpear = data.getDouble("damage-limits.spear", -1);
        s.damageLimitMace = data.getDouble("damage-limits.mace", -1);
        s.damageLimitMinecart = data.getDouble("damage-limits.minecart", -1);
        s.damageLimitTnt = data.getDouble("damage-limits.tnt", -1);
        s.damageLimitCrystal = data.getDouble("damage-limits.crystal", -1);
        s.damageLimitArrow = data.getDouble("damage-limits.arrow", -1);
        s.damageLimitFall = data.getDouble("damage-limits.fall", -1);
        s.damageModification = data.getDouble("damage-modification", 1.0);

        // enchant limits
        s.enchantLimits.clear();
        ConfigurationSection enchantSec = data.getConfigurationSection("enchant-limits");
        if (enchantSec != null) {
            for (String key : enchantSec.getKeys(false)) {
                Enchantment ench = Enchantment.getByName(key);
                if (ench != null) s.enchantLimits.put(ench, enchantSec.getInt(key));
            }
        }

        s.ignoredItems = readItemList(data.getList("ignored-items"));

        s.bannedPotionsT1 = readPotionSet(data.getStringList("banned-potions.t1"));
        s.bannedPotionsT2 = readPotionSet(data.getStringList("banned-potions.t2"));
        s.bannedTippedT1 = readPotionSet(data.getStringList("banned-tipped.t1"));
        s.bannedTippedT2 = readPotionSet(data.getStringList("banned-tipped.t2"));

        s.bannedItems.clear();
        for (String name : data.getStringList("banned-items")) {
            Material mat = Material.matchMaterial(name);
            if (mat != null) s.bannedItems.add(mat);
        }

        // item limits
        s.itemLimits.clear();
        ConfigurationSection limitSec = data.getConfigurationSection("item-limits");
        if (limitSec != null) {
            for (String key : limitSec.getKeys(false)) {
                Material mat = Material.matchMaterial(key);
                if (mat != null) s.itemLimits.put(mat, limitSec.getInt(key));
            }
        }

        // rituals
        s.ritualRadius = data.getDouble("rituals.radius", 5.0);
        s.ritualDuration = data.getInt("rituals.duration", 60);
        s.ritualColor = data.getString("rituals.color", "ORANGE");
        s.ritualItem = data.getItemStack("rituals.item");

        // golden head
        s.goldenHeadCooldown = data.getInt("golden-head.cooldown", 0);
        s.goldenHeadAbsorption = data.getInt("golden-head.absorption", 30);
        s.goldenHeadRegen = data.getInt("golden-head.regen", 10);
        s.goldenHeadSpeedAmp = data.getInt("golden-head.speed-amplifier", 0);
        s.goldenHeadSpeedDur = data.getInt("golden-head.speed-duration", 0);

        s.stopStoreItems = readItemList(data.getList("stop-store-items"));

        s.happyGhastSpeed = data.getDouble("happy-ghast-speed", 1.0);
        s.killSound = data.getString("kill-sound", "ENTITY_PLAYER_LEVELUP");
        s.killSoundPitch = (float) data.getDouble("kill-sound-pitch", 1.0);

        s.shieldSoundFix = data.getBoolean("shield.sound-fix", false);
        s.shieldInstantBlock = data.getBoolean("shield.instant-block", false);
        s.shieldSkipDamageTick = data.getBoolean("shield.skip-damage-tick", false);

        s.infiniteLifetimeDrops = data.getBoolean("infinite-lifetime-drops", false);
        s.clumps = data.getBoolean("clumps", false);
        s.wardenHeart = data.getBoolean("warden-heart", false);

        s.firstJoinKit = data.getString("first-join-kit", null);

        s.disableStringDupers = data.getBoolean("toggles.disable-string-dupers", false);
        s.disableWalls = data.getBoolean("toggles.disable-walls", false);

        s.startBeforeSize = data.getInt("start.before-size", 100);
        s.startGracePeriod = data.getInt("start.grace-period", 30);
        s.startBorderSize = data.getInt("start.border-size", 2000);
        s.startState = data.getBoolean("start.state", false);
        s.startLaunchGlide = data.getBoolean("start.launch-glide", false);

        // kits
        s.kits.clear();
        ConfigurationSection kitSec = data.getConfigurationSection("kits");
        if (kitSec != null) {
            for (String name : kitSec.getKeys(false)) {
                s.kits.put(name, readItemList(kitSec.getList(name)).toArray(new ItemStack[0]));
            }
        }

        // one-time crafts
        s.oneTimeCraftItems = readItemList(data.getList("one-time-craft-items"));
        s.craftedOneTime = new HashSet<>(data.getStringList("crafted-one-time"));

        // custom recipes (simplified: store result key + materials)
        s.customRecipes.clear();
        ConfigurationSection recipeSec = data.getConfigurationSection("custom-recipes");
        if (recipeSec != null) {
            for (String name : recipeSec.getKeys(false)) {
                ItemStack result = recipeSec.getItemStack(name + ".result");
                List<ItemStack> mats = readItemList(recipeSec.getList(name + ".materials"));
                if (result != null) {
                    ItemStack[] arr = new ItemStack[1 + mats.size()];
                    arr[0] = result;
                    ItemStack[] matArr = mats.toArray(new ItemStack[0]);
                    System.arraycopy(matArr, 0, arr, 1, matArr.length);
                    s.customRecipes.put(name, arr);
                }
            }
        }

        // altars
        s.altars.clear();
        ConfigurationSection altarSec = data.getConfigurationSection("altars");
        if (altarSec != null) {
            for (String name : altarSec.getKeys(false)) {
                Settings.Altar altar = new Settings.Altar();
                altar.name = name;
                altar.reward = altarSec.getItemStack(name + ".reward");
                altar.recipe = readItemList(altarSec.getList(name + ".recipe"));
                altar.hologramHeight = altarSec.getDouble(name + ".hologram-height", 2.5);
                altar.itemHeight = altarSec.getDouble(name + ".item-height", 1.0);
                altar.ritual = altarSec.getBoolean(name + ".ritual", false);
                altar.enabled = altarSec.getBoolean(name + ".enabled", true);
                altar.consume = altarSec.getBoolean(name + ".consume", true);
                altar.location = altarSec.getLocation(name + ".location");
                s.altars.put(name.toLowerCase(), altar);
            }
        }

        // spawns
        s.customSpawn = data.getLocation("spawns.custom");
        s.respawnSpawn = data.getLocation("spawns.respawn");
    }

    public void save() {
        if (data == null) return;
        Settings s = settings;

        data.set("toggles.pvp", s.pvpEnabled);
        data.set("toggles.naked-protection", s.nakedProtection);
        data.set("toggles.afk-protection", s.afkProtection);
        data.set("toggles.infinite-restock", s.infiniteRestock);
        data.set("toggles.one-player-sleep", s.onePlayerSleep);
        data.set("toggles.locator-bar", s.locatorBar);
        data.set("toggles.death-spectate", s.deathSpectate);
        data.set("toggles.death-ban", s.deathBan);
        data.set("toggles.dimension-nether-ban", s.dimensionNetherBan);
        data.set("toggles.dimension-end-ban", s.dimensionEndBan);
        data.set("toggles.mace-one-time-craft", s.maceOneTimeCraft);
        data.set("toggles.mace-banned", s.maceBanned);
        data.set("toggles.mace-no-durability-loss", s.maceNoDurabilityLoss);
        data.set("toggles.ban-tnt-minecarts", s.banTntMinecarts);
        data.set("toggles.ban-bed-bombing", s.banBedBombing);
        data.set("toggles.ban-crystal-pvp", s.banCrystalPvp);
        data.set("toggles.ban-netherite", s.banNetherite);
        data.set("toggles.ban-killing-villagers", s.banKillingVillagers);
        data.set("toggles.ban-draining", s.banDraining);
        data.set("toggles.ban-breach-swapping", s.banBreachSwapping);
        data.set("toggles.ban-attribute-swapping", s.banAttributeSwapping);
        data.set("toggles.anti-xray-engine", s.antiXrayEngine);
        data.set("toggles.health-indicator-disabled", s.healthIndicatorDisabled);
        data.set("toggles.health-indicator-builtin", s.healthIndicatorBuiltIn);
        data.set("toggles.seed-cracker", s.seedCrackerProtection);
        data.set("toggles.hide-durability", s.hideDurability);
        data.set("toggles.anti-minimap", s.antiMinimap);
        data.set("toggles.disable-string-dupers", s.disableStringDupers);
        data.set("toggles.disable-walls", s.disableWalls);

        data.set("combat.tag-time", s.combatTagTime);
        data.set("combat.ban-restock", s.combatBanRestock);
        data.set("combat.punishment", s.combatPunishment);
        data.set("combat.display", s.combatDisplay);
        data.set("combat.ban-riptide", s.combatBanRiptide);
        data.set("combat.min-damage", s.combatMinDamage);
        data.set("combat.ban-elytra", s.combatBanElytra);

        data.set("cooldowns.spear", s.cooldownSpear);
        data.set("cooldowns.mace", s.cooldownMace);
        data.set("cooldowns.shield", s.cooldownShield);
        data.set("cooldowns.pearl", s.cooldownPearl);
        data.set("cooldowns.wind-charge", s.cooldownWindCharge);
        data.set("cooldowns.riptide", s.cooldownRiptide);
        data.set("cooldowns.gapple", s.cooldownGapple);

        data.set("damage-limits.spear", s.damageLimitSpear);
        data.set("damage-limits.mace", s.damageLimitMace);
        data.set("damage-limits.minecart", s.damageLimitMinecart);
        data.set("damage-limits.tnt", s.damageLimitTnt);
        data.set("damage-limits.crystal", s.damageLimitCrystal);
        data.set("damage-limits.arrow", s.damageLimitArrow);
        data.set("damage-limits.fall", s.damageLimitFall);
        data.set("damage-modification", s.damageModification);

        Map<String, Object> enchantMap = new HashMap<>();
        for (Map.Entry<Enchantment, Integer> e : s.enchantLimits.entrySet()) {
            enchantMap.put(e.getKey().toString(), e.getValue());
        }
        data.set("enchant-limits", enchantMap);

        data.set("ignored-items", s.ignoredItems);
        data.set("banned-potions.t1", names(s.bannedPotionsT1));
        data.set("banned-potions.t2", names(s.bannedPotionsT2));
        data.set("banned-tipped.t1", names(s.bannedTippedT1));
        data.set("banned-tipped.t2", names(s.bannedTippedT2));

        List<String> bannedItemNames = new ArrayList<>();
        for (Material m : s.bannedItems) bannedItemNames.add(m.name());
        data.set("banned-items", bannedItemNames);

        Map<String, Object> limitMap = new HashMap<>();
        for (Map.Entry<Material, Integer> e : s.itemLimits.entrySet()) limitMap.put(e.getKey().name(), e.getValue());
        data.set("item-limits", limitMap);

        data.set("rituals.radius", s.ritualRadius);
        data.set("rituals.duration", s.ritualDuration);
        data.set("rituals.color", s.ritualColor);
        data.set("rituals.item", s.ritualItem);

        data.set("golden-head.cooldown", s.goldenHeadCooldown);
        data.set("golden-head.absorption", s.goldenHeadAbsorption);
        data.set("golden-head.regen", s.goldenHeadRegen);
        data.set("golden-head.speed-amplifier", s.goldenHeadSpeedAmp);
        data.set("golden-head.speed-duration", s.goldenHeadSpeedDur);

        data.set("stop-store-items", s.stopStoreItems);
        data.set("happy-ghast-speed", s.happyGhastSpeed);
        data.set("kill-sound", s.killSound);
        data.set("kill-sound-pitch", s.killSoundPitch);
        data.set("shield.sound-fix", s.shieldSoundFix);
        data.set("shield.instant-block", s.shieldInstantBlock);
        data.set("shield.skip-damage-tick", s.shieldSkipDamageTick);
        data.set("infinite-lifetime-drops", s.infiniteLifetimeDrops);
        data.set("clumps", s.clumps);
        data.set("warden-heart", s.wardenHeart);
        data.set("first-join-kit", s.firstJoinKit);

        data.set("start.before-size", s.startBeforeSize);
        data.set("start.grace-period", s.startGracePeriod);
        data.set("start.border-size", s.startBorderSize);
        data.set("start.state", s.startState);
        data.set("start.launch-glide", s.startLaunchGlide);

        Map<String, Object> kitMap = new HashMap<>();
        for (Map.Entry<String, ItemStack[]> e : s.kits.entrySet()) kitMap.put(e.getKey(), Arrays.asList(e.getValue()));
        data.set("kits", kitMap);

        data.set("one-time-craft-items", s.oneTimeCraftItems);
        data.set("crafted-one-time", new ArrayList<>(s.craftedOneTime));

        Map<String, Object> recipeMap = new HashMap<>();
        for (Map.Entry<String, ItemStack[]> e : s.customRecipes.entrySet()) {
            Map<String, Object> inner = new HashMap<>();
            inner.put("result", e.getValue()[0]);
            inner.put("materials", Arrays.asList(Arrays.copyOfRange(e.getValue(), 1, e.getValue().length)));
            recipeMap.put(e.getKey(), inner);
        }
        data.set("custom-recipes", recipeMap);

        Map<String, Object> altarMap = new HashMap<>();
        for (Map.Entry<String, Settings.Altar> e : s.altars.entrySet()) {
            Settings.Altar a = e.getValue();
            Map<String, Object> inner = new HashMap<>();
            inner.put("reward", a.reward);
            inner.put("recipe", a.recipe);
            inner.put("hologram-height", a.hologramHeight);
            inner.put("item-height", a.itemHeight);
            inner.put("ritual", a.ritual);
            inner.put("enabled", a.enabled);
            inner.put("consume", a.consume);
            inner.put("location", a.location);
            altarMap.put(e.getKey(), inner);
        }
        data.set("altars", altarMap);

        data.set("spawns.custom", s.customSpawn);
        data.set("spawns.respawn", s.respawnSpawn);

        try {
            data.save(file);
        } catch (IOException e) {
            Bukkit.getLogger().warning("[SMP-Core] Failed to save data.yml: " + e.getMessage());
        }
    }

    private List<String> names(Set<PotionType> set) {
        List<String> out = new ArrayList<>();
        for (PotionType p : set) out.add(p.name());
        return out;
    }

    private Set<PotionType> readPotionSet(List<String> list) {
        Set<PotionType> set = new HashSet<>();
        for (String name : list) {
            try {
                set.add(PotionType.valueOf(name.toUpperCase()));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return set;
    }

    private List<ItemStack> readItemList(List<?> list) {
        List<ItemStack> out = new ArrayList<>();
        if (list == null) return out;
        for (Object o : list) {
            if (o instanceof ItemStack is) out.add(is);
        }
        return out;
    }
}
