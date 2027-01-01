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
    private static final int E4ALL_ONLINE_MODE_BUTTON = 41042;
    private static final int E4ALL_TUNNEL_MODE_BUTTON = 41043;

    @Inject(method = "initGui", at = @At("TAIL"))
    private void e4all$addTunnelModeButton(CallbackInfo ci) {
        this.addButton(new GuiButton(E4ALL_ONLINE_MODE_BUTTON, this.width / 2 - 100, this.height / 4 + 96, 200, 20, onlineModeLabel()) {
            @Override
            public void onClick(double mouseX, double mouseY) {
                Config.cycleOnlineModeState();
                this.displayString = onlineModeLabel();
            }
        });
        this.addButton(new GuiButton(E4ALL_TUNNEL_MODE_BUTTON, this.width / 2 - 100, this.height / 4 + 120, 200, 20, e4all$tunnelLabel()) {
            @Override
            public void onClick(double mouseX, double mouseY) {
                Config.INSTANCE.vanillaTunnelMode.setValue(LegacyTranslate.nextTunnelMode(Config.INSTANCE.vanillaTunnelMode.value()));
                this.displayString = e4all$tunnelLabel();
            }
        });
    }

    private static String onlineModeLabel() {
        return Config.INSTANCE.offlineMode.value() ? "Online Mode: OFF" : "Online Mode: ON";
    }

    private static String e4all$tunnelLabel() {
        return LegacyTranslate.tunnelModeButtonLabel(Config.INSTANCE.vanillaTunnelMode.value());
    }
}
