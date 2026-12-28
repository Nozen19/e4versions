package link.e4all.translate;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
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
 * <p>Modes: {@code auto} tries a direct router port mapping (UPnP IGD,
 * NAT-PMP, PCP or public IPv6) first, then a Bore TCP tunnel (default
 * bore.pub:7835), then a Pinggy SSH TCP tunnel; {@code direct} uses only a
 * router mapping; {@code bore} uses only the Bore tunnel; {@code pinggy} uses
 * only the SSH tunnel; {@code off} disables vanilla publishing.</p>
 *
 * <p>This class only uses Java 8 APIs so the same source works in the modern
 * and legacy (Java 8) builds.</p>
 */
public final class VanillaTunnel {
    private static final Pattern PINGGY_ADDRESS = Pattern.compile("tcp://([A-Za-z0-9.-]+):(\\d{1,5})");
    private static final Pattern BORE_CONNECTION = Pattern.compile("\\\"Connection\\\"\\s*:\\s*\\\"([A-Za-z0-9-]{1,64})\\\"");
    private static final Pattern BORE_HELLO = Pattern.compile("\\\"Hello\\\"\\s*:\\s*(\\d{1,5})");
    private static final Pattern BORE_ERROR = Pattern.compile("\\\"Error\\\"\\s*:\\s*\\\"((?:[^\\\"\\\\]|\\\\.)*)\\\"");
    private static final String BORE_DEFAULT_SERVER = "bore.pub";
    private static final int BORE_DEFAULT_PORT = 7835;
    private static final int BORE_MAX_FRAME_BYTES = 256;
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int MAPPING_LIFETIME_SECONDS = 86400;
    private static final int NAT_PMP_PORT = 5351;

    private final String mode;
    private final String boreServer;
    private final int borePort;
    private final String pinggyServer;
    private final int pinggyPort;
    private final IntSupplier targetPort;
    private final Consumer<String> onAddress;
    private final Consumer<String> onFailure;
    private final Consumer<String> logger;

    private volatile boolean stopped = true;
    private volatile ServerSocket forwarder;
    private volatile Process sshProcess;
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
        this(mode, BORE_DEFAULT_SERVER, BORE_DEFAULT_PORT, pinggyServer, pinggyPort,
                targetPort, onAddress, onFailure, logger);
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
        this.mode = mode == null ? "auto" : mode.trim().toLowerCase(Locale.ROOT);
        String boreHost = boreServer == null ? "" : boreServer.trim();
        if (boreHost.toLowerCase(Locale.ROOT).startsWith("tcp://")) {
            boreHost = boreHost.substring(6).trim();
        }
        while (boreHost.endsWith("/")) {
            boreHost = boreHost.substring(0, boreHost.length() - 1);
        }
        int resolvedBorePort = borePort > 0 && borePort <= 65535 ? borePort : BORE_DEFAULT_PORT;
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
        this.pinggyServer = pinggyServer == null || pinggyServer.trim().isEmpty() ? "free.pinggy.io" : pinggyServer.trim();
        this.pinggyPort = pinggyPort > 0 && pinggyPort <= 65535 ? pinggyPort : 443;
        this.targetPort = targetPort;
        this.onAddress = onAddress;
        this.onFailure = onFailure;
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
            if (!selected.equals("bore") && !selected.equals("pinggy")) {
                String direct = tryDirect();
                if (direct != null) {
                    publish(direct);
                    return;
                }
                if (selected.equals("direct")) {
                    fail("No direct router tunnel was available (UPnP/NAT-PMP/PCP port mapping failed). Set vanillaTunnelMode=bore or pinggy, or forward a TCP port manually.");
                    return;
                }
            }
            if (selected.equals("bore") || selected.equals("auto")) {
                if (runBoreSession()) {
                    return;
                }
                if (stopped) {
                    return;
                }
                if (selected.equals("bore")) {
                    fail("Bore tunnel failed. Check that " + boreServer + ":" + borePort
                            + " is reachable, or set vanillaTunnelMode=pinggy or direct.");
                    return;
                }
                log("e4versions vanilla tunnel: Bore tunnel unavailable; falling back to Pinggy");
            }
            runPinggy();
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

    private void runPinggy() {
        if (forwarder == null) {
            return;
        }
        List<String> sshArgs = new ArrayList<>();
        sshArgs.add("-p");
        sshArgs.add(String.valueOf(pinggyPort));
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
        sshArgs.add("tcp@" + pinggyServer);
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
                fail("Could not start ssh for the Pinggy tunnel (" + describe(startError) + "). Install OpenSSH or use vanillaTunnelMode=direct.");
                return;
            }
            sshProcess = process;
            if (stopped) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
                sshProcess = null;
                return;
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
                    Matcher matcher = PINGGY_ADDRESS.matcher(line);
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
                            log("e4versions vanilla tunnel (pinggy): " + trimmed);
                        }
                    }
                }
            } catch (Throwable t) {
                if (!stopped) {
                    log("e4versions vanilla tunnel (pinggy): " + describe(t));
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
                return;
            }
            if (!gotAddress) {
                failures++;
                if (failures >= 2) {
                    fail("Pinggy tunnel failed to start. Check that ssh is installed and outbound port " + pinggyPort + " is open.");
                    return;
                }
            }
            log("e4versions vanilla tunnel: Pinggy tunnel closed; reconnecting in 5 seconds");
            try {
                Thread.sleep(5000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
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
