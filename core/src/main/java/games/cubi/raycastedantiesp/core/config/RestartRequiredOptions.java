package games.cubi.raycastedantiesp.core.config;

import games.cubi.reconfigurate.annotations.RestartRequired;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.configurate.BasicConfigurationNode;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.NodePath;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.FieldData;
import org.spongepowered.configurate.serialize.SerializationException;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

final class RestartRequiredOptions {
    private static final String RESTART_NOTICE = "Changing this setting requires a restart.";
    private static final List<Option> OPTIONS = discover();

    private RestartRequiredOptions() {
    }

    static @Nullable String firstChanged(RootConfig startup, RootConfig next) {
        for (Option option : OPTIONS) {
            if (!Objects.equals(option.read(startup), option.read(next))) {
                return Arrays.stream(option.path().array()).map(Object::toString).collect(Collectors.joining("."));
            }
        }
        return null;
    }

    static void addComments(CommentedConfigurationNode defaults) {
        for (Option option : OPTIONS) {
            CommentedConfigurationNode node = defaults.node(option.path().array());
            String comment = node.comment();
            node.comment(comment == null || comment.isBlank() ? RESTART_NOTICE : comment.stripTrailing() + "\n" + RESTART_NOTICE);
        }
    }

    /**
     *
     * @return A list of every config annotated with {@link RestartRequired}
     */
    private static List<Option> discover() {
        List<Option> options = new ArrayList<>();
        try {
            collect(RootConfig.class, null, BasicConfigurationNode.root(ConfigMapping.options()), List.of(), options);
        } catch (SerializationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
        return List.copyOf(options);
    }

    private static void collect(Class<?> recordType, @Nullable Class<?> enclosingRecord, ConfigurationNode node, List<Method> parentAccessors, List<Option> options) throws SerializationException {
        Map<String, RecordComponent> components = new HashMap<>();
        for (RecordComponent component : recordType.getRecordComponents()) {
            components.put(component.getName(), component);
        }

        for (FieldData<?, ?> field : ConfigMapping.mapper(recordType).fields()) {
            ConfigurationNode fieldNode = field.resolveNode(node);
            if (fieldNode == null) {
                continue;
            }
            RecordComponent component = components.get(field.name());
            List<Method> accessors = new ArrayList<>(parentAccessors);
            accessors.add(component.getAccessor());

            RestartRequired requirement = component.getAnnotation(RestartRequired.class);
            if (requirement != null && appliesTo(requirement, enclosingRecord)) {
                options.add(new Option(fieldNode.path(), List.copyOf(accessors)));
            }

            Class<?> fieldType = component.getType();
            if (fieldType.isRecord() && fieldType.isAnnotationPresent(ConfigSerializable.class)) {
                collect(fieldType, recordType, fieldNode, accessors, options);
            }
        }
    }

    private static boolean appliesTo(RestartRequired requirement, @Nullable Class<?> enclosingRecord) {
        Class<?>[] scope = requirement.onlyIn();
        return scope.length == 0 || Arrays.asList(scope).contains(enclosingRecord);
    }

    private record Option(NodePath path, List<Method> accessors) {
        private Object read(RootConfig root) {
            Object value = root;
            try {
                for (Method accessor : accessors) {
                    value = accessor.invoke(value);
                }
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not read restart-required option at " + path, exception);
            }
            return value;
        }
    }
}
