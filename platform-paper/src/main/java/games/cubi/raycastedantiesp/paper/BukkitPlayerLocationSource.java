package games.cubi.raycastedantiesp.paper;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.raycastedantiesp.core.players.PlayerLocatable;
import games.cubi.raycastedantiesp.core.players.PlayerLocatableImpl;
import games.cubi.raycastedantiesp.core.players.PlayerPose;
import games.cubi.raycastedantiesp.core.players.PlayerRegistry;
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPoseChangeEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BukkitPlayerLocationSource implements PlayerRegistry.PlayerLocationSource, Listener {
    private final Plugin plugin;
    private final Map<PlayerData, Player> mountedPlayers = new ConcurrentHashMap<>();
    private final Location paperMountedLocation = new Location(null, 0, 0, 0);

    public BukkitPlayerLocationSource(Plugin plugin) {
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

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClientLoadedWorld(PlayerClientLoadedWorldEvent event) {
        Player player = event.getPlayer();
        if (player.hasMetadata("NPC")) {
            return;
        }
        PlayerData playerData = PlayerRegistry.get().getPlayerData(player.getUniqueId());
        if (playerData == null) {
            return;
        }
        update(playerData, player, player.getLocation());
        if (player.isInsideVehicle()) { // "inside" vehicle sounds weird who named this api
            startMountedUpdates(player, playerData);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        // A driver's move event can report the vehicle's location.
        if (!player.isInsideVehicle()) {
            update(player, event.getTo());
        }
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityMount(EntityMountEvent event) {
        if (event.getEntity() instanceof Player player) {
            PlayerData playerData = PlayerRegistry.get().getPlayerData(player.getUniqueId());
            if (playerData != null) {
                startMountedUpdates(player, playerData);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onServerTickEnd(ServerTickEndEvent event) {
        if (RaycastedAntiESP.isFolia) {
            return;
        }
        // Paper moves riders to their seat positions during the world tick.
        mountedPlayers.forEach((playerData, player) -> {
            if (!sampleMountedPlayer(playerData, player, paperMountedLocation)) {
                mountedPlayers.remove(playerData);
            }
        });
    }

    private void startMountedUpdates(Player player, PlayerData playerData) {
        if (mountedPlayers.putIfAbsent(playerData, player) != null || !RaycastedAntiESP.isFolia) {
            return;
        }
        ScheduledTask scheduled = null;
        try {
            Location location = new Location(null, 0, 0, 0);
            // The mount event precedes attachment. The entity scheduler starts on the next tick and follows the player on Folia.
            scheduled = player.getScheduler().runAtFixedRate(plugin, task -> {
                if (!sampleMountedPlayer(playerData, player, location)) {
                    task.cancel();
                    mountedPlayers.remove(playerData);
                }
            }, () -> mountedPlayers.remove(playerData), 1, 1);
        } finally {
            if (scheduled == null) {
                mountedPlayers.remove(playerData);
            }
        }
    }

    private boolean sampleMountedPlayer(PlayerData playerData, Player player, Location location) {
        if (!playerData.isConnected()) {
            return false;
        }
        // Sample once more after dismount before ending mounted tracking.
        update(playerData, player, player.getLocation(location)); // player#getLocation() allocates an object, this reuses the one paperMountedLocation object
        return player.isInsideVehicle();
    }

    /** Publish a sample from a platform-specific event on the player's owning thread. */
    protected final void update(Player player, Location location) {
        PlayerData playerData = PlayerRegistry.get().getPlayerData(player.getUniqueId());
        if (playerData != null) {
            update(playerData, player, location);
        }
    }

    /** Convert a server sample to the coordinates seen in packets. Do not mutate the supplied location. */
    protected Location toClientLocation(Player player, Location location) {
        return location;
    }

    private void update(PlayerData playerData, Player player, Location location) {
        if (location == null) {
            return;
        }
        World world = location.getWorld();
        if (world == null) {
            return;
        }
        location = toClientLocation(player, location);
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
