package games.cubi.raycastedantiesp.core.raycast;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static games.cubi.raycastedantiesp.core.raycast.ParticleSpawner.Colour.*;
import static org.junit.jupiter.api.Assertions.*;

class ParticleBatchTest {
    private final UUID world = UUID.randomUUID();

    @Test
    void preservesCoordinatesAndIncludesPointsAtViewerRadius() {
        ParticleBatch source = new ParticleBatch(10);
        source.spawnParticleAt(world, -0.5, 80, 32.5, RED);
        source.spawnParticleAt(world, -0.5, 81, 32.5, GREEN);
        ParticleBatch viewer = new ParticleBatch(10);
        source.copyNearbyTo(viewer, -0.5, 80, 0.5, 32);
        assertEquals(1, viewer.size());
        assertEquals(-0.5, viewer.x(0));
        assertEquals(80, viewer.y(0));
        assertEquals(32.5, viewer.z(0));
        assertEquals(RED, viewer.colour(0));
    }

    @Test
    void denseSourcesShareOneViewerBudgetAndClearBetweenFrames() {
        ParticleBatch viewer = new ParticleBatch(16);
        for (int j = 0; j < 20; j++) {
            ParticleBatch source = new ParticleBatch(32);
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
