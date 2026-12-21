package games.cubi.raycastedantiesp.core.config;

import games.cubi.reconfigurate.Config;
import games.cubi.reconfigurate.annotations.RestartRequired;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Comment;

@ConfigSerializable
public record PlayerLocationSourceConfig(
        @Comment("Use 'auto' to let plugins select a player location source at startup, or specify a namespace:key to force a particular source.")
        @RestartRequired
        ImplementationSelection key
) implements Config {
    public static final PlayerLocationSourceConfig DEFAULT = new PlayerLocationSourceConfig(ImplementationSelection.AUTO);
}
