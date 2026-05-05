package cn.eautorestworld;

import cn.eautorestworld.command.WorldResetCommand;
import cn.eautorestworld.hook.EAutoRestWorldExpansion;
import cn.eautorestworld.listener.WorldAccessListener;
import cn.eautorestworld.world.WorldConfigRepository;
import cn.eautorestworld.world.WorldResetManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class EAutoRestWorldPlugin extends JavaPlugin {

    public static final String AUTO_RESET_PROPERTY = "eautorestworld.autoReset";
    public static final String AUTO_SHUTDOWN_PROPERTY = "eautorestworld.autoShutdown";

    private WorldConfigRepository worldConfigRepository;
    private WorldResetManager worldResetManager;
    private EAutoRestWorldExpansion placeholderExpansion;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.worldConfigRepository = new WorldConfigRepository(this);
        this.worldConfigRepository.reload();
        this.worldResetManager = new WorldResetManager(this, this.worldConfigRepository);
        this.worldResetManager.reload();

        PluginCommand command = getCommand("eautorestworld");
        if (command != null) {
            WorldResetCommand executor = new WorldResetCommand(this.worldResetManager, this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }

        getServer().getPluginManager().registerEvents(new WorldAccessListener(this.worldResetManager), this);

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            this.placeholderExpansion = new EAutoRestWorldExpansion(this.worldResetManager, this);
            this.placeholderExpansion.register();
            getLogger().info("PlaceholderAPI expansion registered.");
        }

        if (isAutoResetRequested()) {
            getLogger().info("Detected auto reset mode. The target world will be reset automatically after startup.");
            getServer().getScheduler().runTaskLater(this, () -> {
                boolean started = this.worldResetManager.startReset(getServer().getConsoleSender());
                if (!started && shouldShutdownAfterAutoReset()) {
                    getLogger().warning("Auto reset mode failed to start the reset task. Server will shut down.");
                    getServer().shutdown();
                }
            }, 60L);
        }
    }

    @Override
    public void onDisable() {
        if (this.placeholderExpansion != null) {
            this.placeholderExpansion.unregister();
        }
        if (this.worldResetManager != null) {
            this.worldResetManager.shutdown();
        }
    }

    public boolean isAutoResetRequested() {
        return Boolean.getBoolean(AUTO_RESET_PROPERTY);
    }

    public boolean shouldShutdownAfterAutoReset() {
        return Boolean.getBoolean(AUTO_SHUTDOWN_PROPERTY);
    }

    public WorldConfigRepository getWorldConfigRepository() {
        return this.worldConfigRepository;
    }
}
