package games.cubi.raycastedantiesp.core.config.raycast;

import java.util.regex.Pattern;

/** A fully qualified Minecraft key, independent of the server platform. */
public record NamespacedKey(String value) {
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");

    public NamespacedKey {
        validate(value);
    }

    static void validate(String value) {
        if (!KEY.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid namespaced key '" + value + "'");
        }
    }
}
