package link.e4all.translate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;

/**
 * Shared context for the legacy cross-version (ViaProxy) and vanilla-join
 * tunnel support. Each legacy Minecraft version supplies its config values and
 * a chat sink at startup.
 */
public final class LegacyTranslate {
    public static final class Options {
        public final boolean vanillaJoinEnabled;
        public final String vanillaTunnelMode;
        public final String pinggyServer;
        public final int pinggyPort;
        public final boolean crossVersionTranslation;
        public final boolean autoDownloadViaProxy;
        public final int viaProxyMemoryMb;
        public final String viaProxyJavaPath;
        public final boolean offlineMode;
        public final boolean debugLogging;

        public Options(
                boolean vanillaJoinEnabled,
                String vanillaTunnelMode,
                String pinggyServer,
                int pinggyPort,
                boolean crossVersionTranslation,
                boolean autoDownloadViaProxy,
                int viaProxyMemoryMb,
                String viaProxyJavaPath,
                boolean offlineMode,
                boolean debugLogging
        ) {
            this.vanillaJoinEnabled = vanillaJoinEnabled;
            this.vanillaTunnelMode = vanillaTunnelMode;
            this.pinggyServer = pinggyServer;
            this.pinggyPort = pinggyPort;
            this.crossVersionTranslation = crossVersionTranslation;
            this.autoDownloadViaProxy = autoDownloadViaProxy;
            this.viaProxyMemoryMb = viaProxyMemoryMb;
            this.viaProxyJavaPath = viaProxyJavaPath;
            this.offlineMode = offlineMode;
            this.debugLogging = debugLogging;
        }
    }

    public interface OptionsProvider {
        Options get();
    }

    private static volatile OptionsProvider optionsProvider;
    private static volatile Consumer<String> domainConsumer;
    private static volatile Path configDir;

    private LegacyTranslate() {
    }

    public static void configure(Path dir, OptionsProvider provider, Consumer<String> domainConsumer) {
        configDir = dir;
        optionsProvider = provider;
        LegacyTranslate.domainConsumer = domainConsumer;
    }

    public static Options options() {
        OptionsProvider provider = optionsProvider;
        if (provider != null) {
            try {
                Options options = provider.get();
                if (options != null) {
                    return options;
                }
            } catch (Throwable ignored) {
            }
        }
        return new Options(
                true,
                "auto",
                "free.pinggy.io",
                443,
                true,
                true,
                512,
                "",
                false,
                false
        );
    }

    public static Path rootDir() {
        Path dir = configDir;
        if (dir == null) {
            dir = Paths.get(System.getProperty("user.dir", "."));
        }
        Path root = dir.resolve("e4all");
        try {
            Files.createDirectories(root);
        } catch (Throwable ignored) {
        }
        return root;
    }

    public static Path viaProxyDir() {
        return rootDir().resolve("viaproxy");
    }

    public static void notifyDomain(String domain) {
        Consumer<String> consumer = domainConsumer;
        if (consumer != null && domain != null) {
            try {
                consumer.accept(domain);
            } catch (Throwable ignored) {
            }
        }
    }
}
