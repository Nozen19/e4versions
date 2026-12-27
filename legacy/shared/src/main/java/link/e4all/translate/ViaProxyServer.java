package link.e4all.translate;

import org.tinylog.Logger;
import org.tinylog.TaggedLogger;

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
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Host-side ViaProxy process shared by all legacy tunnel connections. It
 * translates older/newer guests to the host's LAN port through ViaVersion and
 * ViaBackwards. ViaProxy 3.5.1 needs Java 17+, so on a Java 8 host a separate
 * Java 17 runtime is located (see {@link JavaRuntimeLocator}).
 */
public final class ViaProxyServer {
    private static final TaggedLogger LOGGER = Logger.tag("e4all_legacy");
    private static final int STARTUP_TIMEOUT_SECONDS = 90;
    private static final int LOG_TAIL_LIMIT = 60;

    private static final ViaProxyServer INSTANCE = new ViaProxyServer();

    private final ViaProxyProvisioner provisioner = new ViaProxyProvisioner(LegacyTranslate.viaProxyDir());
    private final Object lock = new Object();
    private final Object provisionLock = new Object();
    private volatile Thread prefetchThread;
    private final AtomicLong generation = new AtomicLong();
    private final Deque<String> logTail = new ArrayDeque<String>();

    private Process process;
    private Thread starter;
    private volatile int proxyPort;
    private volatile String lastError;
    private volatile String status = "idle";
    private volatile int backendPort = -1;
    private volatile boolean onlineMode;
    private volatile String backendVersion;

    private ViaProxyServer() {
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                @Override
                public void run() {
                    destroyQuietly();
                }
            }, "e4all-viaproxy-shutdown"));
        } catch (IllegalStateException ignored) {
            // Already shutting down.
        }
    }

    public static ViaProxyServer get() {
        return INSTANCE;
    }

    public static boolean isEnabled() {
        try {
            return LegacyTranslate.options().crossVersionTranslation;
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

    public void prefetchAsync() {
        final LegacyTranslate.Options options;
        try {
            options = LegacyTranslate.options();
            if (!options.crossVersionTranslation || !options.autoDownloadViaProxy) {
                return;
            }
        } catch (Throwable ignored) {
            return;
        }
        final Thread existing = this.prefetchThread;
        if (existing != null && existing.isAlive()) {
            return;
        }
        final Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    synchronized (ViaProxyServer.this.provisionLock) {
                        ViaProxyServer.this.provisioner.prepare(true, new java.util.function.Consumer<String>() {
                            @Override
                            public void accept(String message) {
                            }
                        });
                    }
                } catch (Throwable t) {
                    LOGGER.debug("e4all cross-version: prefetch of ViaProxy failed: {}", describeError(t));
                }
            }
        }, "e4all-viaproxy-prefetch");
        thread.setDaemon(true);
        this.prefetchThread = thread;
        thread.start();
    }

    public void start(final int localPort) {
        start(localPort, null);
    }

    public void start(final int localPort, final String backendVersion) {
        if (!isEnabled()) {
            this.stop();
            return;
        }
        if (localPort <= 0) {
            this.fail("The LAN world has no TCP port to translate to yet.");
            return;
        }

        final LegacyTranslate.Options options;
        try {
            options = LegacyTranslate.options();
        } catch (Throwable t) {
            this.fail("Could not read the cross-version config: " + t.getMessage());
            return;
        }
        final boolean online = !options.offlineMode;
        final boolean autoDownload = options.autoDownloadViaProxy;
        final int memoryMb = Math.max(128, Math.min(4096, options.viaProxyMemoryMb));
        final String javaPath = options.viaProxyJavaPath == null ? "" : options.viaProxyJavaPath;
        synchronized (this.lock) {
            final boolean sameVersion = this.backendVersion == null
                    ? backendVersion == null
                    : this.backendVersion.equals(backendVersion);
            if (this.process != null && this.process.isAlive()
                    && this.backendPort == localPort
                    && this.onlineMode == online
                    && sameVersion) {
                return;
            }
            this.stopLocked();
            final long gen = this.generation.incrementAndGet();
            this.backendPort = localPort;
            this.onlineMode = online;
            this.backendVersion = backendVersion;
            this.proxyPort = 0;
            this.lastError = null;
            this.status = "Preparing ViaProxy (ViaVersion + ViaBackwards)...";
            final Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    ViaProxyServer.this.startBlocking(gen, localPort, online, autoDownload, memoryMb, javaPath, backendVersion);
                }
            }, "e4all-viaproxy-start");
            thread.setDaemon(true);
            this.starter = thread;
            thread.start();
        }
    }

    public void restartIfRunning() {
        final int port;
        final String version;
        synchronized (this.lock) {
            if (this.process == null && this.starter == null) {
                return;
            }
            port = this.backendPort;
            version = this.backendVersion;
        }
        if (port > 0) {
            this.start(port, version);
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
            final int memoryMb,
            final String javaPath,
            final String backendVersion
    ) {
        Process started = null;
        try {
            final String javaExecutable = JavaRuntimeLocator.find(javaPath);
            if (javaExecutable == null) {
                throw new IOException(
                        "ViaProxy needs Java 17 or newer. Install Java 17+, or set viaProxyJavaPath in "
                                + "the e4all-legacy config to a Java 17+ executable."
                );
            }
            final int chosenPort = findFreePort();
            final List<String> command = buildCommand(javaExecutable, localPort, online, memoryMb, chosenPort, backendVersion);
            synchronized (this.provisionLock) {
                this.provisioner.prepare(autoDownload, new java.util.function.Consumer<String>() {
                    @Override
                    public void accept(String message) {
                        ViaProxyServer.this.setStatus(gen, message);
                    }
                });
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
            LOGGER.info(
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
            LOGGER.error("e4all cross-version: {}", this.lastError, t);
        }
    }

    private void setStatus(final long gen, final String message) {
        synchronized (this.lock) {
            if (this.generation.get() == gen) {
                this.status = message;
            }
        }
        LOGGER.debug("e4all cross-version: {}", message);
    }

    private void fail(final String message) {
        synchronized (this.lock) {
            this.proxyPort = 0;
            this.lastError = message;
            this.status = message;
        }
        LOGGER.error("e4all cross-version: {}", message);
    }

    private List<String> buildCommand(
            final String javaExecutable,
            final int localPort,
            final boolean online,
            final int memoryMb,
            final int chosenPort,
            final String backendVersion
    ) throws IOException {
        final List<String> command = new ArrayList<String>();
        command.add(javaExecutable);
        command.add("-Xmx" + memoryMb + "m");
        command.add("-DskipUpdateCheck=true");
        command.add("-jar");
        command.add(this.provisioner.jarFile().toAbsolutePath().toString());
        command.add("cli");
        command.add("--bind-address");
        command.add("127.0.0.1:" + chosenPort);
        command.add("--backend-address");
        command.add("127.0.0.1:" + localPort);
        if (backendVersion != null && !backendVersion.isEmpty()) {
            // ViaProxy can only auto-detect 1.7+ servers; older hosts need an explicit version.
            command.add("--backend-version");
            command.add(backendVersion);
        }
        command.add("--frontend-online-mode=" + online);
        command.add("--compression-threshold=-1");
        command.add("--log-ips=false");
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
            printToLog = LegacyTranslate.options().debugLogging;
        } catch (Throwable ignored) {
        }
        final boolean print = printToLog;
        final Path logFile = this.provisioner.logFile();

        final Thread pump = new Thread(new Runnable() {
            @Override
            public void run() {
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
                        synchronized (ViaProxyServer.this.logTail) {
                            ViaProxyServer.this.logTail.addLast(line);
                            while (ViaProxyServer.this.logTail.size() > LOG_TAIL_LIMIT) {
                                ViaProxyServer.this.logTail.removeFirst();
                            }
                        }
                        if (print) {
                            LOGGER.info("[ViaProxy] {}", line);
                        }
                    }
                } catch (IOException ignored) {
                }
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
        Socket socket = null;
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 250);
            return true;
        } catch (IOException exception) {
            return false;
        } finally {
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static int findFreePort() throws IOException {
        ServerSocket socket = null;
        try {
            socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        } finally {
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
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
        String message = t.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return t.getClass().getSimpleName();
        }
        return message;
    }
}
