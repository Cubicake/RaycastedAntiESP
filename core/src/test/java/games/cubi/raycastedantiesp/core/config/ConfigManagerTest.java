package games.cubi.raycastedantiesp.core.config;

import games.cubi.raycastedantiesp.core.config.engine.EngineMode;
import games.cubi.raycastedantiesp.core.config.raycast.NamespacedKey;
import games.cubi.raycastedantiesp.core.config.raycast.BlockSelector;
import games.cubi.reconfigurate.ConfigLoadException;
import org.geysermc.configurate.yaml.NodeStyle;
import org.geysermc.configurate.yaml.YamlConfigurationLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.NodePath;
import org.spongepowered.configurate.loader.HeaderMode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigManagerTest {
    private static final String RESTART_NOTICE = "Changing this setting requires a restart.";

    @TempDir
    Path directory;

    @Test
    void freshConfigLoadsInTwoPhasesFromCodeDefaults() {
        ConfigManager manager = new ConfigManager(directory);

        assertEquals(LoggingConfig.DEFAULT, manager.getLoggingConfig());
        assertFalse(Files.exists(configPath()));
        manager.loadLoggingConfig();

        assertEquals(RootConfig.DEFAULT.loggingConfig(), manager.getLoggingConfig());
        assertThrows(IllegalStateException.class, manager::getDebugConfig);
        assertThrows(IllegalStateException.class, manager::getConfigValues);

        manager.completeInitialLoad();

        assertEquals(RootConfig.DEFAULT.debugConfig(), manager.getDebugConfig());
        assertEquals(RootConfig.DEFAULT.engineConfig(), manager.getEngineConfig());
        assertEquals(RootConfig.DEFAULT.checksConfig().playerConfig(), manager.getPlayerConfig());
        assertTrue(Files.isRegularFile(configPath()));
    }

    @Test
    void lateCompletionCanOnlyRunOnce() {
        ConfigManager manager = earlyManager();

        manager.completeInitialLoad();

        assertThrows(IllegalStateException.class, manager::completeInitialLoad);
    }

    @Test
    void malformedSectionsUseTheirDefaultsWithoutLosingOtherOverrides() throws IOException {
        CommentedConfigurationNode node = defaultNode();
        boolean particles = !RootConfig.DEFAULT.debugConfig().particles().enabled();
        node.node("logging").raw("invalid");
        node.node("updates").raw(List.of("invalid"));
        node.node("checks", "player").comment("User-authored comment").raw("invalid");
        node.node("debug", "particles").raw(particles);
        saveNode(node);

        ConfigManager manager = earlyManager();
        assertEquals(LoggingConfig.DEFAULT, manager.getLoggingConfig());
        manager.completeInitialLoad();

        assertEquals(UpdateConfig.DEFAULT, manager.getUpdateConfig());
        assertEquals(RootConfig.DEFAULT.checksConfig().playerConfig(), manager.getPlayerConfig());
        assertEquals(particles, manager.getDebugConfig().particles());
        assertEquals("User-authored comment", loadNode().node("checks", "player").comment());
    }

    @Test
    void commandRepairsScalarAndListSectionsBeforePublishing() {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        for (String path : List.of("logging", "updates", "checks.player")) {
            for (String rawValue : List.of("invalid", "[invalid]")) {
                ConfigManager.SetConfigResult result = manager.setConfigValue(path, rawValue);

                assertTrue(result.success(), path + ": " + rawValue);
                assertTrue(result.repaired(), path + ": " + rawValue);
                assertEquals(LoggingConfig.DEFAULT, manager.getLoggingConfig());
                assertEquals(UpdateConfig.DEFAULT, manager.getUpdateConfig());
                assertEquals(RootConfig.DEFAULT.checksConfig().playerConfig(), manager.getPlayerConfig());
            }
        }
    }

    @Test
    void commandRepairsUnsupportedSoundSettingsBeforePublishing() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        for (String section : List.of("player", "entity")) {
            ConfigManager.SetConfigResult result = manager.setConfigValue("checks." + section + ".hide-sounds-when-hidden", "true");

            assertTrue(result.success());
            assertTrue(result.repaired());
            assertEquals(false, loadNode().node("checks", section, "hide-sounds-when-hidden").raw());
        }
        assertFalse(manager.getPlayerConfig().hideSoundsWhenHidden());
        assertFalse(manager.getEntityConfig().hideSoundsWhenHidden());
    }

    @Test
    void invalidValueAndCrossFieldViolationRepairOnlyTheirFields() throws IOException {
        ConfigManager manager = earlyManager();
        CommentedConfigurationNode node = loadNode();
        Object unrelatedValue = node.node("updates", "notify-in-game").raw();
        node.node("block-processor", "track-all-blocks").raw(false);
        node.node("checks", "chunk-section", "enabled").raw(true);
        saveNode(node);

        manager.completeInitialLoad();
        ConfigManager.SetConfigResult result = manager.setConfigValue("engine.async.processing-threads", "0");

        assertTrue(result.success());
        assertTrue(result.repaired());
        assertEquals(RootConfig.DEFAULT.engineConfig().asyncConfig(), manager.getEngineConfig().asyncConfig());
        assertEquals(RootConfig.DEFAULT.checksConfig().chunkSectionConfig().enabled(), manager.getChunkSectionConfig().enabled());
        assertEquals(unrelatedValue, loadNode().node("updates", "notify-in-game").raw());
    }

    @Test
    void invalidListElementResetsItsListWithoutLosingOtherOverrides() throws IOException {
        ConfigManager manager = earlyManager();
        CommentedConfigurationNode node = loadNode();
        boolean onlyCheckSneaking = !RootConfig.DEFAULT.checksConfig().playerConfig().onlyCheckSneaking();
        node.node("checks", "entity", "excluded-types").raw(List.of(1));
        node.node("checks", "player", "only-check-sneaking").raw(onlyCheckSneaking);
        saveNode(node);

        manager.completeInitialLoad();

        assertEquals(RootConfig.DEFAULT.checksConfig().entityConfig().excludedTypes(), manager.getEntityConfig().excludedTypes());
        assertEquals(onlyCheckSneaking, manager.getPlayerConfig().onlyCheckSneaking());
    }

    @Test
    void invalidBlockSelectorResetsItsListWithoutLosingOtherOverrides() throws IOException {
        ConfigManager manager = earlyManager();
        CommentedConfigurationNode node = loadNode();
        boolean onlyCheckSneaking = !RootConfig.DEFAULT.checksConfig().playerConfig().onlyCheckSneaking();
        node.node("checks", "tile-entity", "excluded-blocks").raw(List.of("minecraft:chest[]"));
        node.node("checks", "player", "only-check-sneaking").raw(onlyCheckSneaking);
        saveNode(node);

        manager.completeInitialLoad();

        assertEquals(RootConfig.DEFAULT.checksConfig().tileEntityConfig().excludedBlocks(), manager.getTileEntityConfig().excludedBlocks());
        assertEquals(onlyCheckSneaking, manager.getPlayerConfig().onlyCheckSneaking());
    }

    @Test
    void locationSourceChangeThroughSetRequiresRestart() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        ConfigManager.SetConfigResult result = manager.setConfigValue("location-source.key", "external-provider:source");

        assertFalse(result.success());
        assertEquals("location-source.key cannot be changed without a restart.", result.message());
        assertEquals(PlayerLocationSourceConfig.DEFAULT, manager.getPlayerLocationSourceConfig());
        assertEquals(PlayerLocationSourceConfig.DEFAULT.key().toString(), loadNode().node("location-source", "key").raw());
    }

    @Test
    void locationSourceFileEditAppliesOnRestart() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        String configuredKey = "external-provider:source";
        CommentedConfigurationNode node = loadNode();
        node.node("location-source", "key").raw(configuredKey);
        saveNode(node);

        ConfigLoadException exception = assertThrows(ConfigLoadException.class, manager::load);

        assertEquals("location-source.key cannot be changed without a restart.", exception.getMessage());
        assertEquals(PlayerLocationSourceConfig.DEFAULT, manager.getPlayerLocationSourceConfig());

        ConfigManager restartedManager = earlyManager();
        restartedManager.completeInitialLoad();
        restartedManager.load();

        assertEquals(configuredKey, restartedManager.getPlayerLocationSourceConfig().key().toString());
    }

    @Test
    void replacementBlocksLoadForExistingAndCustomDimensionsOnRestart() throws IOException {
        var old = defaultNode();
        old.node("checks", "tile-entity").removeChild("replacement-blocks");
        saveNode(old);
        var manager = earlyManager();
        manager.completeInitialLoad();
        assertEquals(RootConfig.DEFAULT.checksConfig().tileEntityConfig().replacementBlocks(),
                manager.getTileEntityConfig().replacementBlocks());

        var node = loadNode();
        var rule = node.node("checks", "tile-entity", "replacement-blocks", "custom:moon");
        rule.node("above").raw("minecraft:end_stone");
        rule.node("below").raw("minecraft:stone");
        rule.node("split-y-level").raw(-12);
        saveNode(node);
        assertThrows(ConfigLoadException.class, manager::load);
        var restarted = earlyManager();
        restarted.completeInitialLoad();
        var blocks = restarted.getTileEntityConfig().replacementBlocks().get(new NamespacedKey("custom:moon"));
        assertEquals(-12, blocks.splitYLevel());
        assertEquals("minecraft:end_stone", blocks.above());
        assertEquals("minecraft:stone", blocks.below());
    }

    @Test
    void malformedReplacementDimensionIsRepairedAtLoad() throws IOException {
        var node = defaultNode();
        var rules = node.node("checks", "tile-entity", "replacement-blocks");
        rules.node("Invalid:dimension").from(rules.node("minecraft:overworld"));
        saveNode(node);
        var manager = earlyManager();
        manager.completeInitialLoad();
        assertEquals(RootConfig.DEFAULT.checksConfig().tileEntityConfig().replacementBlocks(),
                manager.getTileEntityConfig().replacementBlocks());
        assertTrue(loadNode().node("checks", "tile-entity", "replacement-blocks", "Invalid:dimension").virtual());
    }

    @Test
    void playerEntityAndChunkSectionTogglesRequireRestart() throws IOException {
        CommentedConfigurationNode startup = defaultNode();
        startup.node("block-processor", "track-all-blocks").raw(true);
        saveNode(startup);
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        for (String check : List.of("player", "entity", "chunk-section")) {
            CommentedConfigurationNode edited = startup.copy();
            CommentedConfigurationNode enabled = edited.node("checks", check, "enabled");
            enabled.raw(!enabled.getBoolean());
            saveNode(edited);

            ConfigLoadException exception = assertThrows(ConfigLoadException.class, manager::load);

            assertEquals("checks." + check + ".enabled cannot be changed without a restart.", exception.getMessage());
            assertEquals(ChecksConfig.DEFAULT.playerConfig().enabled(), manager.getPlayerConfig().enabled());
            assertEquals(ChecksConfig.DEFAULT.entityConfig().enabled(), manager.getEntityConfig().enabled());
            assertEquals(ChecksConfig.DEFAULT.chunkSectionConfig().enabled(), manager.getChunkSectionConfig().enabled());
        }
    }

    @Test
    void tileEntityToggleAppliesOnReload() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        boolean enabled = !manager.getTileEntityConfig().enabled();
        CommentedConfigurationNode edited = loadNode();
        edited.node("checks", "tile-entity", "enabled").raw(enabled);
        saveNode(edited);

        manager.load();

        assertEquals(enabled, manager.getTileEntityConfig().enabled());
    }

    @Test
    void invalidCubiKeyIsRepairedAtTheConfigPath() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        for (String invalidValue : List.of("42", "missing-separator", "':source'", "'provider:'", "'provider: '")) {
            ConfigManager.SetConfigResult result = manager.setConfigValue("location-source.key", invalidValue);

            assertTrue(result.success(), invalidValue);
            assertTrue(result.repaired(), invalidValue);
            assertTrue(result.message().contains("location-source.key"));
            assertEquals(PlayerLocationSourceConfig.DEFAULT, manager.getPlayerLocationSourceConfig());
            assertEquals(PlayerLocationSourceConfig.DEFAULT.key().toString(), loadNode().node("location-source", "key").raw());
        }
    }

    @Test
    void excludedBlockMutationIsSavedForRestartWithoutChangingActiveSnapshot() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        BlockSelector added = BlockSelector.parse("example:block");

        ConfigManager.SetConfigResult result = manager.addConfigListValue("checks.tile-entity.excluded-blocks", added.toString());

        assertTrue(result.success());
        assertTrue(result.restartRequired());
        assertEquals("checks.tile-entity.excluded-blocks cannot be changed without a restart.", result.message());
        assertEquals(RootConfig.DEFAULT.checksConfig().tileEntityConfig().excludedBlocks(), manager.getTileEntityConfig().excludedBlocks());
        assertTrue(loadNode().node("checks", "tile-entity", "excluded-blocks").getList(String.class).contains(added.toString()));
    }

    @Test
    void excludedEntityRemovalIsSavedForRestart() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        String removed = "minecraft:arrow";

        ConfigManager.SetConfigResult result = manager.removeConfigListValue("checks.entity.excluded-types", removed);

        assertTrue(result.success());
        assertTrue(result.restartRequired());
        assertEquals("checks.entity.excluded-types cannot be changed without a restart.", result.message());
        assertTrue(manager.getEntityConfig().excludedTypes().contains(removed));
        assertFalse(loadNode().node("checks", "entity", "excluded-types").getList(String.class).contains(removed));

        ConfigManager restartedManager = earlyManager();
        restartedManager.completeInitialLoad();
        assertFalse(restartedManager.getEntityConfig().excludedTypes().contains(removed));
    }

    @Test
    void reorderedEntityExclusionsAllowLiveReload() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        CommentedConfigurationNode edited = loadNode();
        CommentedConfigurationNode excludedTypes = edited.node("checks", "entity", "excluded-types");
        excludedTypes.raw(excludedTypes.getList(String.class).reversed());
        boolean particles = !manager.getDebugConfig().particles().enabled();
        edited.node("debug", "particles").raw(particles);
        saveNode(edited);

        manager.load();

        assertEquals(ChecksConfig.DEFAULT.entityConfig().excludedTypes(), manager.getEntityConfig().excludedTypes());
        assertEquals(particles, manager.getDebugConfig().particles());
    }

    @Test
    void migrationPrefersExistingDestinationAndPreservesUnrelatedValues() throws IOException {
        CommentedConfigurationNode node = defaultNode();
        byte destinationLevel = differentValidLevel(RootConfig.DEFAULT.loggingConfig().info().level());
        byte legacyLevel = differentValidLevel(destinationLevel);
        boolean soundEnabled = !RootConfig.DEFAULT.checksConfig().soundEffectsConfig().enabled();
        String unknownValue = "preserve-me";
        node.node("config-version").raw("2.0");
        node.node("logging", "info", "level").raw(destinationLevel);
        node.node("debug", "info-level").raw(legacyLevel);
        node.node("checks", "sound-effects", "enabled").raw(soundEnabled);
        node.node("checks", "tile-entity", "excluded-blocks").raw(null);
        node.node("unknown-setting").raw(unknownValue);
        node.node("block-processor", "packetevents", "tile-entity-exempted-ids").raw(List.of(1));
        saveNode(node);

        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        CommentedConfigurationNode migrated = loadNode();

        assertEquals(destinationLevel, manager.getLoggingConfig().info().level());
        assertEquals(soundEnabled, manager.getSoundEffectsConfig().enabled());
        assertEquals(RootConfig.CURRENT_VERSION, migrated.node("config-version").getString());
        assertTrue(migrated.node("debug", "info-level").virtual());
        assertTrue(migrated.node("block-processor", "packetevents").virtual());
        assertEquals(
                RootConfig.DEFAULT.checksConfig().tileEntityConfig().excludedBlocks().stream().map(BlockSelector::toString).toList(),
                migrated.node("checks", "tile-entity", "excluded-blocks").getList(String.class)
        );
        assertEquals(unknownValue, migrated.node("unknown-setting").getString());

        String afterMigration = Files.readString(configPath());
        manager.load();
        assertEquals(afterMigration, Files.readString(configPath()));
    }

    @Test
    void acceptedEnumSpellingsArePersistedCanonically() throws IOException {
        CommentedConfigurationNode node = defaultNode();
        node.node("engine", "mode").raw("SiMpLe");
        node.node("block-processor", "mode").raw(
                RootConfig.DEFAULT.blockProcessorConfig().mode().getName().toUpperCase(java.util.Locale.ROOT)
        );
        saveNode(node);

        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        CommentedConfigurationNode canonical = loadNode();

        assertEquals(EngineMode.ASYNC, manager.getEngineConfig().mode());
        assertEquals(EngineMode.ASYNC.getName(), canonical.node("engine", "mode").raw());
        assertEquals(
                RootConfig.DEFAULT.blockProcessorConfig().mode().getName(),
                canonical.node("block-processor", "mode").raw()
        );
    }

    @Test
    void invalidScalarShapeAndEnumUseTheirFieldDefaults() {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        ConfigManager.SetConfigResult scalarResult = manager.setConfigValue("debug.timings", "{invalid: shape}");
        ConfigManager.SetConfigResult enumResult = manager.setConfigValue("engine.mode", "definitely-invalid");

        assertTrue(scalarResult.success());
        assertTrue(scalarResult.repaired());
        assertEquals(RootConfig.DEFAULT.debugConfig().timings(), manager.getDebugConfig().timings());
        assertTrue(enumResult.success());
        assertTrue(enumResult.repaired());
        assertEquals(RootConfig.DEFAULT.engineConfig().mode(), manager.getEngineConfig().mode());
    }

    @Test
    void commandSectionsFillMissingFieldsAndNullUsesTheFieldDefault() {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        boolean particles = !RootConfig.DEFAULT.debugConfig().particles().enabled();

        ConfigManager.SetConfigResult sectionResult = manager.setConfigValue(
                "debug",
                "{particles: " + particles + "}"
        );
        ConfigManager.SetConfigResult nullResult = manager.setConfigValue("updates.notify-in-game", "null");

        assertTrue(sectionResult.success());
        assertEquals(particles, manager.getDebugConfig().particles());
        assertEquals(RootConfig.DEFAULT.debugConfig().timings(), manager.getDebugConfig().timings());
        assertTrue(nullResult.success());
        assertTrue(nullResult.repaired());
        assertEquals(RootConfig.DEFAULT.updateConfig().notifyInGame(), manager.getUpdateConfig().notifyInGame());
    }

    @Test
    void fatalReloadRetainsActiveSnapshotAndDoesNotRewriteFile() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        LoggingConfig activeLogging = manager.getLoggingConfig();
        CommentedConfigurationNode node = loadNode();
        String unsupportedVersion = RootConfig.CURRENT_VERSION + "-future";
        node.node("config-version").raw(unsupportedVersion);
        saveNode(node);
        String beforeReload = Files.readString(configPath());

        assertThrows(ConfigLoadException.class, manager::load);

        assertEquals(activeLogging, manager.getLoggingConfig());
        assertEquals(beforeReload, Files.readString(configPath()));
    }

    @Test
    void commandCannotPublishAnUnsupportedVersion() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        String beforeMutation = Files.readString(configPath());

        ConfigManager.SetConfigResult result = manager.setConfigValue(
                "config-version",
                "'" + RootConfig.CURRENT_VERSION + "-future'"
        );

        assertFalse(result.success());
        assertEquals(beforeMutation, Files.readString(configPath()));
        assertEquals(RootConfig.CURRENT_VERSION, manager.getConfigValues().get("config-version"));
    }

    @Test
    void malformedYamlIsNotOverwritten() throws IOException {
        String malformed = "invalid: [";
        Files.writeString(configPath(), malformed);
        ConfigManager manager = new ConfigManager(directory);

        assertThrows(ConfigLoadException.class, manager::loadLoggingConfig);
        assertEquals(malformed, Files.readString(configPath()));
    }

    @Test
    void missingMappedCommentsArePersisted() throws IOException {
        CommentedConfigurationNode node = defaultNode();
        CommentedPath expected = firstComment(node, NodePath.path());
        clearComments(node);
        saveNode(node);

        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        assertEquals(expected.comment(), loadNode().node(expected.path().array()).comment());
    }

    @Test
    void freshConfigWritesRestartGuidanceOncePerAnnotatedOption() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        manager.load();
        CommentedConfigurationNode saved = loadNode();

        for (String path : List.of(
                "engine.mode", "block-processor.mode", "block-processor.track-all-blocks", "location-source.key",
                "checks.player.enabled", "checks.entity.enabled", "checks.chunk-section.enabled",
                "checks.entity.excluded-types", "checks.tile-entity.excluded-blocks", "checks.tile-entity.replacement-blocks")) {
            String comment = saved.node((Object[]) path.split("\\.")).comment();
            assertNotNull(comment, path);
            assertEquals(1, comment.lines().filter(RESTART_NOTICE::equals).count(), path);
        }
        assertEquals("Track every block rather than only tile entities.\n" + RESTART_NOTICE, saved.node("block-processor", "track-all-blocks").comment());
        assertEquals(RESTART_NOTICE, saved.node("engine", "mode").comment());
        assertEquals("Whether this category is checked.", saved.node("checks", "tile-entity", "enabled").comment());
    }

    @Test
    void restartGuidanceFillsMissingCommentsAndPreservesExistingComments() throws IOException {
        CommentedConfigurationNode edited = defaultNode();
        edited.node("engine", "mode").comment(null);
        edited.node("location-source", "key").comment("User-authored source guidance");
        saveNode(edited);

        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();

        CommentedConfigurationNode saved = loadNode();
        assertEquals(RESTART_NOTICE, saved.node("engine", "mode").comment());
        assertEquals("User-authored source guidance", saved.node("location-source", "key").comment());
    }

    @Test
    void freshConfigWritesGuidanceAboveIndividualEntries() throws IOException {
        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        CommentedConfigurationNode defaults = defaultNode().node("checks", "entity", "excluded-types");
        CommentedConfigurationNode saved = loadNode().node("checks", "entity", "excluded-types");
        List<String> lines = Files.readAllLines(configPath()).stream().map(String::strip).toList();

        assertEquals(defaults.raw(), saved.raw());
        for (int index = 0; index < defaults.childrenList().size(); index++) {
            String comment = defaults.node(index).comment();
            assertEquals(comment, saved.node(index).comment());
            if (comment != null) {
                String[] commentLines = comment.split("\\R");
                int line = lines.indexOf("# " + commentLines[commentLines.length - 1]);
                assertTrue(line >= 0);
                assertEquals("- " + defaults.node(index).getString(), lines.get(line + 1));
            }
        }
    }

    @Test
    void missingEntryCommentsArePersistedWithoutOtherChanges() throws IOException {
        CommentedConfigurationNode node = defaultNode();
        CommentedConfigurationNode list = node.node("checks", "entity", "excluded-types");
        for (CommentedConfigurationNode child : list.childrenList()) {
            child.comment(null);
        }
        saveNode(node);

        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        CommentedConfigurationNode defaults = defaultNode().node("checks", "entity", "excluded-types");
        CommentedConfigurationNode saved = loadNode().node("checks", "entity", "excluded-types");

        assertEquals(defaults.raw(), saved.raw());
        for (int index = 0; index < defaults.childrenList().size(); index++) {
            assertEquals(defaults.node(index).comment(), saved.node(index).comment());
        }

        String content = Files.readString(configPath());
        Files.setLastModifiedTime(configPath(), FileTime.fromMillis(1_000));
        FileTime modified = Files.getLastModifiedTime(configPath());
        manager.load();
        assertEquals(content, Files.readString(configPath()));
        assertEquals(modified, Files.getLastModifiedTime(configPath()));
    }

    @Test
    void entryCommentMergePreservesReorderedSubsetAndUserComments() throws IOException {
        CommentedConfigurationNode node = defaultNode();
        CommentedConfigurationNode list = node.node("checks", "entity", "excluded-types");
        List<String> values = List.of("minecraft:block_display", "minecraft:arrow", "example:custom", "minecraft:potion", "minecraft:wither");
        list.raw(values);
        clearComments(list);
        list.comment("Existing consolidated guidance");
        list.node(1).comment("User-authored projectile guidance");
        list.node(2).comment("User-authored custom entry guidance");
        saveNode(node);

        ConfigManager manager = earlyManager();
        manager.completeInitialLoad();
        CommentedConfigurationNode saved = loadNode().node("checks", "entity", "excluded-types");
        CommentedConfigurationNode defaults = defaultNode().node("checks", "entity", "excluded-types");

        assertEquals(values, saved.getList(String.class));
        assertEquals("Existing consolidated guidance", saved.comment());
        assertEquals("User-authored projectile guidance", saved.node(1).comment());
        assertEquals("User-authored custom entry guidance", saved.node(2).comment());
        assertNull(saved.node(4).comment());
        for (CommentedConfigurationNode child : defaults.childrenList()) {
            if (values.get(0).equals(child.getString())) {
                assertEquals(child.comment(), saved.node(0).comment());
            } else if (values.get(3).equals(child.getString())) {
                assertEquals(child.comment(), saved.node(3).comment());
            }
        }
    }

    private ConfigManager earlyManager() {
        ConfigManager manager = new ConfigManager(directory);
        manager.loadLoggingConfig();
        return manager;
    }

    private Path configPath() {
        return directory.resolve("config.yml");
    }

    private CommentedConfigurationNode defaultNode() {
        return new ConfigManager(directory).createDefaultNode();
    }

    private CommentedConfigurationNode loadNode() throws IOException {
        return loader().load();
    }

    private void saveNode(CommentedConfigurationNode node) throws IOException {
        loader().save(node);
    }

    private YamlConfigurationLoader loader() {
        return YamlConfigurationLoader.builder()
                .path(configPath())
                .nodeStyle(NodeStyle.BLOCK)
                .headerMode(HeaderMode.PRESERVE)
                .defaultOptions(ConfigMapping.options())
                .build();
    }

    private byte differentValidLevel(byte level) {
        return level == 0 ? (byte) 1 : (byte) 0;
    }

    private CommentedPath firstComment(CommentedConfigurationNode node, NodePath path) {
        if (node.comment() != null) {
            return new CommentedPath(path, node.comment());
        }
        for (var entry : node.childrenMap().entrySet()) {
            CommentedPath found = firstComment(
                    (CommentedConfigurationNode) entry.getValue(),
                    path.plus(NodePath.path(entry.getKey()))
            );
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private void clearComments(CommentedConfigurationNode node) {
        node.comment(null);
        for (var child : node.childrenMap().values()) {
            clearComments((CommentedConfigurationNode) child);
        }
        for (var child : node.childrenList()) {
            clearComments((CommentedConfigurationNode) child);
        }
    }

    private record CommentedPath(NodePath path, String comment) {
    }

}
