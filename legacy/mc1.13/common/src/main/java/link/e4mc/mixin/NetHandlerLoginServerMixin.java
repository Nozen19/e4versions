package link.e4mc.mixin;

import link.e4mc.Config;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.NetHandlerLoginServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NetHandlerLoginServer.class)
public class NetHandlerLoginServerMixin {
    @Redirect(
            method = "processLoginStart",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;isServerInOnlineMode()Z")
    )
    private boolean e4all$redirectIsOnlineMode(MinecraftServer instance) {
        if (Config.INSTANCE.offlineMode.value()) {
            return false;
        }
        return instance.isServerInOnlineMode();
    }
}
