package link.e4mc.mixin;

import link.e4mc.Config;
import link.e4mc.E4mcClient;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.world.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
    @Inject(method = "shareToLAN", at = @At("RETURN"))
    private void e4all$onShareToLan(GameType gameType, boolean allowCommands, int port, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) {
            ((IntegratedServer) (Object) this).setOnlineMode(!Config.INSTANCE.offlineMode.value());
            E4mcClient.onLanOpened(((IntegratedServer) (Object) this).getServerPort());
        }
    }

    @Inject(method = "initiateShutdown", at = @At("HEAD"))
    private void e4all$onInitiateShutdown(CallbackInfo ci) {
        E4mcClient.stopHostSession();
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void e4all$onStopServer(CallbackInfo ci) {
        E4mcClient.stopHostSession();
    }
}
