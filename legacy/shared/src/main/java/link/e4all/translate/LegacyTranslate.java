package link.e4all.translate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;

/**
 * Shared context for the legacy cross-version (ViaProxy) and host-only public
 * relay support. Each legacy Minecraft version supplies its config values and
 * a chat sink at startup.
 */
public final class LegacyTranslate {
    public static final class Options {
        public final boolean publicRelayEnabled;
        public final boolean publicRelayUseBroker;
        public final String publicRelayBrokerUrl;
        public final String publicRelayHost;
        public final int publicRelayPort;
        public final boolean crossVersionTranslation;
        public final boolean autoDownloadViaProxy;
        public final int viaProxyMemoryMb;
        public final String viaProxyJavaPath;
        public final boolean offlineMode;
        public final boolean debugLogging;

        public Options(
                boolean publicRelayEnabled,
                boolean publicRelayUseBroker,
                String publicRelayBrokerUrl,
                String publicRelayHost,
                int publicRelayPort,
                boolean crossVersionTranslation,
                boolean autoDownloadViaProxy,
                int viaProxyMemoryMb,
                String viaProxyJavaPath,
                boolean offlineMode,
                boolean debugLogging
        ) {
            this.publicRelayEnabled = publicRelayEnabled;
            this.publicRelayUseBroker = publicRelayUseBroker;
            this.publicRelayBrokerUrl = publicRelayBrokerUrl;
            this.publicRelayHost = publicRelayHost;
            this.publicRelayPort = publicRelayPort;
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
                true,
                "https://broker.e4mc.link/getBestRelay",
                "test.e4mc.link",
                25575,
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
