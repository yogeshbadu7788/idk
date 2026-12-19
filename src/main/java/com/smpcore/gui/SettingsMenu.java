package com.smpcore.gui;

import com.smpcore.Settings;
import com.smpcore.SMPCorePlugin;
import com.smpcore.util.Util;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;

import java.util.*;

/**
 * Builds every SMP Core menu. Actions are encoded on items via PDC key "sc:action".
 */
public class SettingsMenu {

    public static final String ACTION_KEY = "sc:action";
    public static final String MENU_KEY = "sc:menu";

    /** Titles of every inventory this plugin owns (used to cancel foreign clicks). */
    public static final Set<String> OUR_TITLES = new HashSet<>(List.of(
            "SMP Core - Page 1", "SMP Core - Page 2", "SMP Core - Page 3", "SMP Core - Page 4",
            "Enchant Ban / Limits", "Ignored Items", "Potion Ban", "Tipped Arrow Ban",
            "Banned Items", "Combat Rules", "Health Indicator", "Anti-XRay (Paper)",
            "Cooldowns", "Damage Limiters", "Damage Modification", "Item Limits",
            "Rituals", "Glowing Items", "Kill Sound", "Golden Head", "Stop Storing",
            "Altars", "Happy Ghast Speed", "Shield Tweaks", "Custom Recipes",
            "One-Time Crafts", "First Join Kit", "Start Settings", "Mace Settings",
            "Recipe Editor", "Altar Editor"));

    /** Pending results for recipe editors: uuid -> result item. */
    private final Map<UUID, ItemStack> pendingResults = new HashMap<>();

    /** Inventories currently open per player (identity check = "is this our menu"). */
    public final Map<UUID, Inventory> openMenus = new HashMap<>();
    /** Last main-menu page opened (for the Back button). */
    private final Map<UUID, Integer> lastPages = new HashMap<>();
    /** Editors sessions: uuid -> submenu to return to. */
    public final Map<UUID, String> editorReturn = new HashMap<>();
    /** Slots that were prefilled (their items are templates, never returned). */
    public final Map<UUID, Set<Integer>> editorPrefills = new HashMap<>();
    /** What kind of menu is open: "main", a submenu name, "editor". */
    public final Map<UUID, String> openKinds = new HashMap<>();

    private final SMPCorePlugin plugin;
    private final Settings s;
    private final NamespacedKey actionKey;
    private final NamespacedKey menuKey;

    /** Editor sessions: player uuid -> editor type */
    private final Map<UUID, String> editors = new HashMap<>();
    /** Editor type -> slot -> stored items (for recipe/kit editors) */
    private final Map<UUID, Map<Integer, ItemStack>> editorDrafts = new HashMap<>();

    public SettingsMenu(SMPCorePlugin plugin) {
        this.plugin = plugin;
        this.s = plugin.getSettings();
        this.actionKey = new NamespacedKey(plugin, "action");
        this.menuKey = new NamespacedKey(plugin, "menu");
    }

    /** Give back any item sitting in the glowing menu's slot 13 before leaving it. */
    private void returnGlowingItem(Player p) {
        if (!"glowing".equals(openKinds.get(p.getUniqueId()))) return;
        Inventory old = openMenus.get(p.getUniqueId());
        if (old == null || old.getSize() <= 13) return;
        ItemStack it = old.getItem(13);
        if (it != null && it.getType() != Material.AIR
                && it.getType() != Material.GRAY_STAINED_GLASS_PANE) {
            HashMap<Integer, ItemStack> leftover = p.getInventory().addItem(it);
            leftover.values().forEach(l -> p.getWorld().dropItemNaturally(p.getLocation(), l));
        }
    }

    public void openMain(Player p, int page) {
        returnGlowingItem(p);
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("SMP Core - Page " + page));
        if (page == 1) fillPage1(inv);
        else if (page == 2) fillPage2(inv);
        else if (page == 3) fillPage3(inv);
        else fillPage4(inv);

        // navigation
        if (page > 1) inv.setItem(45, tagged(Util.item(Material.ARROW, "&ePrevious page"), "nav:" + (page - 1)));
        if (page < 4) inv.setItem(49, tagged(Util.item(Material.ARROW, "&eNext page"), "nav:" + (page + 1)));
        inv.setItem(53, tagged(Util.item(Material.BARRIER, "&cClose"), "close"));
        lastPages.put(p.getUniqueId(), page);
        openMenus.put(p.getUniqueId(), inv);
        openKinds.put(p.getUniqueId(), "main");
        p.openInventory(inv);
    }

    private void fillPage1(Inventory inv) {
        inv.setItem(0, toggleItem(Material.IRON_SWORD, "PvP", s.pvpEnabled, "toggle:pvp",
                "&7Enable or disable PvP", "&7between all players."));
        inv.setItem(1, toggleItem(Material.LEATHER_HELMET, "Naked Protection", s.nakedProtection, "toggle:naked",
                "&7Players with no armor are", "&7protected until they attack."));
        inv.setItem(2, toggleItem(Material.CLOCK, "AFK Protection", s.afkProtection, "toggle:afk",
                "&7AFK players cannot be harmed."));
        inv.setItem(3, toggleItem(Material.EMERALD, "Infinite Restock", s.infiniteRestock, "toggle:restock",
                "&7Villagers never run out of stock."));
        inv.setItem(4, toggleItem(Material.WHITE_BED, "One Player Sleep", s.onePlayerSleep, "toggle:sleep",
                "&7One player sleeping skips", "&7the night for everyone."));
        inv.setItem(5, toggleItem(Material.SPYGLASS, "Locator Bar", s.locatorBar, "toggle:locator",
                "&7Client locator bar pointing", "&7at other players."));

        inv.setItem(9, dualItem(Material.TOTEM_OF_UNDYING, "Death Ban",
                "&7Left: Spectate &8- " + (s.deathSpectate ? "&aON" : "&cOFF"),
                "&7Right: Ban &8- " + (s.deathBan ? "&aON" : "&cOFF"),
                "death:spectate", "death:ban"));
        inv.setItem(10, dualItem(Material.NETHER_BRICK, "Dimension Ban",
                "&7Left: Nether &8- " + (s.dimensionNetherBan ? "&aBANNED" : "&aOK"),
                "&7Right: End &8- " + (s.dimensionEndBan ? "&cBANNED" : "&aOK"),
                "dim:nether", "dim:end"));
        inv.setItem(11, toggleItem(Material.MACE, "Mace Settings", false, "open:mace",
                "&7One-time craft, ban, durability."));
        inv.setItem(12, toggleItem(Material.TNT_MINECART, "Ban TNT Minecarts", s.banTntMinecarts, "toggle:tntminecart",
                "&7Players cannot use TNT minecarts."));
        inv.setItem(13, toggleItem(Material.RED_BED, "Ban Bed Bombing", s.banBedBombing, "toggle:bedbomb",
                "&7Beds cannot be detonated", "&7in the Nether or End."));
        inv.setItem(14, toggleItem(Material.END_CRYSTAL, "Ban Crystal PvP", s.banCrystalPvp, "toggle:crystal",
                "&7End crystals cannot be placed/used."));
        inv.setItem(15, toggleItem(Material.NETHERITE_INGOT, "Ban Netherite", s.banNetherite, "toggle:netherite",
                "&7Netherite items are banned."));

        inv.setItem(18, toggleItem(Material.VILLAGER_SPAWN_EGG, "Ban Killing Villagers", s.banKillingVillagers, "toggle:villagers",
                "&7Cannot kill villagers with a profession."));
        inv.setItem(19, toggleItem(Material.ENCHANTED_BOOK, "Enchant Ban / Limits", false, "open:enchant",
                "&7Left click to raise limit,", "&7right click to lower it."));
        inv.setItem(20, toggleItem(Material.BOOK, "Ignored Items", false, "open:ignored",
                "&7Items that bypass enchant limits."));
        inv.setItem(21, toggleItem(Material.POTION, "Potion Ban", false, "open:potion",
                "&7Left: disable tier 1, Right: tier 2."));
        inv.setItem(22, toggleItem(Material.SPLASH_POTION, "Tipped Arrow Ban", false, "open:tipped",
                "&7Ban tipped arrows by type."));
        inv.setItem(23, toggleItem(Material.BARRIER, "Banned Items", false, "open:banneditems",
                "&7Hold an item and run &e/banitem", "&7to add it to this list."));
        inv.setItem(24, toggleItem(Material.WATER_BUCKET, "Ban Draining", s.banDraining, "toggle:drain",
                "&7Only the player who made water", "&7can drain it."));

        inv.setItem(27, toggleItem(Material.BOW, "Ban Breach Swapping", s.banBreachSwapping, "toggle:breach",
                "&7Stops mace attribute swapping exploit."));
        inv.setItem(28, toggleItem(Material.IRON_AXE, "Ban Attribute Swapping", s.banAttributeSwapping, "toggle:attrswap",
                "&7Stops axe/sword attribute swap."));
        inv.setItem(29, toggleItem(Material.DEEPSLATE, "Anti-XRay", false, "open:xray",
                "&7Engine: " + (s.antiXrayEngine == 0 ? "&cOFF" : "&aEngine " + s.antiXrayEngine)));
        inv.setItem(30, toggleItem(Material.SHIELD, "Combat Rules", false, "open:combat",
                "&7Combat tag, punishments & display."));
        inv.setItem(31, toggleItem(Material.GOLDEN_APPLE, "Health Indicator", false, "open:health",
                "&7Hide client health / builtin bar."));
        inv.setItem(32, toggleItem(Material.CRAFTING_TABLE, "Seed Cracker Protection", s.seedCrackerProtection, "toggle:seed",
                "&7Blocks world seed leaking."));
        inv.setItem(33, toggleItem(Material.IRON_PICKAXE, "Hide Durability", s.hideDurability, "toggle:durability",
                "&7Hides item durability bars."));
        inv.setItem(34, toggleItem(Material.MAP, "Anti Mini-Map", s.antiMinimap, "toggle:minimap",
                "&7Blocks client minimap mods."));
    }

    private void fillPage2(Inventory inv) {
        inv.setItem(0, cycleItem(Material.CLOCK, "Cooldowns", "open:cooldowns",
                "&7Spear, mace, shield, pearls,", "&7wind charge, riptide, gapples."));
        inv.setItem(1, cycleItem(Material.DIAMOND_SWORD, "Damage Limiters", "open:damagelimits",
                "&7Limit spear, mace, minecart, TNT,", "&7crystal, arrow and fall damage."));
        inv.setItem(2, cycleItem(Material.REDSTONE, "Item Limit", "open:itemlimits",
                "&7Limit how many of an item", "&7a player can hold. &e/itemlimit <n>"));
        inv.setItem(3, cycleItem(Material.IRON_SWORD, "Damage Modification", "open:damage",
                "&7Global damage multiplier: &e" + String.format("%.1f", s.damageModification) + "x"));

        // cooldown display row
        String[][] cds = {
                {"Spear", String.valueOf(s.cooldownSpear)},
                {"Mace", String.valueOf(s.cooldownMace)},
                {"Shield", String.valueOf(s.cooldownShield)},
                {"Ender Pearl", String.valueOf(s.cooldownPearl)},
                {"Wind Charge", String.valueOf(s.cooldownWindCharge)},
                {"Riptide", String.valueOf(s.cooldownRiptide)},
                {"Ench. Golden Apple", String.valueOf(s.cooldownGapple)}
        };
        Material[] mats = {Material.SPYGLASS, Material.MACE, Material.SHIELD, Material.ENDER_PEARL,
                Material.WIND_CHARGE, Material.TRIDENT, Material.ENCHANTED_GOLDEN_APPLE};
        for (int i = 0; i < cds.length; i++) {
            inv.setItem(9 + i, tagged(Util.item(mats[i], "&e" + cds[i][0] + " Cooldown",
                    "&7" + cds[i][1] + "s",
                    "&7Left click: &a+1s", "&7Right click: &c-1s",
                    "&7Shift-click: &ereset"), "cd:" + cds[i][0].toLowerCase().replace(" ", "").replace(".", "")));
        }

        Object[][] dmg = {
                {"Spear", s.damageLimitSpear}, {"Mace", s.damageLimitMace},
                {"Minecart", s.damageLimitMinecart}, {"TNT", s.damageLimitTnt},
                {"Crystal", s.damageLimitCrystal}, {"Arrow", s.damageLimitArrow},
                {"Fall", s.damageLimitFall}
        };
        Material[] dmats = {Material.SPYGLASS, Material.MACE, Material.MINECART, Material.TNT,
                Material.END_CRYSTAL, Material.ARROW, Material.FEATHER};
        for (int i = 0; i < dmg.length; i++) {
            double v = (Double) dmg[i][1];
            String vs = v < 0 ? "Unlimited" : String.format("%.1f", v);
            inv.setItem(18 + i, tagged(Util.item(dmats[i], "&c" + dmg[i][0] + " Limit",
                    "&7Max damage: &e" + vs,
                    "&7Left click: &a+1", "&7Right click: &c-1",
                    "&7(-1 = unlimited)"), "dmg:" + ((String) dmg[i][0]).toLowerCase()));
        }

        inv.setItem(36, tagged(Util.item(Material.BARREL, "&6Item Limits",
                "&7Click to view all limited items."), "open:itemlimits"));
        inv.setItem(37, tagged(Util.item(Material.SPYGLASS, "&6Damage Modification",
                "&7Current: &e" + String.format("%.2f", s.damageModification) + "x",
                "&7Left: +0.1  Right: -0.1  Shift: reset"), "dmod"));
        inv.setItem(40, tagged(Util.item(Material.CLOCK, "&eCombat Rules",
                "&7Tag time: &f" + s.combatTagTime + "s",
                "&7Punishment: &f" + s.combatPunishment,
                "&7Display: &f" + s.combatDisplay), "open:combat"));
    }

    private void fillPage3(Inventory inv) {
        inv.setItem(0, toggleItem(Material.BLAZE_POWDER, "Rituals", false, "open:rituals",
                "&7Radius, duration, color, item.",
                "&7Crafting the item starts a ritual."));
        inv.setItem(1, toggleItem(Material.GLOWSTONE_DUST, "Glowing Items", false, "open:glowing",
                "&7Make items glow in inventory."));
        inv.setItem(2, toggleItem(Material.BONE, "Immortal Dead Drops", s.infiniteLifetimeDrops, "toggle:immortal",
                "&7Death drops never despawn."));
        inv.setItem(3, toggleItem(Material.NOTE_BLOCK, "Kill Sound", false, "open:killsound",
                "&7Sound: &f" + s.killSound, "&7Pitch: &f" + s.killSoundPitch));
        inv.setItem(4, toggleItem(Material.PLAYER_HEAD, "Golden Head", false, "open:goldenhead",
                "&7Absorption, regen, speed, cooldown."));
        inv.setItem(5, toggleItem(Material.ENDER_PEARL, "Vanish", false, "vanish",
                "&7Toggle admin vanish."));

        inv.setItem(9, toggleItem(Material.CHEST, "Stop Storing", false, "open:stopstore",
                "&7Items that cannot be placed", "&7into any chest/GUI."));
        inv.setItem(10, toggleItem(Material.END_PORTAL_FRAME, "Altars", false, "open:altars",
                "&7/altar create <name>, /altar spawn <name>"));
        inv.setItem(11, toggleItem(Material.PIGLIN_SPAWN_EGG, "Happy Ghast Speed", false, "open:ghast",
                "&7Current: &e" + s.happyGhastSpeed));
        inv.setItem(12, toggleItem(Material.SHIELD, "Shield Tweaks", false, "open:shield",
                "&7Sound fix, instant block, damage tick."));
        inv.setItem(13, toggleItem(Material.EXPERIENCE_BOTTLE, "Clumps", s.clumps, "toggle:clumps",
                "&7XP orbs clump and auto-pickup."));
        inv.setItem(14, toggleItem(Material.WRITABLE_BOOK, "Custom Recipes", false, "open:recipes",
                "&7Create your own crafting recipes."));

        inv.setItem(18, toggleItem(Material.NETHERITE_SWORD, "One-Time Crafts", false, "open:onetime",
                "&7Items that can only be crafted once."));
        inv.setItem(19, toggleItem(Material.CHEST, "First Join Kit", false, "open:kit",
                "&7Current: &f" + (s.firstJoinKit == null ? "none" : s.firstJoinKit),
                "&7/sckit save <name>  /sckit join <name>"));
        inv.setItem(20, toggleItem(Material.WARDEN_SPAWN_EGG, "Warden Heart", s.wardenHeart, "toggle:warden",
                "&7Killing a warden drops a heart."));
        inv.setItem(21, toggleItem(Material.COMPASS, "Start Settings", false, "open:start",
                "&7Border, grace period, /start."));
        inv.setItem(22, toggleItem(Material.STRING, "Disable String Dupers", s.disableStringDupers, "toggle:string",
                "&7Blocks string duplication glitches."));
        inv.setItem(23, toggleItem(Material.TRIAL_KEY, "Disable Walls", s.disableWalls, "toggle:walls",
                "&7Disables trial key / walls items."));

        inv.setItem(27, toggleItem(Material.ENDER_CHEST, "Health Indicator", false, "open:health",
                "&7Client / builtin health bars."));
        inv.setItem(28, toggleItem(Material.MAP, "Anti-XRay", false, "open:xray",
                "&7Engine: " + (s.antiXrayEngine == 0 ? "OFF" : "Engine " + s.antiXrayEngine)));
        inv.setItem(29, toggleItem(Material.CLOCK, "Combat Rules", false, "open:combat",
                "&7Combat tag and punishment settings."));
    }

    private void fillPage4(Inventory inv) {
        inv.setItem(13, tagged(Util.item(Material.BOOK, "&bSMP Core v" + plugin.getDescription().getVersion(),
                "&7All-in-one SMP management.",
                "&7All settings are saved in-game.",
                "&7No config editing required."), "info"));
        inv.setItem(20, tagged(Util.item(Material.WRITABLE_BOOK, "&eCommands",
                "&7/settings - open this menu",
                "&7/banitem - ban held item",
                "&7/itemlimit <n> - limit held item",
                "&7/ritual - start ritual",
                "&7/altar <create|spawn|list>",
                "&7/sckit <save|join|list>",
                "&7/invsee <player>",
                "&7/enderchest <player>",
                "&7/sbroadcast <msg>",
                "&7/setcustomspawn, /setrespawnspawn",
                "&7/start, /vanish"), "info"));
        inv.setItem(26, tagged(Util.item(Material.EMERALD, "&aSave & Close",
                "&7Persists all settings."), "save"));
    }

    // ---------- submenu builders ----------

    public void openSub(Player p, String sub) {
        if (!"glowing".equals(sub)) returnGlowingItem(p);
        Inventory inv = null;
        switch (sub) {
            case "enchant" -> inv = buildEnchantMenu();
            case "ignored" -> inv = buildListMenu("Ignored Items", s.ignoredItems, "ignored");
            case "potion" -> inv = buildPotionMenu(false);
            case "tipped" -> inv = buildPotionMenu(true);
            case "banneditems" -> inv = buildBannedItemsMenu();
            case "combat" -> inv = buildCombatMenu();
            case "health" -> inv = buildHealthMenu();
            case "xray" -> inv = buildXrayMenu();
            case "cooldowns" -> inv = buildCooldownMenu();
            case "damagelimits" -> inv = buildDamageLimitMenu();
            case "damage" -> inv = buildDamageModMenu();
            case "itemlimits" -> inv = buildItemLimitMenu();
            case "rituals" -> inv = buildRitualMenu();
            case "glowing" -> inv = buildGlowingMenu();
            case "killsound" -> inv = buildKillSoundMenu();
            case "goldenhead" -> inv = buildGoldenHeadMenu();
            case "stopstore" -> inv = buildListMenu("Stop Storing", s.stopStoreItems, "stopstore");
            case "altars" -> inv = buildAltarMenu();
            case "ghast" -> inv = buildGhastMenu();
            case "shield" -> inv = buildShieldMenu();
            case "recipes" -> inv = buildRecipeMenu();
            case "onetime" -> inv = buildListMenu("One-Time Crafts", s.oneTimeCraftItems, "onetime");
            case "kit" -> inv = buildKitMenu();
            case "start" -> inv = buildStartMenu();
            case "mace" -> inv = buildMaceMenu();
            default -> {
                openMain(p, 1);
                return;
            }
        }
        if (inv != null) {
            openMenus.put(p.getUniqueId(), inv);
            openKinds.put(p.getUniqueId(), sub);
            p.openInventory(inv);
        }
    }

    public int getLastPage(Player p) {
        return lastPages.getOrDefault(p.getUniqueId(), 1);
    }

    public boolean isOpen(Player p, Inventory inv) {
        return openMenus.get(p.getUniqueId()) == inv;
    }

    public void forget(Player p) {
        openMenus.remove(p.getUniqueId());
        openKinds.remove(p.getUniqueId());
        lastPages.remove(p.getUniqueId());
        editorReturn.remove(p.getUniqueId());
        editorPrefills.remove(p.getUniqueId());
    }

    /** Opens the materials editor used by custom recipes and altars. */
    public void openEditor(Player p, String type, String returnTo, List<ItemStack> prefill) {
        String title = type.startsWith("recipe:") ? "Recipe Editor" : "Altar Editor";
        Inventory inv = Bukkit.createInventory(null, 54, Component.text(title));
        for (int i = 45; i <= 48; i++) inv.setItem(i, Util.item(Material.GRAY_STAINED_GLASS_PANE, "&8"));
        inv.setItem(49, tagged(Util.item(Material.BARRIER, "&cCancel"), "editor:cancel"));
        for (int i = 50; i <= 52; i++) inv.setItem(i, Util.item(Material.GRAY_STAINED_GLASS_PANE, "&8"));
        inv.setItem(53, tagged(Util.item(Material.EMERALD_BLOCK, "&aSave"), "editor:save"));
        Set<Integer> pref = new HashSet<>();
        if (prefill != null) {
            int slot = 0;
            for (ItemStack it : prefill) {
                if (slot >= 45 || it == null) break;
                inv.setItem(slot, it.clone());
                pref.add(slot);
                slot++;
            }
        }
        setEditor(p, type);
        editorReturn.put(p.getUniqueId(), returnTo);
        editorPrefills.put(p.getUniqueId(), pref);
        openMenus.put(p.getUniqueId(), inv);
        openKinds.put(p.getUniqueId(), "editor");
        p.openInventory(inv);
    }

    private Inventory backBar(Inventory inv, String title) {
        inv.setItem(49, tagged(Util.item(Material.ARROW, "&eBack"), "back"));
        inv.setItem(53, tagged(Util.item(Material.BARRIER, "&cClose"), "close"));
        return inv;
    }

    private Inventory buildEnchantMenu() {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("Enchant Ban / Limits"));
        List<Enchantment> all = new ArrayList<>(List.of(Enchantment.values()));
        all.sort(Comparator.comparing(e -> e.getKey().toString()));
        int slot = 0;
        for (Enchantment e : all) {
            if (slot >= 45) break;
            int limit = s.enchantLimits.getOrDefault(e, -2); // -2 = unlimited, -1 = banned
            String status = limit == -2 ? "&aUnlimited" : (limit <= 0 ? "&cBANNED" : "&eMax level " + limit);
            String nice = e.getKey().getKey().replace("_", " ");
            ItemStack it = Util.item(Material.ENCHANTED_BOOK, "&b" + capitalize(nice),
                    "&7" + status,
                    "&7Left click: &a+1 level",
                    "&7Right click: &c-1 level",
                    "&7(0 = banned, shift = clear)");
            if (limit <= 0) it.addUnsafeEnchantment(e, 1);
            inv.setItem(slot++, tagged(it, "ench:" + e.getKey().toString()));
        }
        return backBar(inv, "enchant");
    }

    private Inventory buildPotionMenu(boolean tipped) {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text(tipped ? "Tipped Arrow Ban" : "Potion Ban"));
        Set<PotionType> t1 = tipped ? s.bannedTippedT1 : s.bannedPotionsT1;
        Set<PotionType> t2 = tipped ? s.bannedTippedT2 : s.bannedPotionsT2;
        List<PotionType> types = new ArrayList<>(List.of(PotionType.values()));
        types.sort(Comparator.comparing(Enum::name));
        int slot = 0;
        for (PotionType pt : types) {
            if (slot >= 42) break;
            boolean b1 = t1.contains(pt), b2 = t2.contains(pt);
            String name = capitalize(pt.name().replace("_", " "));
            ItemStack it = Util.item(tipped ? Material.ARROW : Material.POTION, "&b" + name,
                    "&7Tier 1: " + (b1 ? "&cBANNED" : "&aOK"),
                    "&7Tier 2: " + (b2 ? "&cBANNED" : "&aOK"),
                    "&7Left click: toggle tier 1",
                    "&7Right click: toggle tier 2");
            inv.setItem(slot++, tagged(it, (tipped ? "tip:" : "pot:") + pt.name()));
        }
        // master toggles
        inv.setItem(45, tagged(Util.item(Material.LIME_DYE, "&aEnable All Tier 1",
                "&7Left: disable all T1, Right: enable all"),
                (tipped ? "tipall:t1" : "potall:t1")));
        inv.setItem(46, tagged(Util.item(Material.RED_DYE, "&cDisable All Tier 1",
                "&7Click to toggle all tier 1"), (tipped ? "tipall:t1" : "potall:t1")));
        inv.setItem(47, tagged(Util.item(Material.LIME_DYE, "&aEnable All Tier 2",
                "&7Left: disable all T2, Right: enable all"),
                (tipped ? "tipall:t2" : "potall:t2")));
        inv.setItem(48, tagged(Util.item(Material.RED_DYE, "&cDisable All Tier 2",
                "&7Click to toggle all tier 2"), (tipped ? "tipall:t2" : "potall:t2")));
        return backBar(inv, "potion");
    }

    private Inventory buildBannedItemsMenu() {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("Banned Items"));
        int slot = 0;
        for (Material m : s.bannedItems) {
            if (slot >= 45) break;
            inv.setItem(slot++, tagged(Util.item(m, "&c" + capitalize(m.name().replace("_", " ")),
                    "&7Click to un-ban this item."), "unban:" + m.name()));
        }
        if (slot == 0) inv.setItem(13, Util.item(Material.BARRIER, "&7No banned items.", "&7Hold an item and run &e/banitem"));
        return backBar(inv, "banneditems");
    }

    private Inventory buildCombatMenu() {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("Combat Rules"));
        inv.setItem(0, tagged(Util.item(Material.CLOCK, "&eCombat Tag Time",
                "&7Current: &f" + s.combatTagTime + "s",
                "&7Left: +1s  Right: -1s"), "combat:tagtime"));
        inv.setItem(1, tagged(Util.item(Material.ENDER_CHEST, "&eBan Combat Restock",
                "&7State: " + (s.combatBanRestock ? "&aON" : "&cOFF")), "combat:restock"));
        inv.setItem(2, tagged(Util.item(Material.SKELETON_SKULL, "&ePunishment",
                "&7Current: &f" + s.combatPunishment.toUpperCase(),
                "&7Left: kill  Right: announce  Shift: none"), "combat:punishment"));
        inv.setItem(3, tagged(Util.item(Material.NAME_TAG, "&eCombat Display",
                "&7Current: &f" + s.combatDisplay,
                "&7Click to cycle: bossbar/actionbar/cooldown/message"), "combat:display"));
        inv.setItem(4, tagged(Util.item(Material.TRIDENT, "&eBan Riptide in Combat",
                "&7State: " + (s.combatBanRiptide ? "&aON" : "&cOFF")), "combat:riptide"));
        inv.setItem(5, tagged(Util.item(Material.IRON_SWORD, "&eMin Damage to Tag",
                "&7Current: &f" + s.combatMinDamage,
                "&7Left: +0.5  Right: -0.5  Shift: 0"), "combat:mindamage"));
        inv.setItem(6, tagged(Util.item(Material.ELYTRA, "&eBan Elytra in Combat",
                "&7State: " + (s.combatBanElytra ? "&aON" : "&cOFF")), "combat:elytra"));
        return backBar(inv, "combat");
    }

    private Inventory buildHealthMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Health Indicator"));
        inv.setItem(11, tagged(Util.item(Material.GOLDEN_APPLE, "&7Hide Client Health",
                "&cPaper has no API to hide the", "&cvanilla hearts - use the",
                "&cbuilt-in bar instead."), "info"));
        inv.setItem(15, toggleItem(Material.CLOCK, "Built-in Health Bar", s.healthIndicatorBuiltIn, "toggle:bihealth",
                "&7Green boss bar showing your", "&7own health, updated live."));
        return backBar(inv, "health");
    }

    private Inventory buildXrayMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Anti-XRay (Paper)"));
        String[] modes = {"OFF", "Engine 1", "Engine 2", "Engine 3"};
        String[] desc = {
                "&7Anti-XRay disabled.",
                "&7Hidden ores are faked (common).",
                "&7Hidden ores + stone deepslate obfuscation.",
                "&7Full anti-xray engine mode 3."
        };
        for (int i = 0; i < 4; i++) {
            Material mat = i == 0 ? Material.COAL_ORE : (i == 1 ? Material.IRON_ORE : (i == 2 ? Material.GOLD_ORE : Material.DIAMOND_ORE));
            inv.setItem(10 + i, tagged(Util.item(mat, "&b" + modes[i], desc[i],
                    s.antiXrayEngine == i ? "&aSELECTED" : "&7Click to select"), "xray:" + i));
        }
        return backBar(inv, "xray");
    }

    private Inventory buildCooldownMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Cooldowns"));
        String[][] cds = {
                {"spear", "Spear", String.valueOf(s.cooldownSpear)},
                {"mace", "Mace", String.valueOf(s.cooldownMace)},
                {"shield", "Shield", String.valueOf(s.cooldownShield)},
                {"pearl", "Ender Pearl", String.valueOf(s.cooldownPearl)},
                {"windcharge", "Wind Charge", String.valueOf(s.cooldownWindCharge)},
                {"riptide", "Riptide", String.valueOf(s.cooldownRiptide)},
                {"gapple", "Ench. Golden Apple", String.valueOf(s.cooldownGapple)}
        };
        Material[] mats = {Material.SPYGLASS, Material.MACE, Material.SHIELD, Material.ENDER_PEARL,
                Material.WIND_CHARGE, Material.TRIDENT, Material.ENCHANTED_GOLDEN_APPLE};
        for (int i = 0; i < cds.length; i++) {
            inv.setItem(9 + i, tagged(Util.item(mats[i], "&e" + cds[i][1],
                    "&7Cooldown: &f" + cds[i][2] + "s",
                    "&7Left: +1s  Right: -1s  Shift: reset"), "cd:" + cds[i][0]));
        }
        return backBar(inv, "cooldowns");
    }

    private Inventory buildDamageLimitMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Damage Limiters"));
        String[][] dmg = {
                {"spear", "Spear", String.valueOf(s.damageLimitSpear)},
                {"mace", "Mace", String.valueOf(s.damageLimitMace)},
                {"minecart", "Minecart", String.valueOf(s.damageLimitMinecart)},
                {"tnt", "TNT", String.valueOf(s.damageLimitTnt)},
                {"crystal", "Crystal", String.valueOf(s.damageLimitCrystal)},
                {"arrow", "Arrow", String.valueOf(s.damageLimitArrow)},
                {"fall", "Fall", String.valueOf(s.damageLimitFall)}
        };
        Material[] mats = {Material.SPYGLASS, Material.MACE, Material.MINECART, Material.TNT,
                Material.END_CRYSTAL, Material.ARROW, Material.FEATHER};
        for (int i = 0; i < dmg.length; i++) {
            double v = Double.parseDouble(dmg[i][2]);
            inv.setItem(9 + i, tagged(Util.item(mats[i], "&c" + dmg[i][1],
                    "&7Limit: &f" + (v < 0 ? "Unlimited" : String.format("%.1f", v)),
                    "&7Left: +1  Right: -1  Shift: unlimited"), "dmg:" + dmg[i][0]));
        }
        return backBar(inv, "damagelimits");
    }

    private Inventory buildDamageModMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Damage Modification"));
        inv.setItem(13, tagged(Util.item(Material.IRON_SWORD, "&eGlobal Damage Modifier",
                "&7Current: &f" + String.format("%.2f", s.damageModification) + "x",
                "&7Left click: &a+0.1",
                "&7Right click: &c-0.1",
                "&7Shift-click: reset to 1.0x"), "dmod"));
        return backBar(inv, "damage");
    }

    private Inventory buildItemLimitMenu() {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("Item Limits"));
        int slot = 0;
        for (Map.Entry<Material, Integer> e : s.itemLimits.entrySet()) {
            if (slot >= 45) break;
            inv.setItem(slot++, tagged(Util.item(e.getKey(), "&c" + capitalize(e.getKey().name().replace("_", " ")),
                    "&7Max held: &f" + e.getValue(),
                    "&7Click to remove the limit."), "unlimit:" + e.getKey().name()));
        }
        if (slot == 0) inv.setItem(13, Util.item(Material.BARRIER, "&7No item limits.",
                "&7Hold an item and run &e/itemlimit <amount>", "&7to limit it."));
        return backBar(inv, "itemlimits");
    }

    private Inventory buildRitualMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Rituals"));
        inv.setItem(10, tagged(Util.item(Material.SNOWBALL, "&eRadius",
                "&7Current: &f" + s.ritualRadius,
                "&7Left: +1  Right: -1"), "ritual:radius"));
        inv.setItem(11, tagged(Util.item(Material.CLOCK, "&eDuration",
                "&7Current: &f" + s.ritualDuration + "s",
                "&7Left: +10s  Right: -10s"), "ritual:duration"));
        inv.setItem(12, tagged(Util.item(Material.ORANGE_DYE, "&eParticle Color",
                "&7Current: &f" + s.ritualColor,
                "&7Click to cycle colors"), "ritual:color"));
        inv.setItem(14, s.ritualItem == null
                ? tagged(Util.item(Material.BARRIER, "&eRitual Item",
                "&7Not set.",
                "&7Hold an item and click this", "&7to bind it (starts on craft)."), "ritual:setitem")
                : tagged(Util.item(s.ritualItem.getType(), "&eRitual Item",
                "&7" + s.ritualItem.getType().name(),
                "&7Hold a new item and click to replace.", "&7Right click to clear."), "ritual:setitem"));
        inv.setItem(16, tagged(Util.item(Material.BEACON, "&aStart Now",
                "&7Hold an item and click to", "&7start a ritual at your location."), "ritual:start"));
        return backBar(inv, "rituals");
    }

    private Inventory buildGlowingMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Glowing Items"));
        inv.setItem(4, Util.item(Material.GLOWSTONE_DUST, "&eMake Item Glow",
                "&7Put an item in the slot below,",
                "&7then click the button to make",
                "&7it glow permanently."));
        inv.setItem(13, Util.item(Material.GRAY_STAINED_GLASS_PANE, "&8Item slot",
                "&7Click with an item in hand", "&7to place it here."));
        inv.setItem(22, tagged(Util.item(Material.YELLOW_STAINED_GLASS_PANE, "&eClick to apply glow"), "glow:apply"));
        return backBar(inv, "glowing");
    }

    private Inventory buildKillSoundMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Kill Sound"));
        String[] sounds = {"ENTITY_PLAYER_LEVELUP", "ENTITY_ENDER_DRAGON_GROWL", "ENTITY_WITHER_SPAWN",
                "BLOCK_ANVIL_LAND", "ENTITY_FIREWORK_ROCKET_BLAST", "UI_TOAST_CHALLENGE_COMPLETE"};
        int slot = 9;
        for (String snd : sounds) {
            inv.setItem(slot++, tagged(Util.item(Material.NOTE_BLOCK, "&b" + snd,
                    s.killSound.equals(snd) ? "&aSELECTED" : "&7Click to select"), "ksound:" + snd));
        }
        inv.setItem(18, tagged(Util.item(Material.ARROW, "&ePitch",
                "&7Current: &f" + s.killSoundPitch,
                "&7Left: +0.1  Right: -0.1"), "kpitch"));
        return backBar(inv, "killsound");
    }

    private Inventory buildGoldenHeadMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Golden Head"));
        inv.setItem(10, tagged(Util.item(Material.CLOCK, "&eCooldown",
                "&7Current: &f" + s.goldenHeadCooldown + "s",
                "&7Left: +5s  Right: -5s"), "gh:cooldown"));
        inv.setItem(11, tagged(Util.item(Material.GOLDEN_APPLE, "&eAbsorption Duration",
                "&7Current: &f" + s.goldenHeadAbsorption + "s",
                "&7Left: +5s  Right: -5s"), "gh:absorption"));
        inv.setItem(12, tagged(Util.item(Material.RECOVERY_COMPASS, "&eRegen Duration",
                "&7Current: &f" + s.goldenHeadRegen + "s",
                "&7Left: +5s  Right: -5s"), "gh:regen"));
        inv.setItem(14, tagged(Util.item(Material.FEATHER, "&eSpeed Amplifier",
                "&7Current: &f" + s.goldenHeadSpeedAmp,
                "&7Left: +1  Right: -1  (0 = none)"), "gh:speedamp"));
        inv.setItem(15, tagged(Util.item(Material.CLOCK, "&eSpeed Duration",
                "&7Current: &f" + s.goldenHeadSpeedDur + "s",
                "&7Left: +5s  Right: -5s"), "gh:speeddur"));
        inv.setItem(13, Util.item(Material.PLAYER_HEAD, "&6Golden Head",
                "&7Consume to gain absorption,",
                "&7regeneration and optional speed."));
        inv.setItem(16, tagged(Util.item(Material.PLAYER_HEAD, "&aGet Golden Head",
                "&7Adds a golden head to your", "&7inventory for testing."), "give:goldenhead"));
        return backBar(inv, "goldenhead");
    }

    private Inventory buildAltarMenu() {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("Altars"));
        int slot = 0;
        for (Map.Entry<String, Settings.Altar> e : s.altars.entrySet()) {
            if (slot >= 45) break;
            Settings.Altar a = e.getValue();
            inv.setItem(slot++, tagged(Util.item(Material.END_PORTAL_FRAME, "&b" + a.name,
                    "&7Enabled: " + (a.enabled ? "&aYES" : "&cNO"),
                    "&7Consume materials: " + (a.consume ? "&aYES" : "&cNO"),
                    "&7Reward: " + (a.reward == null ? "&cnone" : "&f" + a.reward.getType().name()),
                    "&7Left: teleport  Right: toggle enabled"), "altar:" + a.name));
        }
        if (slot == 0) inv.setItem(13, Util.item(Material.BARRIER, "&7No altars yet.",
                "&7/altar create <name> while holding", "&7the reward item, then /altar spawn <name>."));
        return backBar(inv, "altars");
    }

    private Inventory buildGhastMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Happy Ghast Speed"));
        inv.setItem(13, tagged(Util.item(Material.PIGLIN_SPAWN_EGG, "&eGhast Ride Speed",
                "&7Current: &f" + s.happyGhastSpeed,
                "&7Left: +0.1  Right: -0.1"), "ghast:speed"));
        return backBar(inv, "ghast");
    }

    private Inventory buildShieldMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Shield Tweaks"));
        inv.setItem(10, toggleItem(Material.NOTE_BLOCK, "Shield Sound Fix", s.shieldSoundFix, "toggle:ssound",
                "&7Guarantees the shield click", "&7sound always plays."));
        inv.setItem(13, toggleItem(Material.SHIELD, "Instant Block", s.shieldInstantBlock, "toggle:sblock",
                "&7Removes the vanilla raise delay."));
        inv.setItem(16, toggleItem(Material.IRON_SWORD, "Skip Damage Tick", s.shieldSkipDamageTick, "toggle:stick",
                "&7Lets you attack immediately", "&7after blocking."));
        return backBar(inv, "shield");
    }

    private Inventory buildRecipeMenu() {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("Custom Recipes"));
        int slot = 0;
        for (Map.Entry<String, ItemStack[]> e : s.customRecipes.entrySet()) {
            if (slot >= 45) break;
            ItemStack result = e.getValue()[0];
            inv.setItem(slot++, tagged(Util.item(result.getType(), "&b" + e.getKey(),
                    "&7Result: &f" + result.getType().name() + " x" + result.getAmount(),
                    "&7Click to edit materials."), "recipe:" + e.getKey()));
        }
        inv.setItem(49, tagged(Util.item(Material.WRITABLE_BOOK, "&aNew Recipe",
                "&7Hold the RESULT item and click,",
                "&7then place materials in the editor."), "recipe:new"));
        return backBar(inv, "recipes");
    }

    private Inventory buildKitMenu() {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text("First Join Kit"));
        int slot = 0;
        for (String name : s.kits.keySet()) {
            if (slot >= 45) break;
            inv.setItem(slot++, tagged(Util.item(Material.CHEST, "&b" + name,
                    "&7Items: &f" + s.kits.get(name).length,
                    s.firstJoinKit != null && s.firstJoinKit.equalsIgnoreCase(name) ? "&aFIRST JOIN KIT" : "&7Click to set as first join kit"),
                    "kit:set:" + name));
        }
        inv.setItem(49, tagged(Util.item(Material.WRITABLE_BOOK, "&aSave Current Inventory as Kit",
                "&7Run &e/sckit save <name>&7 instead."), "info"));
        return backBar(inv, "kit");
    }

    private Inventory buildStartMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Start Settings"));
        inv.setItem(9, tagged(Util.item(Material.SNOWBALL, "&eBefore Size",
                "&7Current: &f" + s.startBeforeSize,
                "&7Left: +10  Right: -10"), "start:beforesize"));
        inv.setItem(10, tagged(Util.item(Material.CLOCK, "&eGrace Period",
                "&7Current: &f" + s.startGracePeriod + "s",
                "&7Left: +5s  Right: -5s"), "start:grace"));
        inv.setItem(11, tagged(Util.item(Material.ENDER_PEARL, "&eStart Border Size",
                "&7Current: &f" + s.startBorderSize,
                "&7Left: +100  Right: -100"), "start:border"));
        inv.setItem(13, tagged(Util.item(Material.COMPASS, "&eRun /start",
                "&7Shrinks border to &f" + s.startBorderSize,
                "&7and starts grace period."), "start:run"));
        inv.setItem(15, toggleItem(Material.FEATHER, "Launch & Glide", s.startLaunchGlide, "toggle:glide",
                "&7Launch players into the air", "&7when the start begins."));
        inv.setItem(17, toggleItem(Material.COMPARATOR, "Start State",
                s.startState, "toggle:startstate",
                "&7Whether the SMP has started."));
        return backBar(inv, "start");
    }

    private Inventory buildMaceMenu() {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("Mace Settings"));
        inv.setItem(10, toggleItem(Material.CRAFTING_TABLE, "One-Time Craft", s.maceOneTimeCraft, "toggle:macecraft",
                "&7The mace can only be crafted", "&7once on the whole server."));
        inv.setItem(13, toggleItem(Material.MACE, "Ban Mace", s.maceBanned, "toggle:maceban",
                "&7Completely disables the mace."));
        inv.setItem(16, toggleItem(Material.ANVIL, "No Durability Loss", s.maceNoDurabilityLoss, "toggle:macedura",
                "&7Mace never loses durability."));
        return backBar(inv, "mace");
    }

    private Inventory buildListMenu(String title, List<ItemStack> items, String prefix) {
        Inventory inv = Bukkit.createInventory(null, 54, Component.text(title));
        int slot = 0;
        for (ItemStack it : items) {
            if (slot >= 45) break;
            inv.setItem(slot++, tagged(it.clone(), "remove:" + prefix + ":" + it.getType().name()));
        }
        if (slot == 0) inv.setItem(13, Util.item(Material.BARRIER, "&7Nothing here yet.",
                "&7Hold an item and click a slot to add it."));
        // empty slots accept held item
        for (int i = 0; i < 45; i++) {
            if (inv.getItem(i) == null || inv.getItem(i).getType() == Material.AIR) {
                inv.setItem(i, tagged(Util.item(Material.GRAY_STAINED_GLASS_PANE, "&8Empty",
                        "&7Hold an item and click to add."), "addlist:" + prefix));
            }
        }
        return backBar(inv, title);
    }

    // ---------- helpers ----------

    private ItemStack tagged(ItemStack it, String action) {
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
            it.setItemMeta(meta);
        }
        return it;
    }

    private ItemStack toggleItem(Material mat, String name, boolean on, String action, String... lore) {
        String[] full = new String[lore.length + 1];
        System.arraycopy(lore, 0, full, 0, lore.length);
        full[lore.length] = "&7State: " + Util.toggleText(on);
        ItemStack it = Util.item(mat, (on ? "&a" : "&c") + name, full);
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
            it.setItemMeta(meta);
        }
        return it;
    }

    private ItemStack dualItem(Material mat, String name, String line1, String line2, String a1, String a2) {
        // stored as a1 for left, a2 stored in lore line meta via separate key
        ItemStack it = Util.item(mat, "&b" + name, line1, line2, "&7Left & 7Right click to toggle.");
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, a1);
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "action2"), PersistentDataType.STRING, a2);
            it.setItemMeta(meta);
        }
        return it;
    }

    private ItemStack cycleItem(Material mat, String name, String action, String... lore) {
        String[] full = new String[lore.length + 1];
        System.arraycopy(lore, 0, full, 0, lore.length);
        full[lore.length] = "&7Click to open.";
        ItemStack it = Util.item(mat, "&b" + name, full);
        return tagged(it, action);
    }

    public String getAction(ItemStack it) {
        if (it == null) return null;
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
    }

    public String getAction2(ItemStack it) {
        if (it == null) return null;
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(new NamespacedKey(plugin, "action2"), PersistentDataType.STRING);
    }

    public boolean isInEditor(Player p) {
        return editors.containsKey(p.getUniqueId());
    }

    public void setEditor(Player p, String type) {
        editors.put(p.getUniqueId(), type);
    }

    public String getEditor(Player p) {
        return editors.get(p.getUniqueId());
    }

    public void clearEditor(Player p) {
        editors.remove(p.getUniqueId());
        editorDrafts.remove(p.getUniqueId());
    }

    public Map<Integer, ItemStack> draft(Player p) {
        return editorDrafts.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
    }

    public SMPCorePlugin getPlugin() {
        return plugin;
    }

    public boolean isOurMenu(String title) {
        if (title == null) return false;
        if (OUR_TITLES.contains(title)) return true;
        return title.startsWith("SMP Core - Page ");
    }

    public void setPendingResult(Player p, ItemStack result) {
        pendingResults.put(p.getUniqueId(), result);
    }

    public ItemStack getPendingResult(Player p) {
        return pendingResults.get(p.getUniqueId());
    }

    public void clearPendingResult(Player p) {
        pendingResults.remove(p.getUniqueId());
    }

    public Settings getSettings() {
        return s;
    }

    public static String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
