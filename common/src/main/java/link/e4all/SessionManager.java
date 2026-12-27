package link.e4all;

import io.netty.channel.ChannelHandler;
import io.netty.channel.EventLoopGroup;
import link.e4all.translate.RelayHostTunnel;
import link.e4all.translate.TunnelBridgeInitializer;
import link.e4all.translate.ViaTranslationServer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import java.util.function.Consumer;

public final class SessionManager {
    private static final Object LOCK = new Object();
    private static volatile QuiclimeSession session;
    private static volatile RelayHostTunnel relayTunnel;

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
            startPublicRelay(childHandler, group);
            return true;
        }
    }

    private static void startPublicRelay(ChannelHandler childHandler, EventLoopGroup group) {
        stopPublicRelay();
        boolean enabled = false;
        try {
            enabled = Config.INSTANCE.publicRelayEnabled.value();
        } catch (Throwable ignored) {}
        if (!enabled || group == null) {
            return;
        }
        RelayHostTunnel relay = new RelayHostTunnel(
                childHandler,
                group,
                domain -> notifyPublicRelayDomain(domain),
                () -> E4allClient.LOGGER.warn("e4all: public relay connection ended; direct P2P hosting is still active.")
        );
        relayTunnel = relay;
        relay.startAsync();
    }

    private static void notifyPublicRelayDomain(String domain) {
        if (!Agnos.isClient()) {
            return;
        }
        try {
            Component domainComp = Mirror.style(
                    Mirror.literal(domain),
                    ChatFormatting.GREEN,
                    Boolean.TRUE,
                    Mirror.copyToClipboard(domain),
                    Mirror.showText(Mirror.translatable("text.e4all_minecraft.chatbox.copyHover"))
            );
            Component msg = Mirror.append(
                    Mirror.style(Mirror.literal("[e4all]"), ChatFormatting.GOLD, null, null, null),
                    Mirror.literal(" No mod needed for guests. Vanilla Minecraft can join at ")
            );
            msg = Mirror.append(msg, domainComp);
            msg = Mirror.append(msg, Mirror.style(Mirror.literal(" (port 25565)."), ChatFormatting.GRAY, null, null, null));
            Mirror.addMessage(msg);
        } catch (Throwable t) {
            E4allClient.LOGGER.debug("e4all: could not send public relay chat message", t);
        }
    }

    private static void stopPublicRelay() {
        RelayHostTunnel relay = relayTunnel;
        relayTunnel = null;
        if (relay != null) {
            relay.stop();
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
            stopPublicRelay();
            try { ViaTranslationServer.get().stop(); } catch (Throwable ignored) {}
            try { link.e4all.voice.HostVoiceNegotiator.INSTANCE.stop(); } catch (Throwable ignored) {}
            LOCK.notifyAll();
        }
    }

    public static boolean stopCurrent() {
        synchronized (LOCK) {
            QuiclimeSession current = session;
            if (current != null && current.state != QuiclimeSession.State.STOPPED) {
                current.stop();
                stopPublicRelay();
                try { ViaTranslationServer.get().stop(); } catch (Throwable ignored) {}
                try { link.e4all.voice.HostVoiceNegotiator.INSTANCE.stop(); } catch (Throwable ignored) {}
                return true;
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
            stopPublicRelay();
            try {
                if (ViaTranslationServer.isEnabled()) {
                    ViaTranslationServer.get().start(port);
                }
            } catch (Throwable ignored) {}
            QuiclimeSession restarted = new QuiclimeSession(rawHandler, group, owner, port);
            session = restarted;
            restarted.startAsync();
            ChannelHandler rawChild = TunnelBridgeInitializer.unwrap(rawHandler);
            startPublicRelay(rawChild != null ? rawChild : rawHandler, group);
            return true;
        }
    }
}
