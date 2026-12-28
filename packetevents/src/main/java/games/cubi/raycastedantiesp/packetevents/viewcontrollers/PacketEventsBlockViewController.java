/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.packetevents.viewcontrollers;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import games.cubi.locatables.api.BlockSpatial;
import games.cubi.locatables.implementations.ImmutableBlockSpatialImpl;
import games.cubi.locatables.implementations.MutableBlockSpatialImpl;
import games.cubi.logs.Logger;
import games.cubi.raycastedantiesp.core.chunks.BlockInfoResolver;
import games.cubi.raycastedantiesp.core.config.ConfigManager;
import games.cubi.raycastedantiesp.core.config.raycast.TileEntityConfig;
import games.cubi.raycastedantiesp.core.tracked.NettyTileEntity;
import games.cubi.raycastedantiesp.core.tracked.TrackedTileEntity;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.raycastedantiesp.core.players.PlayerLocatable;
import games.cubi.raycastedantiesp.core.players.PlayerRegistry;
import games.cubi.raycastedantiesp.core.view.BlockView;
import games.cubi.raycastedantiesp.core.view.TransitionType;
import games.cubi.raycastedantiesp.packetevents.replaydata.PacketEventsTileEntityReplayData;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.chunkparser.BlockChunkParser;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.chunkparser.ChunkParser;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.chunkparser.NonMutatingBlockChunkParser;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.chunkparser.NonMutatingOcclusionChunkParser;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.chunkparser.OcclusionChunkParser;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

public abstract class PacketEventsBlockViewController implements PacketListener {
    private final BlockInfoResolver blockInfoResolver;
    private final ChunkParser mutatingChunkParser;
    private final ChunkParser nonMutatingChunkParser;
    private final IntSupplier currentTickSupplier;
    private final PacketEventsCommonViewController common;
    private final boolean reconstructMultiBlockCoordinates;
    private TileEntityConfig tileEntityConfig = null;

    protected PacketEventsBlockViewController(BlockInfoResolver blockInfoResolver, boolean trackAllBlocks, IntSupplier currentTickSupplier, boolean reconstructMultiBlockCoordinates) {
        this.reconstructMultiBlockCoordinates = reconstructMultiBlockCoordinates;
        this.blockInfoResolver = blockInfoResolver;
        this.currentTickSupplier = currentTickSupplier;
        common = PacketEventsCommonViewController.get(currentTickSupplier);
        if (false/*trackAllBlocks*/) {
            mutatingChunkParser = new BlockChunkParser(blockInfoResolver);
            nonMutatingChunkParser = new NonMutatingBlockChunkParser(blockInfoResolver);
        } else {
            mutatingChunkParser = new OcclusionChunkParser(blockInfoResolver);
            nonMutatingChunkParser = new NonMutatingOcclusionChunkParser(blockInfoResolver);
        }
    }

    protected abstract IntUnaryOperator getHiddenBlockIds(User viewer);

    @Override
    public void onPacketSend(PacketSendEvent event) {
        UUID viewerUUID = event.getUser().getUUID();
        if (viewerUUID == null) {
            return;
        }

        if (!(ConfigManager.get().getTileEntityConfig() == tileEntityConfig)) {
            tileEntityConfig = ConfigManager.get().getTileEntityConfig();
        }

        PlayerData playerData = PlayerRegistry.get().getPlayerData(viewerUUID);
        if (playerData == null) {
            return;
        }

        UUID world = common.resolvePacketWorld(playerData, event.getUser());
        int currentTick = currentTickSupplier.getAsInt();
        boolean tileChecksEnabled = tileEntityConfig.enabled();
        BlockView blockView = playerData.blockView();
        blockView.applyTileEntityCheckMode(tileChecksEnabled, currentTick,
                tileEntity -> sendTileEntityVisibilityRepair(event.getUser(), tileEntity));

        handleBlockPackets(event, event.getUser(), playerData, world, tileChecksEnabled);

        // The entity controller is guaranteed to have run first, so it is safe to assume this var is accurate.
        if (blockView.hasPendingTransitions() && !playerData.nettyData().packetsAreWithinBundle) {
            User viewer = event.getUser();
            event.getTasksAfterSend().add(() -> processTileEntityTransitions(viewer, playerData));
        }
    }

    private void handleBlockPackets(PacketSendEvent event, User viewer, PlayerData playerData, UUID world, boolean tileChecksEnabled) {
        if (world == null) {
            return;
        }

        BlockView blockView = playerData.blockView();

        if (event.getPacketType() == PacketType.Play.Server.UNLOAD_CHUNK) {
            WrapperPlayServerUnloadChunk packet = new WrapperPlayServerUnloadChunk(event);
            removeChunk(packet, blockView, world);
        } else if (event.getPacketType() == PacketType.Play.Server.BLOCK_CHANGE) {
            WrapperPlayServerBlockChange packet = new WrapperPlayServerBlockChange(event);
            handleSingleBlockChange(event, viewer, playerData, world, packet, tileChecksEnabled);
        } else if (event.getPacketType() == PacketType.Play.Server.MULTI_BLOCK_CHANGE) {
            WrapperPlayServerMultiBlockChange packet = new WrapperPlayServerMultiBlockChange(event);
            handleMultiBlockChange(event, blockView, world, packet, playerData.playerLocation(), tileChecksEnabled, getHiddenBlockIds(viewer));
        } else if (event.getPacketType() == PacketType.Play.Server.BLOCK_ENTITY_DATA) {
            WrapperPlayServerBlockEntityData packet = new WrapperPlayServerBlockEntityData(event);
            ImmutableBlockSpatialImpl position = new ImmutableBlockSpatialImpl(packet.getPosition().getX(), packet.getPosition().getY(), packet.getPosition().getZ());
            TrackedTileEntity<PacketEventsTileEntityReplayData> tileEntity = getTrackedTileEntity(blockView, world, position);
            if (tileEntity == null) {
                // This can be triggered by things such as virtual signs
                Logger.warning("Received standalone block entity data for an uncached tile entity. Location: " + world + " " + position.blockX() + "," + position.blockY() + "," + position.blockZ() + ". Data:" + packet.getBlockEntityType().getName() + packet.getNBT(), 7, PacketEventsBlockViewController.class);
                return;
            }
            ensureTileReplayData(tileEntity).setBlockEntityData(packet.getBlockEntityType(), packet.getNBT());
            boolean visible = tileEntity.visible();
            boolean clientVisible = tileEntity.clientVisible();
            if (!visible || !clientVisible) {
                event.setCancelled(true);
                if (!visible && clientVisible) {
                    sendHiddenBlock(viewer, position);
                    tileEntity.setClientVisible(false);
                }
            }
        } else if (event.getPacketType() == PacketType.Play.Server.CHUNK_DATA) {
            WrapperPlayServerChunkData packet = new WrapperPlayServerChunkData(event);
            ChunkParser parser = tileChecksEnabled ? mutatingChunkParser : nonMutatingChunkParser;
            @Nullable Column result = parser.parse(blockView, world, packet.getColumn(),
                    playerData.nettyData().getCurrentWorldMinHeight() >> 4, getHiddenBlockIds(viewer));
            if (result != null) {
                packet.setColumn(result);
                event.markForReEncode(true);
            }

        } else if (event.getPacketType() == PacketType.Play.Server.MAP_CHUNK_BULK) {
            WrapperPlayServerChunkDataBulk packet = new WrapperPlayServerChunkDataBulk(event);
            throw new RuntimeException("I didn't think this packet existed. Please report this to the developer with details on how to reproduce it so it can be implemented");
        }
    }

    private void removeChunk(WrapperPlayServerUnloadChunk packet, BlockView blockView, UUID world) {
        blockView.removeChunk(world, packet.getChunkX(), packet.getChunkZ());
    }

    private void handleMultiBlockChange(PacketSendEvent event, BlockView blockView, UUID world, WrapperPlayServerMultiBlockChange packet, PlayerLocatable playerLocation, boolean tileChecksEnabled,
            IntUnaryOperator hiddenBlockIds) {
        MutableBlockSpatialImpl key = new MutableBlockSpatialImpl(0, 0, 0);
        if (reconstructMultiBlockCoordinates) {
            // PacketEvents can reuse absolute positions decoded before an earlier listener moved the section.
            // The wire format uses the current section and only the low four bits of each coordinate.
            Vector3i section = packet.getChunkPosition();
            int baseX = section.getX() << 4;
            int baseY = section.getY() << 4;
            int baseZ = section.getZ() << 4;
            for (WrapperPlayServerMultiBlockChange.EncodedBlock change : packet.getBlocks()) {
                setSectionBlockPosition(key, change, baseX, baseY, baseZ);
                applyBlockChange(event, blockView, world, key, change, playerLocation, tileChecksEnabled, hiddenBlockIds);
            }
            return;
        }
        for (WrapperPlayServerMultiBlockChange.EncodedBlock change : packet.getBlocks()) {
            key.setBlockPosition(change.getX(), change.getY(), change.getZ());
            applyBlockChange(event, blockView, world, key, change, playerLocation, tileChecksEnabled, hiddenBlockIds);
        }
    }

    static void setSectionBlockPosition(MutableBlockSpatialImpl key, WrapperPlayServerMultiBlockChange.EncodedBlock change, int baseX, int baseY, int baseZ) {
        key.setBlockPosition(baseX | (change.getX() & 15), baseY | (change.getY() & 15), baseZ | (change.getZ() & 15));
    }

    private void applyBlockChange(PacketSendEvent event, BlockView blockView, UUID world, MutableBlockSpatialImpl key,
                                  WrapperPlayServerMultiBlockChange.EncodedBlock change, PlayerLocatable playerLocation, boolean tileChecksEnabled,
                                  IntUnaryOperator hiddenBlockIds) {
        char blockID = (char) change.getBlockId();
        blockView.upsertBlock(world, key.blockX(), key.blockY(), key.blockZ(), blockID);
        if (!blockInfoResolver.isTileEntity(blockID)) {
            blockView.removeTileEntity(world, key);
            return;
        }
        boolean visibleIfNew = !tileChecksEnabled || visibleIfNew(key, playerLocation, world);
        TrackedTileEntity<?> state = blockView.updateOrInsertTileEntity(world, key, blockID, visibleIfNew);
        if (!tileChecksEnabled) {
            blockView.recordOutboundTileEntityVisibility(state, true);
        } else if (state != null) {
            boolean visible = state.visible();
            if (!visible) {
                change.setBlockId(hiddenBlockIds.applyAsInt(key.blockY()));
                event.markForReEncode(true);
            }
            state.setClientVisible(visible);
        }
    }

    private static class MutableVector3i extends Vector3i {
        private int x,y,z;

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getZ() {
            return z;
        }

        public MutableVector3i set(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }
    }

    private final ThreadLocal<MutableVector3i> vector = ThreadLocal.withInitial(MutableVector3i::new);
    private final ThreadLocal<WrapperPlayServerBlockChange> blockChangeWrapper = ThreadLocal.withInitial(() -> new WrapperPlayServerBlockChange(vector.get(), 0));

    private WrapperPlayServerBlockChange getBlockChangeWith(int x, int y, int z, int blockID) {
        MutableVector3i vec = vector.get().set(x,y,z);
        WrapperPlayServerBlockChange change = blockChangeWrapper.get();
        change.setBlockID(blockID);
        change.setBlockPosition(vec);
        return change;
    }

    private void processTileEntityTransitions(User viewer, PlayerData playerData) {
        BlockView blockView = playerData.blockView();
        int worldEpoch = playerData.acquireWorldEpoch();
        blockView.drainTransitions((type, tileEntity, modeToken, transitionWorldEpoch) ->
                processTileEntityTransition(viewer, blockView, worldEpoch, type, tileEntity, modeToken, transitionWorldEpoch));
    }

    private void processTileEntityTransition(User viewer, BlockView blockView, int worldEpoch,
            TransitionType.Tile type, TrackedTileEntity<?> tileEntity, long modeToken, int transitionWorldEpoch) {
        TrackedTileEntity<PacketEventsTileEntityReplayData> state = resolveCurrentTransitionState(tileEntity, transitionWorldEpoch, worldEpoch);
        if (state == null || state.blockID() == 0) {
            return;
        }
        if (!transitionMatchesCurrentVisibility(type, state.visible())) {
            return;
        }
        switch (type) {
            case HIDE -> {
                if (!blockView.isCurrentEnabledTileEntityMode(modeToken)) {
                    state.setVisible(true);
                    state.setLastChecked(TrackedTileEntity.NEVER_CHECKED);
                    return;
                }
                if (state.clientVisible()) {
                    int blockId = getHiddenBlockIds(viewer).applyAsInt(tileEntity.blockY());
                    viewer.writePacketSilently(getBlockChangeWith(tileEntity.blockX(), tileEntity.blockY(), tileEntity.blockZ(), blockId));
                    state.setClientVisible(false);
                }
            }
            case SHOW -> {
                sendTileEntity(viewer, state);
                state.setClientVisible(true);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void sendTileEntityVisibilityRepair(User viewer, TrackedTileEntity<?> tileEntity) {
        TrackedTileEntity<PacketEventsTileEntityReplayData> state = (TrackedTileEntity<PacketEventsTileEntityReplayData>) tileEntity;
        if (state.blockID() != 0) {
            sendTileEntity(viewer, state);
            state.setClientVisible(true);
        }
    }

    private void sendTileEntity(User viewer, TrackedTileEntity<PacketEventsTileEntityReplayData> tileEntity) {
        viewer.writePacketSilently(getBlockChangeWith(tileEntity.blockX(), tileEntity.blockY(), tileEntity.blockZ(), tileEntity.blockID()));

        PacketEventsTileEntityReplayData replayData = ensureTileReplayData(tileEntity);
        if (replayData.blockEntityType() != null && replayData.nbt() != null) {
            viewer.writePacketSilently(buildBlockEntityDataPacket(tileEntity, replayData));
        }
    }

    private void handleSingleBlockChange(PacketSendEvent event, User viewer, PlayerData playerData, UUID world, WrapperPlayServerBlockChange packet, boolean tileChecksEnabled) {
        char blockID = (char) packet.getBlockId();
        boolean tileEntity = blockInfoResolver.isTileEntity(blockID);
        Vector3i position = packet.getBlockPosition();
        ImmutableBlockSpatialImpl location = new ImmutableBlockSpatialImpl(position.getX(), position.getY(), position.getZ());

        playerData.blockView().upsertBlock(world, position.getX(), position.getY(), position.getZ(), blockID);
        if (tileEntity) {
            boolean visibleIfNew = !tileChecksEnabled || visibleIfNew(location, playerData.playerLocation(), world);
            TrackedTileEntity<?> state = playerData.blockView().updateOrInsertTileEntity(world, location, blockID, visibleIfNew);
            if (!tileChecksEnabled) {
                playerData.blockView().recordOutboundTileEntityVisibility(state, true);
            } else if (state != null) {
                boolean visible = state.visible();
                if (!visible) {
                    event.setCancelled(true);
                    sendHiddenBlock(viewer, location);
                }
                state.setClientVisible(visible);
            }
        } else {
            playerData.blockView().removeTileEntity(world, location);
        }
    }

    private void sendHiddenBlock(User viewer, BlockSpatial location) {
        viewer.writePacketSilently(new WrapperPlayServerBlockChange(
                new Vector3i(location.blockX(), location.blockY(), location.blockZ()),
                getHiddenBlockIds(viewer).applyAsInt(location.blockY())
        ));
    }

    private boolean visibleIfNew(BlockSpatial location, PlayerLocatable playerLocation, UUID packetWorld) {
        return tileEntityConfig.enabled() && playerLocation.cameraDistanceSquared(packetWorld, location) <= tileEntityConfig.hideOnSpawnDistanceSquared();
    }

    private WrapperPlayServerBlockEntityData buildBlockEntityDataPacket(BlockSpatial location, PacketEventsTileEntityReplayData replayData) {
        return new WrapperPlayServerBlockEntityData(
                new Vector3i(location.blockX(), location.blockY(), location.blockZ()),
                replayData.blockEntityType(),
                replayData.nbt()
        );
    }

    static boolean transitionMatchesCurrentVisibility(TransitionType.Tile type, boolean visible) {
        return switch (type) {
            case SHOW -> visible;
            case HIDE -> !visible;
        };
    }

    @SuppressWarnings("unchecked")
    private static TrackedTileEntity<PacketEventsTileEntityReplayData> getTrackedTileEntity(BlockView blockView, UUID world, BlockSpatial position) {
        return (TrackedTileEntity<PacketEventsTileEntityReplayData>) blockView.getTrackedTileEntity(world, position);
    }

    @SuppressWarnings("unchecked")
    static @Nullable TrackedTileEntity<PacketEventsTileEntityReplayData> resolveCurrentTransitionState(
            TrackedTileEntity<?> tileEntity, int transitionWorldEpoch, int currentWorldEpoch) {
        if (transitionWorldEpoch != currentWorldEpoch
                || !(tileEntity instanceof NettyTileEntity<?> nettyTileEntity)
                || nettyTileEntity.isRemoved()) {
            return null;
        }
        return (TrackedTileEntity<PacketEventsTileEntityReplayData>) tileEntity;
    }

    private PacketEventsTileEntityReplayData ensureTileReplayData(TrackedTileEntity<PacketEventsTileEntityReplayData> tileEntity) {
        PacketEventsTileEntityReplayData replayData = tileEntity.extraData();
        if (replayData == null) {
            replayData = new PacketEventsTileEntityReplayData();
            tileEntity.setExtraData(replayData);
        }
        return replayData;
    }
}
