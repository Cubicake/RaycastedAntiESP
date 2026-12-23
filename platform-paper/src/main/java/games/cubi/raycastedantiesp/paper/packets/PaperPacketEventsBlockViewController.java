/*
 * SPDX-License-Identifier: AGPL-3.0-only
 * Copyright © 2026 Cubicake.
 * This file is part of RaycastedAntiESP. RaycastedAntiESP is free software: you can redistribute it and/or
 * modify it under the terms of the GNU Affero General Public License v3.0 only, which can be accessed at
 * https://www.gnu.org/licenses/agpl-3.0.html. See README.md for warranty disclaimer and further information.
 */

package games.cubi.raycastedantiesp.paper.packets;

import com.github.retrooper.packetevents.protocol.player.User;
import games.cubi.raycastedantiesp.core.chunks.BlockInfoResolver;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.PacketEventsBlockViewController;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Material;

import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

public class PaperPacketEventsBlockViewController extends PacketEventsBlockViewController {
    private final HiddenBlockDisguises disguises = new HiddenBlockDisguises(
            blockId(Material.STONE), blockId(Material.DEEPSLATE),
            blockId(Material.NETHERRACK), blockId(Material.END_STONE));

    public PaperPacketEventsBlockViewController(BlockInfoResolver blockInfoResolver, boolean trackAllBlocks, IntSupplier currentTickSupplier, boolean reconstructMultiBlockCoordinates) {
        super(blockInfoResolver, trackAllBlocks, currentTickSupplier, reconstructMultiBlockCoordinates);
    }

    @Override
    protected IntUnaryOperator getHiddenBlockIds(User viewer) {
        var dimension = viewer.getDimensionType();
        return disguises.forDimension(dimension == null ? null : dimension.getName());
    }

    private static int blockId(Material material) {
        return SpigotConversionUtil.fromBukkitBlockData(material.createBlockData()).getGlobalId();
    }
}
