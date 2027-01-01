package link.e4mc.mixin;

import link.e4all.dialtone.DialtoneTicketResolver;
import link.e4mc.Config;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.Optional;

@Mixin(targets = "net.minecraft.client.gui.screens.ConnectScreen$1")
public class ConnectScreenThreadMixin {
    @Redirect(
            method = "run",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/resolver/ServerNameResolver;resolveAddress(Lnet/minecraft/client/multiplayer/resolver/ServerAddress;)Ljava/util/Optional;"
            )
    )
    private Optional<ResolvedServerAddress> e4all$resolveDialtoneHost(ServerNameResolver instance, ServerAddress address) {
        String host = address.getHost();
        DialtoneTicketResolver.PendingTarget target = DialtoneTicketResolver.resolve(
                host,
                address.getPort(),
                Config.INSTANCE.dialtonePlayerEnabled.value(),
                Config.INSTANCE.inviteCodeServiceUrl.value()
        );
        DialtoneTicketResolver.setPendingTarget(target);

        if (target != null && !target.hasRelayFallback) {
            try {
                InetAddress loopback = InetAddress.getByAddress(host, new byte[]{127, 0, 0, 1});
                return Optional.of(ResolvedServerAddress.from(new InetSocketAddress(loopback, address.getPort())));
            } catch (UnknownHostException e) {
                return Optional.empty();
            }
        }
        if (target == null && DialtoneTicketResolver.isDirectTicketOrShortCode(host)) {
            return Optional.empty();
        }
        return instance.resolveAddress(address);
    }

    @Inject(method = "run", at = @At("RETURN"))
    private void e4all$cleanupPendingTarget(CallbackInfo ci) {
        DialtoneTicketResolver.clearPendingTarget();
    }
}
