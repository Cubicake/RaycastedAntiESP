/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.core.view.controller;

import games.cubi.raycastedantiesp.core.config.ConfigManager;
import games.cubi.raycastedantiesp.core.config.raycast.PlayerConfig;
import games.cubi.raycastedantiesp.core.config.raycast.RaycastConfig;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.raycastedantiesp.core.players.PlayerLocatable;
import games.cubi.raycastedantiesp.core.players.PlayerLocatableImpl;
import games.cubi.raycastedantiesp.core.players.PlayerPose;
import games.cubi.raycastedantiesp.core.players.PlayerRegistry;
import games.cubi.raycastedantiesp.core.tracked.NettyEntity;
import games.cubi.raycastedantiesp.core.tracked.TrackedEntity;
import games.cubi.utils.Clearable;
import games.cubi.raycastedantiesp.core.view.BlockView;
import games.cubi.raycastedantiesp.core.view.EntityView;
import games.cubi.raycastedantiesp.core.view.ViewRegistry;
import games.cubi.utils.events.CubiKey;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketEntityViewControllerTest {
    private static final TestController CONTROLLER = new TestController();
    private static final UUID SOURCE_WORLD = UUID.randomUUID();
    private final List<UUID> registeredPlayers = new ArrayList<>();

    @BeforeAll
    static void initialiseViews(@TempDir Path configDirectory) throws IOException {
        CubiKey sourceKey = CubiKey.from(PacketEntityViewControllerTest.class, "test-source");
        Files.writeString(configDirectory.resolve("config.yml"), "location-source:\n  key: " + sourceKey + "\n");
        ConfigManager.initialiseConfigManager(configDirectory).completeInitialLoad();
        PlayerRegistry.PLAYER_LOCATION_SOURCE_REGISTRY.register(sourceKey, () -> new PlayerRegistry.PlayerLocationSource() {
            @Override
            public PlayerLocatable getLocationSourceFor(PlayerData playerData) {
                PlayerLocatableImpl location = new PlayerLocatableImpl();
                location.update(SOURCE_WORLD, 0, 0, 0, 0, 0, PlayerPose.STANDING, 1.62f);
                return location;
            }

            @Override
            public void onSelect() {}
        });
        PlayerRegistry.selectLocationSource();
        ViewRegistry.initialise(
                ignored -> emptyBlockView(),
                ignored -> entityView(false),
                ignored -> entityView(true)
        );
    }

    @Test
    void playerDataKeepsTheLocationFromTheConfiguredSource() {
        UUID playerUUID = UUID.randomUUID();
        registeredPlayers.add(playerUUID);
        PlayerData playerData = PlayerRegistry.get().registerAndGetPlayer(playerUUID, 0, 1, TestEntity::createSelf);

        PlayerLocatable location = playerData.playerLocation();
        assertEquals(SOURCE_WORLD, location.world());
        assertSame(location, playerData.playerLocation());
    }

    @AfterEach
    void unregisterPlayers() {
        for (UUID player : registeredPlayers) {
            PlayerRegistry.get().unregisterPlayer(player);
        }
        registeredPlayers.clear();
    }

    @Test
    void directlyShownSelfVehiclePassengersRemainMountedInReplacementPacket() {
        CONTROLLER.directlyShownEntityIDs.clear();
        CONTROLLER.replacementPassengerPackets.clear();
        UUID playerUUID = UUID.randomUUID();
        registeredPlayers.add(playerUUID);
        PlayerData playerData = PlayerRegistry.get().registerAndGetPlayer(
                playerUUID,
                0,
                1,
                TestEntity::createSelf
        );
        UUID world = UUID.randomUUID();
        playerData.beginWorldTransition();
        playerData.completeWorldTransition(world);

        TestEntity firstPassenger = new TestEntity(playerData, 2, UUID.randomUUID(), false);
        TestEntity secondPassenger = new TestEntity(playerData, 3, UUID.randomUUID(), false);
        @SuppressWarnings("unchecked")
        EntityView<NettyEntity<?>> entityView = (EntityView<NettyEntity<?>>) (EntityView<?>) playerData.entityView();
        for (TestEntity passenger : List.of(firstPassenger, secondPassenger)) {
            passenger.setVisible(false);
            passenger.setClientVisible(false);
            entityView.insertEntity(world, passenger);
        }

        TestEntity self = (TestEntity) playerData.nettyData().getSelfEntity();
        boolean cancelled = CONTROLLER.handleEntityPassengersNow(self, new int[]{2, 3}, playerData, 17);

        assertTrue(cancelled, "the original passenger packet must be suppressed");
        assertEquals(List.of(2, 3), CONTROLLER.directlyShownEntityIDs);
        assertEquals(1, CONTROLLER.replacementPassengerPackets.size());
        assertArrayEquals(new int[]{2, 3}, CONTROLLER.replacementPassengerPackets.get(0));
        for (TestEntity passenger : List.of(firstPassenger, secondPassenger)) {
            assertTrue(passenger.visible(), "direct SHOW must make the passenger engine-visible");
            assertTrue(passenger.clientVisible(), "direct SHOW must make the passenger client-visible");
            assertEquals(1, passenger.vehicleID(), "the passenger must remain attached to the self vehicle");
        }
        assertArrayEquals(new int[]{2, 3}, self.passengerIDs());
    }

    @Test
    @SuppressWarnings("unchecked")
    void rearRiderReceivesDriverFirstEvenIfTheDriverWasHiddenBeforeMounting() {
        CONTROLLER.directlyShownEntityIDs.clear();
        CONTROLLER.replacementPassengerPackets.clear();
        UUID viewer = UUID.randomUUID();
        registeredPlayers.add(viewer);
        PlayerData data = PlayerRegistry.get().registerAndGetPlayer(viewer, 0, 1, TestEntity::createSelf);
        UUID world = UUID.randomUUID();
        data.beginWorldTransition();
        data.completeWorldTransition(world);
        var vehicle = new TestEntity(data, 2, UUID.randomUUID(), true);
        var driver = new TestEntity(data, 3, UUID.randomUUID(), false);
        vehicle.setClientVisible(true);
        driver.setVisible(false);
        driver.setClientVisible(false);
        var vehicles = (EntityView<NettyEntity<?>>) (EntityView<?>) data.entityView();
        var players = (EntityView<NettyEntity<?>>) (EntityView<?>) data.playerView();
        vehicles.insertEntity(world, vehicle);
        players.insertEntity(world, driver);

        assertTrue(CONTROLLER.handleEntityPassengers(vehicle.entityID(), new int[]{3}, data, 16));
        assertTrue(CONTROLLER.directlyShownEntityIDs.isEmpty());
        assertArrayEquals(new int[0], CONTROLLER.replacementPassengerPackets.getLast());

        assertFalse(CONTROLLER.handleEntityPassengers(vehicle.entityID(), new int[]{3, 1}, data, 17));
        assertEquals(List.of(3), CONTROLLER.directlyShownEntityIDs);
        assertArrayEquals(new int[]{3, 1}, vehicle.passengerIDs());
        assertEquals(1, CONTROLLER.replacementPassengerPackets.size());
        assertTrue(driver.clientVisible());
        assertEquals(vehicle.entityID(), data.nettyData().getSelfEntity().vehicleID());

        assertFalse(CONTROLLER.handleEntityPassengers(vehicle.entityID(), new int[]{3}, data, 18));
        assertEquals(NettyEntity.NO_VEHICLE, data.nettyData().getSelfEntity().vehicleID());
    }

    private static EntityView<?> entityView(boolean playerView) {
        Map<Integer, TrackedEntity<?>> entitiesByID = new HashMap<>();
        Map<UUID, TrackedEntity<?>> entitiesByUUID = new HashMap<>();
        return (EntityView<?>) Proxy.newProxyInstance(
                PacketEntityViewControllerTest.class.getClassLoader(),
                new Class[]{EntityView.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "insertEntity" -> {
                        TrackedEntity<?> entity = (TrackedEntity<?>) args[1];
                        entitiesByID.put(entity.entityID(), entity);
                        entitiesByUUID.put(entity.entityUUID(), entity);
                        yield null;
                    }
                    case "removeEntity" -> {
                        int entityID = (Integer) args[0];
                        TrackedEntity<?> removed = entitiesByID.remove(entityID);
                        if (removed != null) {
                            entitiesByUUID.remove(removed.entityUUID());
                        }
                        yield null;
                    }
                    case "getEntity" -> args[0] instanceof Integer
                            ? entitiesByID.get(args[0])
                            : entitiesByUUID.get(args[0]);
                    case "exists" -> args[0] instanceof Integer
                            ? entitiesByID.containsKey(args[0])
                            : entitiesByUUID.containsKey(args[0]);
                    case "size" -> entitiesByID.size();
                    case "getKnownEntities" -> List.copyOf(entitiesByUUID.keySet());
                    case "getKnownEntityIDs" -> entitiesByID.keySet().stream().mapToInt(Integer::intValue).toArray();
                    case "getEntityID" -> {
                        TrackedEntity<?> entity = entitiesByUUID.get(args[0]);
                        yield entity == null ? -1 : entity.entityID();
                    }
                    case "getPosition" -> entitiesByUUID.get(args[0]);
                    case "isVisible" -> {
                        TrackedEntity<?> entity = args[0] instanceof Integer
                                ? entitiesByID.get(args[0])
                                : entitiesByUUID.get(args[0]);
                        yield entity == null || entity.visible();
                    }
                    case "recordDirectVisibility", "setVisibility" -> {
                        NettyEntity<?> entity = (NettyEntity<?>) args[0];
                        boolean current = entitiesByUUID.get(entity.entityUUID()) == entity && !entity.isSelfEntity();
                        if (current) {
                            entity.setVisible((Boolean) args[1]);
                            entity.setLastChecked((Integer) args[2]);
                        }
                        yield method.getName().equals("recordDirectVisibility") ? current : null;
                    }
                    case "forEachNeedingRecheck", "forEachNeedingRecheckEntity" -> 0;
                    case "hasPendingTransitions" -> false;
                    case "flushPendingTransitions", "drainTransitions", "clear" -> null;
                    case "isPlayerView" -> playerView;
                    case "getStringDataForDebugging" -> "test";
                    case "toString" -> "TestEntityView";
                    default -> defaultValue(method.getReturnType());
                }
        );
    }

    private static BlockView emptyBlockView() {
        return (BlockView) Proxy.newProxyInstance(
                PacketEntityViewControllerTest.class.getClassLoader(),
                new Class[]{BlockView.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "toString" -> "TestBlockView";
                    default -> defaultValue(method.getReturnType());
                }
        );
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0F;
        }
        if (returnType == double.class) {
            return 0D;
        }
        if (returnType == byte.class) {
            return (byte) 0;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == char.class) {
            return (char) 0;
        }
        return 0;
    }

    private static final class TestController extends PacketEntityViewController<Void> {
        private final List<Integer> directlyShownEntityIDs = new ArrayList<>();
        private final List<int[]> replacementPassengerPackets = new ArrayList<>();

        @Override
        protected RaycastConfig getCorrectConfig(EntityView<?> view) {
            return PlayerConfig.DEFAULT;
        }

        @Override
        protected NettyEntity<?> createSelfEntity(PlayerData ownData, int entityID, UUID playerUUID) {
            return TestEntity.createSelf(ownData, entityID, playerUUID);
        }

        @Override
        protected NettyEntity<?> processEntitySpawn(PlayerData playerData, Void packet, UUID world, int currentTick) {
            return null;
        }

        @Override
        protected void processDirectEntityShow(PlayerData playerData, EntityView<?> view, NettyEntity<?> entity, int worldEpoch) {
            directlyShownEntityIDs.add(entity.entityID());
            entity.setClientVisible(true);
        }

        @Override
        protected void sendEntityPassengerPacket(int vehicle, IntArrayList passengers, PlayerData playerData) {
            replacementPassengerPackets.add(passengers.toIntArray());
        }

        @Override
        protected int processRelativeMovePacket(Void packet, PlayerData playerData, int currentTick) {
            return -1;
        }

        @Override
        protected int processRelativeMoveAndRotationPacket(Void packet, PlayerData playerData, int currentTick) {
            return -1;
        }

        @Override
        protected int processTeleportPacket(Void packet, PlayerData playerData, int currentTick) {
            return -1;
        }

        @Override
        protected int processPositionSyncPacket(Void packet, PlayerData playerData, int currentTick) {
            return -1;
        }

        @Override
        protected void processTrackedMetadata(Void packet, NettyEntity<?> entity) {}

        @Override
        protected void cachePacket(Void packet, int entityID, PlayerData playerData, int currentTick) {}

        @Override
        protected int processRotationPacket(Void packet, PlayerData playerData, int currentTick) {
            return -1;
        }

        @Override
        protected int processHeadLookPacket(Void packet, PlayerData playerData, int currentTick) {
            return -1;
        }

        @Override
        protected int processEntityVelocityPacket(Void packet, PlayerData playerData, int currentTick) {
            return -1;
        }

        @Override
        protected void insertEntityToPlayerView(NettyEntity<?> entity, PlayerData playerData, UUID world) {}

        @Override
        protected void insertEntityToEntityView(NettyEntity<?> entity, PlayerData playerData, UUID world) {}
    }

    private static final class TestEntity extends NettyEntity<Clearable> {
        private static final Clearable EMPTY_REPLAY_DATA = () -> {};

        private TestEntity(PlayerData owningPlayer, int entityID, UUID entityUUID) {
            super(owningPlayer, entityID, entityUUID, EMPTY_REPLAY_DATA);
        }

        private TestEntity(PlayerData owningPlayer, int entityID, UUID entityUUID, boolean visible) {
            super(owningPlayer, 0, 0, 0, entityID, entityUUID, false, 0, visible, EMPTY_REPLAY_DATA);
        }

        private static TestEntity createSelf(PlayerData owningPlayer, int entityID, UUID playerUUID) {
            return new TestEntity(owningPlayer, entityID, playerUUID);
        }
    }
}
