package link.e4all.translate;

import org.tinylog.Logger;
import org.tinylog.TaggedLogger;

/**
 * Starts and stops the host-side public relay and ViaProxy translation server
 * for the legacy builds.
 */
public final class LegacyCrossVersion {
    private static final TaggedLogger LOGGER = Logger.tag("e4all_legacy");
    private static final Object LOCK = new Object();

    private static volatile LegacyRelayHostTunnel relay;
    private static volatile int localPort;

    private LegacyCrossVersion() {
    }

    public static void startHost(final int port) {
        startHost(port, null);
    }

    public static void startHost(final int port, final String backendVersion) {
        synchronized (LOCK) {
            localPort = port;
            final LegacyTranslate.Options options = LegacyTranslate.options();

            try {
                if (port > 0 && options.crossVersionTranslation) {
                    ViaProxyServer.get().prefetchAsync();
                    ViaProxyServer.get().start(port, backendVersion);
                } else {
                    ViaProxyServer.get().stop();
                }
            } catch (Throwable t) {
                LOGGER.warn("e4all cross-version: could not start translation: {}", t.getMessage());
            }

            LegacyRelayHostTunnel previous = relay;
            relay = null;
            if (previous != null) {
                try {
                    previous.stop();
                } catch (Throwable ignored) {
                }
            }
            if (port > 0 && options.publicRelayEnabled) {
                LegacyRelayHostTunnel tunnel = new LegacyRelayHostTunnel(port);
                relay = tunnel;
                tunnel.startAsync();
            }
        }
    }

    public static void stopHost() {
        synchronized (LOCK) {
            LegacyRelayHostTunnel previous = relay;
            relay = null;
            if (previous != null) {
                try {
                    previous.stop();
                } catch (Throwable ignored) {
                }
            }
            try {
                ViaProxyServer.get().stop();
            } catch (Throwable ignored) {
            }
        }
    }

    public static int localPort() {
        return localPort;
    }

    public static boolean isProxyEnabled() {
        return ViaProxyServer.isEnabled();
    }
}
