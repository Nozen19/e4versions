package link.e4mc.mixin;

import link.e4all.dialtone.DialtoneAddress;
import link.e4mc.Config;
import link.e4mc.LoginUuidFixHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundKeyPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.crypto.SecretKey;
import java.security.PrivateKey;
import java.util.Arrays;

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

    @Redirect(
            method = "handleKey",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/login/ServerboundKeyPacket;getNonce(Ljava/security/PrivateKey;)[B")
    )
    private byte[] e4all$skipGetNonceForDialtone(ServerboundKeyPacket instance, PrivateKey privateKey) {
        if (connection.getRemoteAddress() instanceof DialtoneAddress) {
            return new byte[0];
        }
        return instance.getNonce(privateKey);
    }

    @Redirect(
            method = "handleKey",
            at = @At(value = "INVOKE", target = "Ljava/util/Arrays;equals([B[B)Z", remap = false)
    )
    private boolean e4all$skipNonceCheckForDialtone(byte[] lhs, byte[] rhs) {
        if (connection.getRemoteAddress() instanceof DialtoneAddress) {
            return true;
        }
        return Arrays.equals(lhs, rhs);
    }

    @Redirect(
            method = "handleKey",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/login/ServerboundKeyPacket;getSecretKey(Ljava/security/PrivateKey;)Ljavax/crypto/SecretKey;")
    )
    private SecretKey e4all$skipGetSecretKeyForDialtone(ServerboundKeyPacket instance, PrivateKey privateKey) {
        if (connection.getRemoteAddress() instanceof DialtoneAddress) {
            return null;
        }
        return instance.getSecretKey(privateKey);
    }

    @Redirect(
            method = "handleKey",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;setEncryptionKey(Ljavax/crypto/SecretKey;)V")
    )
    private void e4all$skipSetEncryptionKeyForDialtone(Connection instance, SecretKey secretKey) {
        if (connection.getRemoteAddress() instanceof DialtoneAddress) {
            return;
        }
        if (secretKey != null) {
            instance.setEncryptionKey(secretKey);
        }
    }
}
