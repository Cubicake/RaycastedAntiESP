package games.cubi.raycastedantiesp.core.raycast;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Single-writer reservoir for one world. */
public final class ParticleBatch implements ParticleSpawner {
    private final int limit;
    private double[] positions;
    private Colour[] colours;
    private int seen;

    public ParticleBatch(int limit) {
        if (limit < 1) throw new IllegalArgumentException("Particle limit must be positive");
        this.limit = limit;
    }

    @Override
    public void spawnParticleAt(UUID world, double x, double y, double z, Colour colour) {
        add(x, y, z, colour);
    }

    private void add(double x, double y, double z, Colour colour) {
        int index = seen++;
        if (index >= limit) {
            // Give late rays the same chance as early ones without queueing excess points.
            index = ThreadLocalRandom.current().nextInt(seen);
            if (index >= limit) return;
        }
        if (positions == null) {
            positions = new double[limit * 3];
            colours = new Colour[limit];
        }
        positions[index * 3] = x;
        positions[index * 3 + 1] = y;
        positions[index * 3 + 2] = z;
        colours[index] = colour;
    }

    public void copyNearbyTo(ParticleBatch target, double x, double y, double z, double radius) {
        for (int i = 0; i < size(); i++) {
            double dx = x(i) - x;
            double dy = y(i) - y;
            double dz = z(i) - z;
            if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                target.add(x(i), y(i), z(i), colour(i));
            }
        }
    }

    public int limit() { return limit; }
    public int size() { return Math.min(seen, limit); }
    public void clear() { seen = 0; }
    public double x(int index) { return positions[index * 3]; }
    public double y(int index) { return positions[index * 3 + 1]; }
    public double z(int index) { return positions[index * 3 + 2]; }
    public Colour colour(int index) { return colours[index]; }
}
