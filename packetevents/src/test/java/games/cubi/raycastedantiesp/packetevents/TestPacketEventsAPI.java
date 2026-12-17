/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP.
 * RaycastedAntiESP is free software: you can redistribute it and/or modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.packetevents;

import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.injector.ChannelInjector;
import com.github.retrooper.packetevents.manager.player.PlayerManager;
import com.github.retrooper.packetevents.manager.protocol.ProtocolManager;
import com.github.retrooper.packetevents.manager.server.ServerManager;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.netty.NettyManager;
import io.github.retrooper.packetevents.impl.netty.NettyManagerImpl;

public final class TestPacketEventsAPI extends PacketEventsAPI<Object> {
    private ServerVersion serverVersion = ServerVersion.V_1_21_5;
    private final ServerManager serverManager = () -> serverVersion;
    private final NettyManager nettyManager = new NettyManagerImpl();

    public void setServerVersion(ServerVersion serverVersion) {
        this.serverVersion = serverVersion;
    }

    @Override public void load() {}
    @Override public boolean isLoaded() { return true; }
    @Override public void init() {}
    @Override public boolean isInitialized() { return true; }
    @Override public void terminate() {}
    @Override public boolean isTerminated() { return false; }
    @Override public Object getPlugin() { return this; }
    @Override public ServerManager getServerManager() { return serverManager; }
    @Override public ProtocolManager getProtocolManager() { return null; }
    @Override public PlayerManager getPlayerManager() { return null; }
    @Override public NettyManager getNettyManager() { return nettyManager; }
    @Override public ChannelInjector getInjector() { return null; }
}
