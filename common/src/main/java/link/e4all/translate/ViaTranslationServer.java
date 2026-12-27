package link.e4all.translate;

import link.e4all.Config;
import link.e4all.E4allClient;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Host-side ViaProxy process shared by all e4all tunnel connections.
 *
 * <p>e4all normally hands tunnel channels straight to the integrated server,
 * which only speaks the host's own Minecraft version. With cross-version
 * translation enabled, tunnel channels are instead bridged to a localhost
 * ViaProxy listener that translates older/newer clients to the host's LAN
 * port. ViaProxy bundles ViaVersion, ViaBackwards and ViaRewind.</p>
 *
 * <p>The frontend runs with compression disabled so unmodified e4all guests
 * (which skip Minecraft compression over the tunnel) can still join.</p>
 */
public final class ViaTranslationServer {

    private static final int STARTUP_TIMEOUT_SECONDS = 90;
    private static final int LOG_TAIL_LIMIT = 60;

    private static final ViaTranslationServer INSTANCE = new ViaTranslationServer();

    private final ViaProxyProvisioner provisioner = new ViaProxyProvisioner(ViaProxyProvisioner.defaultDir());
    private final Object lock = new Object();
    private final Object provisionLock = new Object();
    private volatile Thread prefetchThread;
    private final AtomicLong generation = new AtomicLong();
    private final Deque<String> logTail = new ArrayDeque<>();

    private Process process;
    private Thread starter;
    private volatile int proxyPort;
    private volatile String lastError;
    private volatile String status = "idle";
    private volatile int backendPort = -1;
    private volatile boolean onlineMode;

    private ViaTranslationServer() {
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(this::destroyQuietly, "e4all-viaproxy-shutdown"));
        } catch (IllegalStateException ignored) {
            // Already shutting down.
        }
    }

    public static ViaTranslationServer get() {
        return INSTANCE;
    }

    public static boolean isEnabled() {
        try {
            return Config.INSTANCE.crossVersionTranslation.value();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public String status() {
        return this.status;
    }

    public String lastError() {
        return this.lastError;
    }

    public int proxyPort() {
        return this.proxyPort;
    }

    /**
     * Downloads ViaProxy in the background before the host opens a LAN world,
     * so the first guest does not have to wait for the download.
     */
    public void prefetchAsync() {
        boolean autoDownload;
        try {
            if (!Config.INSTANCE.crossVersionTranslation.value() || !Config.INSTANCE.autoDownloadViaProxy.value()) {
                return;
            }
            autoDownload = true;
        } catch (Throwable ignored) {
            return;
        }
        final Thread existing = this.prefetchThread;
        if (existing != null && existing.isAlive()) {
            return;
        }
        final Thread thread = new Thread(() -> {
            try {
                synchronized (this.provisionLock) {
                    this.provisioner.prepare(autoDownload, message -> {});
                }
            } catch (Throwable t) {
                E4allClient.LOGGER.debug("e4all cross-version: prefetch of ViaProxy failed: {}", describeError(t));
            }
        }, "e4all-viaproxy-prefetch");
        thread.setDaemon(true);
        this.prefetchThread = thread;
        thread.start();
    }

    /**
     * Starts (or keeps) the translation server for the given LAN port.
     */
    public void start(final int localPort) {
        if (!isEnabled()) {
            this.stop();
            return;
        }
        if (localPort <= 0) {
            this.fail("The LAN world has no TCP port to translate to yet.");
            return;
        }

        final boolean online;
        final boolean autoDownload;
        final int memoryMb;
        try {
            online = !Config.INSTANCE.offlineMode.value();
            autoDownload = Config.INSTANCE.autoDownloadViaProxy.value();
            memoryMb = Math.max(128, Math.min(4096, Config.INSTANCE.viaProxyMemoryMb.value()));
        } catch (Throwable t) {
            this.fail("Could not read the cross-version config: " + t.getMessage());
            return;
        }
        synchronized (this.lock) {
            if (this.process != null && this.process.isAlive()
                    && this.backendPort == localPort
                    && this.onlineMode == online) {
                return;
            }
            this.stopLocked();
            final long gen = this.generation.incrementAndGet();
            this.backendPort = localPort;
            this.onlineMode = online;
            this.proxyPort = 0;
            this.lastError = null;
            this.status = "Preparing ViaProxy (ViaVersion + ViaBackwards)...";
            final Thread thread = new Thread(
                    () -> this.startBlocking(gen, localPort, online, autoDownload, memoryMb),
                    "e4all-viaproxy-start"
            );
            thread.setDaemon(true);
            this.starter = thread;
            thread.start();
        }
    }

    /**
     * Restarts the proxy after the Online Mode setting changed while hosting.
     */
    public void restartIfRunning() {
        final int port;
        synchronized (this.lock) {
            if (this.process == null && this.starter == null) {
                return;
            }
            port = this.backendPort;
        }
        if (port > 0) {
            this.start(port);
        }
    }

    public void stop() {
        synchronized (this.lock) {
            this.generation.incrementAndGet();
            this.stopLocked();
            this.status = "stopped";
        }
    }

    public int awaitProxyPort(final long timeoutMs) throws IOException {
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(1L, timeoutMs));
        while (true) {
            final int port = this.proxyPort;
            if (port > 0) {
                return port;
            }
            final String error = this.lastError;
            if (error != null) {
                throw new IOException(error);
            }
            if (System.nanoTime() >= deadline) {
                throw new IOException("Timed out waiting for the ViaProxy translation server to start.");
            }
            try {
                Thread.sleep(100L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for the ViaProxy translation server.", exception);
            }
        }
    }

    private void startBlocking(
            final long gen,
            final int localPort,
            final boolean online,
            final boolean autoDownload,
            final int memoryMb
    ) {
        Process started = null;
        try {
            final int chosenPort = findFreePort();
            final List<String> command = buildCommand(localPort, online, memoryMb, chosenPort);
            synchronized (this.provisionLock) {
                this.provisioner.prepare(autoDownload, message -> this.setStatus(gen, message));
            }

            final ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory(this.provisioner.dir().toFile());
            builder.redirectErrorStream(true);
            started = builder.start();

            synchronized (this.lock) {
                if (this.generation.get() != gen) {
                    destroy(started);
                    return;
                }
                this.process = started;
            }

            this.startLogPump(started);
            this.waitUntilReady(gen, started, chosenPort);

            synchronized (this.lock) {
                if (this.generation.get() != gen) {
                    destroy(started);
                    return;
                }
                this.proxyPort = chosenPort;
                this.status = "ViaProxy ready on 127.0.0.1:" + chosenPort;
            }
            E4allClient.LOGGER.info(
                    "e4all cross-version: ViaProxy {} ready on 127.0.0.1:{} -> 127.0.0.1:{} (online-mode frontend: {})",
                    ViaProxyProvisioner.VIA_PROXY_VERSION, chosenPort, localPort, online
            );
        } catch (Throwable t) {
            if (started != null) {
                destroy(started);
            }
            synchronized (this.lock) {
                if (this.generation.get() != gen) {
                    return;
                }
                this.proxyPort = 0;
                this.lastError = "Cross-version translation is unavailable: " + describeError(t);
                this.status = this.lastError;
            }
            E4allClient.LOGGER.error("e4all cross-version: {}", this.lastError, t);
        }
    }

    private void setStatus(final long gen, final String message) {
        synchronized (this.lock) {
            if (this.generation.get() == gen) {
                this.status = message;
            }
        }
        E4allClient.LOGGER.debug("e4all cross-version: {}", message);
    }

    private void fail(final String message) {
        synchronized (this.lock) {
            this.proxyPort = 0;
            this.lastError = message;
            this.status = message;
        }
        E4allClient.LOGGER.error("e4all cross-version: {}", message);
    }

    private List<String> buildCommand(
            final int localPort,
            final boolean online,
            final int memoryMb,
            final int chosenPort
    ) throws IOException {
        final List<String> command = new ArrayList<>();
        command.add(javaExecutable());
        command.add("-Xmx" + memoryMb + "m");
        command.add("-DskipUpdateCheck=true");
        command.add("-jar");
        command.add(this.provisioner.jarFile().toAbsolutePath().toString());
        command.add("cli");
        command.add("--bind-address");
        command.add("127.0.0.1:" + chosenPort);
        command.add("--backend-address");
        command.add("127.0.0.1:" + localPort);
        command.add("--frontend-online-mode=" + online);
        // Unmodified e4all guests skip Minecraft compression over the tunnel.
        command.add("--compression-threshold=-1");
        command.add("--log-ips=false");
        // Some newer server command trees contain argument types that old ViaBackwards
        // releases cannot remap. Keep the connection alive and drop only that packet.
        command.add("--ignore-protocol-translation-errors");
        return command;
    }

    private void waitUntilReady(final long gen, final Process started, final int chosenPort) throws IOException {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(STARTUP_TIMEOUT_SECONDS);
        while (System.nanoTime() < deadline) {
            if (this.generation.get() != gen) {
                throw new IOException("Cross-version startup was cancelled.");
            }
            if (!started.isAlive()) {
                final String detail = this.logTailSummary();
                throw new IOException(
                        "ViaProxy exited with code " + safeExitValue(started) + " before the translation server was ready."
                                + (detail.isEmpty() ? "" : " Last output: " + detail)
                );
            }
            if (canConnect(chosenPort)) {
                return;
            }
            try {
                Thread.sleep(150L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for the ViaProxy translation server.", exception);
            }
        }
        final String detail = this.logTailSummary();
        throw new IOException(
                "ViaProxy did not open its local port within " + STARTUP_TIMEOUT_SECONDS + " seconds."
                        + (detail.isEmpty() ? "" : " Last output: " + detail)
        );
    }

    private void startLogPump(final Process started) {
        synchronized (this.logTail) {
            this.logTail.clear();
        }
        boolean printToLog = false;
        try {
            printToLog = Config.INSTANCE.debugLogging.value();
        } catch (Throwable ignored) {}
        final boolean print = printToLog;
        final Path logFile = this.provisioner.logFile();

        final Thread pump = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(started.getInputStream(), StandardCharsets.UTF_8)
            );
                 BufferedWriter writer = Files.newBufferedWriter(
                         logFile,
                         StandardCharsets.UTF_8,
                         StandardOpenOption.CREATE,
                         StandardOpenOption.APPEND
                 )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    writer.write(line);
                    writer.newLine();
                    writer.flush();
                    synchronized (this.logTail) {
                        this.logTail.addLast(line);
                        while (this.logTail.size() > LOG_TAIL_LIMIT) {
                            this.logTail.removeFirst();
                        }
                    }
                    if (print) {
                        E4allClient.LOGGER.info("[ViaProxy] {}", line);
                    }
                }
            } catch (IOException ignored) {
                // The process ended; the readiness check reports any real failure.
            }
        }, "e4all-viaproxy-log");
        pump.setDaemon(true);
        pump.start();
    }

    private String logTailSummary() {
        synchronized (this.logTail) {
            if (this.logTail.isEmpty()) {
                return "";
            }
            final StringBuilder builder = new StringBuilder();
            int count = 0;
            for (final String line : this.logTail) {
                if (count++ > 0) {
                    builder.append(" | ");
                }
                builder.append(line);
            }
            final String result = builder.toString();
            return result.length() > 600 ? result.substring(result.length() - 600) : result;
        }
    }

    private static int safeExitValue(final Process process) {
        try {
            return process.exitValue();
        } catch (IllegalThreadStateException exception) {
            return -1;
        }
    }

    private static boolean canConnect(final int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 250);
            return true;
        } catch (IOException exception) {
            return false;
        }
    }

    private static int findFreePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        }
    }

    private static String javaExecutable() throws IOException {
        final String javaHome = System.getProperty("java.home");
        if (javaHome != null && !javaHome.isEmpty()) {
            final boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            final Path executable = Paths.get(javaHome, "bin", windows ? "java.exe" : "java");
            if (Files.isRegularFile(executable)) {
                return executable.toAbsolutePath().toString();
            }
        }
        throw new IOException("Could not find a Java executable to start ViaProxy.");
    }

    private void stopLocked() {
        final Process current = this.process;
        final Thread thread = this.starter;
        this.process = null;
        this.starter = null;
        if (thread != null) {
            thread.interrupt();
        }
        if (current != null) {
            destroy(current);
        }
        this.proxyPort = 0;
        this.backendPort = -1;
    }

    private static void destroy(final Process process) {
        if (process == null) {
            return;
        }
        process.destroy();
        try {
            if (!process.waitFor(1500L, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                process.waitFor(1500L, TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
    }

    private void destroyQuietly() {
        final Process current;
        synchronized (this.lock) {
            current = this.process;
            this.process = null;
        }
        destroy(current);
    }

    private static String describeError(final Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        return t.getMessage() == null || t.getMessage().isBlank() ? t.getClass().getSimpleName() : t.getMessage();
    }
}
