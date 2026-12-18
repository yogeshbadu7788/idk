package com.smpcore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class Util {

    public static String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s);
    }

    /** Builds a Component from a &-color string (legacy section serializer). */
    public static Component component(String s) {
        return LegacyComponentSerializer.legacySection()
                .deserialize(color(s))
                .decoration(TextDecoration.ITALIC, false);
    }

    /** Same as {@link #component(String)} - kept for lore lines. */
    public static Component raw(String s) {
        return component(s);
    }

    public static ItemStack item(Material mat, String name, String... lore) {
        ItemStack is = new ItemStack(mat);
        ItemMeta meta = is.getItemMeta();
        if (meta != null) {
            meta.displayName(component(name));
            if (lore.length > 0) {
                List<Component> lines = new ArrayList<>();
                for (String line : lore) lines.add(component(line));
                meta.lore(lines);
            }
            is.setItemMeta(meta);
        }
        return is;
    }

    public static ItemStack item(Material mat, int amount, String name, String... lore) {
        ItemStack is = item(mat, name, lore);
        is.setAmount(amount);
        return is;
    }

    public static boolean isAir(ItemStack is) {
        return is == null || is.getType() == Material.AIR;
    }

    public static String toggleText(boolean on) {
        return on ? "&aENABLED" : "&cDISABLED";
    }
}
