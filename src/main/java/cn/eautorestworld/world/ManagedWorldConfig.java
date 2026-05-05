package cn.eautorestworld.world;

import org.bukkit.World;

public record ManagedWorldConfig(
        String id,
        String worldName,
        String lobbyWorld,
        World.Environment environment,
        String seed,
        int hour,
        int minute,
        double borderSize
) {
}
