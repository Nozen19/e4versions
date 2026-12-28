package link.e4mc.mixin;

import link.e4all.translate.LegacyTranslate;
import link.e4mc.Config;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiShareToLan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiShareToLan.class)
public abstract class GuiShareToLanMixin extends GuiScreen {
    private static final int E4ALL_TUNNEL_MODE_BUTTON = 41043;

    @Inject(method = "initGui", at = @At("TAIL"))
    private void e4all$addTunnelModeButton(CallbackInfo ci) {
        this.controlList.add(
                new GuiButton(E4ALL_TUNNEL_MODE_BUTTON, this.width / 2 - 100,
                this.height / 4 + 72, 200, 20, e4all$tunnelLabel()));
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"))
    private void e4all$toggleTunnelMode(GuiButton button, CallbackInfo ci) {
        if (button.id == E4ALL_TUNNEL_MODE_BUTTON) {
            Config.INSTANCE.vanillaTunnelMode.setValue(LegacyTranslate.nextTunnelMode(Config.INSTANCE.vanillaTunnelMode.value()));
            button.displayString = e4all$tunnelLabel();
        }
    }

    private static String e4all$tunnelLabel() {
        return LegacyTranslate.tunnelModeButtonLabel(Config.INSTANCE.vanillaTunnelMode.value());
    }
}
