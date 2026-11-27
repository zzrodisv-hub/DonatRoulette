package com.example.donatroulette;

import org.bukkit.plugin.java.JavaPlugin;

public class DonatRoulettePlugin extends JavaPlugin {

    private RouletteSession activeSession;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        RouletteCommand commandHandler = new RouletteCommand(this);
        if (getCommand("roulette") != null) {
            getCommand("roulette").setExecutor(commandHandler);
            getCommand("roulette").setTabCompleter(commandHandler);
        }
        getLogger().info("DonatRoulette v" + getPluginMeta().getVersion() + " by zrodisv enabled!");
    }

    @Override
    public void onDisable() {
        if (activeSession != null) {
            activeSession.cancel();
            activeSession = null;
        }
        getLogger().info("DonatRoulette disabled!");
    }

    public RouletteSession getActiveSession() {
        return activeSession;
    }

    public void setActiveSession(RouletteSession activeSession) {
        this.activeSession = activeSession;
    }
}
