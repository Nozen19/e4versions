package link.e4all.translate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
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
        public final String boreServer;
        public final int borePort;
        public final String pinggyServer;
        public final int pinggyPort;
        public final String serveoServer;
        public final int serveoPort;
        public final String playitSecretKey;
        public final String playitAgentPath;
        public final boolean playitAutoDownload;
        public final boolean crossVersionTranslation;
        public final boolean autoDownloadViaProxy;
        public final int viaProxyMemoryMb;
        public final String viaProxyJavaPath;
        public final boolean offlineMode;
        public final boolean debugLogging;

        public Options(
                boolean vanillaJoinEnabled,
                String vanillaTunnelMode,
                String boreServer,
                int borePort,
                String pinggyServer,
                int pinggyPort,
                String serveoServer,
                int serveoPort,
                String playitSecretKey,
                String playitAgentPath,
                boolean playitAutoDownload,
                boolean crossVersionTranslation,
                boolean autoDownloadViaProxy,
                int viaProxyMemoryMb,
                String viaProxyJavaPath,
                boolean offlineMode,
                boolean debugLogging
        ) {
            this.vanillaJoinEnabled = vanillaJoinEnabled;
            this.vanillaTunnelMode = vanillaTunnelMode;
            this.boreServer = boreServer;
            this.borePort = borePort;
            this.pinggyServer = pinggyServer;
            this.pinggyPort = pinggyPort;
            this.serveoServer = serveoServer;
            this.serveoPort = serveoPort;
            this.playitSecretKey = playitSecretKey;
            this.playitAgentPath = playitAgentPath;
            this.playitAutoDownload = playitAutoDownload;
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
    private static volatile Consumer<String> noticeConsumer;
    private static volatile Consumer<String> playitSecretSaver;
    private static volatile Path configDir;

    private LegacyTranslate() {
    }

    public static void configure(Path dir, OptionsProvider provider, Consumer<String> domainConsumer) {
        configDir = dir;
        optionsProvider = provider;
        LegacyTranslate.domainConsumer = domainConsumer;
    }

    public static void setNoticeConsumer(Consumer<String> consumer) {
        noticeConsumer = consumer;
    }

    public static void setPlayitSecretSaver(Consumer<String> saver) {
        playitSecretSaver = saver;
    }

    public static boolean savePlayitSecret(String secret) {
        Consumer<String> saver = playitSecretSaver;
        if (saver == null || secret == null) {
            return false;
        }
        try {
            saver.accept(secret);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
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
                "bore.pub",
                7835,
                "free.pinggy.io",
                443,
                "serveo.net",
                22,
                "",
                "",
                true,
                true,
                true,
                512,
                "",
                false,
                false
        );
    }

    public static final String[] TUNNEL_MODES = {"auto", "playit", "bore", "pinggy", "serveo", "direct", "off"};

    public static String normalizeTunnelMode(String mode) {
        if (mode == null) {
            return "auto";
        }
        String trimmed = mode.trim().toLowerCase(Locale.ROOT);
        for (String candidate : TUNNEL_MODES) {
            if (candidate.equals(trimmed)) {
                return candidate;
            }
        }
        return "auto";
    }

    public static String nextTunnelMode(String current) {
        String mode = normalizeTunnelMode(current);
        for (int i = 0; i < TUNNEL_MODES.length; i++) {
            if (TUNNEL_MODES[i].equals(mode)) {
                return TUNNEL_MODES[(i + 1) % TUNNEL_MODES.length];
            }
        }
        return TUNNEL_MODES[0];
    }

    public static String tunnelModeButtonLabel(String current) {
        String mode = normalizeTunnelMode(current);
        if ("playit".equals(mode)) {
            return "Tunnel Mode: Playit.gg";
        }
        if ("bore".equals(mode)) {
            return "Tunnel Mode: Bore";
        }
        if ("pinggy".equals(mode)) {
            return "Tunnel Mode: Pinggy";
        }
        if ("serveo".equals(mode)) {
            return "Tunnel Mode: Serveo";
        }
        if ("direct".equals(mode)) {
            return "Tunnel Mode: P2P";
        }
        if ("off".equals(mode)) {
            return "Tunnel Mode: Off";
        }
        return "Tunnel Mode: Auto";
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

    public static void notifyNotice(String message) {
        Consumer<String> consumer = noticeConsumer;
        if (consumer != null && message != null) {
            try {
                consumer.accept(message);
            } catch (Throwable ignored) {
            }
        }
    }
}
