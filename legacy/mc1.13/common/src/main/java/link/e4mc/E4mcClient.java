package link.e4mc;

import com.mojang.brigadier.CommandDispatcher;
import link.e4all.translate.LegacyCrossVersion;
import link.e4all.translate.LegacyTranslate;
import link.e4all.translate.ViaProxyServer;
import link.e4mc.command.CommandE4mc;
import link.e4mc.platform.Services;
import link.e4mc.session.E4mcSession;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandSource;
import net.minecraft.command.impl.BanCommand;
import net.minecraft.command.impl.BanListCommand;
import net.minecraft.command.impl.PardonCommand;
import net.minecraft.command.impl.WhitelistCommand;
import net.minecraft.util.text.TextComponentString;
import org.tinylog.Logger;
import org.tinylog.TaggedLogger;

public class E4mcClient {
    public static final String MOD_ID = "e4all_legacy";

    public static E4mcSession session;
    public static int localRelayPort;
    public static final TaggedLogger LOGGER = Logger.tag(MOD_ID);

    public static void init() {
        Config.INSTANCE.id();
        LegacyTranslate.configure(
                Services.AGNOS.configDir(),
                new LegacyTranslate.OptionsProvider() {
                    @Override
                    public LegacyTranslate.Options get() {
                        return Config.translateOptions();
                    }
                },
                new java.util.function.Consumer<String>() {
                    @Override
                    public void accept(String domain) {
                        chat("No mod needed for guests. Vanilla Minecraft can join at " + domain + ".");
                    }
                }
        );
        LegacyTranslate.setNoticeConsumer(new java.util.function.Consumer<String>() {
            @Override
            public void accept(String message) {
                chat(message);
            }
        });
        LegacyTranslate.setPlayitSecretSaver(new java.util.function.Consumer<String>() {
            @Override
            public void accept(String secret) {
                Config.INSTANCE.playitSecretKey.setValue(secret);
            }
        });
        ViaProxyServer.get().prefetchAsync();

        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                LegacyCrossVersion.stopHost();
                if (session != null) {
                    session.stop();
                }
            }
        }, "e4mc-retro-shutdown-hook"));
    }

    private static void chat(String message) {
        if (!Services.AGNOS.isClient()) {
            return;
        }
        try {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null && minecraft.ingameGUI != null) {
                minecraft.ingameGUI.getChatGUI().printChatMessage(new TextComponentString("[e4versions] " + message));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void startHostSession() {
        LegacyCrossVersion.startHost(localRelayPort, "1.13.2");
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

    public static void onLanOpened(int port) {
        if (port <= 0 || port > 65535) {
            LOGGER.error("failed to parse LAN port: {}", port);
            return;
        }
        localRelayPort = port;
        LOGGER.info("e4all local TCP relay listening on {}", localRelayPort);
        startHostSession();
    }

    public static void stopHostSession() {
        LegacyCrossVersion.stopHost();
        if (session != null) {
            session.stop();
            session = null;
        }
    }

    public static void registerCommands(CommandDispatcher<CommandSource> dispatcher) {
        if (Services.AGNOS.isClient() && Config.INSTANCE.restoreDedicatedCommands.value()) {
            BanCommand.register(dispatcher);
            BanListCommand.register(dispatcher);
            PardonCommand.register(dispatcher);
            WhitelistCommand.register(dispatcher);
        }
        CommandE4mc.register(dispatcher);
    }
}
