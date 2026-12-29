package link.e4all.translate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Publishes the host's local Minecraft/ViaProxy port for vanilla clients
 * without any e4mc/e4all relay.
 *
 * <p>Modes: {@code auto} tries Playit.gg (when linked), then a Bore TCP tunnel
 * (default bore.pub:7835), then a Pinggy SSH TCP tunnel, then a Serveo SSH TCP
 * tunnel, then a direct router port mapping (UPnP IGD, NAT-PMP, PCP) as the
 * P2P choice; {@code playit} links/uses Playit.gg only; {@code direct} uses
 * only a router mapping; {@code bore} uses only the Bore tunnel; {@code pinggy}
 * and {@code serveo} use only their SSH tunnel; {@code off} disables vanilla
 * publishing.</p>
 *
 * <p>This class only uses Java 8 APIs so the same source works in the modern
 * and legacy (Java 8) builds.</p>
 */
public final class VanillaTunnel {
    private static final Pattern PINGGY_ADDRESS = Pattern.compile("tcp://([A-Za-z0-9.-]+):(\\d{1,5})");
    private static final Pattern SERVEO_ADDRESS = Pattern.compile("Forwarding TCP connections from ([A-Za-z0-9.-]+):(\\d{1,5})");
    private static final Pattern BORE_CONNECTION = Pattern.compile("\\\"Connection\\\"\\s*:\\s*\\\"([A-Za-z0-9-]{1,64})\\\"");
    private static final Pattern BORE_HELLO = Pattern.compile("\\\"Hello\\\"\\s*:\\s*(\\d{1,5})");
    private static final Pattern BORE_ERROR = Pattern.compile("\\\"Error\\\"\\s*:\\s*\\\"((?:[^\\\"\\\\]|\\\\.)*)\\\"");
    private static final String BORE_DEFAULT_SERVER = "bore.pub";
    private static final int BORE_DEFAULT_PORT = 7835;
    private static final int BORE_MAX_FRAME_BYTES = 256;
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int MAPPING_LIFETIME_SECONDS = 86400;
    private static final int NAT_PMP_PORT = 5351;
    private static final String PLAYIT_API_BASE = "https://api.playit.gg";
    private static final String PLAYIT_AGENT_VERSION = "2.1.1";
    private static final String PLAYIT_RELEASE_BASE = "https://github.com/playit-cloud/playit-agent/releases/download/v" + PLAYIT_AGENT_VERSION + "/";
    private static final String E4VERSIONS_VERSION = "3.1.2";

    /** Tunnel settings shared by the modern and legacy host implementations. */
    public static final class Settings {
        public String mode = "auto";
        public String boreServer = BORE_DEFAULT_SERVER;
        public int borePort = BORE_DEFAULT_PORT;
        public String pinggyServer = "free.pinggy.io";
        public int pinggyPort = 443;
        public String serveoServer = "serveo.net";
        public int serveoPort = 22;
        public String playitSecretKey = "";
        public String playitAgentPath = "";
        public String playitDir = "";
        public boolean playitAutoDownload = true;

        public Settings() {
        }

        public Settings(String mode, String boreServer, int borePort, String pinggyServer, int pinggyPort) {
            this.mode = mode;
            this.boreServer = boreServer;
            this.borePort = borePort;
            this.pinggyServer = pinggyServer;
            this.pinggyPort = pinggyPort;
        }
    }

    private static final class PlayitBinary {
        final String platform;
        final String downloadName;
        final String fileName;
        final String archiveSha256;
        final String expectedSha256;
        final boolean macTar;

        PlayitBinary(String platform, String downloadName, String fileName, String archiveSha256, String expectedSha256, boolean macTar) {
            this.platform = platform;
            this.downloadName = downloadName;
            this.fileName = fileName;
            this.archiveSha256 = archiveSha256;
            this.expectedSha256 = expectedSha256;
            this.macTar = macTar;
        }
    }

    private final String mode;
    private final String boreServer;
    private final int borePort;
    private final String pinggyServer;
    private final int pinggyPort;
    private final String serveoServer;
    private final int serveoPort;
    private String playitSecretKey;
    private final String playitAgentPath;
    private final String playitDir;
    private final boolean playitAutoDownload;
    private final IntSupplier targetPort;
    private final Consumer<String> onAddress;
    private final Consumer<String> onFailure;
    private final Consumer<String> onNotice;
    private final Consumer<String> onPlayitSecret;
    private final Consumer<String> logger;

    private volatile boolean stopped = true;
    private volatile ServerSocket forwarder;
    private volatile Process sshProcess;
    private volatile Process playitProcess;
    private volatile String playitTunnelId;
    private volatile String activePlayitSecret;
    private volatile String lastPlayitError;
    private volatile Socket boreControl;
    private final Set<Socket> boreSockets = Collections.synchronizedSet(new HashSet<Socket>());
    private volatile Runnable directCleanup;
    private volatile String address;

    public VanillaTunnel(
            String mode,
            String pinggyServer,
            int pinggyPort,
            IntSupplier targetPort,
            Consumer<String> onAddress,
            Consumer<String> onFailure,
            Consumer<String> logger
    ) {
        this(new Settings(mode, BORE_DEFAULT_SERVER, BORE_DEFAULT_PORT, pinggyServer, pinggyPort),
                targetPort, onAddress, onFailure, null, null, logger);
    }

    public VanillaTunnel(
            String mode,
            String boreServer,
            int borePort,
            String pinggyServer,
            int pinggyPort,
            IntSupplier targetPort,
            Consumer<String> onAddress,
            Consumer<String> onFailure,
            Consumer<String> logger
    ) {
        this(new Settings(mode, boreServer, borePort, pinggyServer, pinggyPort),
                targetPort, onAddress, onFailure, null, null, logger);
    }

    public VanillaTunnel(
            Settings settings,
            IntSupplier targetPort,
            Consumer<String> onAddress,
            Consumer<String> onFailure,
            Consumer<String> onNotice,
            Consumer<String> onPlayitSecret,
            Consumer<String> logger
    ) {
        Settings s = settings == null ? new Settings() : settings;
        String selectedMode = s.mode == null ? "auto" : s.mode.trim().toLowerCase(Locale.ROOT);
        if (!selectedMode.equals("auto") && !selectedMode.equals("playit") && !selectedMode.equals("bore")
                && !selectedMode.equals("pinggy") && !selectedMode.equals("serveo")
                && !selectedMode.equals("direct") && !selectedMode.equals("off")) {
            selectedMode = "auto";
        }
        this.mode = selectedMode;
        String boreHost = s.boreServer == null ? "" : s.boreServer.trim();
        if (boreHost.toLowerCase(Locale.ROOT).startsWith("tcp://")) {
            boreHost = boreHost.substring(6).trim();
        }
        while (boreHost.endsWith("/")) {
            boreHost = boreHost.substring(0, boreHost.length() - 1);
        }
        int resolvedBorePort = s.borePort > 0 && s.borePort <= 65535 ? s.borePort : BORE_DEFAULT_PORT;
        if (!boreHost.startsWith("[")) {
            int firstColon = boreHost.indexOf(':');
            int lastColon = boreHost.lastIndexOf(':');
            if (firstColon > 0 && firstColon == lastColon) {
                String portText = boreHost.substring(lastColon + 1);
                boolean digits = !portText.isEmpty();
                for (int i = 0; i < portText.length(); i++) {
                    if (!Character.isDigit(portText.charAt(i))) {
                        digits = false;
                        break;
                    }
                }
                if (digits) {
                    try {
                        int parsed = Integer.parseInt(portText);
                        if (parsed > 0 && parsed <= 65535) {
                            resolvedBorePort = parsed;
                            boreHost = boreHost.substring(0, lastColon);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        this.boreServer = boreHost.isEmpty() ? BORE_DEFAULT_SERVER : boreHost;
        this.borePort = resolvedBorePort;
        this.pinggyServer = s.pinggyServer == null || s.pinggyServer.trim().isEmpty() ? "free.pinggy.io" : s.pinggyServer.trim();
        this.pinggyPort = s.pinggyPort > 0 && s.pinggyPort <= 65535 ? s.pinggyPort : 443;
        String serveoHost = s.serveoServer == null ? "" : s.serveoServer.trim();
        this.serveoServer = serveoHost.isEmpty() ? "serveo.net" : serveoHost;
        this.serveoPort = s.serveoPort > 0 && s.serveoPort <= 65535 ? s.serveoPort : 22;
        this.playitSecretKey = s.playitSecretKey == null ? "" : s.playitSecretKey.trim();
        this.playitAgentPath = s.playitAgentPath == null ? "" : s.playitAgentPath.trim();
        this.playitDir = s.playitDir == null || s.playitDir.trim().isEmpty()
                ? new File(System.getProperty("java.io.tmpdir", "."), "e4versions-playit").getPath()
                : s.playitDir.trim();
        this.playitAutoDownload = s.playitAutoDownload;
        this.targetPort = targetPort;
        this.onAddress = onAddress;
        this.onFailure = onFailure;
        this.onNotice = onNotice;
        this.onPlayitSecret = onPlayitSecret;
        this.logger = logger;
    }

    public String address() {
        return address;
    }

    public void startAsync() {
        synchronized (this) {
            if (!stopped) {
                return;
            }
            stopped = false;
        }
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                runTunnel();
            }
        }, "e4versions-vanilla-tunnel");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        stopped = true;
        address = null;
        closeQuietly(forwarder);
        forwarder = null;
        Process process = sshProcess;
        sshProcess = null;
        if (process != null) {
            try {
                process.destroy();
            } catch (Throwable ignored) {
            }
        }
        Process playit = playitProcess;
        playitProcess = null;
        if (playit != null) {
            try {
                playit.destroy();
            } catch (Throwable ignored) {
            }
        }
        String tunnelId = playitTunnelId;
        playitTunnelId = null;
        String secret = activePlayitSecret;
        activePlayitSecret = null;
        if (tunnelId != null && secret != null) {
            deletePlayitTunnelAsync(secret, tunnelId);
        }
        Socket control = boreControl;
        boreControl = null;
        closeQuietly(control);
        Socket[] activeBoreSockets;
        synchronized (boreSockets) {
            activeBoreSockets = boreSockets.toArray(new Socket[0]);
            boreSockets.clear();
        }
        for (Socket boreSocket : activeBoreSockets) {
            closeQuietly(boreSocket);
        }
        final Runnable cleanup = directCleanup;
        directCleanup = null;
        if (cleanup != null) {
            Thread cleanupThread = new Thread(cleanup, "e4versions-vanilla-mapping-cleanup");
            cleanupThread.setDaemon(true);
            cleanupThread.start();
        }
    }

    private void runTunnel() {
        try {
            ServerSocket socket = new ServerSocket(0, 50);
            forwarder = socket;
            if (stopped) {
                closeQuietly(socket);
                return;
            }
            startForwarder(socket);
            String selected = mode;
            if (selected.equals("off")) {
                return;
            }
            if (selected.equals("auto")) {
                if (tryPlayit(false)) {
                    return;
                }
                if (stopped) {
                    return;
                }
                log("e4versions vanilla tunnel: Playit.gg unavailable; falling back to Bore");
                if (runBoreSession()) {
                    return;
                }
                if (stopped) {
                    return;
                }
                log("e4versions vanilla tunnel: Bore tunnel unavailable; falling back to Pinggy");
                if (runSshProvider("pinggy", pinggyServer, pinggyPort, "tcp@" + pinggyServer, PINGGY_ADDRESS)) {
                    return;
                }
                if (stopped) {
                    return;
                }
                log("e4versions vanilla tunnel: Pinggy tunnel unavailable; falling back to Serveo");
                if (runSshProvider("serveo", serveoServer, serveoPort, serveoServer, SERVEO_ADDRESS)) {
                    return;
                }
                if (stopped) {
                    return;
                }
                log("e4versions vanilla tunnel: Serveo tunnel unavailable; falling back to direct P2P router mapping");
                String direct = tryDirect();
                if (direct != null) {
                    publish(direct);
                    return;
                }
                fail("No vanilla join tunnel was available. Playit.gg, Bore, Pinggy, Serveo and the direct P2P router mapping all failed. Set vanillaTunnelMode=playit, bore, pinggy, serveo or direct, or forward a TCP port manually.");
                return;
            }
            if (selected.equals("playit")) {
                if (tryPlayit(true)) {
                    return;
                }
                if (!stopped) {
                    fail(lastPlayitError != null ? lastPlayitError
                            : "Playit.gg tunnel failed. Select Tunnel Mode: Playit.gg again to link a guest account, or use another tunnel mode.");
                }
                return;
            }
            if (selected.equals("bore")) {
                if (runBoreSession()) {
                    return;
                }
                if (!stopped) {
                    fail("Bore tunnel failed. Check that " + boreServer + ":" + borePort
                            + " is reachable, or set vanillaTunnelMode=playit, pinggy, serveo or direct.");
                }
                return;
            }
            if (selected.equals("pinggy")) {
                if (!runSshProvider("pinggy", pinggyServer, pinggyPort, "tcp@" + pinggyServer, PINGGY_ADDRESS) && !stopped) {
                    fail("Pinggy tunnel failed to start. Check that ssh is installed and outbound port " + pinggyPort + " is open.");
                }
                return;
            }
            if (selected.equals("serveo")) {
                if (!runSshProvider("serveo", serveoServer, serveoPort, serveoServer, SERVEO_ADDRESS) && !stopped) {
                    fail("Serveo tunnel failed to start. Check that ssh is installed and " + serveoServer + ":" + serveoPort
                            + " is reachable. Serveo TCP may require a free Serveo account with your SSH key added.");
                }
                return;
            }
            if (selected.equals("direct")) {
                String direct = tryDirect();
                if (direct != null) {
                    publish(direct);
                    return;
                }
                if (!stopped) {
                    fail("No direct router tunnel was available (UPnP/NAT-PMP/PCP port mapping failed). Set vanillaTunnelMode=playit, bore, pinggy or serveo, or forward a TCP port manually.");
                }
            }
        } catch (Throwable t) {
            if (!stopped) {
                fail("Vanilla join tunnel failed: " + describe(t));
            }
        }
    }

    private void publish(String value) {
        if (stopped || value == null) {
            return;
        }
        address = value;
        log("e4versions vanilla tunnel ready at " + value);
        if (onAddress != null) {
            try {
                onAddress.accept(value);
            } catch (Throwable ignored) {
            }
        }
    }

    private void fail(String message) {
        log(message);
        if (!stopped && onFailure != null) {
            try {
                onFailure.accept(message);
            } catch (Throwable ignored) {
            }
        }
        stop();
    }

    private void startForwarder(final ServerSocket server) {
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (!stopped) {
                    try {
                        final Socket client = server.accept();
                        Thread worker = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                pumpClient(client);
                            }
                        }, "e4versions-vanilla-client");
                        worker.setDaemon(true);
                        worker.start();
                    } catch (IOException e) {
                        if (!stopped) {
                            log("e4versions vanilla tunnel: accept loop stopped: " + describe(e));
                        }
                        return;
                    }
                }
            }
        }, "e4versions-vanilla-accept");
        thread.setDaemon(true);
        thread.start();
    }

    private void pumpClient(final Socket client) {
        Socket local = null;
        try {
            client.setTcpNoDelay(true);
            int port = targetPort.getAsInt();
            if (port <= 0 || port > 65535) {
                throw new IOException("local target port is not ready");
            }
            local = new Socket();
            local.setTcpNoDelay(true);
            local.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), CONNECT_TIMEOUT_MS);
            final Socket upstream = local;
            Thread back = new Thread(new Runnable() {
                @Override
                public void run() {
                    copy(upstream, client);
                }
            }, "e4versions-vanilla-up");
            back.setDaemon(true);
            back.start();
            copy(client, local);
        } catch (Throwable t) {
            if (!stopped) {
                log("e4versions vanilla tunnel: client connection failed: " + describe(t));
            }
        } finally {
            closeQuietly(client);
            closeQuietly(local);
        }
    }

    private void copy(Socket from, Socket to) {
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                out.flush();
            }
            try {
                to.shutdownOutput();
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    private String tryDirect() {
        int port = forwarder.getLocalPort();
        String lanIp = findLanIpv4();
        if (lanIp != null) {
            try {
                Mapping upnp = tryUpnp(lanIp, port);
                if (upnp != null) {
                    return formatHostPort(upnp.host, upnp.port);
                }
            } catch (Throwable t) {
                log("e4versions vanilla tunnel: UPnP failed: " + describe(t));
            }
            for (String gateway : gatewayCandidates(lanIp)) {
                try {
                    Mapping pmp = tryNatPmp(gateway, port);
                    if (pmp != null) {
                        return formatHostPort(pmp.host, pmp.port);
                    }
                } catch (Throwable ignored) {
                }
                try {
                    Mapping pcp = tryPcp(gateway, lanIp, port);
                    if (pcp != null) {
                        return formatHostPort(pcp.host, pcp.port);
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static final class Mapping {
        final String host;
        final int port;

        Mapping(String host, int port) {
            this.host = host;
            this.port = port;
        }
    }

    private static final class UpnpMapping {
        final URL controlUrl;
        final String serviceType;
        final int port;

        UpnpMapping(URL controlUrl, String serviceType, int port) {
            this.controlUrl = controlUrl;
            this.serviceType = serviceType;
            this.port = port;
        }
    }

    private Mapping tryNatPmp(String gateway, int port) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setSoTimeout(900);
            InetAddress gw = InetAddress.getByName(gateway);
            byte[] addrRequest = new byte[]{0, 0};
            socket.send(new DatagramPacket(addrRequest, 2, new InetSocketAddress(gw, NAT_PMP_PORT)));
            byte[] addrBuf = new byte[16];
            DatagramPacket addrResp = new DatagramPacket(addrBuf, addrBuf.length);
            socket.receive(addrResp);
            if (addrResp.getLength() < 12 || addrBuf[2] != 0 || addrBuf[3] != 0) {
                return null;
            }
            byte[] extBytes = new byte[]{addrBuf[8], addrBuf[9], addrBuf[10], addrBuf[11]};
            String extIp = InetAddress.getByAddress(extBytes).getHostAddress();
            ByteBuffer request = ByteBuffer.allocate(12);
            request.put((byte) 0).put((byte) 2).putShort((short) 0);
            request.putShort((short) port).putShort((short) port);
            request.putInt(MAPPING_LIFETIME_SECONDS);
            socket.send(new DatagramPacket(request.array(), 12, new InetSocketAddress(gw, NAT_PMP_PORT)));
            byte[] mapBuf = new byte[16];
            DatagramPacket mapResp = new DatagramPacket(mapBuf, mapBuf.length);
            socket.receive(mapResp);
            if (mapResp.getLength() < 16) {
                return null;
            }
            ByteBuffer rb = ByteBuffer.wrap(mapBuf, 0, mapResp.getLength());
            rb.get();
            rb.get();
            if ((rb.getShort() & 0xFFFF) != 0) {
                return null;
            }
            rb.getInt();
            rb.getShort();
            int extPort = rb.getShort() & 0xFFFF;
            if (extPort <= 0 || !isPublicIpv4(extIp)) {
                return null;
            }
            final String gatewayHost = gateway;
            final int mappingPort = port;
            directCleanup = new Runnable() {
                @Override
                public void run() {
                    deleteNatPmp(gatewayHost, mappingPort);
                }
            };
            log("e4versions vanilla tunnel: NAT-PMP TCP mapping active " + extIp + ":" + extPort);
            return new Mapping(extIp, extPort);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
    }

    private void deleteNatPmp(String gateway, int port) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            ByteBuffer request = ByteBuffer.allocate(12);
            request.put((byte) 0).put((byte) 2).putShort((short) 0);
            request.putShort((short) 0).putShort((short) 0);
            request.putInt(0);
            socket.send(new DatagramPacket(request.array(), 12, new InetSocketAddress(InetAddress.getByName(gateway), NAT_PMP_PORT)));
        } catch (Throwable ignored) {
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
    }

    private Mapping tryPcp(String gateway, String lanIp, int port) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setSoTimeout(900);
            InetAddress gw = InetAddress.getByName(gateway);
            final byte[] clientIp16 = ipv4Mapped(lanIp);
            final byte[] nonce = new byte[12];
            new java.security.SecureRandom().nextBytes(nonce);
            byte[] response = exchangePcp(socket, gw, clientIp16, port, nonce, MAPPING_LIFETIME_SECONDS);
            if (response.length < 60 || response[0] != 2 || (response[1] & 0xFF) != 0x81 || response[3] != 0) {
                return null;
            }
            int extPort = ((response[42] & 0xFF) << 8) | (response[43] & 0xFF);
            byte[] extIp16 = new byte[16];
            System.arraycopy(response, 44, extIp16, 0, 16);
            String extIp = fromIpv4MappedOrIpv6(extIp16).getHostAddress();
            if (extPort <= 0 || !isPublicIpv4(extIp)) {
                return null;
            }
            final String gatewayHost = gateway;
            final int mappingPort = port;
            directCleanup = new Runnable() {
                @Override
                public void run() {
                    deletePcp(gatewayHost, clientIp16, mappingPort, nonce);
                }
            };
            log("e4versions vanilla tunnel: PCP TCP mapping active " + extIp + ":" + extPort);
            return new Mapping(extIp, extPort);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
    }

    private static byte[] ipv4Mapped(String lanIp) throws Exception {
        byte[] v4 = InetAddress.getByName(lanIp).getAddress();
        byte[] out = new byte[16];
        if (v4.length == 4) {
            out[10] = (byte) 0xFF;
            out[11] = (byte) 0xFF;
            System.arraycopy(v4, 0, out, 12, 4);
        }
        return out;
    }

    private static byte[] exchangePcp(DatagramSocket socket, InetAddress gw, byte[] clientIp16, int port, byte[] nonce, int lifetime) throws IOException {
        ByteBuffer request = ByteBuffer.allocate(60);
        request.put((byte) 2).put((byte) 1).putShort((short) 0);
        request.putInt(lifetime);
        request.put(clientIp16);
        request.put(nonce);
        request.put((byte) 6); // TCP
        request.put(new byte[3]);
        request.putShort((short) port).putShort((short) port);
        request.put(new byte[16]);
        byte[] data = request.array();
        socket.send(new DatagramPacket(data, data.length, new InetSocketAddress(gw, NAT_PMP_PORT)));
        byte[] buf = new byte[80];
        DatagramPacket resp = new DatagramPacket(buf, buf.length);
        socket.receive(resp);
        byte[] out = new byte[resp.getLength()];
        System.arraycopy(buf, 0, out, 0, resp.getLength());
        return out;
    }

    private void deletePcp(String gateway, byte[] clientIp16, int port, byte[] nonce) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setSoTimeout(700);
            exchangePcp(socket, InetAddress.getByName(gateway), clientIp16, port, nonce, 0);
        } catch (Throwable ignored) {
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
    }

    private Mapping tryUpnp(String lanIp, int port) throws Exception {
        String location = discoverUpnpLocation(1200);
        if (location == null) {
            return null;
        }
        String description = httpGet(location, 2500);
        if (description == null) {
            return null;
        }
        Matcher matcher = Pattern.compile("<service>(.*?)</service>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(description);
        String serviceType = null;
        String controlUrl = null;
        while (matcher.find()) {
            String block = matcher.group(1);
            if (block.contains("WANIPConnection") || block.contains("WANPPPConnection")) {
                serviceType = tag(block, "serviceType");
                controlUrl = tag(block, "controlURL");
                if (serviceType != null && controlUrl != null) {
                    break;
                }
            }
        }
        if (serviceType == null || controlUrl == null) {
            return null;
        }
        URL control = new URL(new URL(location), controlUrl);
        String addBody = "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + port + "</NewExternalPort>"
                + "<NewProtocol>TCP</NewProtocol><NewInternalPort>" + port + "</NewInternalPort>"
                + "<NewInternalClient>" + lanIp + "</NewInternalClient><NewEnabled>1</NewEnabled>"
                + "<NewPortMappingDescription>e4versions</NewPortMappingDescription>"
                + "<NewLeaseDuration>" + MAPPING_LIFETIME_SECONDS + "</NewLeaseDuration>";
        if (soap(control, serviceType, "AddPortMapping", addBody) == null) {
            return null;
        }
        final UpnpMapping mapping = new UpnpMapping(control, serviceType, port);
        String ip = null;
        String external = soap(control, serviceType, "GetExternalIPAddress", "");
        if (external != null) {
            ip = tag(external, "NewExternalIPAddress");
        }
        if (!isPublicIpv4(ip)) {
            log("e4versions vanilla tunnel: router reports external IP " + ip + " (not public; likely CGNAT)");
            deleteUpnpMapping(mapping);
            return null;
        }
        directCleanup = new Runnable() {
            @Override
            public void run() {
                deleteUpnpMapping(mapping);
            }
        };
        log("e4versions vanilla tunnel: UPnP TCP mapping active " + ip + ":" + port);
        return new Mapping(ip, port);
    }

    private String discoverUpnpLocation(int timeoutMs) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            String search = "M-SEARCH * HTTP/1.1\r\n"
                    + "HOST: 239.255.255.250:1900\r\n"
                    + "MAN: \"ssdp:discover\"\r\n"
                    + "MX: 1\r\n"
                    + "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n";
            byte[] bytes = search.getBytes(StandardCharsets.UTF_8);
            socket.send(new DatagramPacket(bytes, bytes.length,
                    new InetSocketAddress(InetAddress.getByName("239.255.255.250"), 1900)));
            long deadline = System.currentTimeMillis() + Math.max(250, timeoutMs);
            while (System.currentTimeMillis() < deadline) {
                socket.setSoTimeout((int) Math.max(100L, deadline - System.currentTimeMillis()));
                byte[] buf = new byte[4096];
                DatagramPacket response = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(response);
                } catch (IOException timeout) {
                    return null;
                }
                String body = new String(buf, 0, response.getLength(), StandardCharsets.UTF_8);
                String[] lines = body.split("\\r?\\n");
                for (String line : lines) {
                    int colon = line.indexOf(':');
                    if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase("LOCATION")) {
                        return line.substring(colon + 1).trim();
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (socket != null) {
                socket.close();
            }
        }
        return null;
    }

    private String httpGet(String url, int timeoutMs) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setRequestMethod("GET");
            if (connection.getResponseCode() != 200) {
                return null;
            }
            return readAll(connection.getInputStream());
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String soap(URL control, String serviceType, String action, String inner) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) control.openConnection();
            connection.setConnectTimeout(2500);
            connection.setReadTimeout(3000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
            connection.setRequestProperty("SOAPAction", "\"" + serviceType + "#" + action + "\"");
            String envelope = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                    + "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:" + action
                    + " xmlns:u=\"" + serviceType + "\">" + inner + "</u:" + action + "></s:Body></s:Envelope>";
            byte[] data = envelope.getBytes(StandardCharsets.UTF_8);
            OutputStream out = connection.getOutputStream();
            out.write(data);
            out.flush();
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = stream == null ? "" : readAll(stream);
            if (code != 200) {
                log("e4versions vanilla tunnel: UPnP " + action + " returned HTTP " + code);
                return null;
            }
            return body;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void deleteUpnpMapping(UpnpMapping mapping) {
        try {
            String body = "<NewRemoteHost></NewRemoteHost><NewExternalPort>" + mapping.port
                    + "</NewExternalPort><NewProtocol>TCP</NewProtocol>";
            soap(mapping.controlUrl, mapping.serviceType, "DeletePortMapping", body);
        } catch (Throwable ignored) {
        }
    }

    private boolean runBoreSession() {
        boolean everPublished = false;
        int failuresAfterPublish = 0;
        while (!stopped) {
            Socket control = null;
            try {
                control = new Socket();
                boreControl = control;
                control.connect(new InetSocketAddress(boreServer, borePort), CONNECT_TIMEOUT_MS);
                control.setTcpNoDelay(true);
                control.setSoTimeout(CONNECT_TIMEOUT_MS);
                InputStream in = control.getInputStream();
                OutputStream out = control.getOutputStream();
                sendBoreFrame(out, "{\"Hello\":0}");
                String response = readBoreFrame(in);
                if (response == null) {
                    throw new IOException("Bore server closed the control connection");
                }
                int remotePort = parseBoreHello(response);
                control.setSoTimeout(0);
                publish(formatHostPort(boreServer, remotePort));
                everPublished = true;
                failuresAfterPublish = 0;
                while (!stopped) {
                    String frame = readBoreFrame(in);
                    if (frame == null) {
                        throw new IOException("Bore control connection closed");
                    }
                    handleBoreControlFrame(frame);
                }
                return true;
            } catch (Throwable t) {
                if (!stopped) {
                    log("e4versions vanilla tunnel (bore): " + describe(t));
                }
            } finally {
                if (boreControl == control) {
                    boreControl = null;
                }
                closeQuietly(control);
            }
            if (stopped) {
                return true;
            }
            if (!everPublished) {
                return false;
            }
            failuresAfterPublish++;
            if (failuresAfterPublish > 1) {
                return false;
            }
            log("e4versions vanilla tunnel: Bore connection closed; reconnecting in 3 seconds");
            if (!sleepQuietly(3000L)) {
                return false;
            }
        }
        return true;
    }

    private static void sendBoreFrame(OutputStream out, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        if (bytes.length + 1 > BORE_MAX_FRAME_BYTES) {
            throw new IOException("Bore frame is too large");
        }
        out.write(bytes);
        out.write(0);
        out.flush();
    }

    private static String readBoreFrame(InputStream in) throws IOException {
        ByteArrayOutputStream frame = new ByteArrayOutputStream(64);
        while (true) {
            int value = in.read();
            if (value < 0) {
                if (frame.size() == 0) {
                    return null;
                }
                throw new IOException("Bore frame ended before its delimiter");
            }
            if (value == 0) {
                return new String(frame.toByteArray(), StandardCharsets.UTF_8);
            }
            if (frame.size() >= BORE_MAX_FRAME_BYTES) {
                throw new IOException("Bore frame is too large");
            }
            frame.write(value);
        }
    }

    private static int parseBoreHello(String frame) throws IOException {
        String trimmed = frame == null ? "" : frame.trim();
        Matcher hello = BORE_HELLO.matcher(trimmed);
        if (hello.find()) {
            try {
                int port = Integer.parseInt(hello.group(1));
                if (port > 0 && port <= 65535) {
                    return port;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        Matcher error = BORE_ERROR.matcher(trimmed);
        if (error.find()) {
            throw new IOException("Bore server error: " + unescapeBoreJson(error.group(1)));
        }
        if (trimmed.contains("\"Challenge\"")) {
            throw new IOException("Bore server requires authentication");
        }
        throw new IOException("unexpected Bore server response: " + trimmed);
    }

    private void handleBoreControlFrame(String frame) throws IOException {
        String trimmed = frame == null ? "" : frame.trim();
        if (trimmed.isEmpty() || trimmed.equals("\"Heartbeat\"") || trimmed.startsWith("{\"Heartbeat\"")) {
            return;
        }
        Matcher connection = BORE_CONNECTION.matcher(trimmed);
        if (connection.find()) {
            final String uuid = connection.group(1);
            Thread worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    handleBoreConnection(uuid);
                }
            }, "e4versions-bore-connection");
            worker.setDaemon(true);
            worker.start();
            return;
        }
        Matcher error = BORE_ERROR.matcher(trimmed);
        if (error.find()) {
            throw new IOException("Bore server error: " + unescapeBoreJson(error.group(1)));
        }
        if (trimmed.contains("\"Challenge\"")) {
            throw new IOException("Bore server requires authentication");
        }
        if (trimmed.startsWith("{\"Hello\"")) {
            return;
        }
        log("e4versions vanilla tunnel (bore): ignoring control frame " + trimmed);
    }

    private void handleBoreConnection(final String uuid) {
        Socket remote = null;
        try {
            remote = new Socket();
            boreSockets.add(remote);
            remote.connect(new InetSocketAddress(boreServer, borePort), CONNECT_TIMEOUT_MS);
            remote.setTcpNoDelay(true);
            OutputStream out = remote.getOutputStream();
            sendBoreFrame(out, "{\"Accept\":\"" + uuid + "\"}");
            pumpClient(remote);
        } catch (Throwable t) {
            if (!stopped) {
                log("e4versions vanilla tunnel (bore): connection failed: " + describe(t));
            }
        } finally {
            if (remote != null) {
                boreSockets.remove(remote);
                closeQuietly(remote);
            }
        }
    }

    private static String unescapeBoreJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\\"", "\"").replace("\\\\", "\\").replace("\\n", "\n").replace("\\r", "\r");
    }

    private static boolean sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static String sshKnownHostsFile() {
        String tmp = System.getProperty("java.io.tmpdir", ".");
        String normalized = tmp.replace('\\', '/');
        if (!normalized.endsWith("/")) {
            normalized = normalized + "/";
        }
        return normalized + "e4all-ssh-known-hosts";
    }

    private static List<String> sshExecutables() {
        List<String> executables = new ArrayList<>();
        executables.add("ssh");
        if (isWindows()) {
            String windir = System.getenv("WINDIR");
            if (windir != null && !windir.trim().isEmpty()) {
                executables.add(windir.trim() + "\\System32\\OpenSSH\\ssh.exe");
            }
            executables.add("C:\\Windows\\System32\\OpenSSH\\ssh.exe");
        } else {
            executables.add("/usr/bin/ssh");
            executables.add("/usr/local/bin/ssh");
        }
        return executables;
    }

    private boolean runSshProvider(String provider, String server, int port, String destination,
                                   Pattern addressPattern) {
        if (forwarder == null) {
            return false;
        }
        List<String> sshArgs = new ArrayList<>();
        sshArgs.add("-p");
        sshArgs.add(String.valueOf(port));
        sshArgs.add("-o");
        sshArgs.add("StrictHostKeyChecking=no");
        sshArgs.add("-o");
        sshArgs.add("UserKnownHostsFile=" + sshKnownHostsFile());
        sshArgs.add("-o");
        sshArgs.add("BatchMode=yes");
        sshArgs.add("-o");
        sshArgs.add("ConnectTimeout=15");
        sshArgs.add("-o");
        sshArgs.add("ServerAliveInterval=30");
        sshArgs.add("-o");
        sshArgs.add("ServerAliveCountMax=3");
        sshArgs.add("-R0:127.0.0.1:" + forwarder.getLocalPort());
        sshArgs.add(destination);
        List<String> sshExecutables = sshExecutables();
        int executableIndex = 0;
        int failures = 0;
        while (!stopped) {
            Process process = null;
            Throwable startError = null;
            for (int attempt = executableIndex; attempt < sshExecutables.size(); attempt++) {
                List<String> command = new ArrayList<>();
                command.add(sshExecutables.get(attempt));
                command.addAll(sshArgs);
                try {
                    ProcessBuilder builder = new ProcessBuilder(command);
                    builder.redirectErrorStream(true);
                    process = builder.start();
                    executableIndex = attempt;
                    break;
                } catch (Throwable t) {
                    startError = t;
                }
            }
            if (process == null) {
                log("e4versions vanilla tunnel (" + provider + "): could not start ssh: " + describe(startError));
                return false;
            }
            sshProcess = process;
            if (stopped) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
                sshProcess = null;
                return true;
            }
            try {
                process.getOutputStream().close();
            } catch (Throwable ignored) {
            }
            boolean gotAddress = false;
            BufferedReader reader = null;
            try {
                reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    Matcher matcher = addressPattern.matcher(line);
                    if (matcher.find()) {
                        gotAddress = true;
                        failures = 0;
                        String next = matcher.group(1) + ":" + matcher.group(2);
                        if (!next.equals(address)) {
                            publish(next);
                        }
                    } else {
                        String trimmed = line.trim();
                        if (!trimmed.isEmpty()) {
                            log("e4versions vanilla tunnel (" + provider + "): " + trimmed);
                        }
                    }
                }
            } catch (Throwable t) {
                if (!stopped) {
                    log("e4versions vanilla tunnel (" + provider + "): " + describe(t));
                }
            } finally {
                if (reader != null) {
                    try {
                        reader.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            try {
                process.waitFor();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            sshProcess = null;
            if (stopped) {
                return true;
            }
            if (!gotAddress) {
                failures++;
                if (failures >= 2) {
                    log("e4versions vanilla tunnel (" + provider + "): no public address after " + failures + " attempts (" + server + ":" + port + ")");
                    return false;
                }
            }
            log("e4versions vanilla tunnel: " + provider + " tunnel closed; reconnecting in 5 seconds");
            if (!sleepQuietly(5000L)) {
                return true;
            }
        }
        return true;
    }

    private void notifyUser(String message) {
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        if (onNotice != null) {
            try {
                onNotice.accept(message);
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean tryPlayit(boolean allowClaim) {
        if (forwarder == null) {
            return false;
        }
        lastPlayitError = null;
        String secret = playitSecretKey == null ? "" : playitSecretKey.trim();
        if (secret.isEmpty()) {
            if (!allowClaim) {
                String notice = "Playit.gg is not linked yet. Select Tunnel Mode: Playit.gg once and open the guest claim link to use Playit.gg first; using the next tunnel.";
                lastPlayitError = notice;
                log("e4versions vanilla tunnel: " + notice);
                notifyUser(notice);
                return false;
            }
            secret = claimPlayitGuest();
            if (secret == null) {
                return false;
            }
            playitSecretKey = secret;
            if (onPlayitSecret != null) {
                try {
                    onPlayitSecret.accept(secret);
                } catch (Throwable t) {
                    log("e4versions vanilla tunnel (playit): could not save guest agent key: " + describe(t));
                }
            }
        }
        activePlayitSecret = secret;
        Path daemon;
        try {
            daemon = ensurePlayitDaemon();
        } catch (Throwable t) {
            lastPlayitError = "Playit.gg agent unavailable: " + describe(t);
            log("e4versions vanilla tunnel (playit): " + lastPlayitError);
            cleanupPlayit();
            return false;
        }
        try {
            startPlayitDaemon(daemon, secret);
            if (!sleepQuietly(1500L)) {
                return true;
            }
            JsonObject runData = playitRequest(secret, "/v1/agents/rundata", "{}");
            requirePlayitSuccess(runData, "agent lookup");
            JsonObject run = jsonObject(runData, "data");
            String agentId = jsonString(run, "agent_id");
            if (agentId == null || agentId.isEmpty()) {
                throw new IOException("Playit.gg did not return an agent id");
            }
            String accountStatus = null;
            try {
                accountStatus = jsonString(jsonObject(run, "permissions"), "account_status");
            } catch (Throwable ignored) {
            }
            log("e4versions vanilla tunnel (playit): agent ready" + (accountStatus == null ? "" : " (" + accountStatus + " account)"));
            String createBody = "{\"name\":\"e4versions\",\"protocol\":{\"type\":\"raw-ports\",\"details\":{\"port_type\":\"tcp\",\"port_count\":1,\"software_description\":\"e4versions\"}},\"origin\":{\"type\":\"agent\",\"data\":{\"agent_id\":\""
                    + agentId + "\",\"config\":{\"fields\":[{\"name\":\"local_ip\",\"value\":\"127.0.0.1\"},{\"name\":\"local_port\",\"value\":\""
                    + forwarder.getLocalPort() + "\"}]}}},\"endpoint\":{\"type\":\"region\",\"details\":{\"region\":\"global\",\"port\":null}},\"enabled\":true}";
            JsonObject created = playitRequest(secret, "/v1/tunnels/create", createBody);
            requirePlayitSuccess(created, "tunnel create");
            String tunnelId = jsonString(jsonObject(created, "data"), "id");
            if (tunnelId == null || tunnelId.isEmpty()) {
                throw new IOException("Playit.gg did not return a tunnel id");
            }
            playitTunnelId = tunnelId;
            if (!sleepQuietly(1000L)) {
                return true;
            }
            String publicAddress = pollPlayitAddress(secret, tunnelId);
            if (publicAddress == null) {
                throw new IOException("Playit.gg tunnel was created but no public address was assigned");
            }
            publish(publicAddress);
            int restarts = 0;
            while (!stopped) {
                Process current = playitProcess;
                if (current == null) {
                    break;
                }
                int exit = -1;
                try {
                    exit = current.waitFor();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (stopped) {
                    return true;
                }
                log("e4versions vanilla tunnel (playit): agent stopped (exit " + exit + "); restarting in 3 seconds");
                if (!sleepQuietly(3000L)) {
                    return true;
                }
                if (stopped) {
                    return true;
                }
                try {
                    startPlayitDaemon(daemon, secret);
                } catch (Throwable t) {
                    lastPlayitError = "Playit.gg agent stopped and could not restart: " + describe(t);
                    log("e4versions vanilla tunnel (playit): " + lastPlayitError);
                    cleanupPlayit();
                    return false;
                }
                if (++restarts > 20) {
                    lastPlayitError = "Playit.gg agent stopped too many times.";
                    log("e4versions vanilla tunnel (playit): " + lastPlayitError);
                    cleanupPlayit();
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            lastPlayitError = "Playit.gg tunnel failed: " + describe(t);
            log("e4versions vanilla tunnel (playit): " + lastPlayitError);
            cleanupPlayit();
            return false;
        }
    }

    private String claimPlayitGuest() {
        SecureRandom random = new SecureRandom();
        byte[] raw = new byte[5];
        for (int attempt = 0; attempt < 8 && !stopped; attempt++) {
            random.nextBytes(raw);
            String code = hex(raw);
            String url = "https://playit.gg/claim/" + code;
            String notice = "Playit.gg guest setup: open " + url + " in a browser and continue as a guest. Waiting for the claim...";
            log("e4versions vanilla tunnel (playit): " + notice);
            notifyUser(notice);
            long deadline = System.currentTimeMillis() + 10L * 60L * 1000L;
            while (!stopped && System.currentTimeMillis() < deadline) {
                if (!sleepQuietly(2000L)) {
                    return null;
                }
                try {
                    String setupBody = "{\"code\":\"" + code + "\",\"agent_type\":\"self-managed\",\"version\":\"e4versions " + E4VERSIONS_VERSION + "\"}";
                    JsonObject setup = playitRequest(null, "/claim/setup", setupBody);
                    String status = jsonString(setup, "status");
                    if ("fail".equals(status)) {
                        String fail = jsonString(setup, "data");
                        if ("InvalidCode".equals(fail) || "CodeExpired".equals(fail)) {
                            log("e4versions vanilla tunnel (playit): claim code expired; generating a new link");
                            break;
                        }
                        log("e4versions vanilla tunnel (playit): claim setup failed: " + fail);
                        continue;
                    }
                    if (!"success".equals(status)) {
                        log("e4versions vanilla tunnel (playit): claim setup error: " + describePlayitResult(setup));
                        continue;
                    }
                    JsonElement data = setup.get("data");
                    String state = data != null && data.isJsonPrimitive() ? data.getAsString() : "";
                    if ("UserRejected".equals(state)) {
                        lastPlayitError = "Playit.gg guest setup was rejected in the browser.";
                        log("e4versions vanilla tunnel (playit): " + lastPlayitError);
                        return null;
                    }
                    if ("UserAccepted".equals(state)) {
                        JsonObject exchange = playitRequest(null, "/claim/exchange", "{\"code\":\"" + code + "\"}");
                        String exchangeStatus = jsonString(exchange, "status");
                        if ("success".equals(exchangeStatus)) {
                            String secret = jsonString(jsonObject(exchange, "data"), "secret_key");
                            if (secret != null && !secret.isEmpty()) {
                                notifyUser("Playit.gg guest account linked. Starting the Playit.gg tunnel...");
                                return secret;
                            }
                        } else if ("fail".equals(exchangeStatus) && "NotAccepted".equals(jsonString(exchange, "data"))) {
                            continue;
                        }
                        log("e4versions vanilla tunnel (playit): claim exchange failed: " + describePlayitResult(exchange));
                    }
                } catch (Throwable t) {
                    log("e4versions vanilla tunnel (playit): claim poll error: " + describe(t));
                }
            }
        }
        if (lastPlayitError == null) {
            lastPlayitError = "Playit.gg guest setup did not finish. Select Tunnel Mode: Playit.gg again to get a new claim link.";
        }
        return null;
    }

    private String pollPlayitAddress(String secret, String tunnelId) throws IOException {
        long[] delays = {0L, 1000L, 2000L, 3000L, 5000L, 8000L, 10000L, 15000L, 15000L, 15000L, 15000L};
        for (long delay : delays) {
            if (stopped) {
                return null;
            }
            if (delay > 0 && !sleepQuietly(delay)) {
                return null;
            }
            JsonObject listed = playitRequest(secret, "/v1/tunnels/list", "{}");
            String status = jsonString(listed, "status");
            if (!"success".equals(status)) {
                log("e4versions vanilla tunnel (playit): waiting for address (" + describePlayitResult(listed) + ")");
                continue;
            }
            JsonObject data = jsonObject(listed, "data");
            JsonArray tunnels = data == null ? null : jsonArray(data, "tunnels");
            if (tunnels == null) {
                continue;
            }
            for (JsonElement element : tunnels) {
                if (element == null || !element.isJsonObject()) {
                    continue;
                }
                JsonObject tunnel = element.getAsJsonObject();
                if (!tunnelId.equals(jsonString(tunnel, "id"))) {
                    continue;
                }
                JsonArray addresses = jsonArray(tunnel, "connect_addresses");
                if (addresses == null) {
                    continue;
                }
                String best = null;
                int bestRank = Integer.MAX_VALUE;
                for (JsonElement addressElement : addresses) {
                    if (addressElement == null || !addressElement.isJsonObject()) {
                        continue;
                    }
                    JsonObject addressObject = addressElement.getAsJsonObject();
                    String type = jsonString(addressObject, "type");
                    int rank;
                    if ("domain".equals(type)) {
                        rank = 0;
                    } else if ("auto".equals(type)) {
                        rank = 1;
                    } else if ("addr4".equals(type)) {
                        rank = 2;
                    } else if ("addr6".equals(type)) {
                        rank = 3;
                    } else {
                        continue;
                    }
                    JsonObject value = jsonObject(addressObject, "value");
                    String valueAddress = jsonString(value, "address");
                    if (valueAddress != null && !valueAddress.isEmpty() && rank < bestRank) {
                        best = valueAddress;
                        bestRank = rank;
                    }
                }
                if (best != null) {
                    return best;
                }
            }
        }
        return null;
    }

    private JsonObject playitRequest(String secret, String path, String body) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(PLAYIT_API_BASE + path).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "e4versions/" + E4VERSIONS_VERSION);
            if (secret != null && !secret.trim().isEmpty()) {
                connection.setRequestProperty("Authorization", "Agent-Key " + secret.trim());
            }
            byte[] data = body.getBytes(StandardCharsets.UTF_8);
            OutputStream out = connection.getOutputStream();
            out.write(data);
            out.flush();
            out.close();
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String text = stream == null ? "" : readAll(stream);
            JsonObject object = parseJsonObject(text);
            if (object == null) {
                throw new IOException("Playit.gg returned HTTP " + status + ": " + (text.length() > 200 ? text.substring(0, 200) : text));
            }
            return object;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static void requirePlayitSuccess(JsonObject response, String action) throws IOException {
        String status = jsonString(response, "status");
        if ("success".equals(status)) {
            return;
        }
        throw new IOException("Playit.gg " + action + " failed: " + describePlayitResult(response));
    }

    private static String describePlayitResult(JsonObject response) {
        if (response == null) {
            return "empty response";
        }
        String status = jsonString(response, "status");
        JsonElement data = response.get("data");
        if ("fail".equals(status)) {
            return data != null && data.isJsonPrimitive() ? data.getAsString() : "request failed";
        }
        if (data != null && data.isJsonObject()) {
            String message = jsonString(data.getAsJsonObject(), "message");
            if (message != null && !message.isEmpty()) {
                return message;
            }
        }
        return data == null ? "unknown error" : data.toString();
    }

    private Path ensurePlayitDaemon() throws Exception {
        if (playitAgentPath != null && !playitAgentPath.isEmpty()) {
            Path configured = Paths.get(playitAgentPath);
            if (Files.isRegularFile(configured)) {
                return configured;
            }
            log("e4versions vanilla tunnel (playit): configured playitAgentPath was not found: " + configured);
        }
        if (!playitAutoDownload) {
            throw new IOException("the Playit.gg agent is not installed and playitAutoDownload is off");
        }
        PlayitBinary binary = playitBinaryForPlatform();
        if (binary == null) {
            throw new IOException("automatic Playit.gg agent download is not available on this platform; install playitd and set playitAgentPath");
        }
        Path dir = playitWorkDir();
        Files.createDirectories(dir);
        Path target = dir.resolve(binary.fileName);
        if (Files.isRegularFile(target) && binary.expectedSha256.equalsIgnoreCase(sha256(target))) {
            target.toFile().setExecutable(true, false);
            return target;
        }
        Path archive = dir.resolve(binary.downloadName);
        log("e4versions vanilla tunnel (playit): downloading the Playit.gg agent " + PLAYIT_AGENT_VERSION + " (" + binary.platform + ")");
        Path temp = archive.resolveSibling(archive.getFileName().toString() + ".part");
        downloadFile(PLAYIT_RELEASE_BASE + binary.downloadName, temp);
        String archiveHash = sha256(temp);
        if (!binary.archiveSha256.equalsIgnoreCase(archiveHash)) {
            Files.deleteIfExists(temp);
            throw new IOException("Playit.gg agent download failed SHA-256 verification");
        }
        if (binary.macTar) {
            Files.move(temp, archive, StandardCopyOption.REPLACE_EXISTING);
            Process tar = new ProcessBuilder("tar", "-xzf", archive.toString(), "-C", dir.toString())
                    .redirectErrorStream(true).start();
            try {
                tar.getInputStream().close();
            } catch (Throwable ignored) {
            }
            int exit = tar.waitFor();
            if (exit != 0) {
                throw new IOException("could not extract the Playit.gg agent archive (tar exit " + exit + ")");
            }
            Path extractedDir = dir.resolve("playit-macos-universal");
            Path extracted = extractedDir.resolve("playitd");
            if (!Files.isRegularFile(extracted) || !binary.expectedSha256.equalsIgnoreCase(sha256(extracted))) {
                throw new IOException("extracted Playit.gg agent failed SHA-256 verification");
            }
            Files.move(extracted, target, StandardCopyOption.REPLACE_EXISTING);
            deleteIfExists(extractedDir.resolve("playit"));
            deleteIfExists(extractedDir.resolve("LICENSE.txt"));
            deleteIfExists(extracted);
            deleteIfExists(extractedDir);
            deleteIfExists(archive);
        } else {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
        if (!binary.expectedSha256.equalsIgnoreCase(sha256(target))) {
            throw new IOException("Playit.gg agent failed SHA-256 verification");
        }
        target.toFile().setExecutable(true, false);
        return target;
    }

    private static PlayitBinary playitBinaryForPlatform() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            if (arch.contains("64") || arch.contains("aarch")) {
                return new PlayitBinary("windows-x86_64", "playitd-windows-x86_64.exe", "playitd-windows-x86_64.exe",
                        "386ac5b8a10d21fa249f7a5698b14a1770266ef820eed7d84f687f1ea7324ed3",
                        "386ac5b8a10d21fa249f7a5698b14a1770266ef820eed7d84f687f1ea7324ed3", false);
            }
            return new PlayitBinary("windows-x86", "playitd-windows-x86.exe", "playitd-windows-x86.exe",
                    "aff80f94eade9d469a6054a797e96c438a4a211ed3b22f481cf4c30adca3be55",
                    "aff80f94eade9d469a6054a797e96c438a4a211ed3b22f481cf4c30adca3be55", false);
        }
        if (os.contains("mac")) {
            return new PlayitBinary("macos-universal", "playit-macos-universal.tar.gz", "playitd-macos",
                    "14191c18c754abd67c5ab3cfa25215f8a1c0d847c9e6cfdb6ff65cc97d557e01",
                    "7ce0131713d8574be2d1ccab158db39993cae4b44807d1e105fe21243cbfae04", true);
        }
        if (os.contains("linux")) {
            if (arch.contains("aarch64") || arch.contains("arm64")) {
                return new PlayitBinary("linux-aarch64", "playit-linux-aarch64", "playitd-linux-aarch64",
                        "99e3ad83e8c84976be530cd16f08edf952319cb4f3a3e84d2a2117e689c6373f",
                        "99e3ad83e8c84976be530cd16f08edf952319cb4f3a3e84d2a2117e689c6373f", false);
            }
            if (arch.contains("arm") || arch.contains("aarch32")) {
                return new PlayitBinary("linux-armv7", "playit-linux-armv7", "playitd-linux-armv7",
                        "0ecfa2fb75d829ee25a1f75a488fd45bb1d4828cd7b3a99092ea1257235be843",
                        "0ecfa2fb75d829ee25a1f75a488fd45bb1d4828cd7b3a99092ea1257235be843", false);
            }
            if (arch.contains("64")) {
                return new PlayitBinary("linux-amd64", "playit-linux-amd64", "playitd-linux-amd64",
                        "b7ec3d5894257881b47b0955f67c5e23961338c934e5fdbbabfe44ad9330eb09",
                        "b7ec3d5894257881b47b0955f67c5e23961338c934e5fdbbabfe44ad9330eb09", false);
            }
            return new PlayitBinary("linux-i686", "playit-linux-i686", "playitd-linux-i686",
                    "78dd23b3b40c1367d92768a477b7a6c4f4c1bfd79bf02a7bbd009094e9ad6c7e",
                    "78dd23b3b40c1367d92768a477b7a6c4f4c1bfd79bf02a7bbd009094e9ad6c7e", false);
        }
        return null;
    }

    private Path playitWorkDir() throws IOException {
        Path dir = Paths.get(playitDir);
        Files.createDirectories(dir);
        return dir;
    }

    private void startPlayitDaemon(Path daemon, final String secret) throws IOException {
        Path work = playitWorkDir();
        Path logPath = work.resolve("playitd.log");
        List<String> command = new ArrayList<>();
        command.add(daemon.toString());
        command.add("--secret");
        command.add(secret);
        command.add("--ipc");
        command.add("stdio");
        command.add("--log-path");
        command.add(logPath.toString());
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(work.toFile());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        playitProcess = process;
        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                BufferedReader input = null;
                try {
                    input = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                    String line;
                    while ((line = input.readLine()) != null) {
                        String trimmed = line.trim();
                        if (trimmed.isEmpty() || trimmed.startsWith("{\"message_kind\"")) {
                            continue;
                        }
                        log("e4versions vanilla tunnel (playit agent): " + trimmed);
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (input != null) {
                        try {
                            input.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        }, "e4versions-playit-log");
        reader.setDaemon(true);
        reader.start();
    }

    private void cleanupPlayit() {
        Process process = playitProcess;
        playitProcess = null;
        if (process != null) {
            try {
                process.destroy();
            } catch (Throwable ignored) {
            }
        }
        String tunnelId = playitTunnelId;
        playitTunnelId = null;
        String secret = activePlayitSecret;
        activePlayitSecret = null;
        if (tunnelId != null && secret != null) {
            deletePlayitTunnelAsync(secret, tunnelId);
        }
    }

    private void deletePlayitTunnelAsync(final String secret, final String tunnelId) {
        Thread cleanup = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    playitRequest(secret, "/tunnels/delete", "{\"tunnel_id\":\"" + tunnelId + "\"}");
                } catch (Throwable ignored) {
                }
            }
        }, "e4versions-playit-cleanup");
        cleanup.setDaemon(true);
        cleanup.start();
    }

    private static JsonObject parseJsonObject(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement element = new JsonParser().parse(text);
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String jsonString(JsonObject object, String name) {
        if (object == null) {
            return null;
        }
        try {
            JsonElement element = object.get(name);
            if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
                return null;
            }
            return element.getAsString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static JsonObject jsonObject(JsonObject object, String name) {
        if (object == null) {
            return null;
        }
        try {
            JsonElement element = object.get(name);
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static JsonArray jsonArray(JsonObject object, String name) {
        if (object == null) {
            return null;
        }
        try {
            JsonElement element = object.get(name);
            return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            out.append(Character.forDigit((value >> 4) & 0xF, 16));
            out.append(Character.forDigit(value & 0xF, 16));
        }
        return out.toString();
    }

    private static String sha256(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        InputStream in = Files.newInputStream(file);
        try {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        } finally {
            in.close();
        }
        return hex(digest.digest());
    }

    private static void downloadFile(String url, Path target) throws IOException {
        HttpURLConnection connection = null;
        InputStream in = null;
        OutputStream out = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setInstanceFollowRedirects(true);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            connection.setRequestProperty("User-Agent", "e4versions/" + E4VERSIONS_VERSION);
            int status = connection.getResponseCode();
            if (status != 200) {
                throw new IOException("HTTP " + status + " while downloading " + url);
            }
            in = connection.getInputStream();
            out = Files.newOutputStream(target);
            byte[] buffer = new byte[32 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static void deleteIfExists(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (Throwable ignored) {
            }
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String tag(String xml, String name) {
        if (xml == null) {
            return null;
        }
        Matcher matcher = Pattern.compile("<(?:[A-Za-z0-9]+:)?" + name + "[^>]*>(.*?)</(?:[A-Za-z0-9]+:)?" + name + ">",
                Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(xml);
        if (!matcher.find()) {
            return null;
        }
        return matcher.group(1).trim().replace("&amp;", "&");
    }

    private String findLanIpv4() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                try {
                    if (!iface.isUp() || iface.isLoopback()) {
                        continue;
                    }
                } catch (Throwable ignored) {
                    continue;
                }
                Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses != null && addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()
                            || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
                        continue;
                    }
                    if (address.isSiteLocalAddress()) {
                        return address.getHostAddress();
                    }
                    if (fallback == null) {
                        fallback = address.getHostAddress();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static List<String> gatewayCandidates(String lanIp) {
        List<String> result = new ArrayList<>();
        int lastDot = lanIp.lastIndexOf('.');
        if (lastDot > 0) {
            String prefix = lanIp.substring(0, lastDot);
            result.add(prefix + ".1");
            result.add(prefix + ".254");
        }
        return result;
    }

    private static boolean isPublicIpv4(String ip) {
        if (ip == null) {
            return false;
        }
        String[] parts = ip.trim().split("\\.");
        if (parts.length != 4) {
            return false;
        }
        try {
            int a = Integer.parseInt(parts[0]);
            int b = Integer.parseInt(parts[1]);
            if (a == 0 || a == 10 || a == 127 || a >= 224 || a == 169 && b == 254) {
                return false;
            }
            if (a == 172 && b >= 16 && b <= 31) {
                return false;
            }
            if (a == 192 && b == 168) {
                return false;
            }
            if (a == 100 && b >= 64 && b <= 127) {
                return false;
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static InetAddress fromIpv4MappedOrIpv6(byte[] addr16) throws Exception {
        boolean v4Mapped = true;
        for (int i = 0; i < 10; i++) {
            if (addr16[i] != 0) {
                v4Mapped = false;
                break;
            }
        }
        if (v4Mapped && (addr16[10] & 0xFF) == 0xFF && (addr16[11] & 0xFF) == 0xFF) {
            byte[] v4 = new byte[]{addr16[12], addr16[13], addr16[14], addr16[15]};
            return Inet4Address.getByAddress(v4);
        }
        return InetAddress.getByAddress(addr16);
    }

    private static String formatHostPort(String host, int port) {
        String clean = host;
        if (clean.startsWith("[") && clean.endsWith("]")) {
            clean = clean.substring(1, clean.length() - 1);
        }
        if (clean.indexOf(':') >= 0) {
            return "[" + clean + "]:" + port;
        }
        return clean + ":" + port;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private void log(String message) {
        if (logger != null) {
            try {
                logger.accept(message);
            } catch (Throwable ignored) {
            }
        }
    }

    private static String describe(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        String message = t.getMessage();
        return message == null || message.trim().isEmpty() ? t.getClass().getSimpleName() : message;
    }

    private static void closeQuietly(ServerSocket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void closeQuietly(Socket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
