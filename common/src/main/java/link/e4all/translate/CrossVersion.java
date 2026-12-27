package link.e4all.translate;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks e4all hosts that announce cross-version support in their connection
 * code. Guests on the same fork keep the normal Minecraft login crypto for
 * those hosts instead of e4all's legacy no-encryption/no-compression tunnel
 * shortcut.
 */
public final class CrossVersion {
    private static final Set<String> MODERN_HOST_TICKETS = ConcurrentHashMap.newKeySet();

    private CrossVersion() {}

    public static void markModernHost(String ticket) {
        if (ticket != null && !ticket.isBlank()) {
            MODERN_HOST_TICKETS.add(ticket.trim());
        }
    }

    public static boolean isModernHost(String ticket) {
        return ticket != null && !ticket.isBlank() && MODERN_HOST_TICKETS.contains(ticket.trim());
    }

    public static void clear(String ticket) {
        if (ticket != null) {
            MODERN_HOST_TICKETS.remove(ticket.trim());
        }
    }
}
