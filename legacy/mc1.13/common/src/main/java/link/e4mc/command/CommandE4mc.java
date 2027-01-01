package link.e4mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import link.e4all.translate.LegacyTranslate;
import link.e4mc.Config;
import link.e4mc.E4mcClient;
import link.e4mc.session.E4mcSession;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandSource;
import net.minecraft.command.Commands;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import com.mojang.brigadier.arguments.StringArgumentType;

public class CommandE4mc {
    private static final SuggestionProvider<CommandSource> TUNNEL_MODES = (context, builder) -> {
        for (String mode : LegacyTranslate.TUNNEL_MODES) {
            builder.suggest(mode);
        }
        return builder.buildFuture();
    };

    public static void register(CommandDispatcher<CommandSource> dispatcher) {
        dispatcher.register(
                Commands.literal("e4mc")
                        .requires(src -> {
                            if (src.getServer().isDedicatedServer()) {
                                return src.hasPermissionLevel(4);
                            } else {
                                try {
                                    return src.getServer().getServerOwner().equals(src.asPlayer().getGameProfile().getName());
                                } catch (CommandSyntaxException e) {
                                    return false;
                                }
                            }
                        })
                        .then(Commands.literal("offline")
                                .executes(context -> {
                                    Config.INSTANCE.offlineMode.setValue(true);
                                    Minecraft.getInstance().getIntegratedServer().setOnlineMode(false);
                                    context.getSource().sendFeedback(new TextComponentString("[e4versions] Offline mode enabled for this LAN world."), true);
                                    return 1;
                                }))
                        .then(Commands.literal("stop")
                                .executes(context -> {
                                    if ((E4mcClient.session != null) && (E4mcClient.session.getState() != E4mcSession.State.STOPPED)) {
                                        E4mcClient.stopHostSession();
                                        context.getSource().sendFeedback(new TextComponentTranslation("text.e4mc_minecraft.closeServer"), true);
                                    } else {
                                        context.getSource().sendFeedback(new TextComponentTranslation("text.e4mc_minecraft.serverAlreadyClosed"), true);
                                    }
                                    return 1;
                                }))
                        .then(Commands.literal("restart")
                                .executes(context -> {
                                    if ((E4mcClient.session != null) && (E4mcClient.session.getState() == E4mcSession.State.STARTED)) {
                                        E4mcClient.stopHostSession();
                                        E4mcClient.startHostSession();
                                        context.getSource().sendFeedback(new TextComponentString("[e4versions] Restarted the public tunnel."), true);
                                    } else {
                                        context.getSource().sendFeedback(new TextComponentTranslation("text.e4mc_minecraft.serverAlreadyClosed"), true);
                                    }
                                    return 1;
                                }))
                        .then(Commands.literal("tunnel")
                                .executes(context -> {
                                    String mode = LegacyTranslate.normalizeTunnelMode(Config.INSTANCE.vanillaTunnelMode.value());
                                    context.getSource().sendFeedback(new TextComponentString("[e4versions] " + LegacyTranslate.tunnelModeButtonLabel(mode)), true);
                                    return 1;
                                })
                                .then(Commands.argument("mode", StringArgumentType.word())
                                        .suggests(TUNNEL_MODES)
                                        .executes(context -> {
                                            String requested = StringArgumentType.getString(context, "mode");
                                            String mode = LegacyTranslate.normalizeTunnelMode(requested);
                                            Config.INSTANCE.vanillaTunnelMode.setValue(mode);
                                            context.getSource().sendFeedback(new TextComponentString("[e4versions] " + LegacyTranslate.tunnelModeButtonLabel(mode)), true);
                                            return 1;
                                        })))
                        .executes(context -> {
                            throw new CommandException(new TextComponentTranslation("commands.e4mc.usage"));
                        })
        );
    }
}
