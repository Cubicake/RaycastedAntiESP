/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.paper.packets;

import com.github.retrooper.packetevents.resources.ResourceLocation;

import java.util.function.IntUnaryOperator;

final class HiddenBlockDisguises {
    private static final ResourceLocation NETHER = ResourceLocation.minecraft("the_nether");
    private static final ResourceLocation END = ResourceLocation.minecraft("the_end");

    private final IntUnaryOperator overworld;
    private final IntUnaryOperator nether;
    private final IntUnaryOperator end;

    HiddenBlockDisguises(int stone, int deepslate, int netherrack, int endStone) {
        overworld = y -> y > 0 ? stone : deepslate;
        nether = y -> netherrack;
        end = y -> endStone;
    }

    IntUnaryOperator forDimension(ResourceLocation name) {
        if (END.equals(name)) return end;
        if (NETHER.equals(name)) return nether;
        return overworld;
    }
}
