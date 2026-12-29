package link.e4mc;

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

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class E4mcClient {
    public static final String MOD_ID = "e4all_legacy";

    public static E4mcSession session;
    public static int localRelayPort;
    public static final TaggedLogger LOGGER = Logger.tag(MOD_ID);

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
        link.e4all.translate.LegacyTranslate.setNoticeConsumer(new java.util.function.Consumer<String>() {
            @Override
            public void accept(String message) {
                if (Services.AGNOS.isClient()) {
                    net.minecraft.client.Minecraft.getMinecraft().ingameGUI.getChatGUI()
                            .printChatMessage("[e4versions] " + message);
                }
            }
        });
        link.e4all.translate.LegacyTranslate.setPlayitSecretSaver(new java.util.function.Consumer<String>() {
            @Override
            public void accept(String secret) {
                Config.INSTANCE.playitSecretKey.setValue(secret);
            }
        });
        link.e4all.translate.ViaProxyServer.get().prefetchAsync();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            link.e4all.translate.LegacyCrossVersion.stopHost();
            if (session != null)
                session.stop();
        }, "e4mc-retro-shutdown-hook"));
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

        String trimmed = address.trim();
        int separator = trimmed.lastIndexOf(':');
        String portText = separator < 0 ? trimmed : trimmed.substring(separator + 1);
        if (portText.isEmpty()) {
            LOGGER.error("failed to parse LAN address: {}", address);
            return;
        }

        try {
            localRelayPort = Integer.parseInt(portText);
        } catch (NumberFormatException e) {
            LOGGER.error(e, "failed to parse LAN port from address: {}", address);
            return;
        }
        if (localRelayPort <= 0 || localRelayPort > 65535) {
            LOGGER.error("failed to parse LAN port from address: {}", address);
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
