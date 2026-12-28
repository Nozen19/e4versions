package link.e4all.translate;

import org.tinylog.Logger;
import org.tinylog.TaggedLogger;

import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * Starts and stops the ViaProxy translation server and the relay-free
 * vanilla-join tunnel for the legacy builds.
 */
public final class LegacyCrossVersion {
    private static final TaggedLogger LOGGER = Logger.tag("e4all_legacy");
    private static final Object LOCK = new Object();

    private static volatile VanillaTunnel tunnel;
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

            VanillaTunnel previous = tunnel;
            tunnel = null;
            if (previous != null) {
                try {
                    previous.stop();
                } catch (Throwable ignored) {
                }
            }
            String mode = options.vanillaTunnelMode == null ? "auto" : options.vanillaTunnelMode.trim();
            if (port > 0 && options.vanillaJoinEnabled && !mode.isEmpty() && !mode.equalsIgnoreCase("off")) {
                final int fallbackPort = port;
                VanillaTunnel created = new VanillaTunnel(
                        mode,
                        options.boreServer,
                        options.borePort,
                        options.pinggyServer,
                        options.pinggyPort,
                        new IntSupplier() {
                            @Override
                            public int getAsInt() {
                                return resolveTargetPort(fallbackPort);
                            }
                        },
                        new Consumer<String>() {
                            @Override
                            public void accept(String address) {
                                LegacyTranslate.notifyDomain(address);
                            }
                        },
                        new Consumer<String>() {
                            @Override
                            public void accept(String reason) {
                                LOGGER.warn("e4versions: vanilla join tunnel unavailable: {}", reason);
                            }
                        },
                        new Consumer<String>() {
                            @Override
                            public void accept(String message) {
                                LOGGER.info(message);
                            }
                        }
                );
                tunnel = created;
                created.startAsync();
            }
        }
    }

    private static int resolveTargetPort(int fallbackPort) {
        try {
            if (ViaProxyServer.isEnabled()) {
                int port = ViaProxyServer.get().awaitProxyPort(90_000L);
                if (port > 0) {
                    return port;
                }
            }
        } catch (Throwable t) {
            LOGGER.warn("e4all cross-version: ViaProxy is unavailable ({}); the vanilla tunnel uses the LAN port",
                    ViaProxyServer.get().lastError());
        }
        return fallbackPort;
    }

    public static void stopHost() {
        synchronized (LOCK) {
            VanillaTunnel previous = tunnel;
            tunnel = null;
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
