package com.smpcore.commands;

import com.smpcore.Settings;
import com.smpcore.SMPCorePlugin;
import com.smpcore.gui.SettingsMenu;
import com.smpcore.managers.AltarManager;
import com.smpcore.util.Util;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class CoreCommands implements CommandExecutor, Listener {

    private final SMPCorePlugin plugin;
    private final Settings s;
    private final SettingsMenu menu;
    private final AltarManager altars;

    /** Active /invsee + /enderchest views: viewer -> (target, is ender chest). */
    private record InvSeeView(UUID target, boolean ender) {}
    private final Map<UUID, InvSeeView> invSeeViews = new HashMap<>();

    public CoreCommands(SMPCorePlugin plugin, Settings settings, SettingsMenu menu, AltarManager altars) {
        this.plugin = plugin;
        this.s = settings;
        this.menu = menu;
        this.altars = altars;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "settings" -> menu.openMain(player, 1);
            case "banitem" -> banItem(player);
            case "itemlimit" -> itemLimit(player, args);
            case "ritual" -> ritual(player);
            case "altar" -> altar(player, args);
            case "sckit" -> kit(player, args);
            case "invsee" -> invSee(player, args, false);
            case "enderchest" -> invSee(player, args, true);
            case "sbroadcast" -> broadcast(player, args);
            case "setcustomspawn" -> {
                s.customSpawn = player.getLocation().clone();
                plugin.getSettingsManager().save();
                player.sendMessage(Util.color("&a[SMP-Core] Custom spawn set."));
            }
            case "setrespawnspawn" -> {
                s.respawnSpawn = player.getLocation().clone();
                plugin.getSettingsManager().save();
                player.sendMessage(Util.color("&a[SMP-Core] Respawn point set."));
            }
            case "start" -> plugin.getGameListeners().runStart(player);
            case "vanish" -> plugin.getGameListeners().toggleVanish(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void banItem(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType() == Material.AIR) {
            player.sendMessage(Util.color("&c[SMP-Core] Hold the item you want to ban."));
            return;
        }
        s.bannedItems.add(held.getType());
        plugin.getSettingsManager().save();
        player.sendMessage(Util.color("&a[SMP-Core] Banned &f" + held.getType().name()
                + "&a. Be careful - it is removed from players on use."));
    }

    private void itemLimit(Player player, String[] args) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType() == Material.AIR) {
            player.sendMessage(Util.color("&c[SMP-Core] Hold the item you want to limit."));
            return;
        }
        if (args.length == 0) {
            player.sendMessage(Util.color("&c[SMP-Core] Usage: /itemlimit <amount|clear>"));
            return;
        }
        if (args[0].equalsIgnoreCase("clear")) {
            s.itemLimits.remove(held.getType());
            plugin.getSettingsManager().save();
            player.sendMessage(Util.color("&a[SMP-Core] Limit removed for " + held.getType().name() + "."));
            return;
        }
        int limit;
        try {
            limit = Integer.parseInt(args[0]);
        } catch (NumberFormatException ex) {
            player.sendMessage(Util.color("&c[SMP-Core] Usage: /itemlimit <amount|clear>"));
            return;
        }
        if (limit <= 0) {
            player.sendMessage(Util.color("&c[SMP-Core] Limit must be at least 1."));
            return;
        }
        s.itemLimits.put(held.getType(), limit);

        // drop the excess
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == held.getType()) total += item.getAmount();
        }
        int toRemove = total - limit;
        if (toRemove > 0) {
            int removed = 0;
            ItemStack[] contents = player.getInventory().getContents();
                for (int i = 0; i < contents.length && removed < toRemove; i++) {
                    ItemStack item = contents[i];
                    if (item == null || item.getType() != held.getType()) continue;
                    int take = Math.min(toRemove - removed, item.getAmount());
                    removed += take;
                    int leftAmt = item.getAmount() - take;
                    if (leftAmt <= 0) player.getInventory().setItem(i, null);
                    else {
                        ItemStack upd = item.clone();
                        upd.setAmount(leftAmt);
                        player.getInventory().setItem(i, upd);
                    }
                }
            if (removed > 0) {
                player.getWorld().dropItemNaturally(player.getLocation(),
                        new ItemStack(held.getType(), removed));
            }
            player.sendMessage(Util.color("&c[SMP-Core] You are only allowed to carry "
                    + limit + " " + held.getType().name().replace("_", " ") + "."));
        }
        plugin.getSettingsManager().save();
        player.sendMessage(Util.color("&a[SMP-Core] Limit set to " + limit + " for "
                + held.getType().name() + "."));
    }

    private void ritual(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType() == Material.AIR) {
            player.sendMessage(Util.color("&c[SMP-Core] Hold the item you want to ritual."));
            return;
        }
        plugin.getRitualManager().startRitual(player.getLocation(), held.clone(), player);
        player.closeInventory();
    }

    private void altar(Player player, String[] args) {
        if (args.length == 0) {
            player.sendMessage(Util.color("&c[SMP-Core] Usage: /altar <create|spawn|delete|list> [name]"));
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "create" -> {
                if (args.length < 2) {
                    player.sendMessage(Util.color("&c[SMP-Core] Usage: /altar create <name> (hold the reward)"));
                    return;
                }
                ItemStack held = player.getInventory().getItemInMainHand();
                if (held.getType() == Material.AIR) {
                    player.sendMessage(Util.color("&c[SMP-Core] Hold the reward item first."));
                    return;
                }
                String name = args[1].toLowerCase(Locale.ROOT);
                Settings.Altar altar = new Settings.Altar();
                altar.name = args[1];
                altar.reward = held.clone();
                altar.reward.setAmount(1);
                s.altars.put(name, altar);
                plugin.getSettingsManager().save();
                player.sendMessage(Util.color("&a[SMP-Core] Altar &f" + args[1]
                        + "&a created. Use &e/altar spawn " + args[1] + "&a."));
            }
            case "spawn" -> {
                Settings.Altar altar = requireAltar(player, args);
                if (altar == null) return;
                altar.location = player.getLocation().clone();
                altar.enabled = true;
                altars.spawn(altar);
                plugin.getSettingsManager().save();
                player.sendMessage(Util.color("&a[SMP-Core] Altar &f" + altar.name + "&a spawned."));
            }
            case "delete" -> {
                Settings.Altar altar = requireAltar(player, args);
                if (altar == null) return;
                altars.despawn(altar);
                s.altars.remove(altar.name.toLowerCase(Locale.ROOT));
                plugin.getSettingsManager().save();
                player.sendMessage(Util.color("&e[SMP-Core] Altar &f" + altar.name + "&e deleted."));
            }
            case "list" -> {
                if (s.altars.isEmpty()) {
                    player.sendMessage(Util.color("&7[SMP-Core] No altars yet."));
                    return;
                }
                player.sendMessage(Util.color("&aAltars: &f" + String.join(", ", s.altars.keySet())));
            }
            default -> player.sendMessage(Util.color("&c[SMP-Core] Usage: /altar <create|spawn|delete|list> [name]"));
        }
    }

    private Settings.Altar requireAltar(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(Util.color("&c[SMP-Core] Usage: /altar <spawn|delete> <name>"));
            return null;
        }
        Settings.Altar altar = s.altars.get(args[1].toLowerCase(Locale.ROOT));
        if (altar == null) {
            player.sendMessage(Util.color("&c[SMP-Core] Unknown altar: " + args[1]));
        }
        return altar;
    }

    private void kit(Player player, String[] args) {
        if (args.length == 0) {
            player.sendMessage(Util.color("&c[SMP-Core] Usage: /sckit <save|join|list|delete> [name]"));
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "save" -> {
                if (args.length < 2) {
                    player.sendMessage(Util.color("&c[SMP-Core] Usage: /sckit save <name>"));
                    return;
                }
                List<ItemStack> items = new ArrayList<>();
                items.addAll(Arrays.asList(player.getInventory().getStorageContents()));
                items.addAll(Arrays.asList(player.getInventory().getArmorContents()));
                ItemStack offhand = player.getInventory().getItemInOffHand();
                if (offhand.getType() != Material.AIR) items.add(offhand);
                items.removeIf(item -> item == null || item.getType() == Material.AIR);
                s.kits.put(args[1], items.toArray(new ItemStack[0]));
                plugin.getSettingsManager().save();
                player.sendMessage(Util.color("&a[SMP-Core] Kit &f" + args[1] + "&a saved ("
                        + items.size() + " stacks)."));
            }
            case "join" -> {
                if (args.length < 2) {
                    player.sendMessage(Util.color("&c[SMP-Core] Usage: /sckit join <name|none>"));
                    return;
                }
                if (args[1].equalsIgnoreCase("none")) {
                    s.firstJoinKit = null;
                    player.sendMessage(Util.color("&e[SMP-Core] First join kit disabled."));
                } else {
                    if (!s.kits.containsKey(args[1])) {
                        player.sendMessage(Util.color("&c[SMP-Core] Unknown kit: " + args[1]));
                        return;
                    }
                    s.firstJoinKit = args[1];
                    player.sendMessage(Util.color("&a[SMP-Core] Players will now receive the "
                            + args[1] + " kit when they first join."));
                }
                plugin.getSettingsManager().save();
            }
            case "list" -> {
                if (s.kits.isEmpty()) {
                    player.sendMessage(Util.color("&7[SMP-Core] No kits yet."));
                    return;
                }
                player.sendMessage(Util.color("&aKits: &f" + String.join(", ", s.kits.keySet())
                        + (s.firstJoinKit != null ? " &7(first join: &f" + s.firstJoinKit + "&7)" : "")));
            }
            case "delete" -> {
                if (args.length < 2 || !s.kits.containsKey(args[1])) {
                    player.sendMessage(Util.color("&c[SMP-Core] Usage: /sckit delete <name>"));
                    return;
                }
                s.kits.remove(args[1]);
                if (args[1].equals(s.firstJoinKit)) s.firstJoinKit = null;
                plugin.getSettingsManager().save();
                player.sendMessage(Util.color("&e[SMP-Core] Kit &f" + args[1] + "&e deleted."));
            }
            default -> player.sendMessage(Util.color("&c[SMP-Core] Usage: /sckit <save|join|list|delete> [name]"));
        }
    }

    private void invSee(Player player, String[] args, boolean enderChest) {
        if (args.length == 0) {
            player.sendMessage(Util.color("&c[SMP-Core] Usage: /"
                    + (enderChest ? "enderchest" : "invsee") + " <player>"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            player.sendMessage(Util.color("&c[SMP-Core] Player not found."));
            return;
        }

        // Paper cannot reliably open another player's inventory window, so use a
        // chest view: changes are written back to the target when the view closes.
        int size = enderChest ? 27 : 36;
        Inventory view = Bukkit.createInventory(null, size,
                Component.text(target.getName() + (enderChest ? " - Ender Chest" : " - Inventory")));
        ItemStack[] src = enderChest
                ? target.getEnderChest().getContents()
                : target.getInventory().getStorageContents();
        for (int i = 0; i < Math.min(size, src.length); i++) {
            if (src[i] != null && src[i].getType() != Material.AIR) {
                view.setItem(i, src[i].clone());
            }
        }
        player.openInventory(view);
        // registered after openInventory so closing a previous view writes back first
        invSeeViews.put(player.getUniqueId(), new InvSeeView(target.getUniqueId(), enderChest));
        player.sendMessage(Util.color("&7[SMP-Core] Viewing &f" + target.getName()
                + "&7's " + (enderChest ? "ender chest" : "inventory")
                + "&7. Changes are saved when you close it."));
    }

    @EventHandler
    public void onViewClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player viewer)) return;
        InvSeeView view = invSeeViews.remove(viewer.getUniqueId());
        if (view == null) return;
        Player target = Bukkit.getPlayer(view.target());
        if (target == null) return;

        Inventory top = event.getInventory();
        ItemStack[] contents = new ItemStack[top.getSize()];
        for (int i = 0; i < top.getSize(); i++) {
            ItemStack it = top.getItem(i);
            contents[i] = (it == null || it.getType() == Material.AIR) ? null : it.clone();
        }
        if (view.ender()) {
            target.getEnderChest().setContents(contents);
        } else {
            ItemStack[] storage = new ItemStack[36];
            System.arraycopy(contents, 0, storage, 0, Math.min(36, contents.length));
            target.getInventory().setStorageContents(storage);
        }
        viewer.sendMessage(Util.color("&7[SMP-Core] Saved &f" + target.getName() + "&7's "
                + (view.ender() ? "ender chest" : "inventory") + "&7."));
    }

    private void broadcast(Player player, String[] args) {
        if (args.length == 0) {
            player.sendMessage(Util.color("&c[SMP-Core] Usage: /sbroadcast <message>"));
            return;
        }
        String message = String.join(" ", args);
        Bukkit.broadcastMessage(Util.color("&6&l[Broadcast] &r" + message));
    }
}
