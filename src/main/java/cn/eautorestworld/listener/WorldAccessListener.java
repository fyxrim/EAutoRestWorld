package cn.eautorestworld.listener;

import cn.eautorestworld.world.WorldResetManager;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public final class WorldAccessListener implements Listener {

    private final WorldResetManager worldResetManager;

    public WorldAccessListener(WorldResetManager worldResetManager) {
        this.worldResetManager = worldResetManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (this.worldResetManager.shouldBlockAccess(event.getTo())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(this.worldResetManager.getNoEntryMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        if (this.worldResetManager.shouldBlockAccess(event.getTo())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(this.worldResetManager.getNoEntryMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        if (!this.worldResetManager.shouldBlockAccess(event.getRespawnLocation())) {
            return;
        }
        event.setRespawnLocation(this.worldResetManager.getLobbySpawnLocation());
        event.getPlayer().sendMessage(this.worldResetManager.getNoEntryMessage());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!this.worldResetManager.isResetting()) {
            return;
        }
        if (!this.worldResetManager.isTargetWorld(player.getWorld().getName())) {
            return;
        }

        Location safeLocation = this.worldResetManager.getLobbySpawnLocation();
        this.worldResetManager.getPlugin().getServer().getScheduler().runTask(
                this.worldResetManager.getPlugin(),
                () -> {
                    if (player.isOnline()) {
                        player.teleport(safeLocation);
                        player.sendMessage(this.worldResetManager.getNoEntryMessage());
                    }
                });
    }
}
