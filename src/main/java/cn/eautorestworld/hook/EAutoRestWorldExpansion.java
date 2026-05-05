package cn.eautorestworld.hook;

import cn.eautorestworld.EAutoRestWorldPlugin;
import cn.eautorestworld.world.WorldResetManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class EAutoRestWorldExpansion extends PlaceholderExpansion {

    private final WorldResetManager worldResetManager;
    private final EAutoRestWorldPlugin plugin;

    public EAutoRestWorldExpansion(WorldResetManager worldResetManager, EAutoRestWorldPlugin plugin) {
        this.worldResetManager = worldResetManager;
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "eautorestworld";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Codex";
    }

    @Override
    public @NotNull String getVersion() {
        return this.plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        return switch (params.toLowerCase()) {
            case "countdown" -> this.worldResetManager.getFormattedCountdown();
            case "next_reset" -> this.worldResetManager.getFormattedNextReset();
            case "status" -> this.worldResetManager.getStatusText();
            case "seconds" -> String.valueOf(this.worldResetManager.getRemainingSeconds());
            case "target_world" -> this.worldResetManager.getTargetWorldName();
            default -> null;
        };
    }
}
