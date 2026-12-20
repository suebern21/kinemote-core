package com.suebern.kinemote;

import com.suebern.kinemote.storage.StorageConfig;
import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;

public final class KinemoteLoader implements PluginLoader {
    private static final String[] REMOTE_LIBRARIES = {
        "com.zaxxer:HikariCP:6.3.0",
        "org.mariadb.jdbc:mariadb-java-client:3.5.3"
    };

    @Override
    public void classloader(@NotNull PluginClasspathBuilder builder) {
        StorageConfig config;
        try {
            config = StorageConfig.load(builder.getContext().getDataDirectory());
        } catch (IOException e) {
            builder.getContext().getLogger().warn("{}", e.getMessage());
            return;
        }
        if (!config.type().remote()) return;
        var resolver = new MavenLibraryResolver();
        resolver.addRepository(new RemoteRepository.Builder("central", "default",
            "https://maven-central.storage-download.googleapis.com/maven2").build());
        for (var library : REMOTE_LIBRARIES) resolver.addDependency(new Dependency(new DefaultArtifact(library), null));
        builder.addLibrary(resolver);
    }
}
