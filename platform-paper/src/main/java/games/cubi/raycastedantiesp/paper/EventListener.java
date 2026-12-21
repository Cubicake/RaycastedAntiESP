/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.paper;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.destroystokyo.paper.event.server.ServerTickStartEvent;
import games.cubi.logs.Logger;
import games.cubi.raycastedantiesp.core.Core;
import games.cubi.raycastedantiesp.core.entity.EntityBypassRegistry;
import games.cubi.raycastedantiesp.core.config.ConfigManager;
import games.cubi.raycastedantiesp.core.players.PlayerRegistry;
import games.cubi.raycastedantiesp.paper.engine.PaperAsyncEngine;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.raycastedantiesp.paper.utils.PaperListener;
import games.cubi.raycastedantiesp.core.config.ImplementationSelection;
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.server.ServerLoadEvent;

import java.util.function.IntSupplier;
import java.util.logging.Level;

import static games.cubi.raycastedantiesp.paper.UpdateChecker.checkForUpdates;

public class EventListener extends PaperListener {
    private final RaycastedAntiESP plugin;
    private final PaperAsyncEngine engine;
    private final IntSupplier currentTickSupplier;
    private static EventListener instance = null;

    private EventListener(RaycastedAntiESP plugin, PaperAsyncEngine engine, IntSupplier currentTickSupplier) {
        this.plugin = plugin;
        this.engine = engine;
        this.currentTickSupplier = currentTickSupplier;
    }

    public static EventListener initialise(RaycastedAntiESP plugin, PaperAsyncEngine engine, IntSupplier currentTickSupplier) {
        if (instance == null) {
            instance = new EventListener(plugin, engine, currentTickSupplier);
        }
        return instance;
    }

    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        if (event.getType() != ServerLoadEvent.LoadType.STARTUP) {
            return;
        }
        try {
            Core.getInstance().lateInitialisationLogic();
        } catch (Throwable failure) {
            ImplementationSelection sourceKey = ConfigManager.get().getPlayerLocationSourceConfig().key();
            plugin.getLogger().log(Level.SEVERE, "Failed to select player location source '" + sourceKey + "'. Disabling RaycastedAntiESP.", failure);
            plugin.getServer().getPluginManager().disablePlugin(plugin);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) //Paper ignoreCancelled means "do not run this method if the event is cancelled", not "run even if cancelled"
    public void onEntityRemove(EntityRemoveEvent event) {
        EntityBypassRegistry.markEntityDespawned(event.getEntity().getEntityId());
    }

    @EventHandler(priority = EventPriority.LOWEST) //Runs first
    public void onPlayerJoin(PlayerClientLoadedWorldEvent e) {
        Player player = e.getPlayer();

        if (player.hasMetadata("NPC")) return;

        PlayerData playerData = PlayerRegistry.get().getPlayerData(player.getUniqueId());
        if (playerData == null) {
            Logger.error("Player joined before packet state was registered. Kicking player=" + player.getName() + " uuid=" + player.getUniqueId(), 1, EventListener.class);
            player.kick(MiniMessage.miniMessage().deserialize("RaycastedAntiESP failed to initialise your packet state. Please reconnect. Report this issue to the server you are playing on if you are still unable to join."));
            return;
        }

        if (ConfigManager.get().getUpdateConfig().notifyInGame()
                && player.hasPermission("raycastedantiesp.updatecheck")
                && (currentTickSupplier.getAsInt() - playerData.getJoinTick() < 10)) { //todo: centralise permission strings to prevent issues when perm names are changed
            checkForUpdates(plugin, player);
        }

        boolean hasBypassPermission = player.hasPermission("raycastedantiesp.bypass");
        playerData.setBypassPermission(hasBypassPermission);
    }

    @EventHandler(priority = EventPriority.LOWEST) //Runs first
    public void serverTickStartEvent(ServerTickStartEvent event) {

    }

    @EventHandler(priority = EventPriority.MONITOR) //Runs last
    public void serverTickStopEvent(ServerTickEndEvent event) {
    }
}
