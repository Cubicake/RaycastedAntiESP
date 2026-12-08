/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.core.config;

import games.cubi.reconfigurate.Config;
import games.cubi.reconfigurate.annotations.RestartRequired;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Comment;

@ConfigSerializable
public record BlockProcessorConfig(
        @Comment("Block processor implementation used by the plugin.")
        @RestartRequired
        BlockProcessorMode mode,
        @Comment("Track every block rather than only tile entities.")
        @RestartRequired
        boolean trackAllBlocks
) implements Config {
    public static final BlockProcessorConfig DEFAULT = new BlockProcessorConfig(BlockProcessorMode.PACKETEVENTS, false);
}
