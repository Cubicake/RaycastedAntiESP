/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.paper.packets;

import com.github.retrooper.packetevents.resources.ResourceLocation;
import games.cubi.raycastedantiesp.core.config.raycast.NamespacedKey;
import games.cubi.raycastedantiesp.core.config.raycast.TileEntityConfig;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HiddenBlockDisguisesTest {
    @Test
    void selectsDisguiseByDimensionAndHeight() {
        int stone = 1, deepslate = 2, netherrack = 3, endStone = 4;
        var rules = new HashMap<>(TileEntityConfig.DEFAULT.replacementBlocks());
        rules.put(new NamespacedKey("custom:moon"), new TileEntityConfig.ReplacementBlocks("minecraft:end_stone", "minecraft:stone", -12));
        var ids = Map.of("minecraft:stone", stone, "minecraft:deepslate", deepslate,
                "minecraft:netherrack", netherrack, "minecraft:end_stone", endStone);
        var disguises = new HiddenBlockDisguises(rules, ids::get);
        record Case(ResourceLocation dimension, int y, int expected) {}

        for (var row : List.of(
                new Case(ResourceLocation.minecraft("the_nether"), 64, netherrack),
                new Case(ResourceLocation.minecraft("the_end"), 64, endStone),
                new Case(ResourceLocation.minecraft("overworld"), 0, deepslate),
                new Case(ResourceLocation.minecraft("overworld"), 1, stone),
                new Case(ResourceLocation.minecraft("unknown"), 0, deepslate),
                new Case(ResourceLocation.minecraft("unknown"), 1, stone),
                new Case(new ResourceLocation("custom:moon"), -12, stone),
                new Case(new ResourceLocation("custom:moon"), -11, endStone),
                new Case(null, 1, stone))) {
            assertEquals(row.expected(), disguises.forDimension(row.dimension()).applyAsInt(row.y()), row::toString);
        }
    }

    @Test
    void fallsBackToConfiguredOverworldForUnmappedDimensions() {
        var blocks = new TileEntityConfig.ReplacementBlocks("minecraft:dirt", "minecraft:stone", 25);
        var disguises = new HiddenBlockDisguises(Map.of(new NamespacedKey("minecraft:overworld"), blocks),
                Map.of("minecraft:dirt", 4, "minecraft:stone", 1)::get);
        assertEquals(1, disguises.forDimension(ResourceLocation.minecraft("unknown")).applyAsInt(25));
        assertEquals(4, disguises.forDimension(null).applyAsInt(26));
    }
}
