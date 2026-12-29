package link.e4all;

import io.netty.channel.ChannelHandler;
import io.netty.channel.EventLoopGroup;
import link.e4all.translate.VanillaTunnel;
import link.e4all.translate.TunnelBridgeInitializer;
import link.e4all.translate.ViaTranslationServer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import java.util.function.Consumer;

public final class SessionManager {
    private static final Object LOCK = new Object();
    private static volatile QuiclimeSession session;
    private static volatile VanillaTunnel vanillaTunnel;

    private SessionManager() {}

    public static QuiclimeSession current() {
        return session;
    }

    public static boolean isHosting(MinecraftServer server) {
        QuiclimeSession s = session;
        return s != null && s.ownsServer(server);
    }

    public static boolean ownsActiveSession(MinecraftServer server) {
        QuiclimeSession s = session;
        return s == null || s.ownsServer(server);
    }

    public static boolean startForServer(ChannelHandler childHandler, EventLoopGroup group, MinecraftServer server, int localPort) {
        synchronized (LOCK) {
            QuiclimeSession existing = session;
            if (existing != null && existing.ownsServer(server)
                    && (existing.state == QuiclimeSession.State.STARTING
                        || existing.state == QuiclimeSession.State.STARTED)) {
                E4allClient.LOGGER.info("e4all: relay session already active for this world (state: {}), keeping it",
                        existing.state);
                return false;
            }

            if (existing != null) {
                E4allClient.LOGGER.info("e4all: dropping stale relay session (state: {}, owns this world: {}), starting the new one",
                        existing.state, existing.ownsServer(server));
                session = null;
                existing.stop(); // asynchronous, never blocks the server thread
            }

            ChannelHandler sessionHandler = childHandler;
            try {
                if (ViaTranslationServer.isEnabled()) {
                    // Start the cross-version proxy and route tunnel connections
                    // through it instead of handing them to the integrated server.
                    ViaTranslationServer.get().start(localPort);
                    sessionHandler = new TunnelBridgeInitializer(childHandler);
                } else {
                    ViaTranslationServer.get().stop();
                }
            } catch (Throwable t) {
                E4allClient.LOGGER.warn("e4all cross-version: could not start translation, using direct tunnel", t);
                sessionHandler = childHandler;
            }

            QuiclimeSession created = new QuiclimeSession(sessionHandler, group, server, localPort);
            session = created;
            E4allClient.LOGGER.info("e4all: starting a relay session for the current world ({})",
                    ServerStartupTracker.describe(server));
            long readyTimeout = 0L;
            try {
                readyTimeout = Config.INSTANCE.loginReadyTimeoutMs.value();
            } catch (Throwable ignored) {}
            E4allClient.LOGGER.info("e4all: guest logins are admitted once this world is ticking, "
                    + "owns the tunnel and has a player in it (login ready timeout: {} ms)", readyTimeout);
            created.startAsync();
            startVanillaTunnel(localPort);
            startGeyser(localPort);
            return true;
        }
    }

    private static void startVanillaTunnel(final int localPort) {
        stopVanillaTunnel();
        boolean enabled = false;
        VanillaTunnel.Settings settings = new VanillaTunnel.Settings();
        try {
            enabled = Config.INSTANCE.vanillaJoinEnabled.value();
            settings.mode = Config.INSTANCE.vanillaTunnelMode.value();
            settings.boreServer = Config.INSTANCE.boreServer.value();
            settings.borePort = Config.INSTANCE.borePort.value();
            settings.pinggyServer = Config.INSTANCE.pinggyServer.value();
            settings.pinggyPort = Config.INSTANCE.pinggyPort.value();
            settings.serveoServer = Config.INSTANCE.serveoServer.value();
            settings.serveoPort = Config.INSTANCE.serveoPort.value();
            settings.playitSecretKey = Config.INSTANCE.playitSecretKey.value();
            settings.playitAgentPath = Config.INSTANCE.playitAgentPath.value();
            settings.playitAutoDownload = Config.INSTANCE.playitAutoDownload.value();
            java.nio.file.Path configDir = Agnos.configDir();
            if (configDir != null) {
                settings.playitDir = configDir.resolve("e4all").resolve("playit").toString();
            }
        } catch (Throwable ignored) {}
        String mode = settings.mode;
        if (!enabled || mode == null || mode.trim().isEmpty() || mode.trim().equalsIgnoreCase("off")) {
            return;
        }
        VanillaTunnel tunnel = new VanillaTunnel(
                settings,
                () -> resolveVanillaTargetPort(localPort),
                address -> notifyVanillaAddress(address),
                reason -> notifyVanillaFailure(reason),
                message -> notifyTunnelNotice(message),
                secret -> savePlayitSecret(secret),
                message -> E4allClient.LOGGER.info(message)
        );
        vanillaTunnel = tunnel;
        tunnel.startAsync();
    }

    private static void savePlayitSecret(String secret) {
        try {
            Config.INSTANCE.playitSecretKey.setValue(secret, true);
            E4allClient.LOGGER.info("e4versions: saved the Playit.gg guest agent key to the config");
        } catch (Throwable t) {
            E4allClient.LOGGER.warn("e4versions: could not save the Playit.gg guest agent key", t);
        }
    }

    private static void notifyTunnelNotice(String message) {
        if (!Agnos.isClient()) {
            return;
        }
        try {
            Mirror.addMessage(Mirror.style(
                    Mirror.literal("[e4versions] " + message),
                    ChatFormatting.GOLD, null, null, null));
        } catch (Throwable t) {
            E4allClient.LOGGER.debug("e4all: could not send tunnel notice", t);
        }
    }

    private static void startGeyser(final int localPort) {
        try {
            if (link.e4all.translate.GeyserManager.isEnabled()) {
                link.e4all.translate.GeyserManager.get().startAsync(() -> resolveVanillaTargetPort(localPort));
            } else {
                link.e4all.translate.GeyserManager.get().stop();
            }
        } catch (Throwable t) {
            E4allClient.LOGGER.warn("e4versions geyser: could not start: {}", t.getMessage());
        }
    }

    private static void stopGeyser() {
        try {
            link.e4all.translate.GeyserManager.get().stop();
        } catch (Throwable ignored) {
        }
    }

    private static int resolveVanillaTargetPort(int localPort) {
        try {
            if (ViaTranslationServer.isEnabled()) {
                int port = ViaTranslationServer.get().awaitProxyPort(90_000L);
                if (port > 0) {
                    return port;
                }
            }
        } catch (Throwable t) {
            E4allClient.LOGGER.warn("e4all cross-version: ViaProxy is unavailable ({}); the vanilla tunnel uses the LAN port",
                    ViaTranslationServer.get().lastError());
        }
        return localPort;
    }

    private static void notifyVanillaAddress(String address) {
        if (!Agnos.isClient()) {
            return;
        }
        try {
            Component addressComp = Mirror.style(
                    Mirror.literal(address),
                    ChatFormatting.GREEN,
                    Boolean.TRUE,
                    Mirror.copyToClipboard(address),
                    Mirror.showText(Mirror.translatable("text.e4all_minecraft.chatbox.copyHover"))
            );
            Component msg = Mirror.append(
                    Mirror.style(Mirror.literal("[e4versions]"), ChatFormatting.GOLD, null, null, null),
                    Mirror.literal(" No mod needed for guests. Vanilla Minecraft can join at ")
            );
            msg = Mirror.append(msg, addressComp);
            Mirror.addMessage(msg);
        } catch (Throwable t) {
            E4allClient.LOGGER.debug("e4all: could not send vanilla tunnel chat message", t);
        }
    }

    private static void notifyVanillaFailure(String reason) {
        if (!Agnos.isClient()) {
            return;
        }
        try {
            Mirror.addMessage(Mirror.style(
                    Mirror.literal("[e4versions] Vanilla join tunnel unavailable: " + reason + " Direct P2P still works."),
                    ChatFormatting.RED, null, null, null));
        } catch (Throwable t) {
            E4allClient.LOGGER.debug("e4all: could not send vanilla tunnel failure message", t);
        }
    }

    private static void stopVanillaTunnel() {
        VanillaTunnel tunnel = vanillaTunnel;
        vanillaTunnel = null;
        if (tunnel != null) {
            tunnel.stop();
        }
    }

    public static void stopIfOwns(MinecraftServer server, String stopReason, String keepReason) {
        synchronized (LOCK) {
            QuiclimeSession current = session;
            if (current == null) return;
            if (!current.ownsServer(server)) {
                if (current.state == QuiclimeSession.State.STOPPED) {
                    session = null;
                    return;
                }
                if (keepReason != null) {
                    E4allClient.LOGGER.info(keepReason);
                }
                return;
            }
            if (current.state != QuiclimeSession.State.STOPPED) {
                if (stopReason != null) {
                    E4allClient.LOGGER.info(stopReason);
                }
                current.stop();
            }
            session = null;
            stopVanillaTunnel();
            stopGeyser();
            try { ViaTranslationServer.get().stop(); } catch (Throwable ignored) {}
            try { link.e4all.voice.HostVoiceNegotiator.INSTANCE.stop(); } catch (Throwable ignored) {}
            LOCK.notifyAll();
        }
    }

    public static boolean stopCurrent() {
        synchronized (LOCK) {
            QuiclimeSession current = session;
            if (current != null) {
                boolean active = current.state != QuiclimeSession.State.STOPPED;
                if (active) {
                    current.stop();
                }
                stopVanillaTunnel();
                stopGeyser();
                if (active) {
                    try { ViaTranslationServer.get().stop(); } catch (Throwable ignored) {}
                    try { link.e4all.voice.HostVoiceNegotiator.INSTANCE.stop(); } catch (Throwable ignored) {}
                }
                return active;
            }
            return false;
        }
    }

    public static boolean restartCurrent() {
        synchronized (LOCK) {
            QuiclimeSession current = session;
            if (current == null) {
                return false;
            }
            ChannelHandler rawHandler = current.handler;
            EventLoopGroup group = current.group;
            MinecraftServer owner = current.ownerServer();
            int port = current.localPort();
            if (current.state != QuiclimeSession.State.STOPPED) {
                current.stopSync();
            }
            stopVanillaTunnel();
            try {
                if (ViaTranslationServer.isEnabled()) {
                    ViaTranslationServer.get().start(port);
                }
            } catch (Throwable ignored) {}
            QuiclimeSession restarted = new QuiclimeSession(rawHandler, group, owner, port);
            session = restarted;
            restarted.startAsync();
            startVanillaTunnel(port);
            startGeyser(port);
            return true;
        }
    }
}
