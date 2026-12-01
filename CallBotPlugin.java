package me.prime.callbot;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class CallBotPlugin extends JavaPlugin {

    private HornItem horn;
    private BanishItem banish;
    private BotManager bots;
    private InfinitePearl pearl;
    private NullSystem nulls;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (getConfig().getInt("config-version", 1) < 4) {
            saveResource("config.yml", true);
            reloadConfig();
        }
        horn = new HornItem(this);
        banish = new BanishItem(this);
        pearl = new InfinitePearl(this);
        getServer().getPluginManager().registerEvents(pearl, this);
        bots = new BotManager(this);
        getServer().getPluginManager().registerEvents(bots, this);
        nulls = new NullSystem(this, bots);
        getServer().getPluginManager().registerEvents(nulls, this);
        getServer().getPluginManager().registerEvents(new HornListener(this, horn, banish, bots), this);

        PluginCommand cmd = getCommand("callhorn");
        if (cmd != null) {
            CallCommand handler = new CallCommand(horn, banish, bots, nulls);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }
        bots.start();
    }

    public InfinitePearl pearl() {
        return pearl;
    }

    @Override
    public void onDisable() {
        if (bots != null) {
            bots.shutdown();
        }
    }
}
