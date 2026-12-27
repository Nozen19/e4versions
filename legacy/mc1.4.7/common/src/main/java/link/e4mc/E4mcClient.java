package link.e4mc;

import dev.xhyrom.e4mc.cloudflared.CloudflaredWrapper;
import link.e4mc.command.CommandE4mc;
import link.e4mc.command.CommandServerBanCompat;
import link.e4mc.command.CommandServerBanlistCompat;
import link.e4mc.command.CommandServerPardonCompat;
import link.e4mc.command.CommandServerWhitelistCompat;
import link.e4mc.platform.Services;
import link.e4mc.session.E4mcSession;
import net.minecraft.command.*;
import org.tinylog.Logger;
import org.tinylog.TaggedLogger;

import java.net.ServerSocket;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class E4mcClient {
    public static final String MOD_ID = "e4all_legacy";

    public static E4mcSession session;
    public static int localRelayPort;
    public static final TaggedLogger LOGGER = Logger.tag(MOD_ID);

    private static final Map<String, Integer> activeProxies = new ConcurrentHashMap<>();
    private static final Map<String, CloudflaredWrapper> activeProxyProcesses = new ConcurrentHashMap<>();
    private static final int MAX_ACTIVE_PROXIES = 16;
    private static boolean cloudflaredAvailable = false;

    public static void init() {
        Config.INSTANCE.id();
        link.e4all.translate.LegacyTranslate.configure(Services.AGNOS.configDir(),
                new link.e4all.translate.LegacyTranslate.OptionsProvider() {
                    @Override
                    public link.e4all.translate.LegacyTranslate.Options get() {
                        return Config.translateOptions();
                    }
                },
                new java.util.function.Consumer<String>() {
                    @Override
                    public void accept(String domain) {
                        if (Services.AGNOS.isClient()) {
                            net.minecraft.client.Minecraft.getMinecraft().ingameGUI.getChatGUI()
                                    .printChatMessage("[e4versions] No mod needed for guests. Vanilla Minecraft can join at " + domain + ".");
                        }
                    }
                });
        link.e4all.translate.ViaProxyServer.get().prefetchAsync();

        // Cloudflared is not used by e4versions legacy builds.
        cloudflaredAvailable = false;

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            link.e4all.translate.LegacyCrossVersion.stopHost();
            if (session != null)
                session.stop();

            cleanupClientProxies();
        }, "e4mc-retro-shutdown-hook"));
    }

    private static void ensureProxyCapacity() {
        if (activeProxies.size() >= MAX_ACTIVE_PROXIES) {
            evictOldestProxy();
        }
    }

    private static void evictOldestProxy() {
        synchronized (activeProxies) {
            if (activeProxies.isEmpty()) {
                return;
            }

            String hostToEvict = activeProxies.keySet().iterator().next();
            activeProxies.remove(hostToEvict);
            CloudflaredWrapper wrapper = activeProxyProcesses.remove(hostToEvict);

            if (wrapper != null) {
                try {
                    wrapper.stop();
                } catch (Exception e) {
                    LOGGER.error(e, "failed to stop cloudflared client proxy for host {} during eviction", hostToEvict);
                }
            }
        }
    }

    public static void startHostSession() {
        link.e4all.translate.LegacyCrossVersion.startHost(localRelayPort, "1.4.6-1.4.7");
        if (session == null || session.getState() == E4mcSession.State.STOPPED) {
            session = new TunnelHostSession();
        }
    }

    private static final class TunnelHostSession implements E4mcSession {
        private volatile E4mcSession.State state = E4mcSession.State.STARTED;

        @Override
        public void startAsync() {
            state = E4mcSession.State.STARTED;
        }

        @Override
        public void stop() {
            state = E4mcSession.State.STOPPED;
        }

        @Override
        public E4mcSession.State getState() {
            return state;
        }
    }

    public static void onLanOpened(String address) {
        if (address == null) {
            return;
        }

        int separator = address.lastIndexOf(':');
        if (separator < 0 || separator == address.length() - 1) {
            LOGGER.error("failed to parse LAN address: {}", address);
            return;
        }

        try {
            localRelayPort = Integer.parseInt(address.substring(separator + 1));
        } catch (NumberFormatException e) {
            LOGGER.error(e, "failed to parse LAN port from address: {}", address);
            return;
        }

        LOGGER.info("e4mc local TCP relay listening on " + localRelayPort);
        startHostSession();
    }

    public static void stopHostSession() {
        link.e4all.translate.LegacyCrossVersion.stopHost();
        if (session != null) {
            session.stop();
            session = null;
        }
    }

    public static void cleanupClientProxies() {
        for (CloudflaredWrapper wrapper : activeProxyProcesses.values()) {
            try {
                wrapper.stop();
            } catch (Exception e) {
                LOGGER.error(e, "failed to stop cloudflared client proxy during cleanup");
            }
        }

         activeProxyProcesses.clear();
         activeProxies.clear();
    }

    public static int getOrCreateClientProxy(String host) {
        if (!cloudflaredAvailable) {
            LOGGER.error("cannot create cloudflared client proxy for host {} because cloudflared is not available.", host);
            throw new IllegalStateException(
                    "cloudflared is not available; cannot create client proxy for host: " + host
            );
        }

        ensureProxyCapacity();

        return activeProxies.computeIfAbsent(host, targetHost -> {
            try (ServerSocket s = new ServerSocket(0)) {
                int port = s.getLocalPort();
                CloudflaredWrapper wrapper = new CloudflaredWrapper();
                wrapper.startClientProxy(targetHost, port);

                activeProxyProcesses.put(targetHost, wrapper);
                return port;
            } catch (Exception e) {
                throw new IllegalStateException(
                        "failed to allocate port for cloudflared proxy on host: " + targetHost, e
                );
            }
        });
    }

    public static List<CommandBase> commands() {
        if (Services.AGNOS.isClient() && Config.INSTANCE.restoreDedicatedCommands.value()) {
            return Arrays.asList(
                    new CommandServerBanCompat(),
                    new CommandServerBanlistCompat(),
                    new CommandServerPardonCompat(),
                    new CommandServerWhitelistCompat(),
                    new CommandE4mc()
            );
        } else {
            return Collections.singletonList(
                    new CommandE4mc()
            );
        }
    }
}
