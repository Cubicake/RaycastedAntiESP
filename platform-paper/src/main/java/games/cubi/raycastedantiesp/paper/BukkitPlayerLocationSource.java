package games.cubi.raycastedantiesp.paper;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.raycastedantiesp.core.players.PlayerLocatable;
import games.cubi.raycastedantiesp.core.players.PlayerLocatableImpl;
import games.cubi.raycastedantiesp.core.players.PlayerPose;
import games.cubi.raycastedantiesp.core.players.PlayerRegistry;
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPoseChangeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

final class BukkitPlayerLocationSource implements PlayerRegistry.PlayerLocationSource, Listener {
    private final RaycastedAntiESP plugin;

    BukkitPlayerLocationSource(RaycastedAntiESP plugin) {
        this.plugin = plugin;
    }

    @Override
    public PlayerLocatable getLocationSourceFor(PlayerData playerData) {
        return new PlayerLocatableImpl();
    }

    @Override
    public void onSelect() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClientLoadedWorld(PlayerClientLoadedWorldEvent event) {
        Player player = event.getPlayer();
        if (!player.hasMetadata("NPC")) {
            update(player, player.getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        update(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        update(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        update(player, player.getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        update(event.getPlayer(), event.getRespawnLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerPostRespawn(PlayerPostRespawnEvent event) {
        Player player = event.getPlayer();
        update(player, player.getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityPoseChange(EntityPoseChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        PlayerData playerData = PlayerRegistry.get().getPlayerData(player.getUniqueId());
        if (playerData == null) {
            return;
        }
        // Bukkit fires this event before applying the pose and eye height.
        player.getScheduler().run(plugin, task -> update(playerData, player, player.getLocation()), null);
    }

    private static void update(Player player, Location location) {
        PlayerData playerData = PlayerRegistry.get().getPlayerData(player.getUniqueId());
        if (playerData != null) {
            update(playerData, player, location);
        }
    }

    private static void update(PlayerData playerData, Player player, Location location) {
        if (location == null) {
            return;
        }
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        PlayerLocatableImpl playerLocation = (PlayerLocatableImpl) playerData.playerLocation();
        playerLocation.update(world.getUID(), location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch(),
                toPlayerPose(player.getPose()), (float) player.getEyeHeight());
    }

    private static PlayerPose toPlayerPose(Pose pose) {
        return switch (pose) {
            case STANDING -> PlayerPose.STANDING;
            case SNEAKING -> PlayerPose.SNEAKING;
            case SWIMMING -> PlayerPose.SWIMMING;
            case FALL_FLYING -> PlayerPose.FALL_FLYING;
            case SPIN_ATTACK -> PlayerPose.SPIN_ATTACK;
            case SLEEPING -> PlayerPose.SLEEPING;
            case DYING -> PlayerPose.DYING;
            default -> PlayerPose.UNKNOWN;
        };
    }
}
