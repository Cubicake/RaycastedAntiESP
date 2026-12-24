package games.cubi.raycastedantiesp.core.raycast;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static games.cubi.raycastedantiesp.core.raycast.ParticleSpawner.Colour.*;
import static org.junit.jupiter.api.Assertions.*;

class ParticleBatchTest {
    private final UUID world = UUID.randomUUID();

    @Test
    void denseCellLeavesRoomForAnIsolatedPoint() {
        ParticleBatch batch = new ParticleBatch(6, 2, 5);
        for (int i = 0; i < 1000; i++) {
            batch.spawnParticleAt(world, 0.1 + i / 1000.0, 1.9, 1.9, RED);
        }
        batch.spawnParticleAt(world, 2, 1.9, 1.9, GREEN);
        assertEquals(6, batch.size());
        assertEquals(GREEN, batch.colour(5));
    }

    @Test
    void viewerAppliesCellCapAcrossWorkerBatchesAndResetsItOnClear() {
        ParticleBatch viewer = new ParticleBatch(20, 2, 5);
        for (int worker = 0; worker < 2; worker++) {
            ParticleBatch source = new ParticleBatch(20, 2, 5);
            for (int i = 0; i < 5; i++) {
                source.spawnParticleAt(world, -0.5, 0, 0, RED);
                source.spawnParticleAt(world, 0, 0, 0, GREEN);
            }
            source.copyNearbyTo(viewer, 0, 0, 0, 32);
        }
        assertEquals(10, viewer.size());
        viewer.clear();
        viewer.spawnParticleAt(world, -0.5, 0, 0, BLUE);
        assertEquals(1, viewer.size());
        assertEquals(BLUE, viewer.colour(0));
    }

    @Test
    void redReplacesGreenInAFullCellEvenWhenTheBatchIsFull() {
        ParticleBatch batch = new ParticleBatch(3, 4, 2);
        batch.spawnParticleAt(world, 2, 0, 0, GREEN);
        batch.spawnParticleAt(world, 3, 0, 0, GREEN);
        batch.spawnParticleAt(world, 4, 0, 0, GREEN);

        ParticleBatch source = new ParticleBatch(2, 4, 2);
        source.spawnParticleAt(world, 1, 0, 0, RED);
        source.copyNearbyTo(batch, 0, 0, 0, 32);
        assertEquals(1, batch.x(0));
        assertEquals(RED, batch.colour(0));
        assertEquals(GREEN, batch.colour(1));

        batch.spawnParticleAt(world, 0, 0, 0, RED);
        batch.spawnParticleAt(world, 1, 0, 0, GREEN);
        batch.spawnParticleAt(world, 1, 0, 0, RED);
        assertEquals(3, batch.size());
        assertEquals(0, batch.x(1));
        assertEquals(RED, batch.colour(1));
        assertEquals(4, batch.x(2));
        assertEquals(GREEN, batch.colour(2));
    }

    @Test
    void preservesCoordinatesAndIncludesPointsAtViewerRadius() {
        ParticleBatch source = new ParticleBatch(10, 2, 5);
        source.spawnParticleAt(world, -0.5, 80, 32.5, RED);
        source.spawnParticleAt(world, -0.5, 81, 32.5, GREEN);
        ParticleBatch viewer = new ParticleBatch(10, 2, 5);
        source.copyNearbyTo(viewer, -0.5, 80, 0.5, 32);
        assertEquals(1, viewer.size());
        assertEquals(-0.5, viewer.x(0));
        assertEquals(80, viewer.y(0));
        assertEquals(32.5, viewer.z(0));
        assertEquals(RED, viewer.colour(0));
    }

    @Test
    void denseSourcesShareOneViewerBudgetAndClearBetweenFrames() {
        ParticleBatch viewer = new ParticleBatch(16, 2, 5);
        for (int j = 0; j < 20; j++) {
            ParticleBatch source = new ParticleBatch(32, 2, 5);
            for (int i = 0; i < 1000; i++) {
                source.spawnParticleAt(world, i, i + 1, -i, i % 2 == 0 ? GREEN : RED);
            }
            assertEquals(32, source.size());
            source.copyNearbyTo(viewer, 0, 0, 0, 2000);
        }
        assertEquals(16, viewer.size());
        for (int i = 0; i < viewer.size(); i++) {
            assertEquals(viewer.x(i) + 1, viewer.y(i));
            assertEquals(-viewer.x(i), viewer.z(i));
            assertEquals(viewer.x(i) % 2 == 0 ? GREEN : RED, viewer.colour(i));
        }
        viewer.clear();
        viewer.spawnParticleAt(world, 1, 2, 3, BLUE);
        assertEquals(1, viewer.size());
        assertEquals(BLUE, viewer.colour(0));
    }
}
