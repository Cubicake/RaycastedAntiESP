package games.cubi.raycastedantiesp.core.raycast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Collects particles per worker and publishes a read-only snapshot at the end of each tick. */
public final class ParticleBuffers {
    private record Snapshot(List<Map<UUID, ParticleBatch>> workers, long created) {}

    private volatile Snapshot published = new Snapshot(List.of(), 0);
    private List<Map<UUID, ParticleBatch>> collecting;
    private int limit;
    private int cellSize;
    private int cellLimit;

    /** Called before submitting workers. Published batches are never cleared or reused. */
    public void beginTick(int workers, int limit, int cellSize, int cellLimit) {
        this.limit = limit;
        this.cellSize = cellSize;
        this.cellLimit = cellLimit;
        collecting = new ArrayList<>(workers);
        for (int i = 0; i < workers; i++) collecting.add(new HashMap<>());
    }

    /** Each worker accesses only its own map. The batch is writable until publication. */
    public ParticleBatch forWorld(int worker, UUID world) {
        Map<UUID, ParticleBatch> worlds = collecting.get(worker);
        return worlds.computeIfAbsent(world, k -> new ParticleBatch(limit, cellSize, cellLimit));
    }

    /** Only the last worker may publish, after all writes have completed. */
    public boolean publish(long now) {
        published = new Snapshot(collecting, now);
        for (Map<UUID, ParticleBatch> worlds : collecting) {
            for (ParticleBatch batch : worlds.values()) {
                if (batch.size() > 0) return true;
            }
        }
        return false;
    }

    /** The local snapshot remains readable even when the next tick is published concurrently. */
    public long copyNearbyTo(ParticleBatch target, UUID world, double x, double y, double z, double radius, long lastDisplayed) {
        Snapshot snapshot = published;
        if (snapshot.created == lastDisplayed) return lastDisplayed;
        for (Map<UUID, ParticleBatch> worlds : snapshot.workers) {
            ParticleBatch batch = worlds.get(world);
            if (batch != null) batch.copyNearbyTo(target, x, y, z, radius);
        }
        return snapshot.created;
    }
}
