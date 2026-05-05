package cn.eautorestworld.world;

import cn.eautorestworld.EAutoRestWorldPlugin;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import io.papermc.paper.datapack.Datapack;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.scheduler.BukkitTask;

public final class WorldResetManager {

    private static final DateTimeFormatter NEXT_RESET_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final EAutoRestWorldPlugin plugin;
    private final WorldConfigRepository worldConfigRepository;

    private volatile boolean resetting;
    private volatile String lastStartFailureMessage = ChatColor.RED + "World reset is already running.";
    private BukkitTask scheduledResetTask;
    private ZonedDateTime nextResetTime;

    public WorldResetManager(EAutoRestWorldPlugin plugin, WorldConfigRepository worldConfigRepository) {
        this.plugin = plugin;
        this.worldConfigRepository = worldConfigRepository;
    }

    public EAutoRestWorldPlugin getPlugin() {
        return this.plugin;
    }

    public synchronized void reload() {
        this.worldConfigRepository.reload();
        cancelScheduledReset();
        if (this.resetting) {
            this.plugin.getLogger().warning("Reload requested while a reset task is still running.");
            return;
        }
        scheduleNextReset();
    }

    public synchronized void shutdown() {
        cancelScheduledReset();
    }

    public synchronized boolean startReset(CommandSender initiator) {
        if (this.resetting) {
            this.lastStartFailureMessage = getAlreadyRunningMessage();
            return false;
        }

        try {
            validateConfiguration();
        } catch (IllegalStateException exception) {
            this.lastStartFailureMessage = ChatColor.RED
                    + Objects.requireNonNullElse(exception.getMessage(), "Invalid configuration.");
            this.plugin.getLogger().severe(exception.getMessage());
            if (initiator != null) {
                initiator.sendMessage(this.lastStartFailureMessage);
            }
            return false;
        }

        cancelScheduledReset();
        this.resetting = true;
        this.lastStartFailureMessage = null;

        warnIfNonVanillaDatapacks(initiator);
        Bukkit.broadcastMessage(getResetStartedMessage());

        Location lobbySpawn = getLobbySpawnLocation();
        World targetWorld = Bukkit.getWorld(getTargetWorldName());
        if (targetWorld != null) {
            List<Player> players = new ArrayList<>(targetWorld.getPlayers());
            for (Player player : players) {
                player.teleport(lobbySpawn);
                player.sendMessage(getTeleportedMessage());
            }

            if (!Bukkit.unloadWorld(targetWorld, false)) {
                this.resetting = false;
                this.lastStartFailureMessage = getResetFailedMessage();
                scheduleNextReset();
                this.plugin.getLogger().severe("Failed to unload world: " + targetWorld.getName());
                if (initiator != null) {
                    initiator.sendMessage(getResetFailedMessage());
                }
                return false;
            }
        }

        Path containerPath = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
        Path worldPath = containerPath.resolve(getTargetWorldName()).normalize();
        if (!worldPath.startsWith(containerPath)) {
            this.resetting = false;
            this.lastStartFailureMessage = getResetFailedMessage();
            scheduleNextReset();
            this.plugin.getLogger().severe("Unsafe world path detected, aborting delete: " + worldPath);
            if (initiator != null) {
                initiator.sendMessage(getResetFailedMessage());
            }
            return false;
        }

        Bukkit.getScheduler().runTaskAsynchronously(this.plugin, () -> {
            try {
                deleteWorldFolderWithRetry(worldPath);
                Bukkit.getScheduler().runTask(this.plugin, () -> recreateWorld(initiator));
            } catch (IOException | InterruptedException exception) {
                Bukkit.getScheduler().runTask(this.plugin, () -> handleResetFailure(initiator, exception));
            }
        });
        return true;
    }

    public synchronized boolean isResetting() {
        return this.resetting;
    }

    public boolean shouldBlockAccess(Location location) {
        return this.resetting
                && location != null
                && location.getWorld() != null
                && isTargetWorld(location.getWorld().getName());
    }

    public boolean isTargetWorld(String worldName) {
        return getTargetWorldName().equalsIgnoreCase(worldName);
    }

    public String getTargetWorldName() {
        ManagedWorldConfig activeWorld = this.worldConfigRepository.getActiveWorld();
        return activeWorld == null ? "ziyuan" : activeWorld.worldName();
    }

    public String getStatusText() {
        if (this.resetting) {
            return this.plugin.getConfig().getString("placeholder.status-resetting", "resetting");
        }
        return this.plugin.getConfig().getString("placeholder.status-open", "open");
    }

    public String getFormattedNextReset() {
        return getNextResetTime().format(NEXT_RESET_FORMATTER);
    }

    public long getRemainingSeconds() {
        Duration duration = Duration.between(ZonedDateTime.now(ZoneId.systemDefault()), getNextResetTime());
        return Math.max(0L, duration.getSeconds());
    }

    public String getFormattedCountdown() {
        long totalSeconds = getRemainingSeconds();
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }

    public Location getLobbySpawnLocation() {
        ManagedWorldConfig activeWorld = this.worldConfigRepository.getActiveWorld();
        String lobbyWorldName = activeWorld == null ? "world" : activeWorld.lobbyWorld();

        World lobbyWorld = Bukkit.getWorld(lobbyWorldName);
        if (lobbyWorld == null) {
            lobbyWorld = Bukkit.createWorld(new WorldCreator(lobbyWorldName));
        }

        if (lobbyWorld != null) {
            return lobbyWorld.getSpawnLocation();
        }

        List<World> worlds = Bukkit.getWorlds();
        if (worlds.isEmpty()) {
            throw new IllegalStateException("No loaded worlds available for lobby fallback.");
        }
        return worlds.get(0).getSpawnLocation();
    }

    public String getNoEntryMessage() {
        return colorize(this.plugin.getConfig().getString("messages.resetting-entry", "&cWorld is resetting, please wait."));
    }

    public String getAlreadyRunningMessage() {
        return colorize(this.plugin.getConfig().getString("messages.reset-already-running", "&cWorld reset is already running."));
    }

    public String getResetStartedMessage() {
        return colorize(this.plugin.getConfig().getString(
                "messages.reset-started",
                "&6Target world reset started. Entry is temporarily blocked."));
    }

    public String getResetFailedMessage() {
        return colorize(this.plugin.getConfig().getString("messages.reset-failed", "&cWorld reset failed. Check console."));
    }

    public String getTeleportedMessage() {
        return colorize(this.plugin.getConfig().getString(
                "messages.teleported-to-lobby",
                "&eWorld is resetting, you were moved to the lobby."));
    }

    public String getLastStartFailureMessage() {
        return Objects.requireNonNullElse(this.lastStartFailureMessage, getAlreadyRunningMessage());
    }

    public String getDatapackWarningMessage() {
        return colorize(this.plugin.getConfig().getString(
                "messages.datapack-warning",
                "&eDetected enabled non-vanilla datapacks, target world may not generate vanilla terrain."));
    }

    public String colorize(String text) {
        return ChatColor.translateAlternateColorCodes('&', Objects.requireNonNullElse(text, ""));
    }

    private void handleResetFailure(CommandSender initiator, Exception exception) {
        this.resetting = false;
        this.lastStartFailureMessage = getResetFailedMessage();
        scheduleNextReset();
        this.plugin.getLogger().severe("Unexpected error while resetting world: " + exception.getMessage());
        exception.printStackTrace();
        if (initiator != null) {
            initiator.sendMessage(getResetFailedMessage());
        }
    }

    private synchronized void scheduleNextReset() {
        this.nextResetTime = calculateNextResetTime();
        long delayTicks = Math.max(
                1L,
                (Duration.between(ZonedDateTime.now(ZoneId.systemDefault()), this.nextResetTime).toMillis() + 49L) / 50L);
        this.scheduledResetTask = Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            this.scheduledResetTask = null;
            boolean started = startReset(Bukkit.getConsoleSender());
            if (!started) {
                scheduleNextReset();
            }
        }, delayTicks);
        this.plugin.getLogger().info("Next world reset time: " + getFormattedNextReset());
    }

    private synchronized void cancelScheduledReset() {
        if (this.scheduledResetTask != null) {
            this.scheduledResetTask.cancel();
            this.scheduledResetTask = null;
        }
        this.nextResetTime = null;
    }

    private ZonedDateTime getNextResetTime() {
        if (this.nextResetTime == null) {
            this.nextResetTime = calculateNextResetTime();
        }
        return this.nextResetTime;
    }

    private ZonedDateTime calculateNextResetTime() {
        ManagedWorldConfig activeWorld = this.worldConfigRepository.getActiveWorld();
        int hour = activeWorld == null ? 12 : activeWorld.hour();
        int minute = activeWorld == null ? 0 : activeWorld.minute();

        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        ZonedDateTime next = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0);
        if (!next.isAfter(now)) {
            next = next.plusDays(1);
        }
        return next;
    }

    private void recreateWorld(CommandSender initiator) {
        try {
            ManagedWorldConfig activeWorld = this.worldConfigRepository.getActiveWorld();
            WorldCreator creator = new WorldCreator(getTargetWorldName());
            creator.environment(activeWorld == null ? World.Environment.NORMAL : activeWorld.environment());
            creator.type(WorldType.NORMAL);
            creator.generateStructures(true);
            creator.generator((ChunkGenerator) null);
            creator.biomeProvider((BiomeProvider) null);

            String seedText = activeWorld == null ? "" : activeWorld.seed();
            if (seedText != null && !seedText.isBlank()) {
                creator.seed(Long.parseLong(seedText.trim()));
            }

            World world = creator.createWorld();
            if (world == null) {
                throw new IllegalStateException("Bukkit.createWorld returned null.");
            }

            WorldBorder border = world.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(activeWorld == null ? 10000.0D : activeWorld.borderSize());
            applyGameRules(world);

            this.resetting = false;
            this.lastStartFailureMessage = null;
            scheduleNextReset();

            String finishedMessage = colorize(this.plugin.getConfig().getString(
                    "messages.reset-finished",
                    "&aTarget world reset completed."));
            Bukkit.broadcastMessage(finishedMessage);
            if (initiator != null) {
                initiator.sendMessage(finishedMessage);
            }
        } catch (Exception exception) {
            handleResetFailure(initiator, exception);
        }
    }

    private void validateConfiguration() {
        ManagedWorldConfig activeWorld = this.worldConfigRepository.getActiveWorld();
        String lobbyWorld = activeWorld == null ? "world" : activeWorld.lobbyWorld();
        if (getTargetWorldName().equalsIgnoreCase(lobbyWorld)) {
            throw new IllegalStateException("target-world.name cannot be the same as lobby-world.");
        }
    }

    private void warnIfNonVanillaDatapacks(CommandSender initiator) {
        if (!this.plugin.getConfig().getBoolean("datapack-check.warn-non-vanilla", true)) {
            return;
        }

        Collection<Datapack> enabledPacks = this.plugin.getServer().getDatapackManager().getEnabledPacks();
        List<Datapack> nonVanillaPacks = enabledPacks.stream()
                .filter(pack -> !"vanilla".equalsIgnoreCase(pack.getName()))
                .toList();
        if (nonVanillaPacks.isEmpty()) {
            return;
        }

        String packNames = nonVanillaPacks.stream()
                .map(Datapack::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
        this.plugin.getLogger().warning("检测到已启用的非原版数据包，目标世界可能不会生成纯原版地形: " + packNames);
        if (initiator != null) {
            initiator.sendMessage(getDatapackWarningMessage());
            initiator.sendMessage(ChatColor.YELLOW + "已启用数据包: " + packNames);
        }
    }

    private void applyGameRules(World world) {
        boolean keepInventory = this.plugin.getConfig().getBoolean("gamerules.keep-inventory", true);
        world.setGameRule(GameRule.KEEP_INVENTORY, keepInventory);

        Map<String, Object> values = this.plugin.getConfig().getConfigurationSection("gamerules") == null
                ? Map.of()
                : this.plugin.getConfig().getConfigurationSection("gamerules").getValues(false);
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            if ("keep-inventory".equalsIgnoreCase(key)) {
                continue;
            }

            String gameruleName = key.replace('-', '_').toUpperCase(Locale.ROOT);
            GameRule<?> rule = GameRule.getByName(gameruleName);
            if (rule == null) {
                this.plugin.getLogger().warning("未知游戏规则，已跳过: " + key);
                continue;
            }

            Object value = entry.getValue();
            if (value instanceof Boolean booleanValue) {
                applyGameRule(world, rule, booleanValue);
                continue;
            }
            if (value instanceof Number numberValue) {
                applyGameRule(world, rule, numberValue.intValue());
                continue;
            }

            this.plugin.getLogger().warning("游戏规则值类型不支持，已跳过: " + key + "=" + value);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void applyGameRule(World world, GameRule<?> rule, T value) {
        world.setGameRule((GameRule<T>) rule, value);
    }

    private World.Environment parseEnvironment(String value) {
        if (value == null || value.isBlank()) {
            return World.Environment.NORMAL;
        }
        try {
            return World.Environment.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            this.plugin.getLogger().warning("Invalid world environment, falling back to NORMAL: " + value);
            return World.Environment.NORMAL;
        }
    }

    private void deleteWorldFolderWithRetry(Path worldPath) throws IOException, InterruptedException {
        if (!Files.exists(worldPath)) {
            return;
        }

        IOException lastException = null;
        for (int attempt = 1; attempt <= 10; attempt++) {
            try {
                deleteWorldFolder(worldPath);
                return;
            } catch (IOException exception) {
                lastException = exception;
                if (attempt == 10) {
                    break;
                }
                Thread.sleep(500L);
            }
        }

        if (lastException != null) {
            throw lastException;
        }
    }

    private void deleteWorldFolder(Path worldPath) throws IOException {
        Files.walkFileTree(worldPath, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) {
                    throw exc;
                }
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
