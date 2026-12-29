package link.e4mc.mixin;

import link.e4all.dialtone.DialtoneTicketResolver;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerAddress.class)
public abstract class ServerAddressMixin {
    @Inject(method = "parseString", at = @At("HEAD"), cancellable = true)
    private static void e4all$allowDialtoneTickets(String address, CallbackInfoReturnable<ServerAddress> cir) {
        if (address != null && DialtoneTicketResolver.isDirectTicketOrShortCode(address)) {
            cir.setReturnValue(new ServerAddress(address, 25565));
        }
    }
}
