package com.smpcore.gui;

import com.smpcore.Settings;
import com.smpcore.SMPCorePlugin;
import com.smpcore.util.Util;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionType;

import java.util.*;

/**
 * Dispatches every click inside SMP Core menus.
 */
public class MenuListener implements Listener {

    private final SMPCorePlugin plugin;
    private final SettingsMenu menu;

    public MenuListener(SMPCorePlugin plugin, SettingsMenu menu) {
        this.plugin = plugin;
        this.menu = menu;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        menu.forget(event.getPlayer());
        menu.clearEditor(event.getPlayer());
        menu.clearPendingResult(event.getPlayer());
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Inventory top = event.getInventory();
        if (!menu.isOpen(player, top)) return;

        String kind = menu.openKinds.get(player.getUniqueId());
        if ("editor".equals(kind)) {
            Set<Integer> prefills = menu.editorPrefills.getOrDefault(player.getUniqueId(), Set.of());
            for (int i = 0; i < 45; i++) {
                if (prefills.contains(i)) continue;
                ItemStack it = top.getItem(i);
                if (it != null && it.getType() != Material.AIR) {
                    HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(it);
                    leftover.values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
                }
            }
            menu.clearEditor(player);
            menu.clearPendingResult(player);
        } else if ("glowing".equals(kind)) {
            ItemStack slot = top.getSize() > 13 ? top.getItem(13) : null;
            if (slot != null && slot.getType() != Material.AIR && slot.getType() != Material.GRAY_STAINED_GLASS_PANE) {
                HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(slot);
                leftover.values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
            }
        }
        menu.forget(player);
        plugin.getSettingsManager().save();
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (!menu.isOpen(player, top)) return;
        boolean editorKind = "editor".equals(menu.openKinds.get(player.getUniqueId()));
        for (int raw : event.getRawSlots()) {
            if (raw >= top.getSize()) continue; // bottom inventory is fine
            if (editorKind && raw < 45) continue; // editor material slots
            event.setCancelled(true);
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (!menu.isOpen(player, top)) return;

        String kind = menu.openKinds.get(player.getUniqueId());
        boolean editorKind = "editor".equals(kind);

        // Clicks inside the player's own inventory
        if (event.getClickedInventory() != null && event.getClickedInventory() == player.getInventory()) {
            if (event.isShiftClick() && !editorKind) {
                event.setCancelled(true); // never move items from the player inv into a settings menu
            }
            return;
        }
        if (event.getClickedInventory() != top) return;

        String action = menu.getAction(event.getCurrentItem());
        if (action == null) {
            int raw = event.getRawSlot();
            if (editorKind && raw < 45) return;           // editable material slots
            if ("glowing".equals(kind) && top.getSize() == 27 && raw == 13) return; // glowing item slot
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);

        String action2 = menu.getAction2(event.getCurrentItem());
        boolean right = event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT;
        boolean shift = event.isShiftClick();
        String use = (right && action2 != null) ? action2 : action;
        handle(player, event, use, right, shift, top);
    }

    private void handle(Player player, InventoryClickEvent event, String action, boolean right, boolean shift, Inventory top) {
        Settings s = plugin.getSettings();

        if (action.startsWith("nav:")) {
            menu.openMain(player, Integer.parseInt(action.substring(4)));
            return;
        }
        if (action.equals("close")) {
            player.closeInventory();
            return;
        }
        if (action.equals("back")) {
            menu.openMain(player, menu.getLastPage(player));
            return;
        }
        if (action.equals("info")) {
            return;
        }
        if (action.equals("hidinfo")) {
            player.sendMessage(Util.color("&e[SMP-Core] The vanilla hearts are rendered by the "
                    + "client and Paper has no API to hide them. Turn on the "
                    + "&aBuilt-in Health Bar &einstead - it shows your health as a green boss bar."));
            return;
        }
        if (action.equals("save")) {
            plugin.getSettingsManager().save();
            player.sendMessage(Util.color("&a[SMP-Core] Settings saved."));
            return;
        }
        if (action.equals("vanish")) {
            plugin.getGameListeners().toggleVanish(player);
            return;
        }
        if (action.startsWith("open:")) {
            menu.openSub(player, action.substring(5));
            return;
        }

        // ---- basic toggles ----
        if (action.startsWith("toggle:")) {
            String key = action.substring(7);
            switch (key) {
                case "pvp" -> s.pvpEnabled = !s.pvpEnabled;
                case "naked" -> s.nakedProtection = !s.nakedProtection;
                case "afk" -> s.afkProtection = !s.afkProtection;
                case "restock" -> s.infiniteRestock = !s.infiniteRestock;
                case "sleep" -> s.onePlayerSleep = !s.onePlayerSleep;
                case "locator" -> {
                    s.locatorBar = !s.locatorBar;
                    plugin.getGameListeners().applyLocator();
                }
                case "tntminecart" -> s.banTntMinecarts = !s.banTntMinecarts;
                case "bedbomb" -> s.banBedBombing = !s.banBedBombing;
                case "crystal" -> s.banCrystalPvp = !s.banCrystalPvp;
                case "netherite" -> s.banNetherite = !s.banNetherite;
                case "villagers" -> s.banKillingVillagers = !s.banKillingVillagers;
                case "drain" -> s.banDraining = !s.banDraining;
                case "breach" -> s.banBreachSwapping = !s.banBreachSwapping;
                case "attrswap" -> s.banAttributeSwapping = !s.banAttributeSwapping;
                case "seed" -> s.seedCrackerProtection = !s.seedCrackerProtection;
                case "durability" -> {
                    s.hideDurability = !s.hideDurability;
                    plugin.getGameListeners().applyDurability(player);
                }
                case "minimap" -> s.antiMinimap = !s.antiMinimap;
                case "immortal" -> s.infiniteLifetimeDrops = !s.infiniteLifetimeDrops;
                case "clumps" -> s.clumps = !s.clumps;
                case "warden" -> s.wardenHeart = !s.wardenHeart;
                case "string" -> s.disableStringDupers = !s.disableStringDupers;
                case "walls" -> s.disableWalls = !s.disableWalls;
                case "glide" -> s.startLaunchGlide = !s.startLaunchGlide;
                case "startstate" -> s.startState = !s.startState;
                case "macecraft" -> s.maceOneTimeCraft = !s.maceOneTimeCraft;
                case "maceban" -> s.maceBanned = !s.maceBanned;
                case "macedura" -> s.maceNoDurabilityLoss = !s.maceNoDurabilityLoss;
                case "ssound" -> s.shieldSoundFix = !s.shieldSoundFix;
                case "sblock" -> s.shieldInstantBlock = !s.shieldInstantBlock;
                case "stick" -> s.shieldSkipDamageTick = !s.shieldSkipDamageTick;
                case "hidelhealth" -> s.healthIndicatorDisabled = !s.healthIndicatorDisabled;
                case "bihealth" -> {
                    s.healthIndicatorBuiltIn = !s.healthIndicatorBuiltIn;
                    stateMsg(player, "Built-in Health Bar", s.healthIndicatorBuiltIn);
                }
                default -> {
                }
            }
            reopen(player);
            return;
        }

        // ---- dual left/right toggles ----
        if (action.startsWith("death:")) {
            if (action.endsWith("spectate")) s.deathSpectate = !s.deathSpectate;
            else s.deathBan = !s.deathBan;
            reopen(player);
            return;
        }
        if (action.startsWith("dim:")) {
            if (action.endsWith("nether")) s.dimensionNetherBan = !s.dimensionNetherBan;
            else s.dimensionEndBan = !s.dimensionEndBan;
            reopen(player);
            return;
        }

        // ---- remove an item limit (click in the item-limits menu) ----
        if (action.startsWith("unlimit:")) {
            Material mat = Material.matchMaterial(action.substring(8));
            if (mat != null) {
                s.itemLimits.remove(mat);
                player.sendMessage(Util.color("&e[SMP-Core] Limit removed for "
                        + mat.name().replace("_", " ") + "."));
            }
            menu.openSub(player, "itemlimits");
            return;
        }

        // ---- enchant limits ----
        if (action.startsWith("ench:")) {
            Enchantment ench = Enchantment.getByName(action.substring(5));
            if (ench == null) return;
            if (shift) {
                s.enchantLimits.remove(ench);
            } else if (right) {
                int cur = s.enchantLimits.getOrDefault(ench, -2);
                int next = (cur == -2) ? ench.getMaxLevel() : Math.max(0, cur - 1);
                s.enchantLimits.put(ench, next);
            } else {
                int cur = s.enchantLimits.getOrDefault(ench, -2);
                int max = ench.getMaxLevel();
                int next = (cur == -2) ? max : (cur >= max ? -2 : cur + 1);
                s.enchantLimits.put(ench, next);
            }
            menu.openSub(player, "enchant");
            return;
        }

        // ---- list menus (ignored / stop-store / one-time) ----
        if (action.startsWith("remove:")) {
            String rest = action.substring(7);
            int idx = rest.indexOf(':');
            String prefix = rest.substring(0, idx);
            Material mat = Material.matchMaterial(rest.substring(idx + 1));
            if (mat == null) return;
            switch (prefix) {
                case "ignored" -> s.ignoredItems.removeIf(it -> it.getType() == mat);
                case "stopstore" -> s.stopStoreItems.removeIf(it -> it.getType() == mat);
                case "onetime" -> s.oneTimeCraftItems.removeIf(it -> it.getType() == mat);
                default -> {
                }
            }
            player.sendMessage(Util.color("&e[SMP-Core] Removed " + mat.name() + "."));
            menu.openSub(player, prefix.equals("ignored") ? "ignored" : (prefix.equals("stopstore") ? "stopstore" : "onetime"));
            return;
        }
        if (action.startsWith("addlist:")) {
            String prefix = action.substring(8);
            ItemStack held = player.getInventory().getItemInMainHand();
            if (held.getType() == Material.AIR) {
                player.sendMessage(Util.color("&c[SMP-Core] Hold an item in your main hand first."));
                return;
            }
            List<ItemStack> list = switch (prefix) {
                case "ignored" -> s.ignoredItems;
                case "stopstore" -> s.stopStoreItems;
                case "onetime" -> s.oneTimeCraftItems;
                default -> new ArrayList<>();
            };
            if (list.stream().anyMatch(it -> it.getType() == held.getType())) {
                player.sendMessage(Util.color("&c[SMP-Core] That item is already on the list."));
                return;
            }
            ItemStack add = held.clone();
            add.setAmount(1);
            list.add(add);
            player.sendMessage(Util.color("&a[SMP-Core] Added " + held.getType().name() + "."));
            menu.openSub(player, prefix);
            return;
        }
        if (action.startsWith("unban:")) {
            Material mat = Material.matchMaterial(action.substring(6));
            if (mat != null) s.bannedItems.remove(mat);
            player.sendMessage(Util.color("&e[SMP-Core] Un-banned " + action.substring(6) + "."));
            menu.openSub(player, "banneditems");
            return;
        }

        // ---- potions / tipped arrows ----
        if (action.startsWith("pot:") || action.startsWith("tip:")) {
            boolean tipped = action.startsWith("tip:");
            PotionType pt;
            try {
                pt = PotionType.valueOf(action.substring(4));
            } catch (IllegalArgumentException ex) {
                return;
            }
            Set<PotionType> t1 = tipped ? s.bannedTippedT1 : s.bannedPotionsT1;
            Set<PotionType> t2 = tipped ? s.bannedTippedT2 : s.bannedPotionsT2;
            if (right) {
                if (!t2.remove(pt)) t2.add(pt);
            } else {
                if (!t1.remove(pt)) t1.add(pt);
            }
            menu.openSub(player, tipped ? "tipped" : "potion");
            return;
        }
        if (action.startsWith("potall:") || action.startsWith("tipall:")) {
            boolean tipped = action.startsWith("tipall:");
            boolean t2side = action.endsWith("t2");
            Set<PotionType> set = tipped
                    ? (t2side ? s.bannedTippedT2 : s.bannedTippedT1)
                    : (t2side ? s.bannedPotionsT2 : s.bannedPotionsT1);
            if (set.size() >= PotionType.values().length) set.clear();
            else set.addAll(List.of(PotionType.values()));
            menu.openSub(player, tipped ? "tipped" : "potion");
            return;
        }

        // ---- combat rules ----
        if (action.startsWith("combat:")) {
            String key = action.substring(7);
            switch (key) {
                case "tagtime" -> s.combatTagTime = shift ? 15 : (right ? Math.max(1, s.combatTagTime - 1) : s.combatTagTime + 1);
                case "restock" -> {
                    s.combatBanRestock = !s.combatBanRestock;
                    stateMsg(player, "Ban Combat Restock", s.combatBanRestock);
                }
                case "riptide" -> {
                    s.combatBanRiptide = !s.combatBanRiptide;
                    stateMsg(player, "Ban Riptide in Combat", s.combatBanRiptide);
                }
                case "elytra" -> {
                    s.combatBanElytra = !s.combatBanElytra;
                    stateMsg(player, "Ban Elytra in Combat", s.combatBanElytra);
                }
                case "punishment" -> {
                    if (shift) s.combatPunishment = "none";
                    else if (right)
                        s.combatPunishment = s.combatPunishment.equals("kill") ? "none" : "kill";
                    else
                        s.combatPunishment = s.combatPunishment.equals("kill") ? "announce" : (s.combatPunishment.equals("announce") ? "none" : "kill");
                }
                case "display" -> {
                    List<String> opts = List.of("bossbar", "actionbar", "cooldown", "message");
                    int i = Math.max(0, opts.indexOf(s.combatDisplay));
                    s.combatDisplay = right ? opts.get((i + opts.size() - 1) % opts.size()) : opts.get((i + 1) % opts.size());
                }
                case "mindamage" -> {
                    if (shift) s.combatMinDamage = 0;
                    else if (right) s.combatMinDamage = Math.max(0, s.combatMinDamage - 0.5);
                    else s.combatMinDamage += 0.5;
                }
                default -> {
                }
            }
            plugin.getSettingsManager().save();
            menu.openSub(player, "combat");
            return;
        }

        // ---- anti-xray ----
        if (action.startsWith("xray:")) {
            try {
                s.antiXrayEngine = Integer.parseInt(action.substring(5));
            } catch (NumberFormatException ignored) {
                return;
            }
            plugin.getGameListeners().applyAntiXray(player);
            menu.openSub(player, "xray");
            return;
        }

        // ---- cooldowns ----
        if (action.startsWith("cd:")) {
            String key = action.substring(3);
            int delta = shift ? 0 : (right ? -1 : 1);
            switch (key) {
                case "spear" -> s.cooldownSpear = shift ? 0 : Math.max(0, s.cooldownSpear + delta);
                case "mace" -> s.cooldownMace = shift ? 0 : Math.max(0, s.cooldownMace + delta);
                case "shield" -> s.cooldownShield = shift ? 0 : Math.max(0, s.cooldownShield + delta);
                case "pearl" -> s.cooldownPearl = shift ? 0 : Math.max(0, s.cooldownPearl + delta);
                case "windcharge" -> s.cooldownWindCharge = shift ? 0 : Math.max(0, s.cooldownWindCharge + delta);
                case "riptide" -> s.cooldownRiptide = shift ? 0 : Math.max(0, s.cooldownRiptide + delta);
                case "gapple" -> s.cooldownGapple = shift ? 0 : Math.max(0, s.cooldownGapple + delta);
                default -> {
                }
            }
            if (top.getSize() == 27) menu.openSub(player, "cooldowns");
            else menu.openMain(player, menu.getLastPage(player));
            return;
        }

        // ---- damage limits ----
        if (action.startsWith("dmg:")) {
            String key = action.substring(4);
            double v = getDamageLimit(s, key);
            if (shift) v = -1;
            else if (right) v = (v <= 0) ? -1 : v - 1;
            else v = (v < 0) ? 0 : v + 1;
            setDamageLimit(s, key, v);
            if (top.getSize() == 27) menu.openSub(player, "damagelimits");
            else menu.openMain(player, menu.getLastPage(player));
            return;
        }
        if (action.startsWith("dmod")) {
            if (shift) s.damageModification = 1.0;
            else if (right) s.damageModification = Math.max(0.1, Math.round((s.damageModification - 0.1) * 10) / 10.0);
            else s.damageModification = Math.round((s.damageModification + 0.1) * 10) / 10.0;
            menu.openSub(player, "damage");
            return;
        }

        // ---- rituals ----
        if (action.startsWith("ritual:")) {
            String key = action.substring(7);
            switch (key) {
                case "radius" -> s.ritualRadius = shift ? 5 : Math.max(1, Math.min(32, s.ritualRadius + (right ? -1 : 1)));
                case "duration" -> s.ritualDuration = shift ? 60 : Math.max(10, s.ritualDuration + (right ? -10 : 10));
                case "color" -> {
                    List<String> colors = List.of("ORANGE", "LIME", "RED", "AQUA", "YELLOW", "PURPLE", "WHITE", "GREEN");
                    int i = Math.max(0, colors.indexOf(s.ritualColor));
                    s.ritualColor = colors.get((i + 1) % colors.size());
                }
                case "setitem" -> {
                    if (right) {
                        s.ritualItem = null;
                        player.sendMessage(Util.color("&e[SMP-Core] Ritual item cleared."));
                    } else {
                        ItemStack held = player.getInventory().getItemInMainHand();
                        if (held.getType() == Material.AIR) {
                            player.sendMessage(Util.color("&c[SMP-Core] Hold an item first."));
                            return;
                        }
                        s.ritualItem = held.clone();
                        player.sendMessage(Util.color("&a[SMP-Core] Ritual item set to " + held.getType().name() + "."));
                    }
                }
                case "start" -> {
                    ItemStack held = player.getInventory().getItemInMainHand();
                    if (held.getType() == Material.AIR) {
                        player.sendMessage(Util.color("&c[SMP-Core] Hold an item first."));
                        return;
                    }
                    plugin.getRitualManager().startRitual(player.getLocation(), held.clone(), player);
                    player.closeInventory();
                    return;
                }
                default -> {
                }
            }
            menu.openSub(player, "rituals");
            return;
        }

        // ---- glowing ----
        if (action.startsWith("glow:")) {
            ItemStack target = top.getItem(13);
            if (target == null || target.getType() == Material.AIR || target.getType() == Material.GRAY_STAINED_GLASS_PANE) {
                player.sendMessage(Util.color("&c[SMP-Core] Put an item in the slot first."));
                return;
            }
            ItemStack glow = target.clone();
            var meta = glow.getItemMeta();
            if (meta != null) {
                meta.setEnchantmentGlintOverride(true);
                glow.setItemMeta(meta);
            }
            top.setItem(13, glow);
            player.sendMessage(Util.color("&a[SMP-Core] Item now glows."));
            return;
        }

        // ---- kill sound ----
        if (action.startsWith("ksound:")) {
            s.killSound = action.substring(7);
            menu.openSub(player, "killsound");
            return;
        }
        if (action.startsWith("kpitch")) {
            if (shift) s.killSoundPitch = 1.0f;
            else if (right) s.killSoundPitch = Math.max(0.1f, Math.round((s.killSoundPitch - 0.1f) * 10) / 10.0f);
            else s.killSoundPitch = Math.min(2.0f, Math.round((s.killSoundPitch + 0.1f) * 10) / 10.0f);
            menu.openSub(player, "killsound");
            return;
        }

        // ---- golden head ----
        if (action.startsWith("gh:")) {
            String key = action.substring(3);
            int delta = shift ? 0 : (right ? -5 : 5);
            switch (key) {
                case "cooldown" -> s.goldenHeadCooldown = Math.max(0, s.goldenHeadCooldown + delta);
                case "absorption" -> s.goldenHeadAbsorption = Math.max(0, s.goldenHeadAbsorption + delta);
                case "regen" -> s.goldenHeadRegen = Math.max(0, s.goldenHeadRegen + delta);
                case "speedamp" -> s.goldenHeadSpeedAmp = Math.max(0, Math.min(5, s.goldenHeadSpeedAmp + (shift ? 0 : (right ? -1 : 1))));
                case "speeddur" -> s.goldenHeadSpeedDur = Math.max(0, s.goldenHeadSpeedDur + delta);
                default -> {
                }
            }
            menu.openSub(player, "goldenhead");
            return;
        }
        if (action.startsWith("give:")) {
            player.getInventory().addItem(goldenHead());
            player.sendMessage(Util.color("&a[SMP-Core] Golden head given."));
            return;
        }

        // ---- altars ----
        if (action.startsWith("altar:")) {
            String name = action.substring(6).toLowerCase(Locale.ROOT);
            Settings.Altar altar = s.altars.get(name);
            if (altar == null) return;
            if (shift) {
                menu.openEditor(player, "altar:" + name, "altars", altar.recipe);
                return;
            }
            if (right) {
                altar.enabled = !altar.enabled;
                if (altar.enabled) plugin.getAltarManager().spawn(altar);
                else plugin.getAltarManager().despawn(altar);
            } else if (altar.location != null) {
                player.teleport(altar.location);
            }
            menu.openSub(player, "altars");
            return;
        }

        // ---- ghast ----
        if (action.startsWith("ghast:")) {
            if (shift) s.happyGhastSpeed = 1.0;
            else if (right) s.happyGhastSpeed = Math.max(0.1, Math.round((s.happyGhastSpeed - 0.1) * 10) / 10.0);
            else s.happyGhastSpeed = Math.min(5.0, Math.round((s.happyGhastSpeed + 0.1) * 10) / 10.0);
            menu.openSub(player, "ghast");
            return;
        }

        // ---- recipes ----
        if (action.startsWith("recipe:")) {
            String key = action.substring(7);
            if (key.equals("new")) {
                ItemStack held = player.getInventory().getItemInMainHand();
                if (held.getType() == Material.AIR) {
                    player.sendMessage(Util.color("&c[SMP-Core] Hold the result item first."));
                    return;
                }
                String rkey = held.getType().name().toLowerCase(Locale.ROOT);
                ItemStack result = held.clone();
                result.setAmount(1);
                menu.setPendingResult(player, result);
                menu.openEditor(player, "recipe:" + rkey, "recipes", null);
                return;
            }
            ItemStack[] existing = s.customRecipes.get(key);
            if (existing == null) return;
            menu.setPendingResult(player, existing[0]);
            List<ItemStack> mats = new ArrayList<>(Arrays.asList(existing).subList(1, existing.length));
            menu.openEditor(player, "recipe:" + key, "recipes", mats);
            return;
        }

        // ---- kits ----
        if (action.startsWith("kit:set:")) {
            String name = action.substring(8);
            if (right || (s.firstJoinKit != null && s.firstJoinKit.equalsIgnoreCase(name))) {
                s.firstJoinKit = null;
                player.sendMessage(Util.color("&e[SMP-Core] First join kit disabled."));
            } else {
                s.firstJoinKit = name;
                player.sendMessage(Util.color("&a[SMP-Core] Players will now receive the " + name + " kit when they first join."));
            }
            menu.openSub(player, "kit");
            return;
        }

        // ---- start ----
        if (action.startsWith("start:")) {
            String key = action.substring(6);
            switch (key) {
                case "beforesize" -> s.startBeforeSize = Math.max(0, s.startBeforeSize + (shift ? 0 : (right ? -10 : 10)));
                case "grace" -> s.startGracePeriod = Math.max(0, s.startGracePeriod + (shift ? 0 : (right ? -5 : 5)));
                case "border" -> s.startBorderSize = Math.max(100, s.startBorderSize + (shift ? 0 : (right ? -100 : 100)));
                case "run" -> {
                    plugin.getGameListeners().runStart(player);
                    player.closeInventory();
                    return;
                }
                default -> {
                }
            }
            menu.openSub(player, "start");
            return;
        }

        // ---- editors ----
        if (action.startsWith("editor:")) {
            if (action.endsWith("save")) saveEditor(player, top);
            else cancelEditor(player);
            return;
        }
    }

    /** Reopen whichever menu the player is currently in after a toggle. */
    private void reopen(Player player) {
        plugin.getSettingsManager().save();
        String kind = menu.openKinds.get(player.getUniqueId());
        if (kind != null && !"main".equals(kind) && !"editor".equals(kind)) {
            menu.openSub(player, kind);
        } else {
            menu.openMain(player, menu.getLastPage(player));
        }
    }

    /** Chat confirmation so toggle state is never ambiguous. */
    private void stateMsg(Player player, String label, boolean on) {
        player.sendMessage(Util.color("&e[SMP-Core] " + label + ": "
                + (on ? "&aENABLED" : "&cDISABLED")));
    }

    private void saveEditor(Player player, Inventory top) {
        Settings s = plugin.getSettings();
        String editor = menu.getEditor(player);
        if (editor == null) return;

        List<ItemStack> mats = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            ItemStack it = top.getItem(i);
            if (it != null && it.getType() != Material.AIR) mats.add(it.clone());
        }
        if (mats.isEmpty()) {
            player.sendMessage(Util.color("&c[SMP-Core] Add at least one material first."));
            return;
        }

        if (editor.startsWith("recipe:")) {
            String key = editor.substring(7);
            ItemStack result = menu.getPendingResult(player);
            if (result == null) {
                player.sendMessage(Util.color("&c[SMP-Core] Missing result item, please redo this recipe."));
            } else {
                ItemStack[] arr = new ItemStack[1 + mats.size()];
                arr[0] = result;
                System.arraycopy(mats.toArray(new ItemStack[0]), 0, arr, 1, mats.size());
                s.customRecipes.put(key, arr);
                player.sendMessage(Util.color("&a[SMP-Core] Custom recipe saved (" + key + ")."));
            }
        } else if (editor.startsWith("altar:")) {
            String name = editor.substring(6).toLowerCase(Locale.ROOT);
            Settings.Altar altar = s.altars.get(name);
            if (altar != null) {
                altar.recipe = mats;
                player.sendMessage(Util.color("&a[SMP-Core] Altar recipe saved (" + name + ")."));
            }
        }
        finishEditor(player, top);
    }

    private void cancelEditor(Player player) {
        Inventory top = menu.openMenus.get(player.getUniqueId());
        if (top != null) finishEditor(player, top);
    }

    private void finishEditor(Player player, Inventory top) {
        Set<Integer> prefills = menu.editorPrefills.getOrDefault(player.getUniqueId(), Set.of());
        // hand non-template items back
        for (int i = 0; i < 45; i++) {
            if (prefills.contains(i)) continue;
            ItemStack it = top.getItem(i);
            if (it != null && it.getType() != Material.AIR) {
                HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(it);
                leftover.values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
            }
        }
        // everything still inside is a template: never return it
        Set<Integer> all = new HashSet<>();
        for (int i = 0; i < 45; i++) all.add(i);
        menu.editorPrefills.put(player.getUniqueId(), all);
        menu.clearEditor(player);
        menu.clearPendingResult(player);

        String ret = menu.editorReturn.remove(player.getUniqueId());
        if (ret != null) {
            menu.openSub(player, ret);
            menu.editorPrefills.remove(player.getUniqueId());
        } else {
            player.closeInventory();
        }
    }

    private ItemStack goldenHead() {
        return Util.item(Material.PLAYER_HEAD, "&6Golden Head",
                "&7Absorption, regeneration & speed.",
                "&7Consume for a powerful boost.");
    }

    private double getDamageLimit(Settings s, String key) {
        return switch (key) {
            case "spear" -> s.damageLimitSpear;
            case "mace" -> s.damageLimitMace;
            case "minecart" -> s.damageLimitMinecart;
            case "tnt" -> s.damageLimitTnt;
            case "crystal" -> s.damageLimitCrystal;
            case "arrow" -> s.damageLimitArrow;
            case "fall" -> s.damageLimitFall;
            default -> -1;
        };
    }

    private void setDamageLimit(Settings s, String key, double v) {
        switch (key) {
            case "spear" -> s.damageLimitSpear = v;
            case "mace" -> s.damageLimitMace = v;
            case "minecart" -> s.damageLimitMinecart = v;
            case "tnt" -> s.damageLimitTnt = v;
            case "crystal" -> s.damageLimitCrystal = v;
            case "arrow" -> s.damageLimitArrow = v;
            case "fall" -> s.damageLimitFall = v;
            default -> {
            }
        }
    }
}
