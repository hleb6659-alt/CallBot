package me.prime.callbot;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class CallBotPlugin extends JavaPlugin {

    private HornItem horn;
    private BanishItem banish;
    private BotManager bots;
    private NullTotems totems;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (getConfig().getInt("config-version", 1) < 4) {
            saveResource("config.yml", true);
            reloadConfig();
        }
        horn = new HornItem(this);
        banish = new BanishItem(this);
        totems = new NullTotems(this);
        getServer().getPluginManager().registerEvents(totems, this);
        totems.start();
        bots = new BotManager(this);
        getServer().getPluginManager().registerEvents(bots, this);
        getServer().getPluginManager().registerEvents(new HornListener(this, horn, banish, bots), this);

        PluginCommand cmd = getCommand("callhorn");
        if (cmd != null) {
            CallCommand handler = new CallCommand(horn, banish, bots);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }
        bots.start();
    }

    public NullTotems totems() {
        return totems;
    }

    @Override
    public void onDisable() {
        if (bots != null) {
            bots.shutdown();
        }
    }
}
