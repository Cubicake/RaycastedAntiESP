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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerLocatableConcurrencyTest {
    private static final UUID WORLD = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_WORLD = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final ImmutableLocatable TARGET = new ImmutableLocatableImpl(WORLD, 0.0, 0.0, 0.0);

    @Test
    void cameraReadsRemainUsableDuringLocationUpdates() throws Exception {
        PlayerLocatableImpl location = new PlayerLocatableImpl();
        AtomicBoolean running = new AtomicBoolean(true);
        CountDownLatch readersStarted = new CountDownLatch(4);
        ExecutorService executor = Executors.newFixedThreadPool(5);
        List<Future<?>> readers = new ArrayList<>();

        try {
            for (int i = 0; i < 4; i++) {
                readers.add(executor.submit(() -> runReader(location, running, readersStarted)));
            }

            assertTrue(readersStarted.await(5, TimeUnit.SECONDS));
            executor.submit(() -> runWriter(location)).get(10, TimeUnit.SECONDS);
            running.set(false);
            for (Future<?> reader : readers) {
                reader.get(10, TimeUnit.SECONDS);
            }
        } finally {
            running.set(false);
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private static void runWriter(PlayerLocatableImpl location) {
        for (int i = 0; i < 20_000; i++) {
            location.update(WORLD, 1, 2, 3, 0, 0, PlayerPose.STANDING, 1.0f);
            location.update(OTHER_WORLD, 10, 20, 30, 0, 0, PlayerPose.SWIMMING, 0.5f);
            location.setWorld(null);
        }
    }

    private static void runReader(PlayerLocatable location, AtomicBoolean running, CountDownLatch readersStarted) {
        readersStarted.countDown();
        while (running.get()) {
            assertNotNull(location.pose());
            ImmutableLocatable camera = location.cameraLocation();
            assertTrue(camera == null || Double.isFinite(camera.lengthSquared()),
                    () -> "Observed a non-finite camera position: " + camera);
            double distanceSquared = location.cameraDistanceSquared(WORLD, TARGET);
            assertTrue(distanceSquared >= 0.0, () -> "Observed an invalid camera distance: " + distanceSquared);
        }
    }
}
