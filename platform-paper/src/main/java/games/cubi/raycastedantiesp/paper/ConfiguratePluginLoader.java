package games.cubi.raycastedantiesp.paper;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.graph.Exclusion;
import org.eclipse.aether.repository.RemoteRepository;

import java.util.List;

public final class ConfiguratePluginLoader implements PluginLoader {
    @Override
    public void classloader(PluginClasspathBuilder classpathBuilder) {
        try {
            Class.forName("org.geysermc.configurate.yaml.YamlConfigurationLoader", false, getClass().getClassLoader());
            return;
        } catch (ClassNotFoundException ignored) {
            // Older Paper versions need the Geyser YAML loader alongside their existing Configurate core.
        }

        MavenLibraryResolver resolver = new MavenLibraryResolver();
        resolver.addRepository(new RemoteRepository.Builder("papermc", "default", "https://repo.papermc.io/repository/maven-public/").build());
        resolver.addDependency(new Dependency(new DefaultArtifact("org.geysermc.configurate:configurate-yaml:4.3.0"), null)
                .setExclusions(List.of(new Exclusion("org.geysermc.configurate", "configurate-core", "*", "*"))));
        classpathBuilder.addLibrary(resolver);
    }
}
