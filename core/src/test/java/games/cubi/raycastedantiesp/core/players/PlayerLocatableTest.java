/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.core.players;

import games.cubi.locatables.api.ImmutableLocatable;
import games.cubi.locatables.implementations.ImmutableLocatableImpl;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerLocatableTest {
    private static final UUID WORLD = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_WORLD = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void poseCameraOffsetsAreExposed() {
        assertEquals(1.62f, PlayerPose.UNKNOWN.cameraYOffset());
        assertEquals(1.62f, PlayerPose.STANDING.cameraYOffset());
        assertEquals(1.27f, PlayerPose.SNEAKING.cameraYOffset());
        assertEquals(0.40f, PlayerPose.SWIMMING.cameraYOffset());
        assertEquals(0.40f, PlayerPose.FALL_FLYING.cameraYOffset());
        assertEquals(0.40f, PlayerPose.SPIN_ATTACK.cameraYOffset());
        assertEquals(0.20f, PlayerPose.SLEEPING.cameraYOffset());
        assertEquals(0.20f, PlayerPose.DYING.cameraYOffset());
    }

    @Test
    void startsInvalidAndInitializesCompleteCameraState() {
        PlayerLocatableImpl location = new PlayerLocatableImpl();
        ImmutableLocatable target = new ImmutableLocatableImpl(WORLD, 10.0, 20.0, 30.0);

        assertNull(location.world());
        assertNull(location.cameraLocation());
        assertEquals(Double.POSITIVE_INFINITY, location.cameraDistanceSquared(WORLD, target));

        location.update(WORLD, 10.0, 20.0, 30.0, 90.0f, -25.0f, PlayerPose.SNEAKING, 0.75f);

        assertEquals(WORLD, location.world());
        assertEquals(10.0, location.x());
        assertEquals(20.0, location.y());
        assertEquals(30.0, location.z());
        assertEquals(90.0f, location.yaw());
        assertEquals(-25.0f, location.pitch());
        assertEquals(PlayerPose.SNEAKING, location.pose());
        assertEquals(0.75f, location.cameraYOffset());
        assertEquals(20.75, location.cameraY());
        assertEquals(new ImmutableLocatableImpl(WORLD, 10.0, 20.75, 30.0), location.cameraLocation());
        assertEquals(0.75 * 0.75, location.cameraDistanceSquared(WORLD, target));
        assertEquals(Double.POSITIVE_INFINITY, location.cameraDistanceSquared(OTHER_WORLD, target));
    }

    @Test
    void cameraSnapshotRetainsItsWorldAndPositionAfterAnUpdate() {
        PlayerLocatableImpl location = new PlayerLocatableImpl();
        location.update(WORLD, 1.0, 2.0, 3.0, 4.0f, 5.0f, PlayerPose.STANDING, 1.5f);
        ImmutableLocatable cameraLocation = location.cameraLocation();

        location.update(OTHER_WORLD, 6.0, 7.0, 8.0, 9.0f, 10.0f, PlayerPose.SNEAKING, 1.0f);

        assertEquals(new ImmutableLocatableImpl(WORLD, 1.0, 3.5, 3.0), cameraLocation);
        assertEquals(new ImmutableLocatableImpl(OTHER_WORLD, 6.0, 8.0, 8.0), location.cameraLocation());
    }

    @Test
    void locatableMutationsPreserveViewStateWithANullWorld() {
        PlayerLocatableImpl location = new PlayerLocatableImpl();
        location.update(WORLD, 1.0, 2.0, 3.0, 4.0f, 5.0f, PlayerPose.SLEEPING, 0.25f);

        assertSame(location, location.setPosition(6.0, 7.0, 8.0));
        assertSame(location, location.setLocation(OTHER_WORLD, 9.0, 10.0, 11.0));
        assertEquals(OTHER_WORLD, location.world());

        assertSame(location, location.setWorld(null));
        assertNull(location.world());
        assertNull(location.cameraLocation());
        assertEquals(9.0, location.x());
        assertEquals(10.0, location.y());
        assertEquals(11.0, location.z());

        location.setWorld(OTHER_WORLD);
        assertSame(location, location.setLocation(null, 12.0, 13.0, 14.0));

        assertNull(location.world());
        assertNull(location.cameraLocation());
        assertEquals(12.0, location.x());
        assertEquals(13.0, location.y());
        assertEquals(14.0, location.z());
        assertEquals(4.0f, location.yaw());
        assertEquals(5.0f, location.pitch());
        assertEquals(PlayerPose.SLEEPING, location.pose());
        assertEquals(0.25f, location.cameraYOffset());
    }

    @Test
    void coordinateSettersUpdateTheirOwnFields() {
        PlayerLocatable location = new PlayerLocatableImpl();
        location.setLocation(WORLD, 1.0, 2.0, 3.0);

        assertSame(location, location.setX(4.5));
        assertSame(location, location.setY(5.5));
        assertSame(location, location.setZ(6.5));

        assertEquals(WORLD, location.world());
        assertEquals(4.5, location.x());
        assertEquals(5.5, location.y());
        assertEquals(6.5, location.z());
    }

    @Test
    void equalityUsesWorldAndFootCoordinatesOnly() {
        PlayerLocatableImpl first = new PlayerLocatableImpl();
        PlayerLocatableImpl second = new PlayerLocatableImpl();
        first.update(WORLD, 1.0, 2.0, 3.0, 4.0f, 5.0f, PlayerPose.STANDING, 1.62f);
        second.update(WORLD, 1.0, 2.0, 3.0, 90.0f, -5.0f, PlayerPose.SLEEPING, 0.20f);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertTrue(first.strictlyEquals(second));
    }

    @Test
    void updateRequiresWorldAndPose() {
        PlayerLocatableImpl location = new PlayerLocatableImpl();

        assertThrows(NullPointerException.class, () -> location.update(null, 0, 0, 0, 0, 0, PlayerPose.STANDING, 1.62f));
        assertThrows(NullPointerException.class, () -> location.update(WORLD, 0, 0, 0, 0, 0, null, 1.62f));
        assertNull(location.cameraLocation());
    }
}
