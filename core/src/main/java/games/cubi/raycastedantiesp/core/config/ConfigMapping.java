package games.cubi.raycastedantiesp.core.config;

import games.cubi.raycastedantiesp.core.config.engine.EngineMode;
import games.cubi.raycastedantiesp.core.config.raycast.BlockSelector;
import games.cubi.raycastedantiesp.core.config.raycast.NamespacedKey;
import games.cubi.reconfigurate.ConfigMapper;
import games.cubi.utils.events.CubiKey;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.ConfigurationOptions;
import org.spongepowered.configurate.objectmapping.ObjectMapper;
import org.spongepowered.configurate.serialize.SerializationException;
import org.spongepowered.configurate.serialize.TypeSerializer;
import org.spongepowered.configurate.serialize.TypeSerializerCollection;

import java.lang.reflect.Constructor;
import java.lang.reflect.Type;

final class ConfigMapping {
    static final String HEADER = "An explanation of this configuration file and what all the options do can be found at https://raycastedantiesp.cubi.games/config/";
    private static final Constructor<CubiKey> CUBI_KEY_CONSTRUCTOR = cubiKeyConstructor();
    private static final ObjectMapper.Factory MAPPER = ConfigMapper.mapperBuilder().build();
    private static final ConfigurationOptions OPTIONS = createOptions();

    private ConfigMapping() {
    }

    static ConfigurationOptions options() {
        return OPTIONS;
    }

    static ObjectMapper.Factory mapper() {
        return MAPPER;
    }

    private static ConfigurationOptions createOptions() {
        TypeSerializerCollection serializers = ConfigMapper.serializerBuilder()
                .registerExact(BlockSelector.class, blockSelectorSerializer())
                .registerExact(NamespacedKey.class, namespacedKeySerializer())
                .registerExact(CubiKey.class, cubiKeySerializer())
                .registerExact(ImplementationSelection.class, implementationSelectionSerializer())
                .registerExact(EngineMode.class, ConfigMapper.enumSerializer(EngineMode::fromString, EngineMode::getName))
                .registerExact(BlockProcessorMode.class, ConfigMapper.enumSerializer(BlockProcessorMode::fromString, BlockProcessorMode::getName))
                .registerAnnotatedObjects(MAPPER)
                .build();

        return ConfigurationOptions.defaults()
                .header(HEADER)
                .serializers(serializers)
                .shouldCopyDefaults(true);
    }

    private static TypeSerializer<BlockSelector> blockSelectorSerializer() {
        return new TypeSerializer<>() {
            @Override
            public BlockSelector deserialize(@NotNull Type expectedType, @NotNull ConfigurationNode node) throws SerializationException {
                Object raw = node.rawScalar();
                if (!(raw instanceof String value)) {
                    throw new SerializationException(expectedType, "Expected a namespaced block selector");
                }
                try {
                    return BlockSelector.parse(value);
                } catch (IllegalArgumentException exception) {
                    throw new SerializationException(expectedType, exception.getMessage(), exception);
                }
            }

            @Override
            public void serialize(@NotNull Type expectedType, BlockSelector value, @NotNull ConfigurationNode node) {
                node.raw(value == null ? null : value.toString());
            }
        };
    }

    private static TypeSerializer<NamespacedKey> namespacedKeySerializer() {
        return new TypeSerializer<>() {
            @Override
            public NamespacedKey deserialize(@NotNull Type type, @NotNull ConfigurationNode node) throws SerializationException {
                if (!(node.rawScalar() instanceof String key)) {
                    throw new SerializationException(type, "Expected a namespaced key");
                }
                try {
                    return new NamespacedKey(key);
                } catch (IllegalArgumentException ex) {
                    throw new SerializationException(type, ex.getMessage(), ex);
                }
            }

            @Override
            public void serialize(@NotNull Type type, NamespacedKey key, @NotNull ConfigurationNode node) {
                node.raw(key == null ? null : key.value());
            }
        };
    }

    private static TypeSerializer<CubiKey> cubiKeySerializer() {
        return new TypeSerializer<>() {
            @Override
            public CubiKey deserialize(@NotNull Type expectedType, @NotNull ConfigurationNode node) throws SerializationException {
                if (!(node.rawScalar() instanceof String value)) {
                    throw new SerializationException(expectedType, "Expected a CubiKey string in namespace:key format");
                }
                int separator = value.indexOf(':');
                if (separator < 0) {
                    throw new SerializationException(expectedType, "Expected a CubiKey in namespace:key format");
                }
                String namespace = value.substring(0, separator);
                String key = value.substring(separator + 1);
                if (namespace.isBlank() || key.isBlank()) {
                    throw new SerializationException(expectedType, "CubiKey namespace and key must be non-blank");
                }
                try {
                    return CUBI_KEY_CONSTRUCTOR.newInstance(namespace, key);
                } catch (ReflectiveOperationException exception) {
                    throw new SerializationException(expectedType, "Could not construct the CubiKey", exception);
                }
            }

            @Override
            public void serialize(@NotNull Type expectedType, CubiKey value, @NotNull ConfigurationNode node) {
                node.raw(value == null ? null : value.toString());
            }
        };
    }

    private static TypeSerializer<ImplementationSelection> implementationSelectionSerializer() {
        return new TypeSerializer<>() {
            @Override
            public ImplementationSelection deserialize(@NotNull Type type, @NotNull ConfigurationNode node) throws SerializationException {
                if ("auto".equals(node.rawScalar())) return ImplementationSelection.AUTO;
                return new ImplementationSelection(node.require(CubiKey.class));
            }

            @Override
            public void serialize(@NotNull Type type, ImplementationSelection value, @NotNull ConfigurationNode node) {
                node.raw(value == null ? null : value.toString());
            }
        };
    }

    private static Constructor<CubiKey> cubiKeyConstructor() {
        try {
            // Use the configured namespace verbatim. The public factory derives it from a class.
            Constructor<CubiKey> constructor = CubiKey.class.getDeclaredConstructor(String.class, String.class);
            constructor.setAccessible(true);
            return constructor;
        } catch (NoSuchMethodException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
