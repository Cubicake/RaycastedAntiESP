package games.cubi.raycastedantiesp.paper.packets;

import games.cubi.utils.events.Event;

public final class PacketConfigurationEvent extends Event {
    private boolean reconstructMultiBlockCoordinates;

    /** Request this when a packet modifier moves a section without updating its decoded block positions. */
    public void requireMultiBlockCoordinateReconstruction() {
        reconstructMultiBlockCoordinates = true;
    }

    public boolean shouldReconstructMultiBlockCoordinates() {
        return reconstructMultiBlockCoordinates;
    }
}