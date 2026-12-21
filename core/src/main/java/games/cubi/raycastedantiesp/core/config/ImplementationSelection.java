package games.cubi.raycastedantiesp.core.config;

import games.cubi.utils.ImplementationRegistry;
import games.cubi.utils.events.CubiKey;
import org.jetbrains.annotations.Nullable;

/** An explicit implementation key or an automatic choice deferred until registration is complete. */
public record ImplementationSelection(@Nullable CubiKey explicitKey) {
    public static final ImplementationSelection AUTO = new ImplementationSelection(null);

    public CubiKey resolve(ImplementationRegistry<?> registry) {
        return explicitKey == null ? registry.getDefaultKey() : explicitKey;
    }

    @Override
    public String toString() {
        return explicitKey == null ? "auto" : explicitKey.toString();
    }
}
