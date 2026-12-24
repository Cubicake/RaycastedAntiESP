package games.cubi.raycastedantiesp.core.raycast;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Single-writer reservoir for one world. */
public final class ParticleBatch implements ParticleSpawner {
    private record Cell(int x, int y, int z) {}

    private static final class CellSamples {
        private int offered;
        private int retainedGreens;
    }

    private final int limit;
    private final int cellSize;
    private final int cellLimit;
    private final Map<Cell, CellSamples> samplesByCell = new HashMap<>();
    private double[] positions;
    private Colour[] colours;
    private CellSamples[] sampleCells;
    private int seen;

    public ParticleBatch(int limit, int cellSize, int cellLimit) {
        if (limit < 1) throw new IllegalArgumentException("Particle limit must be positive");
        if (cellSize < 1 || cellLimit < 1) throw new IllegalArgumentException("Particle cell size and limit must be positive");
        this.limit = limit;
        this.cellSize = cellSize;
        this.cellLimit = cellLimit;
    }

    @Override
    public void spawnParticleAt(UUID world, double x, double y, double z, Colour colour) {
        add(x, y, z, colour);
    }

    private void add(double x, double y, double z, Colour colour) {
        Cell cell = new Cell((int) Math.floor(x / cellSize), (int) Math.floor(y / cellSize), (int) Math.floor(z / cellSize));
        CellSamples samples = samplesByCell.computeIfAbsent(cell, key -> new CellSamples());
        if (samples.offered >= cellLimit) {
            // A red point in a saturated cell may take a retained green slot without competing again for the global budget.
            if (colour == Colour.RED && samples.retainedGreens > 0) {
                for (int i = 0; i < size(); i++) {
                    if (sampleCells[i] == samples && colours[i] == Colour.GREEN) {
                        store(i, x, y, z, colour, samples);
                        break;
                    }
                }
            }
            return;
        }
        samples.offered++;

        int index = seen++;
        if (index >= limit) {
            // Give every candidate admitted by its cell the same chance of claiming a slot.
            index = ThreadLocalRandom.current().nextInt(seen);
            if (index >= limit) return;
        }
        if (positions == null) {
            positions = new double[limit * 3];
            colours = new Colour[limit];
            sampleCells = new CellSamples[limit];
        }
        store(index, x, y, z, colour, samples);
    }

    private void store(int index, double x, double y, double z, Colour colour, CellSamples samples) {
        if (sampleCells[index] != null && colours[index] == Colour.GREEN) sampleCells[index].retainedGreens--;
        positions[index * 3] = x;
        positions[index * 3 + 1] = y;
        positions[index * 3 + 2] = z;
        colours[index] = colour;
        sampleCells[index] = samples;
        if (colour == Colour.GREEN) samples.retainedGreens++;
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
    public void clear() {
        if (sampleCells != null) Arrays.fill(sampleCells, 0, size(), null);
        seen = 0;
        samplesByCell.clear();
    }
    public double x(int index) { return positions[index * 3]; }
    public double y(int index) { return positions[index * 3 + 1]; }
    public double z(int index) { return positions[index * 3 + 2]; }
    public Colour colour(int index) { return colours[index]; }
}
