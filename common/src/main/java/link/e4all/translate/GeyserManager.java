package link.e4all.translate;

import link.e4all.Agnos;
import link.e4all.Config;
import link.e4all.E4allClient;
import link.e4all.Mirror;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntSupplier;

/**
 * Optional built-in Geyser support for Fabric 1.20.5+ and NeoForge 1.21.1.
 *
 * <p>Runs Geyser Standalone (SHA-256 verified download) as a child process and
 * points it at the host's LAN/ViaProxy port so Minecraft Bedrock players can
 * join on the configured UDP port. Experimental and off by default.</p>
 */
public final class GeyserManager {
    private static final String VERSION_LABEL = "2.13.0";
    private static final String DOWNLOAD_URL = "https://download.geysermc.org/v2/projects/geyser/versions/2.13.0/builds/1359/downloads/standalone";
    private static final String SHA256 = "507d90811ba94cdea772153e7c107129721d535f45b850af2f23ae68607ac6ff";
    private static final int DEFAULT_PORT = 19132;
    private static final GeyserManager INSTANCE = new GeyserManager();

    private final Object lock = new Object();
    private final AtomicLong generation = new AtomicLong();
    private Process process;
    private volatile String status = "idle";
    private volatile String lastError;

    private GeyserManager() {
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(this::destroyQuietly, "e4versions-geyser-shutdown"));
        } catch (Throwable ignored) {
        }
    }

    public static GeyserManager get() {
        return INSTANCE;
    }

    public static boolean isEnabled() {
        try {
            return Config.INSTANCE.geyserEnabled.value() && Agnos.supportsGeyser();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public String status() {
        return status;
    }

    public String lastError() {
        return lastError;
    }

    /**
     * Starts Geyser asynchronously when it is enabled and this platform
     * supports it. Safe to call on every LAN host start.
     */
    public void startAsync(final IntSupplier targetPort) {
        boolean enabled;
        boolean autoDownload;
        boolean offlineMode;
        int configuredPort;
        try {
            enabled = Config.INSTANCE.geyserEnabled.value() && Agnos.supportsGeyser();
            autoDownload = Config.INSTANCE.autoDownloadGeyser.value();
            offlineMode = Config.INSTANCE.offlineMode.value();
            configuredPort = Config.INSTANCE.geyserPort.value();
        } catch (Throwable t) {
            E4allClient.LOGGER.warn("e4versions geyser: could not read config: {}", describe(t));
            return;
        }
        if (!enabled) {
            stop();
            return;
        }
        final int port = configuredPort >= 1024 && configuredPort <= 65535 ? configuredPort : DEFAULT_PORT;
        final long gen = generation.incrementAndGet();
        Thread starter = new Thread(() -> start(gen, targetPort, port, autoDownload, offlineMode), "e4versions-geyser-start");
        starter.setDaemon(true);
        starter.start();
    }

    private boolean active(long gen) {
        return generation.get() == gen;
    }

    private void start(long gen, IntSupplier targetPort, int port, boolean autoDownload, boolean offlineMode) {
        try {
            status = "starting";
            int backendPort = targetPort == null ? -1 : targetPort.getAsInt();
            if (backendPort <= 0 || backendPort > 65535) {
                throw new IOException("the LAN world port is not ready");
            }
            if (!active(gen)) {
                return;
            }
            Path dir = Agnos.configDir().resolve("e4all").resolve("geyser");
            Files.createDirectories(dir);
            Path jar = dir.resolve("Geyser-Standalone-" + VERSION_LABEL + ".jar");
            if (!isValidJar(jar)) {
                if (!autoDownload) {
                    throw new IOException("Geyser-Standalone-" + VERSION_LABEL + ".jar is missing and autoDownloadGeyser is off");
                }
                status = "downloading";
                E4allClient.LOGGER.info("e4versions geyser: downloading Geyser Standalone {}", VERSION_LABEL);
                download(jar);
            }
            if (!active(gen)) {
                return;
            }
            Path config = dir.resolve("config.yml");
            writeConfig(config, port, backendPort, offlineMode);
            List<String> command = new ArrayList<>();
            command.add(javaExecutable());
            command.add("-Xms256M");
            command.add("-Xmx512M");
            command.add("-jar");
            command.add(jar.toString());
            command.add("--nogui");
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory(dir.toFile());
            builder.redirectErrorStream(true);
            Process started;
            synchronized (lock) {
                if (!active(gen)) {
                    return;
                }
                destroyLocked();
                started = builder.start();
                process = started;
                status = "running";
                lastError = null;
            }
            final long runGen = gen;
            Thread logger = new Thread(() -> drainLogs(started, runGen, port), "e4versions-geyser-log");
            logger.setDaemon(true);
            logger.start();
            String lanIp = findLanIpv4();
            String where = lanIp == null ? "UDP port " + port : lanIp + " UDP port " + port;
            notifyChat("Geyser Bedrock cross-play is starting on " + where + " (experimental).");
            int exit = started.waitFor();
            synchronized (lock) {
                if (process == started) {
                    process = null;
                    if (active(runGen)) {
                        status = "stopped";
                        if (exit != 0) {
                            lastError = "Geyser stopped with exit code " + exit;
                            E4allClient.LOGGER.warn("e4versions geyser: {}", lastError);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            if (active(gen)) {
                status = "error";
                lastError = describe(t);
                E4allClient.LOGGER.warn("e4versions geyser: could not start: {}", lastError);
                notifyChat("Geyser Bedrock cross-play could not start: " + lastError);
            }
        }
    }

    private void drainLogs(Process started, long gen, int port) {
        BufferedReader reader = null;
        boolean announced = false;
        try {
            reader = new BufferedReader(new InputStreamReader(started.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                E4allClient.LOGGER.info("e4versions geyser: {}", trimmed);
                boolean ready = (trimmed.contains("Done (") && trimmed.contains("/geyser"))
                        || trimmed.contains("Started Geyser on") || trimmed.contains("Bedrock server listening");
                if (!announced && active(gen) && ready) {
                    announced = true;
                    notifyChat("Geyser Bedrock cross-play is ready on port " + port + " (UDP for Bedrock; NetherNet also opens TCP on this port).");
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public void stop() {
        generation.incrementAndGet();
        synchronized (lock) {
            destroyLocked();
        }
        status = "idle";
    }

    private void destroyLocked() {
        Process current = process;
        process = null;
        if (current != null) {
            try {
                current.destroy();
            } catch (Throwable ignored) {
            }
        }
    }

    private void destroyQuietly() {
        try {
            stop();
        } catch (Throwable ignored) {
        }
    }

    private static String javaExecutable() {
        String home = System.getProperty("java.home", "");
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        Path candidate = home.isEmpty() ? null : java.nio.file.Paths.get(home, "bin", windows ? "java.exe" : "java");
        if (candidate != null && Files.isRegularFile(candidate)) {
            return candidate.toString();
        }
        return windows ? "java.exe" : "java";
    }

    private static void writeConfig(Path config, int bedrockPort, int javaPort, boolean offlineMode) throws IOException {
        String authType = offlineMode ? "offline" : "online";
        String yaml = "# Generated by e4versions. Edit the e4all config instead when possible.\n"
                + "bedrock:\n"
                + "  address: 0.0.0.0\n"
                + "  port: " + bedrockPort + "\n"
                + "  webrtc-port: 0\n"
                + "  transport: nethernet\n"
                + "java:\n"
                + "  address: 127.0.0.1\n"
                + "  port: " + javaPort + "\n"
                + "  auth-type: " + authType + "\n"
                + "motd:\n"
                + "  primary-motd: e4versions\n"
                + "  secondary-motd: Bedrock cross-play\n";
        Files.write(config, yaml.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isValidJar(Path jar) {
        if (!Files.isRegularFile(jar)) {
            return false;
        }
        try {
            return SHA256.equalsIgnoreCase(sha256(jar));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void download(Path jar) throws Exception {
        Path temp = jar.resolveSibling(jar.getFileName().toString() + ".part");
        HttpURLConnection connection = null;
        InputStream in = null;
        OutputStream out = null;
        try {
            connection = (HttpURLConnection) new URL(DOWNLOAD_URL).openConnection();
            connection.setInstanceFollowRedirects(true);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(120000);
            connection.setRequestProperty("User-Agent", "e4versions/3.1.2");
            int status = connection.getResponseCode();
            if (status != 200) {
                throw new IOException("HTTP " + status + " while downloading Geyser Standalone");
            }
            in = connection.getInputStream();
            out = Files.newOutputStream(temp);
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
        try {
            if (!SHA256.equalsIgnoreCase(sha256(temp))) {
                throw new IOException("Geyser Standalone download failed SHA-256 verification");
            }
            Files.move(temp, jar, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            try {
                Files.deleteIfExists(temp);
            } catch (Throwable ignored) {
            }
        }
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
        StringBuilder out = new StringBuilder(64);
        for (byte value : digest.digest()) {
            out.append(Character.forDigit((value >> 4) & 0xF, 16));
            out.append(Character.forDigit(value & 0xF, 16));
        }
        return out.toString();
    }

    private static String findLanIpv4() {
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
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()
                            && !address.isLinkLocalAddress() && address.isSiteLocalAddress()) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void notifyChat(String message) {
        if (!Agnos.isClient()) {
            return;
        }
        try {
            Component component = Mirror.style(Mirror.literal("[e4versions] " + message), ChatFormatting.GOLD, null, null, null);
            Mirror.addMessage(component);
        } catch (Throwable ignored) {
        }
    }

    private static String describe(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        String message = t.getMessage();
        return message == null || message.trim().isEmpty() ? t.getClass().getSimpleName() : message;
    }
}
