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
import games.cubi.raycastedantiesp.core.config.raycast.TileEntityConfig;
import games.cubi.raycastedantiesp.packetevents.viewcontrollers.PacketEventsBlockViewController;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;

import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;

public class PaperPacketEventsBlockViewController extends PacketEventsBlockViewController {
    private final HiddenBlockDisguises disguises;

    public PaperPacketEventsBlockViewController(BlockInfoResolver blockInfoResolver, boolean trackAllBlocks,
                                               IntSupplier currentTickSupplier, boolean reconstructMultiBlockCoordinates,
                                               TileEntityConfig config) {
        super(blockInfoResolver, trackAllBlocks, currentTickSupplier, reconstructMultiBlockCoordinates);
        disguises = new HiddenBlockDisguises(config.replacementBlocks(), name -> blockId(name, blockInfoResolver));
    }

    @Override
    protected IntUnaryOperator getHiddenBlockIds(User viewer) {
        var dimension = viewer.getDimensionType();
        return disguises.forDimension(dimension == null ? null : dimension.getName());
    }

    private static int blockId(String name, BlockInfoResolver resolver) {
        var key = NamespacedKey.fromString(name);
        var block = key == null ? null : Registry.BLOCK.get(key);
        if (block == null) throw new IllegalArgumentException("Unknown block " + name);
        var data = block.createBlockData();
        int id = SpigotConversionUtil.fromBukkitBlockData(data).getGlobalId();
        if (data.getMaterial().isAir() || resolver.hasBlockEntityData(id)) {
            throw new IllegalArgumentException("Air and tile entities cannot be replacements: " + name);
        }
        return id;
    }
}
