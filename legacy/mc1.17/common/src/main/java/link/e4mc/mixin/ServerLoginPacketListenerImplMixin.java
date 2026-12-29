package link.e4mc.mixin;

import link.e4all.dialtone.DialtoneAddress;
import link.e4mc.Config;
import link.e4mc.LoginUuidFixHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


@Mixin(ServerLoginPacketListenerImpl.class)
public class ServerLoginPacketListenerImplMixin {
    @Shadow
    @Final
    public Connection connection;

    @Shadow
    @Final
    private MinecraftServer server;

    @Inject(method = "handleHello", at = @At("HEAD"), cancellable = true)
    private void e4all$preventHostImpersonation(ServerboundHelloPacket packet, CallbackInfo ci) {
        if (LoginUuidFixHelper.preventHostImpersonation(
                server,
                connection,
                packet.getGameProfile(),
                reason -> ((ServerLoginPacketListenerImpl) (Object) this).disconnect(new TextComponent(reason)))) {
            ci.cancel();
        }
    }

    @Inject(method = "handleHello", at = @At("TAIL"))
    private void e4all$resolveOfflineUuidTail(ServerboundHelloPacket packet, CallbackInfo ci) {
        LoginUuidFixHelper.resolveOfflineUuidTail(
                this,
                server,
                connection,
                reason -> ((ServerLoginPacketListenerImpl) (Object) this).disconnect(new TextComponent(reason)));
    }

    @Redirect(
            method = "handleHello",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;usesAuthentication()Z")
    )
    private boolean e4all$redirectUsesAuthentication(MinecraftServer instance) {
        if (Config.INSTANCE.offlineMode.value()) {
            return false;
        }
        if (connection.getRemoteAddress() instanceof DialtoneAddress) {
            return true;
        }
        return instance.usesAuthentication();
    }

}
