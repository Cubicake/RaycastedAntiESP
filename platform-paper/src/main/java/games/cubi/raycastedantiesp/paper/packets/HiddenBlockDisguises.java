/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.paper.packets;

import com.github.retrooper.packetevents.resources.ResourceLocation;
import games.cubi.logs.Logger;
import games.cubi.raycastedantiesp.core.config.raycast.NamespacedKey;
import games.cubi.raycastedantiesp.core.config.raycast.TileEntityConfig;
import games.cubi.raycastedantiesp.core.config.raycast.TileEntityConfig.ReplacementBlocks;
import net.kyori.adventure.key.InvalidKeyException;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

final class HiddenBlockDisguises {
    private static final NamespacedKey OVERWORLD = new NamespacedKey("minecraft:overworld");

    private final Map<ResourceLocation, IntUnaryOperator> dimensions;
    private final IntUnaryOperator fallback;

    HiddenBlockDisguises(Map<NamespacedKey, ReplacementBlocks> rules, ToIntFunction<String> blockId) {
        var resolved = new HashMap<ResourceLocation, IntUnaryOperator>();
        rules.forEach((key, blocks) -> {
            try {
                var name = new ResourceLocation(key.value());
                resolved.put(name, resolve(blocks, blockId));
            } catch (IllegalArgumentException | InvalidKeyException e) {
                Logger.warning("Ignoring checks.tile-entity.replacement-blocks entry '" + key.value() + "': " + e.getMessage(),
                        4, HiddenBlockDisguises.class);
            }
        });
        dimensions = Map.copyOf(resolved);
        var overworld = dimensions.get(new ResourceLocation(OVERWORLD.value()));
        fallback = overworld != null ? overworld : resolve(TileEntityConfig.DEFAULT.replacementBlocks().get(OVERWORLD), blockId);
    }

    private static IntUnaryOperator resolve(ReplacementBlocks blocks, ToIntFunction<String> blockId) {
        int above = blockId.applyAsInt(blocks.above());
        int below = blockId.applyAsInt(blocks.below());
        return y -> y > blocks.splitYLevel() ? above : below;
    }

    IntUnaryOperator forDimension(ResourceLocation name) {
        return name == null ? fallback : dimensions.getOrDefault(name, fallback);
    }
}
