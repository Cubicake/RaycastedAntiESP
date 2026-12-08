/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.core.config;

import games.cubi.reconfigurate.Config;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Comment;

@ConfigSerializable
public record UpdateConfig(
        boolean checkRelease,
        boolean checkBeta,
        boolean checkAlpha,
        @Comment("When true, players with permission are notified; otherwise only the console is notified.")
        boolean notifyInGame
) implements Config {
    public static final UpdateConfig DEFAULT = new UpdateConfig(true, true, true, true);

    public boolean anyChannelEnabled() {
        return checkRelease || checkBeta || checkAlpha;
    }
}
