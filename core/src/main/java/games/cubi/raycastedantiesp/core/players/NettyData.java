/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.core.players;

import games.cubi.logs.Logger;
import games.cubi.raycastedantiesp.core.tracked.EntitySpawnTask;
import games.cubi.raycastedantiesp.core.tracked.NettyEntity;
import games.cubi.raycastedantiesp.core.utils.Packet.Packets;
import games.cubi.utils.Clearable;
import games.cubi.utils.VarHandler;
import games.cubi.utils.lists.IntArrayListMarker;
import games.cubi.utils.lists.PrimitiveIntArrayList;
import it.unimi.dsi.fastutil.ints.Int2IntArrayMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.VarHandle;

import static games.cubi.raycastedantiesp.core.tracked.NettyEntity.NO_LEASHER;
import static games.cubi.raycastedantiesp.core.tracked.NettyEntity.NO_VEHICLE;

/**
 * Per-player mutable state intended for Netty-side packet tracking and deferred reconciliation.
 */
public class NettyData implements Clearable {
    //
    public boolean packetsAreWithinBundle = false;
    //
    private static final int DEFAULT_MAP_SIZE = 16;
    //
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    // START Leash tracking:
    //
    private final Int2ObjectArrayMap<int[]> unresolvedLeashedEntityIDsByHolderID = new Int2ObjectArrayMap<>(DEFAULT_MAP_SIZE);
    private final Int2IntArrayMap unresolvedHolderIDsByLeashedEntityID = new Int2IntArrayMap(DEFAULT_MAP_SIZE);

    public void addUnresolvedLeash(int holderEntityID, int leashedEntityID) {
        int previousHolderEntityID = unresolvedHolderIDsByLeashedEntityID.put(leashedEntityID, holderEntityID);
        if (previousHolderEntityID != NO_LEASHER && previousHolderEntityID != holderEntityID) {
            removeLeashedEntityFromUnresolvedHolder(previousHolderEntityID, leashedEntityID);
        }
        unresolvedLeashedEntityIDsByHolderID.compute(holderEntityID, (ignored, existing) -> {
            if (PrimitiveIntArrayList.contains(existing, leashedEntityID)) {
                return existing;
            }
            return PrimitiveIntArrayList.add(existing, leashedEntityID);
        });
    }

    public boolean removeUnresolvedLeash(int holderEntityID, int leashedEntityID) {
        if (unresolvedHolderIDsByLeashedEntityID.get(leashedEntityID) != holderEntityID) {
            return false;
        }
        unresolvedHolderIDsByLeashedEntityID.remove(leashedEntityID);
        removeLeashedEntityFromUnresolvedHolder(holderEntityID, leashedEntityID);
        return true;
    }

    public int getUnresolvedHolderForLeashedEntity(int leashedEntityID) {
        return unresolvedHolderIDsByLeashedEntityID.get(leashedEntityID);
    }

    public int[] getUnresolvedLeashes(int holderEntityID) {
        return PrimitiveIntArrayList.getCopyOrNull(unresolvedLeashedEntityIDsByHolderID.get(holderEntityID));
    }

    /**
     * Returns internal Netty-thread reconciliation state without copying it.
     * Callers must not mutate the returned array.
     */
    public int[] getUnresolvedLeashesNoAlloc(int holderEntityID) {
        return unresolvedLeashedEntityIDsByHolderID.get(holderEntityID);
    }

    public int[] consumeUnresolvedLeashes(int holderEntityID) {
        int[] existing = unresolvedLeashedEntityIDsByHolderID.remove(holderEntityID);
        if (PrimitiveIntArrayList.isEmpty(existing)) {
            return existing;
        }
        for (int leashedEntityID : existing) {
            if (unresolvedHolderIDsByLeashedEntityID.get(leashedEntityID) == holderEntityID) {
                unresolvedHolderIDsByLeashedEntityID.remove(leashedEntityID);
            }
        }
        return existing;
    }

    public int consumeUnresolvedHolderForLeashedEntity(int leashedEntityID) {
        int holderEntityID = unresolvedHolderIDsByLeashedEntityID.remove(leashedEntityID);
        if (holderEntityID == NO_LEASHER) {
            return NO_LEASHER;
        }
        removeLeashedEntityFromUnresolvedHolder(holderEntityID, leashedEntityID);
        return holderEntityID;
    }

    private void removeLeashedEntityFromUnresolvedHolder(int holderEntityID, int leashedEntityID) {
        unresolvedLeashedEntityIDsByHolderID.computeIfPresent(holderEntityID, (ignored, existing) -> {
            int[] updated = PrimitiveIntArrayList.remove(existing, leashedEntityID);
            return PrimitiveIntArrayList.isEmpty(updated) ? null : updated;
        });
    }
    //
    // END Leash tracking.
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    //

    //
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    // START Passenger tracking:
    //
    /**
     * Latest full passenger list for a vehicle that is not represented by a tracked entity.
     * Normally this is temporary reconciliation state while a vehicle or passenger is waiting to spawn.
     * Bypassed vehicles remain untracked, so their authoritative passenger list stays here until it is
     * replaced by another passenger packet or cleared by the vehicle's destroy packet.
     */
    private final Int2ObjectArrayMap<int[]> unresolvedPassengerIDsByVehicleID = new Int2ObjectArrayMap<>(DEFAULT_MAP_SIZE);
    /**
     * Reverse lookup for passenger relationships stored above.
     * Lets a later passenger spawn discover which untracked vehicle most recently claimed it as a passenger.
     * This may grow larger than {@link #unresolvedPassengerIDsByVehicleID} if vehicles have several passengers, so it's an open hash map.
     */
    private final Int2IntOpenHashMap unresolvedVehicleIDsByPassengerID = new Int2IntOpenHashMap(DEFAULT_MAP_SIZE);

    {
        unresolvedHolderIDsByLeashedEntityID.defaultReturnValue(NO_LEASHER);
        unresolvedVehicleIDsByPassengerID.defaultReturnValue(NO_VEHICLE);
    }

    public int[] getUnresolvedPassengers(int vehicleEntityID) {
        return PrimitiveIntArrayList.getCopyOrNull(unresolvedPassengerIDsByVehicleID.get(vehicleEntityID));
    }

    /**
     * Returns internal Netty-thread reconciliation state without copying it.
     * Callers must not mutate the returned array.
     */
    public int[] getUnresolvedPassengersNoAlloc(int vehicleEntityID) {
        return unresolvedPassengerIDsByVehicleID.get(vehicleEntityID);
    }

    /**
     * Replaces any previous unresolved passenger state for this vehicle.
     * The passenger packet is authoritative, so the latest packet wins.
     */
    public void setUnresolvedPassengers(int vehicleEntityID, int[] passengerIDs) {
        consumeUnresolvedPassengers(vehicleEntityID);
        if (PrimitiveIntArrayList.isEmpty(passengerIDs)) {
            return;
        }
        int[] copiedPassengerIDs = passengerIDs.clone();
        unresolvedPassengerIDsByVehicleID.put(vehicleEntityID, copiedPassengerIDs);
        for (int passengerID : copiedPassengerIDs) {
            int previousVehicleID = unresolvedVehicleIDsByPassengerID.put(passengerID, vehicleEntityID);
            if (previousVehicleID != NO_VEHICLE && previousVehicleID != vehicleEntityID) {
                removePassengerFromUnresolvedVehicle(previousVehicleID, passengerID);
            }
        }
    }

    public int[] consumeUnresolvedPassengers(int vehicleEntityID) {
        int[] existing = unresolvedPassengerIDsByVehicleID.remove(vehicleEntityID);
        if (PrimitiveIntArrayList.isEmpty(existing)) {
            return existing;
        }
        for (int passengerID : existing) {
            if (unresolvedVehicleIDsByPassengerID.get(passengerID) == vehicleEntityID) {
                unresolvedVehicleIDsByPassengerID.remove(passengerID);
            }
        }
        return existing;
    }

    public int getUnresolvedVehicleForPassenger(int passengerEntityID) {
        return unresolvedVehicleIDsByPassengerID.get(passengerEntityID);
    }

    public boolean removeUnresolvedPassengerLink(int passengerEntityID, int vehicleEntityID) {
        if (unresolvedVehicleIDsByPassengerID.get(passengerEntityID) != vehicleEntityID) {
            return false;
        }
        unresolvedVehicleIDsByPassengerID.remove(passengerEntityID);
        removePassengerFromUnresolvedVehicle(vehicleEntityID, passengerEntityID);
        return true;
    }

    public int consumeUnresolvedVehicleForPassenger(int passengerEntityID) {
        int vehicleEntityID = unresolvedVehicleIDsByPassengerID.remove(passengerEntityID);
        if (vehicleEntityID == NO_VEHICLE) {
            return NO_VEHICLE;
        }
        removePassengerFromUnresolvedVehicle(vehicleEntityID, passengerEntityID);
        return vehicleEntityID;
    }

    private void removePassengerFromUnresolvedVehicle(int vehicleEntityID, int passengerEntityID) {
        unresolvedPassengerIDsByVehicleID.computeIfPresent(vehicleEntityID, (ignored, existing) -> {
            if (!PrimitiveIntArrayList.contains(existing, passengerEntityID)) {
                return existing;
            }
            int[] updated = PrimitiveIntArrayList.remove(existing, passengerEntityID);
            return PrimitiveIntArrayList.isEmpty(updated) ? null : updated;
        });
    }
    //
    // END Passenger tracking.
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    //

    //
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    // START Netty entity spawn task queue:
    //
    private final Int2ObjectArrayMap<EntitySpawnTask> pendingPostEntitySpawnTasksByEntityID = new Int2ObjectArrayMap<>(16); // shot in the dark guess at capacity here. Can't be the more generic Int2ObjectMap because that doesn't expose a fast iterator.
    private volatile boolean evictPendingPostSpawnTasksOnNextPacket; private static final VarHandle EVICT_PENDING_POST_SPAWN_TASKS_ON_NEXT_PACKET_HANDLE = VarHandler.get(NettyData.class, "evictPendingPostSpawnTasksOnNextPacket", boolean.class);
    /**
     * This is intended for reconciliation tasks due to Minecraft sending packets out of order. For example, {@link Packets#ENTITY_EQUIPMENT} is sent before the corresponding {@link Packets#SPAWN_ENTITY} packet, so caching of the equipment packet must await the spawn packet.
     * @param entityID The entity ID to associate the task with. Immediately after a {@link Packets#SPAWN_ENTITY} packet is processed for this entity ID, the task will be consumed and run.
     * @param task The task to run.
     */
    public void addPostEntitySpawnTask(int entityID, EntitySpawnTask task) {
        if (task.getNext() != null) {
            Logger.errorAndReturn(new IllegalArgumentException("Pending netty task was chained before queueing. Task=" + task), 4, NettyData.class);
        }
        EntitySpawnTask existing = pendingPostEntitySpawnTasksByEntityID.get(entityID);
        if (existing == null) {
            pendingPostEntitySpawnTasksByEntityID.put(entityID, task);
            return;
        }
        existing.appendLinkedTask(task);
    }

    public void runPendingPostSpawnTaskForEntity(int entityID) {
        EntitySpawnTask pendingTasks = consumePendingPostSpawnTasksForEntity(entityID);
        if (pendingTasks != null) {
            pendingTasks.runLinkedTasks();
        }
    }

    public void evictPendingPostSpawnTasksIfRequired(int currentTick) {
        if ((boolean) EVICT_PENDING_POST_SPAWN_TASKS_ON_NEXT_PACKET_HANDLE.getOpaque(this)
                && (boolean) EVICT_PENDING_POST_SPAWN_TASKS_ON_NEXT_PACKET_HANDLE.compareAndExchangeAcquire(this, true, false)) evictOldPendingPostSpawnTasks(currentTick);
    }

    public void markPendingPostSpawnTasksForEviction() {
        EVICT_PENDING_POST_SPAWN_TASKS_ON_NEXT_PACKET_HANDLE.setOpaque(this, true);
    }

    public EntitySpawnTask consumePendingPostSpawnTasksForEntity(int entityID) {
        return pendingPostEntitySpawnTasksByEntityID.remove(entityID);
    }

    public void clearPendingPostSpawnTasksForEntity(int entityID) {
        pendingPostEntitySpawnTasksByEntityID.remove(entityID);
    }

    public void evictOldPendingPostSpawnTasks(int currentTick) {
        ObjectIterator<Int2ObjectMap.Entry<EntitySpawnTask>> iterator = pendingPostEntitySpawnTasksByEntityID.int2ObjectEntrySet().fastIterator();
        while (iterator.hasNext()) {
            Int2ObjectMap.Entry<EntitySpawnTask> entry = iterator.next();
            EntitySpawnTask survivingHead = entry.getValue().trimExpiredTasks(currentTick);
            if (survivingHead == null) {
                iterator.remove();
            } else {
                entry.setValue(survivingHead);
            }
        }
    }

    //
    // END Netty entity spawn task queue.
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    //

    //
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    // START Recently destroyed entity tracking:
    //
    /**
     * How long an entity stays marked as destroyed. A post-spawn task queued for an entity is evicted after {@link EntitySpawnTask#TICKS_BEFORE_EVICTION} ticks anyway,
     * so there is no point remembering a destroyed entity for longer than that.
     */
    public static final int DESTROYED_ENTITY_EXPIRY_TICKS = EntitySpawnTask.TICKS_BEFORE_EVICTION;
    /** Hard limit on remembered destroyed entities, so killing many entities at once cannot cause runaway memory growth. The oldest entry is dropped when full. */
    public static final int MAX_RECENTLY_DESTROYED_ENTITIES = 16;
    /**
     * Entity ID to the tick it was destroyed at, in insertion order (oldest first).
     * Minecraft can send packets for an entity (position sync, metadata, ...) after its destroy packet. Without this,
     * those packets look like they arrived before the spawn packet and would be queued as post-spawn tasks that never run.
     */
    private final Int2IntArrayMap recentlyDestroyedEntityTicksByID = new Int2IntArrayMap(MAX_RECENTLY_DESTROYED_ENTITIES);

    public void recordDestroyedEntity(int entityID, int currentTick) {
        recentlyDestroyedEntityTicksByID.remove(entityID); // so a repeat destroy moves to the newest position
        if (recentlyDestroyedEntityTicksByID.size() >= MAX_RECENTLY_DESTROYED_ENTITIES) {
            recentlyDestroyedEntityTicksByID.remove(recentlyDestroyedEntityTicksByID.keySet().iterator().nextInt());
        }
        recentlyDestroyedEntityTicksByID.put(entityID, currentTick);
    }

    public boolean isRecentlyDestroyed(int entityID, int currentTick) {
        if (!recentlyDestroyedEntityTicksByID.containsKey(entityID)) {
            return false;
        }
        int ticksSinceDestroyed = currentTick - recentlyDestroyedEntityTicksByID.get(entityID);
        if (ticksSinceDestroyed < 0 || ticksSinceDestroyed >= DESTROYED_ENTITY_EXPIRY_TICKS) {
            recentlyDestroyedEntityTicksByID.remove(entityID);
            return false;
        }
        return true;
    }

    /** Call when an entity with this ID is spawned, so packets for the new entity are never mistaken for trailing packets of the old one. */
    public void forgetDestroyedEntity(int entityID) {
        recentlyDestroyedEntityTicksByID.remove(entityID);
    }
    //
    // END Recently destroyed entity tracking.
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    //

    //
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    // START Self entity tracking:
    //
    private final NettyEntity<?> selfEntity;
    private final int selfEntityID;

    public NettyData(NettyEntity<?> selfEntity) {
        this.selfEntity = selfEntity;
        this.selfEntityID = selfEntity.entityID();
    }

    public NettyEntity<?> getSelfEntity() {
        return selfEntity;
    }

    public int getSelfEntityID() {
        return selfEntityID;
    }

    public boolean isSelfEntityID(int entityID) {
        return entityID == selfEntityID;
    }
    //
    // END Self entity tracking.
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    //

    //
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    // START World-transition destroy tracking:
    //
    private int @IntArrayListMarker [] expectedWorldTransitionDestroyEntityIDs;

    /**
     * When changing worlds, the server sends destroy packets for all the entities in the old world, but we want to clear the view. Tracking them here allows those destroy packets to be handled correctly.
     */
    public void setExpectedWorldTransitionDestroyEntityIDs(int[] expectedEntityIDs) {
        expectedWorldTransitionDestroyEntityIDs = PrimitiveIntArrayList.isEmpty(expectedEntityIDs) ? null : expectedEntityIDs.clone();
    }

    public boolean consumeExpectedWorldTransitionDestroyEntityID(int entityID) {
        if (!PrimitiveIntArrayList.contains(expectedWorldTransitionDestroyEntityIDs, entityID)) {
            return false;
        }
        expectedWorldTransitionDestroyEntityIDs = PrimitiveIntArrayList.remove(expectedWorldTransitionDestroyEntityIDs, entityID);
        if (PrimitiveIntArrayList.isEmpty(expectedWorldTransitionDestroyEntityIDs)) {
            expectedWorldTransitionDestroyEntityIDs = null;
        }
        return true;
    }
    //
    // END World-transition destroy tracking.
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    //

    //
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    // START World tracking:
    //

    private int currentWorldMinHeight = Integer.MIN_VALUE; // Netty thread access only
    private String currentWorldName = null; // Netty thread access only

    public int getCurrentWorldMinHeight() {
        if (currentWorldMinHeight == Integer.MIN_VALUE) {
            Logger.error(new IllegalStateException("Current world min height was requested before it was set"), 3, NettyData.class);
            return -64;
        }
        return currentWorldMinHeight;
    }

    public NettyData setCurrentWorldMinHeight(int currentWorldMinHeight) {
        this.currentWorldMinHeight = currentWorldMinHeight;
        return this;
    }

    /**
     *
     * @return The current world name, or null if the player is still in the process of joining the server.
     */
    public @Nullable String getCurrentWorldName() {
        return currentWorldName;
    }

    public NettyData setCurrentWorldName(String currentWorldName) {
        this.currentWorldName = currentWorldName;
        return this;
    }

    //
    // END World tracking.
    // ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------
    //

    public void clearPendingReconciliationState() {
        unresolvedLeashedEntityIDsByHolderID.clear();
        unresolvedHolderIDsByLeashedEntityID.clear();
        unresolvedPassengerIDsByVehicleID.clear();
        unresolvedVehicleIDsByPassengerID.clear();
        pendingPostEntitySpawnTasksByEntityID.clear();
        recentlyDestroyedEntityTicksByID.clear();
        evictPendingPostSpawnTasksOnNextPacket = false;
    }

    @Override
    public void clear() {
        clearPendingReconciliationState();
        expectedWorldTransitionDestroyEntityIDs = null;
        if (selfEntity != null) {
            selfEntity.clear();
        }
        currentWorldMinHeight = Integer.MIN_VALUE;
        currentWorldName = null;
    }
}
