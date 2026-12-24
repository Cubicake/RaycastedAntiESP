package games.cubi.raycastedantiesp.core.raycast;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import static games.cubi.raycastedantiesp.core.raycast.ParticleSpawner.Colour.*;
import static org.junit.jupiter.api.Assertions.*;

class ParticleBuffersTest {
    private final ParticleBuffers buffers = new ParticleBuffers();
    private final UUID world = UUID.randomUUID();

    @Test
    void observersShareAWorkerBudgetAndWorldsRemainSeparate() {
        UUID other = UUID.randomUUID();
        buffers.beginTick(2, 4, 2, 5);
        ParticleBatch first = buffers.forWorld(0, world);
        for (int i = 0; i < 30; i++) buffers.forWorld(0, world).spawnParticleAt(world, 1, 2, 3, RED);
        assertSame(first, buffers.forWorld(0, world));
        assertEquals(4, first.size());
        buffers.forWorld(0, other).spawnParticleAt(other, 1, 2, 3, BLUE);
        buffers.forWorld(1, world).spawnParticleAt(world, 1, 2, 3, GREEN);
        assertTrue(buffers.publish(1));

        ParticleBatch viewer = new ParticleBatch(10, 2, 5);
        assertEquals(1, buffers.copyNearbyTo(viewer, world, 0, 0, 0, 32, 0));
        assertEquals(5, viewer.size());
        assertEquals(GREEN, viewer.colour(4));
        for (int i = 0; i < 4; i++) assertEquals(RED, viewer.colour(i));
        viewer.clear();
        buffers.copyNearbyTo(viewer, other, 0, 0, 0, 32, 0);
        assertEquals(1, viewer.size());
        assertEquals(BLUE, viewer.colour(0));
    }

    @Test
    void newTicksLeavePublishedBatchesUntouchedAndHandleConfigChanges() {
        buffers.beginTick(1, 4, 2, 5);
        ParticleBatch first = buffers.forWorld(0, world);
        first.spawnParticleAt(world, 0, 0, 0, GREEN);
        buffers.publish(1);
        ParticleBatch viewer = new ParticleBatch(4, 2, 5);
        buffers.copyNearbyTo(viewer, world, 0, 0, 0, 32, 1);
        assertEquals(0, viewer.size());
        buffers.beginTick(1, 4, 2, 5);
        assertEquals(1, buffers.copyNearbyTo(viewer, world, 0, 0, 0, 32, 0));
        assertEquals(1, viewer.size());
        viewer.clear();
        assertFalse(buffers.publish(2));
        assertEquals(2, buffers.copyNearbyTo(viewer, world, 0, 0, 0, 32, 1));
        assertEquals(0, viewer.size());
        buffers.beginTick(1, 4, 2, 5);
        ParticleBatch third = buffers.forWorld(0, world);
        assertNotSame(first, third);
        assertEquals(0, third.size());
        assertFalse(buffers.publish(3));
        assertEquals(1, first.size());
        assertEquals(GREEN, first.colour(0));
        buffers.beginTick(2, 7, 2, 5);
        assertEquals(7, buffers.forWorld(1, world).limit());
        buffers.beginTick(1, 2, 2, 5);
        assertEquals(2, buffers.forWorld(0, world).limit());
    }

    @Test
    void overlappingPublicationNeverMixesTicks() throws Exception {
        AtomicBoolean done = new AtomicBoolean();
        CountDownLatch ready = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var reader = executor.submit(() -> {
                ParticleBatch viewer = new ParticleBatch(32, 2, 5);
                long last = 0;
                ready.countDown();
                do {
                    viewer.clear();
                    last = buffers.copyNearbyTo(viewer, world, 0, 0, 0, 100_000, last);
                    if (viewer.size() == 0) continue;
                    assertEquals(32, viewer.size());
                    for (int i = 0; i < viewer.size(); i++) {
                        assertEquals((double) last, viewer.x(i));
                        assertEquals((double) -last, viewer.z(i));
                    }
                } while (!done.get());
            });
            try {
                ready.await();
                for (int tick = 1; tick <= 10_000; tick++) {
                    buffers.beginTick(1, 32, 2, 5);
                    ParticleBatch batch = buffers.forWorld(0, world);
                    for (int i = 0; i < 32; i++) batch.spawnParticleAt(world, tick, i, -tick, RED);
                    assertTrue(buffers.publish(tick));
                }
            } finally {
                done.set(true);
            }
            reader.get();
        }
    }
}
