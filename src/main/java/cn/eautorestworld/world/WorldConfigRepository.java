package cn.eautorestworld.world;

import cn.eautorestworld.EAutoRestWorldPlugin;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class WorldConfigRepository {

    private static final String ACTIVE_WORLD_KEY = "active-world";

    private final EAutoRestWorldPlugin plugin;
    private final Map<String, ManagedWorldConfig> worlds = new LinkedHashMap<>();
    private String activeWorldId;

    public WorldConfigRepository(EAutoRestWorldPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        this.worlds.clear();
        FileConfiguration config = this.plugin.getConfig();
        ConfigurationSection worldsSection = config.getConfigurationSection("worlds");
        if (worldsSection != null && !worldsSection.getKeys(false).isEmpty()) {
            for (String id : worldsSection.getKeys(false)) {
                ConfigurationSection section = worldsSection.getConfigurationSection(id);
                if (section == null) {
                    continue;
                }
                ManagedWorldConfig world = readWorld(id, section);
                this.worlds.put(normalizeId(id), world);
            }
        } else {
            ManagedWorldConfig legacyWorld = new ManagedWorldConfig(
                    "default",
                    config.getString("target-world.name", "ziyuan"),
                    config.getString("lobby-world", "world"),
                    parseEnvironment(config.getString("target-world.environment", "NORMAL")),
                    config.getString("target-world.seed", ""),
                    clamp(config.getInt("schedule.hour", 12), 0, 23),
                    clamp(config.getInt("schedule.minute", 0), 0, 59),
                    config.getDouble("world-border.size", 10000.0D)
            );
            this.worlds.put("default", legacyWorld);
        }

        String configuredActive = normalizeId(config.getString(ACTIVE_WORLD_KEY, "default"));
        if (!this.worlds.containsKey(configuredActive)) {
            configuredActive = this.worlds.keySet().stream().findFirst().orElse("default");
            config.set(ACTIVE_WORLD_KEY, configuredActive);
            saveConfig();
        }
        this.activeWorldId = configuredActive;
    }

    public ManagedWorldConfig getActiveWorld() {
        return this.worlds.get(this.activeWorldId);
    }

    public String getActiveWorldId() {
        return this.activeWorldId;
    }

    public ManagedWorldConfig getWorld(String id) {
        return this.worlds.get(normalizeId(id));
    }

    public Collection<ManagedWorldConfig> getWorlds() {
        return List.copyOf(this.worlds.values());
    }

    public boolean setActiveWorld(String id) {
        String normalized = normalizeId(id);
        if (!this.worlds.containsKey(normalized)) {
            return false;
        }
        this.activeWorldId = normalized;
        this.plugin.getConfig().set(ACTIVE_WORLD_KEY, normalized);
        saveConfig();
        return true;
    }

    public boolean addWorld(String id, String worldName, String lobbyWorld, String environmentName) {
        String normalized = normalizeId(id);
        if (this.worlds.containsKey(normalized)) {
            return false;
        }

        FileConfiguration config = this.plugin.getConfig();
        ManagedWorldConfig active = Objects.requireNonNullElseGet(getActiveWorld(), () -> new ManagedWorldConfig(
                "default", "ziyuan", "world", World.Environment.NORMAL, "", 12, 0, 10000.0D));
        ManagedWorldConfig added = new ManagedWorldConfig(
                normalized,
                worldName,
                lobbyWorld,
                parseEnvironment(environmentName),
                "",
                active.hour(),
                active.minute(),
                active.borderSize()
        );
        this.worlds.put(normalized, added);
        writeWorld(config, added);
        if (this.activeWorldId == null) {
            this.activeWorldId = normalized;
            config.set(ACTIVE_WORLD_KEY, normalized);
        }
        saveConfig();
        return true;
    }

    public boolean removeWorld(String id) {
        String normalized = normalizeId(id);
        ManagedWorldConfig removed = this.worlds.remove(normalized);
        if (removed == null) {
            return false;
        }

        this.plugin.getConfig().set("worlds." + normalized, null);
        if (normalized.equals(this.activeWorldId)) {
            this.activeWorldId = this.worlds.keySet().stream().findFirst().orElse(null);
            this.plugin.getConfig().set(ACTIVE_WORLD_KEY, this.activeWorldId);
        }
        saveConfig();
        return true;
    }

    public boolean updateWorldField(String id, String field, String value) {
        String normalized = normalizeId(id);
        ManagedWorldConfig current = this.worlds.get(normalized);
        if (current == null) {
            return false;
        }

        ManagedWorldConfig updated = switch (field.toLowerCase(Locale.ROOT)) {
            case "world", "worldname", "name" -> new ManagedWorldConfig(
                    current.id(), value, current.lobbyWorld(), current.environment(), current.seed(),
                    current.hour(), current.minute(), current.borderSize());
            case "lobby", "lobbyworld" -> new ManagedWorldConfig(
                    current.id(), current.worldName(), value, current.environment(), current.seed(),
                    current.hour(), current.minute(), current.borderSize());
            case "environment", "env" -> new ManagedWorldConfig(
                    current.id(), current.worldName(), current.lobbyWorld(), parseEnvironment(value), current.seed(),
                    current.hour(), current.minute(), current.borderSize());
            case "seed" -> new ManagedWorldConfig(
                    current.id(), current.worldName(), current.lobbyWorld(), current.environment(), value,
                    current.hour(), current.minute(), current.borderSize());
            case "hour" -> new ManagedWorldConfig(
                    current.id(), current.worldName(), current.lobbyWorld(), current.environment(), current.seed(),
                    clamp(Integer.parseInt(value), 0, 23), current.minute(), current.borderSize());
            case "minute" -> new ManagedWorldConfig(
                    current.id(), current.worldName(), current.lobbyWorld(), current.environment(), current.seed(),
                    current.hour(), clamp(Integer.parseInt(value), 0, 59), current.borderSize());
            case "border", "bordersize" -> new ManagedWorldConfig(
                    current.id(), current.worldName(), current.lobbyWorld(), current.environment(), current.seed(),
                    current.hour(), current.minute(), Double.parseDouble(value));
            default -> null;
        };
        if (updated == null) {
            return false;
        }

        this.worlds.put(normalized, updated);
        writeWorld(this.plugin.getConfig(), updated);
        saveConfig();
        return true;
    }

    public List<String> getFieldNames() {
        List<String> fields = new ArrayList<>();
        fields.add("world");
        fields.add("lobby");
        fields.add("environment");
        fields.add("seed");
        fields.add("hour");
        fields.add("minute");
        fields.add("border");
        return fields;
    }

    private ManagedWorldConfig readWorld(String id, ConfigurationSection section) {
        return new ManagedWorldConfig(
                normalizeId(id),
                section.getString("name", id),
                section.getString("lobby-world", "world"),
                parseEnvironment(section.getString("environment", "NORMAL")),
                section.getString("seed", ""),
                clamp(section.getInt("schedule.hour", 12), 0, 23),
                clamp(section.getInt("schedule.minute", 0), 0, 59),
                section.getDouble("world-border.size", 10000.0D)
        );
    }

    private void writeWorld(FileConfiguration config, ManagedWorldConfig world) {
        String base = "worlds." + world.id();
        config.set(base + ".name", world.worldName());
        config.set(base + ".lobby-world", world.lobbyWorld());
        config.set(base + ".environment", world.environment().name());
        config.set(base + ".seed", world.seed());
        config.set(base + ".schedule.hour", world.hour());
        config.set(base + ".schedule.minute", world.minute());
        config.set(base + ".world-border.size", world.borderSize());
    }

    private void saveConfig() {
        this.plugin.saveConfig();
    }

    private String normalizeId(String id) {
        return Objects.requireNonNullElse(id, "default").trim().toLowerCase(Locale.ROOT);
    }

    private World.Environment parseEnvironment(String value) {
        if (value == null || value.isBlank()) {
            return World.Environment.NORMAL;
        }
        try {
            return World.Environment.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return World.Environment.NORMAL;
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
