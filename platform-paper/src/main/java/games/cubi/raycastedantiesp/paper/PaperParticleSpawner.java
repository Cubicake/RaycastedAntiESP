/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.paper;

import games.cubi.raycastedantiesp.core.config.DebugConfig;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.raycastedantiesp.core.raycast.ParticleBuffers;
import games.cubi.raycastedantiesp.core.raycast.ParticleBatch;
import games.cubi.raycastedantiesp.core.raycast.ParticleSpawner;
import games.cubi.raycastedantiesp.core.raycast.ParticleSpawner.Colour;
import games.cubi.utils.ImplementationRegistry;
import games.cubi.utils.events.CubiKey;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public class PaperParticleSpawner implements ParticleSpawner.Provider, Listener {
    public static final ImplementationRegistry<Transformer> TRANSFORMERS = new ImplementationRegistry<>();

    /** Each logical worker owns its transformer. Prepare once per observer, using only thread-safe APIs. */
    public interface Transformer {
        /** Return null if the observer's coordinates cannot be resolved. */
        ParticleSpawner prepare(PlayerData observer, ParticleSpawner output);
    }

    interface Sender {
        /** A busy sender still owns the viewer's reusable batch. */
        default boolean busy() { return false; }
        void send(Player player, UUID world, ParticleBatch batch, long deadline);
    }

    private final Supplier<Transformer> transformers;
    private final Supplier<Sender> senders;
    private final Map<UUID, Viewer> viewers = new ConcurrentHashMap<>();
    private final ParticleBuffers buffers = new ParticleBuffers();
    private Transformer[] workers = new Transformer[0];

    public PaperParticleSpawner() {
        this(() -> PaperParticleSpawner::sendPaper);
    }

    PaperParticleSpawner(Supplier<Sender> senders) {
        TRANSFORMERS.freeze();
        CubiKey key = TRANSFORMERS.getDefaultKey();
        transformers = () -> TRANSFORMERS.getFrom(key);
        this.senders = senders;
        Bukkit.getPluginManager().registerEvents(this, RaycastedAntiESP.get());
        for (Player player : Bukkit.getOnlinePlayers()) {
            viewers.put(player.getUniqueId(), new Viewer(player));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        viewers.put(player.getUniqueId(), new Viewer(player));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        viewers.remove(event.getPlayer().getUniqueId());
    }

    @Override
    public void beginTick(int count) {
        if (workers.length != count) {
            workers = new Transformer[count];
            for (int i = 0; i < count; i++) workers[i] = transformers.get();
        }
        DebugConfig.Particles particles = RaycastedAntiESP.getConfigManager().getDebugConfig().particles();
        buffers.beginTick(count, particles.limit(), particles.cellSize(), particles.cellLimit());
    }

    @Override
    public ParticleSpawner forObserver(int worker, PlayerData observer, UUID world) {
        ParticleBatch batch = buffers.forWorld(worker, world);
        return workers[worker].prepare(observer, batch);
    }

    @Override
    public void finishTick() {
        if (!buffers.publish(System.nanoTime())) return;
        for (Viewer viewer : viewers.values()) viewer.schedule();
    }

    private final class Viewer {
        private final Player player;
        private volatile boolean scheduled;
        private long lastDisplayed;
        private ParticleBatch nearby;
        private DebugConfig.Particles nearbyConfig;
        private Sender sender;

        private Viewer(Player player) {
            this.player = player;
        }

        private void schedule() {
            // Only the last engine worker schedules. The region always reads the newest completed tick.
            if (scheduled) return;
            scheduled = true;
            player.getScheduler().run(RaycastedAntiESP.get(), task -> display(), () -> scheduled = false);
        }

        private void display() {
            scheduled = false;
            if (!player.isOnline() || !player.hasPermission("raycastedantiesp.debug.particles")) return;
            DebugConfig.Particles particles = RaycastedAntiESP.getConfigManager().getDebugConfig().particles();
            if (!particles.enabled()) return;
            if (sender == null) sender = senders.get();
            if (sender.busy()) return;
            if (nearbyConfig != particles) {
                nearby = new ParticleBatch(particles.limit(), particles.cellSize(), particles.cellLimit());
                nearbyConfig = particles;
            }
            nearby.clear();
            Location location = player.getLocation();
            UUID world = location.getWorld().getUID();
            lastDisplayed = buffers.copyNearbyTo(nearby, world, location.getX(), location.getY(), location.getZ(), particles.viewDistance(), lastDisplayed);
            long deadline = lastDisplayed + TimeUnit.MILLISECONDS.toNanos(particles.maxAgeMs());
            if (nearby.size() == 0 || System.nanoTime() - deadline >= 0) return;
            sender.send(player, world, nearby, deadline);
        }
    }

    private static void sendPaper(Player player, UUID world, ParticleBatch batch, long deadline) {
        for (int i = 0; i < batch.size(); i++) {
            player.spawnParticle(Particle.DUST, batch.x(i), batch.y(i), batch.z(i), 0, toBukkitDust(batch.colour(i)));
        }
    }

    private static final Particle.DustOptions RED_DUST = new Particle.DustOptions(Color.RED, 1);
    private static final Particle.DustOptions GREEN_DUST = new Particle.DustOptions(Color.GREEN, 1);
    private static final Particle.DustOptions BLUE_DUST = new Particle.DustOptions(Color.BLUE, 1);

    private static Particle.DustOptions toBukkitDust(Colour colour) {
        return switch (colour) {
            case RED -> RED_DUST;
            case GREEN -> GREEN_DUST;
            case BLUE -> BLUE_DUST;
        };
    }
}
