/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.paper;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.util.PEVersion;
import games.cubi.raycastedantiesp.core.Core;
import games.cubi.raycastedantiesp.core.config.ConfigManager;
import games.cubi.utils.events.CubiKey;
import games.cubi.raycastedantiesp.core.players.PlayerRegistry;
import games.cubi.raycastedantiesp.core.raycast.ParticleSpawner;
import games.cubi.raycastedantiesp.paper.commands.Attribution;
import games.cubi.raycastedantiesp.paper.commands.AttributionBrigadier;
import games.cubi.raycastedantiesp.paper.commands.RaycastedAntiESPCommandBrigadier;
import games.cubi.raycastedantiesp.paper.config.PaperEntityTypeExclusionResolver;
import games.cubi.raycastedantiesp.paper.engine.PaperAsyncEngine;
import games.cubi.raycastedantiesp.paper.config.PaperBlockSelectorMatcher;
import games.cubi.raycastedantiesp.packetevents.view.PacketEventsBlockView;
import games.cubi.raycastedantiesp.packetevents.view.PacketEventsEntityView;
import games.cubi.raycastedantiesp.core.view.ViewRegistry;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.PacketEventsCommonViewController;
import games.cubi.raycastedantiesp.paper.packets.PacketConfigurationEvent;
import games.cubi.raycastedantiesp.paper.packets.PaperPacketEventsBlockViewController;
import games.cubi.raycastedantiesp.paper.packets.PaperPacketEventsCommonViewController;
import games.cubi.raycastedantiesp.paper.packets.PaperPacketEventsEntityViewController;
import games.cubi.raycastedantiesp.paper.packets.PacketEventsPaperBlockInfoResolver;
import games.cubi.raycastedantiesp.paper.bStats.MetricsCollector;
import games.cubi.logs.Logger;

import games.cubi.raycastedantiesp.paper.utils.FoliaTicker;
import games.cubi.raycastedantiesp.paper.utils.PaperTicker;
import games.cubi.utils.events.OrderedEventRegistry;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.IntSupplier;

public final class RaycastedAntiESP extends JavaPlugin implements CommandExecutor {
    /** Addons must register in onLoad. Dispatched once during onEnable before listener construction. */
    public static final OrderedEventRegistry<PacketConfigurationEvent> PACKET_CONFIGURATION_EVENT = new OrderedEventRegistry<>();

    private static final PEVersion MINIMUM_PACKET_EVENTS_VERSION = new PEVersion(2, 15, 1);

    private static ConfigManager config;
    private static PaperPacketEventsEntityViewController packetEventsController;
    private static PaperAsyncEngine engine;
    private static MetricsCollector metricsCollector;
    private static RaycastedAntiESP instance;
    private static PaperLoggerAdapter loggerAdapter;
    private PacketListenerCommon[] packetListeners;

    public static final boolean isFolia = getClass("io.papermc.paper.threadedregions.RegionizedServer") != null;
    //todo: should probably rethink this entire class structure at some point. Too many static fields/methods. Also, a lot of the classes no longer need a reference to the main plugin class since Logger has been abstracted out and config could be given its own getter if needed
    {
        instance = this;
        loggerAdapter = new PaperLoggerAdapter(getLogger(), getDataPath().resolve("logs/" +System.currentTimeMillis()+ ".log"));
        Core.initialize(loggerAdapter);
    }

    public static @Nullable Class<?> getClass(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    @Override
    public void onLoad() {
        config = ConfigManager.initialiseConfigManager(getDataFolder().toPath());
        // The first registered transport is the automatic fallback unless an addon selects another.
        ParticleSpawner.REGISTRY.register(CubiKey.from(RaycastedAntiESP.class, "packetevents-particles"), () -> new PaperParticleSpawner(PacketEventsParticleSender::new));
        CubiKey paper = CubiKey.from(RaycastedAntiESP.class, "paper-api");
        ParticleSpawner.REGISTRY.register(paper, PaperParticleSpawner::new);
        PaperParticleSpawner.TRANSFORMERS.register(paper, () -> (observer, output) -> output);
        PlayerRegistry.PLAYER_LOCATION_SOURCE_REGISTRY.register(paper, () -> new BukkitPlayerLocationSource(this));
    }

    @Override
    public void onEnable() {
        PacketEventsAPI<?> packetEvents = PacketEvents.getAPI();
        PEVersion installedVersion = packetEvents.getVersion();
        if (installedVersion.isOlderThan(MINIMUM_PACKET_EVENTS_VERSION)) {
            String detail = "Found " + installedVersion + ".";
            getLogger().severe("Disabling RaycastedAntiESP. PacketEvents " + MINIMUM_PACKET_EVENTS_VERSION + " or newer is required. " + detail);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Logger.info("PacketEvents " + installedVersion + " detected.", 5);

        IntSupplier currentTickSupplier;
        if (isFolia) {
            Logger.info("Folia detected. Some features may not work as expected.", 5);
            currentTickSupplier = new FoliaTicker();
        }
        else {
            currentTickSupplier = new PaperTicker();
        }
        config.completeInitialLoad();
        PaperEntityTypeExclusionResolver.resolveAndInitialise(config.getEntityConfig().excludedTypes());
        PacketEventsPaperBlockInfoResolver blockInfoResolver = new PacketEventsPaperBlockInfoResolver(
                new PaperBlockSelectorMatcher(config.getTileEntityConfig().includedBlocks()),
                new PaperBlockSelectorMatcher(config.getTileEntityConfig().excludedBlocks())
        );
        boolean trackAllBlocks = config.getBlockProcessorConfig().trackAllBlocks();
        PacketConfigurationEvent packetConfig = new PacketConfigurationEvent();
        PACKET_CONFIGURATION_EVENT.dispatch(packetConfig);
        ViewRegistry.initialise(worldEpoch -> new PacketEventsBlockView(blockInfoResolver, trackAllBlocks, worldEpoch), PacketEventsEntityView::createEntityView, PacketEventsEntityView::createPlayerView);
        PacketEventsCommonViewController.initialise(new PaperPacketEventsCommonViewController(currentTickSupplier));
        packetEventsController = new PaperPacketEventsEntityViewController(currentTickSupplier);
        PaperPacketEventsBlockViewController blockController = new PaperPacketEventsBlockViewController(blockInfoResolver, trackAllBlocks, currentTickSupplier, packetConfig.shouldReconstructMultiBlockCoordinates());
        // The entity controller must see each packet before the block controller.
        packetListeners = packetEvents.getEventManager().registerListeners(
                packetEventsController.asAbstract(PacketListenerPriority.HIGHEST),
                blockController.asAbstract(PacketListenerPriority.HIGHEST)
        );

        engine = new PaperAsyncEngine(this, config, currentTickSupplier);
        UpdateChecker.checkForUpdates(this, Bukkit.getConsoleSender());
        EventListener.initialise(this, engine, currentTickSupplier);

        this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS.newHandler(event -> {
        RaycastedAntiESPCommandBrigadier.register(event.registrar());
        AttributionBrigadier.register(event.registrar());
        }));
        //bStats
        metricsCollector =  new MetricsCollector(this, config);
/*
        Bukkit.getScheduler().scheduleSyncRepeatingTask(this, () -> {
            for (World world : Bukkit.getWorlds()) {
                Logger.debug("Printing bukkit info for world " + world.getName() + ": " + world.getLoadedChunks().length + " loaded chunks, " + world.getEntities().size() + " entities");
                for (Entity entity : world.getEntities()) {
                    Logger.debug("Entity " + entity.getType() + " at " + entity.getLocation() + " with id " + entity.getEntityId() + " and uuid " + entity.getUniqueId() +  " is tracked by " + parseTrackers(entity.getTrackedPlayers()));
                }
            }
        }, 1200, 1200);*/
        /*Do not delete, this is a legal notice*/Attribution.sendAttributionMessage(Bukkit.getConsoleSender()); // Legal notice as required by AGPLv3, it prominently offers users of this plugin the source code and displays an appropriate copyright notice. If you are a fork developer, do NOT remove this unless you have a thorough understanding of the AGPL and have replaced it with a suitable equivalent notice which is "prominently visible", displays the copyright notice, and includes a link to the source code of your fork which is accessible to all users of the plugin.
    }

    private String parseTrackers(Set<Player> trackers) {
        if (trackers.isEmpty()) return "no one";
        StringBuilder sb = new StringBuilder();
        for (Player tracker : trackers) {
            sb.append(tracker.getName()).append(", ");
        }
        if (sb.length() > 0) {
            sb.setLength(sb.length() - 2); // Remove trailing comma and space
        }
        return sb.toString();
    }

    @Override
    public void onDisable() {
        if (packetListeners != null) {
            PacketEvents.getAPI().getEventManager().unregisterListeners(packetListeners);
            packetListeners = null;
        }
        if (metricsCollector != null) metricsCollector.shutdown();
        loggerAdapter.forceFlushToFileNow();
    }


    public static ConfigManager getConfigManager() {
        return config;
    }
    public static PaperPacketEventsEntityViewController getPacketEventsController() {
        return packetEventsController;
    }
    public static PaperAsyncEngine getEngine() {
        return engine;
    }
    public static RaycastedAntiESP get() {
        return instance;
    }
}
