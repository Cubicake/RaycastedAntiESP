/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.core.config.raycast;

import games.cubi.reconfigurate.annotations.RestartRequired;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Comment;
import org.spongepowered.configurate.objectmapping.meta.Setting;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@ConfigSerializable
public record TileEntityConfig(
        @Setting(nodeFromParent = true)
        RaycastSettings raycastSettings,
        @Comment("Blocks that should not be managed as tile entities. Use namespaced block keys.\n"
                + "\"minecraft:chest\" matches every chest state.\n"
                + "\"minecraft:chest[waterlogged=true]\" matches all waterlogged chests, regardless of facing or chest type.\n"
                + "Omitted properties are wildcards. All specified properties must match. Specify every property to select one exact state.\n"
                + "A block is excluded if any list entry matches.")
        @RestartRequired
        List<BlockSelector> excludedBlocks,
        @Comment("Replacement blocks by dimension type. Use namespaced dimension and block keys.\n"
                + "The lower block applies at or below split-y-level. Unknown dimensions use the overworld rule.")
        @RestartRequired
        Map<NamespacedKey, ReplacementBlocks> replacementBlocks
) implements RaycastConfig {
    public static final TileEntityConfig DEFAULT = new TileEntityConfig(
            new RaycastSettings(true, (byte) 3, (short) 8, (short) 64, (short) 24, (short) -1),
            List.of(BlockSelector.parse("minecraft:beacon")),
            Map.of(
                    new NamespacedKey("minecraft:overworld"), new ReplacementBlocks("minecraft:stone", "minecraft:deepslate", 0),
                    new NamespacedKey("minecraft:the_nether"), new ReplacementBlocks("minecraft:netherrack", "minecraft:netherrack", 0),
                    new NamespacedKey("minecraft:the_end"), new ReplacementBlocks("minecraft:end_stone", "minecraft:end_stone", 0))
    );

    public TileEntityConfig {
        excludedBlocks = List.copyOf(excludedBlocks);
        replacementBlocks = Map.copyOf(replacementBlocks);
    }

    @ConfigSerializable
    public record ReplacementBlocks(String above, String below, int splitYLevel) {
        public ReplacementBlocks {
            Objects.requireNonNull(above, "above");
            Objects.requireNonNull(below, "below");
        }
    }
}
