package link.e4all.dialtone;

import java.net.InetAddress;
import java.net.InetSocketAddress;

public class DialtoneAddress extends InetSocketAddress {
    public static final String GAME_ALPN = "e4mc-dialtone";
    public static final String VOICE_ALPN = "e4all-voice";

    public final String actualAddress;
    public final String alpn;
    /** True when the host announced cross-version support and the guest should use normal login crypto. */
    public final boolean modernHandshake;
    /** Memory-only guest password for an upcoming pre-login auth handshake (never persisted). */
    public char[] authPassword;

    public void wipeAuthPassword() {
        if (authPassword != null) {
            java.util.Arrays.fill(authPassword, '\0');
            authPassword = null;
        }
    }

    public DialtoneAddress(String ticket) {
        this(ticket, GAME_ALPN, null, false);
    }

    public DialtoneAddress(String ticket, String alpn) {
        this(ticket, alpn, null, false);
    }

    public DialtoneAddress(String ticket, String alpn, char[] authPassword) {
        this(ticket, alpn, authPassword, false);
    }

    public DialtoneAddress(String ticket, String alpn, char[] authPassword, boolean modernHandshake) {
        super(InetAddress.getLoopbackAddress(), 0);
        actualAddress = ticket;
        this.alpn = alpn;
        this.modernHandshake = modernHandshake;
        this.authPassword = authPassword == null ? null : authPassword.clone();
    }

    @Override
    public String toString() {
        return actualAddress;
    }
}
