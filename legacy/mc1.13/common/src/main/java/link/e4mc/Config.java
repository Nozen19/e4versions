/**
 * MIT License
 *
 * Copyright (c) 2024 Skye
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package link.e4mc;

import folk.sisby.kaleido.api.ReflectiveConfig;
import folk.sisby.kaleido.lib.quiltconfig.api.annotations.Comment;
import folk.sisby.kaleido.lib.quiltconfig.api.values.TrackedValue;
import link.e4mc.platform.Services;

public class Config extends ReflectiveConfig {

    public static final Config INSTANCE = Config.createToml(
        Services.AGNOS.configDir(),
        "e4all-legacy",
        "e4all-legacy",
        Config.class
    );

    @Comment("Publish the LAN world so vanilla clients need no mod. Uses Playit.gg when linked, then a Bore TCP tunnel (bore.pub), then a Pinggy TCP tunnel, then a Serveo TCP tunnel, then a direct P2P router TCP port mapping. No e4mc relays are used.")
    public final TrackedValue<Boolean> vanillaJoinEnabled = this.value(true);
    @Comment("Vanilla join tunnel mode: auto (Playit.gg, then Bore, then Pinggy, then Serveo, then direct P2P router mapping), playit (Playit.gg only), bore (Bore TCP tunnel), pinggy (SSH tunnel through Pinggy), serveo (SSH tunnel through Serveo), direct (P2P router port mapping only), or off. Use the Tunnel Mode button on the Open to LAN screen to change this.")
    public final TrackedValue<String> vanillaTunnelMode = this.value("auto");
    @Comment("Bore TCP tunnel server used for vanilla joins. The default is the public bore.pub server; point this at a self-hosted Bore server if you run one.")
    public final TrackedValue<String> boreServer = this.value("bore.pub");
    @Comment("Bore TCP tunnel control port. The public Bore protocol uses 7835.")
    public final TrackedValue<Integer> borePort = this.value(7835);
    @Comment("Pinggy SSH server used for the fallback TCP tunnel.")
    public final TrackedValue<String> pinggyServer = this.value("free.pinggy.io");
    public final TrackedValue<Integer> pinggyPort = this.value(443);
    @Comment("Serveo SSH server used for the Serveo TCP tunnel.")
    public final TrackedValue<String> serveoServer = this.value("serveo.net");
    @Comment("Serveo SSH port. The default is 22.")
    public final TrackedValue<Integer> serveoPort = this.value(22);
    @Comment("Playit.gg agent secret key (64 hex characters). Leave empty to link a Playit.gg guest account from the Playit.gg tunnel mode.")
    public final TrackedValue<String> playitSecretKey = this.value("");
    @Comment("Optional full path to a Playit.gg playitd agent executable. Leave empty to download the official agent (SHA-256 verified) into config/e4all/playit.")
    public final TrackedValue<String> playitAgentPath = this.value("");
    @Comment("Allow e4versions to download the Playit.gg agent from GitHub on first use (SHA-256 verified).")
    public final TrackedValue<Boolean> playitAutoDownload = this.value(true);
    @Comment("Allow guests on older or newer Minecraft versions to join by running ViaProxy (ViaVersion + ViaBackwards) in front of the LAN world.")
    public final TrackedValue<Boolean> crossVersionTranslation = this.value(true);
    @Comment("Allow e4all to download ViaProxy from GitHub on first use (SHA-256 verified). If disabled, put ViaProxy-3.5.1.jar into config/e4all/viaproxy manually.")
    public final TrackedValue<Boolean> autoDownloadViaProxy = this.value(true);
    @Comment("Maximum memory (in MB) for the ViaProxy translation process (128-4096).")
    public final TrackedValue<Integer> viaProxyMemoryMb = this.value(512);
    @Comment("Optional full path to a Java 17+ executable used only to run ViaProxy. Leave empty to find one automatically.")
    public final TrackedValue<String> viaProxyJavaPath = this.value("");
    @Comment("Enable verbose debug logging (never logs tokens/secrets).")
    public final TrackedValue<Boolean> debugLogging = this.value(false);
    @Comment("Allow offline profiles to join the hosted LAN world (also makes the cross-version proxy frontend accept offline clients).")
    public final TrackedValue<Boolean> offlineMode = this.value(false);

    public static void cycleOnlineModeState() {
        INSTANCE.offlineMode.setValue(!INSTANCE.offlineMode.value());
    }

    public static link.e4all.translate.LegacyTranslate.Options translateOptions() {
        return new link.e4all.translate.LegacyTranslate.Options(
                INSTANCE.vanillaJoinEnabled.value(),
                INSTANCE.vanillaTunnelMode.value(),
                INSTANCE.boreServer.value(),
                INSTANCE.borePort.value(),
                INSTANCE.pinggyServer.value(),
                INSTANCE.pinggyPort.value(),
                INSTANCE.serveoServer.value(),
                INSTANCE.serveoPort.value(),
                INSTANCE.playitSecretKey.value(),
                INSTANCE.playitAgentPath.value(),
                INSTANCE.playitAutoDownload.value(),
                INSTANCE.crossVersionTranslation.value(),
                INSTANCE.autoDownloadViaProxy.value(),
                INSTANCE.viaProxyMemoryMb.value(),
                INSTANCE.viaProxyJavaPath.value(),
                INSTANCE.offlineMode.value(),
                INSTANCE.debugLogging.value()
        );
    }

    @Comment(
        "Disables TLS certificate validation for relay connections.\n" +
        "Use this only as a last resort if you're experiencing SSL certificate errors.\n" +
        "This is insecure and not recommended.\n" +
        "Instead, it is strongly recommended to install the Azul Zulu 8 JDK, which avoids these issues.\n" +
        "For a proper fix, including how to import the certificate manually, see:\n" +
        "https://github.com/xhyrom/e4mc-retro/issues/2#issuecomment-3102506009"
    )
    public final TrackedValue<Boolean> useInsecureTLS = this.value(false);

    @Comment(
        "Allows use of certain dedicated server commands such as /ban and /whitelist"
    )
    public final TrackedValue<Boolean> restoreDedicatedCommands = this.value(
        true
    );

    @Comment("Whether to use whitelists on LAN worlds")
    public final TrackedValue<Boolean> useWhiteList = this.value(false);
}
