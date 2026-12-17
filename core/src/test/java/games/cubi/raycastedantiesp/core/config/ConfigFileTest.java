package games.cubi.raycastedantiesp.core.config;

import games.cubi.reconfigurate.ConfigFile;
import games.cubi.reconfigurate.ConfigLoadException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConfigFileTest {
    @TempDir
    Path directory;

    @Test
    void failedSavePreservesOriginalAndRemovesTemporaryFile() throws IOException {
        Path configPath = directory.resolve("settings.yml");
        Files.writeString(configPath, "enabled: true\n");
        ConfigFile file = new ConfigFile(configPath, path -> {
            YamlConfigurationLoader.Builder builder = YamlConfigurationLoader.builder().path(path);
            if (!path.equals(configPath)) {
                builder.sink(() -> {
                    Files.writeString(path, "partial output");
                    throw new IOException("save failed");
                });
            }
            return builder.build();
        });
        CommentedConfigurationNode node = file.load();
        node.node("enabled").raw(false);

        assertThrows(ConfigLoadException.class, () -> file.save(node));

        assertEquals("enabled: true\n", Files.readString(configPath));
        try (var files = Files.list(directory)) {
            assertEquals(List.of(configPath), files.toList());
        }
    }
}
