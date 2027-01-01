package link.e4mc.mixin;

import link.e4all.translate.LegacyTranslate;
import link.e4mc.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShareToLanScreen.class)
public abstract class ShareToLanScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void e4all$addOnlineModeButton(CallbackInfo ci) {
        ShareToLanScreen screen = (ShareToLanScreen) (Object) this;
        ((ScreenAccessor) this).e4all$addRenderableWidget(new Button(
                screen.width / 2 - 100, screen.height / 4 + 72, 200, 20, e4all$label(), button -> {
                    Config.cycleOnlineModeState();
                    // Don't mutate server online-mode here, it will be applied when LAN actually publishes.
                    // Minecraft.getInstance().getSingleplayerServer().setUsesAuthentication(!Config.INSTANCE.offlineMode.value());
                    button.setMessage(e4all$label());
                }));
        ((ScreenAccessor) this).e4all$addRenderableWidget(new Button(
                screen.width / 2 - 100, screen.height / 4 + 96, 200, 20, e4all$tunnelLabel(), button -> {
                    Config.INSTANCE.vanillaTunnelMode.setValue(LegacyTranslate.nextTunnelMode(Config.INSTANCE.vanillaTunnelMode.value()));
                    button.setMessage(e4all$tunnelLabel());
                }));
    }

    private static Component e4all$label() {
        return new TextComponent(Config.onlineModeButtonLabel());
    }

    private static Component e4all$tunnelLabel() {
        return new TextComponent(LegacyTranslate.tunnelModeButtonLabel(Config.INSTANCE.vanillaTunnelMode.value()));
    }
}
