/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.core.raycast;

import games.cubi.locatables.api.Locatable;
import games.cubi.locatables.api.Spatial;
import games.cubi.raycastedantiesp.core.players.PlayerData;
import games.cubi.utils.ImplementationRegistry;

import java.util.UUID;

public interface ParticleSpawner {
    /** Register during plugin load */
    ImplementationRegistry<Provider> REGISTRY = new ImplementationRegistry<>();

    interface Provider {
        /** Called before scheduling workers. Worker indices are stable even if scheduler threads change. */
        void beginTick(int workers);

        ParticleSpawner forObserver(int worker, PlayerData observer, UUID world);

        /** Called once by the last worker. */
        void finishTick();
    }

    enum Colour {
        RED, GREEN, BLUE,
    }

    default void spawnParticleAt(Locatable locatable, Colour colour) {
        spawnParticleAt(locatable.world(), locatable, colour);
    }

    default void spawnParticleAt(UUID world, Spatial spatial, Colour colour) {
        spawnParticleAt(world, spatial.x(), spatial.y(), spatial.z(), colour);
    }

    void spawnParticleAt(UUID world, double x, double y, double z, Colour colour);
}
