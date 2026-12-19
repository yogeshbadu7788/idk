package com.smpcore;

import com.smpcore.commands.CoreCommands;
import com.smpcore.gui.MenuListener;
import com.smpcore.gui.SettingsMenu;
import com.smpcore.listeners.GameListeners;
import com.smpcore.managers.AltarManager;
import com.smpcore.managers.CombatManager;
import com.smpcore.managers.RitualManager;
import com.smpcore.managers.SettingsManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class SMPCorePlugin extends JavaPlugin {

    private static SMPCorePlugin instance;
    private Settings settings;
    private SettingsManager settingsManager;
    private SettingsMenu menu;
    private RitualManager ritualManager;
    private AltarManager altarManager;
    private CombatManager combatManager;
    private GameListeners gameListeners;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        settings = new Settings();
        settingsManager = new SettingsManager(this, settings);
        settingsManager.load();

        menu = new SettingsMenu(this);
        ritualManager = new RitualManager(this, settings);
        altarManager = new AltarManager(this, settings);
        combatManager = new CombatManager(this, settings);

        gameListeners = new GameListeners(this, settings, ritualManager, altarManager, combatManager);
        getServer().getPluginManager().registerEvents(new MenuListener(this, menu), this);
        getServer().getPluginManager().registerEvents(gameListeners, this);
        getServer().getPluginManager().registerEvents(combatManager, this);

        CoreCommands commands = new CoreCommands(this, settings, menu, altarManager);
        getServer().getPluginManager().registerEvents(commands, this);
        String[] cmds = {"settings", "banitem", "itemlimit", "ritual", "altar", "sckit",
                "invsee", "enderchest", "sbroadcast", "setcustomspawn", "setrespawnspawn",
                "start", "vanish"};
        for (String name : cmds) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) cmd.setExecutor(commands);
        }

        altarManager.spawnAll();
        getLogger().info("SMP-Core enabled.");
    }

    @Override
    public void onDisable() {
        if (settingsManager != null) settingsManager.save();
        if (altarManager != null) altarManager.removeAll();
        if (ritualManager != null) ritualManager.removeAll();
        getLogger().info("SMP-Core disabled.");
    }

    public static SMPCorePlugin getInstance() {
        return instance;
    }

    public Settings getSettings() {
        return settings;
    }

    public SettingsManager getSettingsManager() {
        return settingsManager;
    }

    public SettingsMenu getMenu() {
        return menu;
    }

    public RitualManager getRitualManager() {
        return ritualManager;
    }

    public AltarManager getAltarManager() {
        return altarManager;
    }

    public CombatManager getCombatManager() {
        return combatManager;
    }

    public GameListeners getGameListeners() {
        return gameListeners;
    }
}
