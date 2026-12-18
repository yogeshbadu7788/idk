package com.smpcore;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionType;

import java.util.*;

/**
 * All SMP Core settings. Persisted to data.yml by SettingsManager.
 */
public class Settings {

    // ---- Page 1: basic toggles ----
    public boolean pvpEnabled = true;
    public boolean nakedProtection = false;
    public boolean afkProtection = false;
    public boolean infiniteRestock = false;
    public boolean onePlayerSleep = false;
    public boolean locatorBar = true;

    // Death ban: left click = spectate, right click = ban
    public boolean deathSpectate = false;
    public boolean deathBan = false;

    // Dimension ban: left click = nether, right click = end
    public boolean dimensionNetherBan = false;
    public boolean dimensionEndBan = false;

    // Mace
    public boolean maceOneTimeCraft = false;
    public boolean maceBanned = false;
    public boolean maceNoDurabilityLoss = false;

    public boolean banTntMinecarts = false;
    public boolean banBedBombing = false;
    public boolean banCrystalPvp = false;
    public boolean banNetherite = false;
    public boolean banKillingVillagers = false;

    /** Enchantment -> max level. -1 = fully banned, absent = unlimited. */
    public Map<Enchantment, Integer> enchantLimits = new HashMap<>();
    /** Items that bypass enchant limits. */
    public List<ItemStack> ignoredItems = new ArrayList<>();

    public Set<PotionType> bannedPotionsT1 = new HashSet<>();
    public Set<PotionType> bannedPotionsT2 = new HashSet<>();
    public Set<PotionType> bannedTippedT1 = new HashSet<>();
    public Set<PotionType> bannedTippedT2 = new HashSet<>();

    public Set<Material> bannedItems = new HashSet<>();
    public boolean banDraining = false;
    public boolean banBreachSwapping = false;
    public boolean banAttributeSwapping = false;

    /** 0 = off, 1/2/3 = Paper anti-xray engine mode */
    public int antiXrayEngine = 0;

    // Combat rules
    public int combatTagTime = 15;
    public boolean combatBanRestock = false;
    public String combatPunishment = "kill"; // kill | announce | none
    public String combatDisplay = "bossbar"; // bossbar | actionbar | cooldown | message
    public boolean combatBanRiptide = false;
    public double combatMinDamage = 0.5;
    public boolean combatBanElytra = false;

    public boolean healthIndicatorDisabled = false; // hide client-side health
    public boolean healthIndicatorBuiltIn = false;  // show server-side health
    public boolean seedCrackerProtection = false;
    public boolean hideDurability = false;
    public boolean antiMinimap = false;

    // ---- Page 2: cooldowns (seconds, 0 = off) ----
    public int cooldownSpear = 0;
    public int cooldownMace = 0;
    public int cooldownShield = 0;
    public int cooldownPearl = 0;
    public int cooldownWindCharge = 0;
    public int cooldownRiptide = 0;
    public int cooldownGapple = 0;

    // ---- Page 2: damage limiters (-1 = unlimited) ----
    public double damageLimitSpear = -1;
    public double damageLimitMace = -1;
    public double damageLimitMinecart = -1;
    public double damageLimitTnt = -1;
    public double damageLimitCrystal = -1;
    public double damageLimitArrow = -1;
    public double damageLimitFall = -1;

    public Map<Material, Integer> itemLimits = new HashMap<>();
    public double damageModification = 1.0;

    // ---- Page 3: rituals ----
    public double ritualRadius = 5.0;
    public int ritualDuration = 60; // seconds
    public String ritualColor = "ORANGE";
    public ItemStack ritualItem = null;

    // Golden head
    public int goldenHeadCooldown = 0;
    public int goldenHeadAbsorption = 30; // seconds
    public int goldenHeadRegen = 10;      // seconds
    public int goldenHeadSpeedAmp = 0;
    public int goldenHeadSpeedDur = 0;    // seconds

    public Set<UUID> vanished = new HashSet<>();
    public List<ItemStack> stopStoreItems = new ArrayList<>();

    // Altars
    public Map<String, Altar> altars = new HashMap<>();

    public double happyGhastSpeed = 1.0;
    public String killSound = "ENTITY_PLAYER_LEVELUP";
    public float killSoundPitch = 1.0f;

    public boolean shieldSoundFix = false;
    public boolean shieldInstantBlock = false;
    public boolean shieldSkipDamageTick = false;

    public boolean infiniteLifetimeDrops = false;
    public boolean clumps = false;

    public Map<String, ItemStack[]> customRecipes = new HashMap<>();
    public List<ItemStack> oneTimeCraftItems = new ArrayList<>();
    public Set<String> craftedOneTime = new HashSet<>();

    public String firstJoinKit = null;
    public Map<String, ItemStack[]> kits = new HashMap<>();

    public boolean wardenHeart = false;

    // Start settings
    public int startBeforeSize = 100;
    public int startGracePeriod = 30;
    public int startBorderSize = 2000;
    public boolean startState = false;
    public boolean startLaunchGlide = false;
    public boolean disableStringDupers = false;
    public boolean disableWalls = false;

    public Location customSpawn = null;
    public Location respawnSpawn = null;

    /** Transient: epoch millis until when the /start grace period lasts. */
    public long graceUntil = 0;

    public static class Altar {
        public String name;
        public ItemStack reward;
        public List<ItemStack> recipe = new ArrayList<>();
        public double hologramHeight = 2.5;
        public double itemHeight = 1.0;
        public boolean ritual = false;
        public boolean enabled = true;
        public boolean consume = true;
        public Location location = null;
        public UUID displayId = null;
        public UUID hologramId = null;
    }

    public static class Ritual {
        public Location location;
        public ItemStack item;
        public long endTime;
        public String color;
        public UUID hologramId;
        public UUID bossbarId;
        /** Transient per-player adventure boss bars. */
        public transient Map<UUID, net.kyori.adventure.bossbar.BossBar> bars = new HashMap<>();
        public transient Set<UUID> shown = new HashSet<>();
    }
}
