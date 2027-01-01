package link.e4all.mixin;

import link.e4all.ScreenWidgetHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.gui.screens.ShareToLanScreen.class)
public abstract class ShareToLanScreenMixin extends Screen {
    @Unique
    private Object e4all$button = null;
    @Unique
    private Object e4all$settingsButton = null;
    @Unique
    private Object e4all$tunnelButton = null;
    @Unique
    private Object e4all$geyserButton = null;

    protected ShareToLanScreenMixin(Component component) {
        super(component);
    }

    @Inject(method = "init", at = @At("TAIL"), require = 0, remap = false)
    private void e4all$onInit(CallbackInfo ci) {
        this.e4all$button = ScreenWidgetHelper.updateOrCreateOnlineModeButton(this, this.e4all$button, "ShareToLanScreen");
        this.e4all$settingsButton = ScreenWidgetHelper.updateOrCreateServerSettingsButton(this, this.e4all$settingsButton, "ShareToLanScreen");
        this.e4all$tunnelButton = ScreenWidgetHelper.updateOrCreateTunnelModeButton(this, this.e4all$tunnelButton, "ShareToLanScreen");
        this.e4all$geyserButton = ScreenWidgetHelper.updateOrCreateGeyserButton(this, this.e4all$geyserButton, "ShareToLanScreen");
        try {
            link.e4all.translate.ViaTranslationServer.get().prefetchAsync();
        } catch (Throwable ignored) {}
    }

    @Inject(method = "repositionElements", at = @At("TAIL"), require = 0, remap = false)
    private void e4all$onReposition(CallbackInfo ci) {
        this.e4all$button = ScreenWidgetHelper.updateOrCreateOnlineModeButton(this, this.e4all$button, "ShareToLanScreen");
        this.e4all$settingsButton = ScreenWidgetHelper.updateOrCreateServerSettingsButton(this, this.e4all$settingsButton, "ShareToLanScreen");
        this.e4all$tunnelButton = ScreenWidgetHelper.updateOrCreateTunnelModeButton(this, this.e4all$tunnelButton, "ShareToLanScreen");
        this.e4all$geyserButton = ScreenWidgetHelper.updateOrCreateGeyserButton(this, this.e4all$geyserButton, "ShareToLanScreen");
    }
}
