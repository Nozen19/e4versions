package link.e4all.translate;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds a Java 17+ executable for ViaProxy on legacy (Java 8) hosts. The
 * current JVM is used when it is already 17+, otherwise the launcher runtimes
 * and common JDK install folders are checked.
 */
public final class JavaRuntimeLocator {
    private static final Pattern VERSION_PATTERN = Pattern.compile("\"(\\d+)(?:\\.(\\d+))?");

    private JavaRuntimeLocator() {
    }

    public static String find(String configuredPath) {
        if (configuredPath != null && !configuredPath.trim().isEmpty()) {
            Path explicit = toExecutable(Paths.get(configuredPath.trim()));
            if (explicit != null && isJava17Plus(explicit)) {
                return explicit.toAbsolutePath().toString();
            }
        }

        Set<Path> candidates = new LinkedHashSet<Path>();
        Path currentHome = javaHome();
        if (currentHome != null) {
            Path current = executableInHome(currentHome);
            if (current != null && isJava17Plus(current)) {
                return current.toAbsolutePath().toString();
            }
        }

        addHome(candidates, System.getenv("E4ALL_JAVA_HOME"));
        addHome(candidates, System.getenv("JAVA_HOME"));
        addPrismRuntimes(candidates);
        addCommonInstallDirs(candidates);

        for (Path candidate : candidates) {
            if (candidate != null && Files.isRegularFile(candidate) && isJava17Plus(candidate)) {
                return candidate.toAbsolutePath().toString();
            }
        }
        if (isJava17Plus(Paths.get("java"))) {
            return "java";
        }
        return null;
    }

    private static Path javaHome() {
        String home = System.getProperty("java.home");
        return home == null || home.isEmpty() ? null : Paths.get(home);
    }

    private static void addHome(Set<Path> candidates, String home) {
        if (home == null || home.trim().isEmpty()) {
            return;
        }
        Path executable = executableInHome(Paths.get(home.trim()));
        if (executable != null) {
            candidates.add(executable);
        }
    }

    private static Path toExecutable(Path path) {
        if (path == null) {
            return null;
        }
        if (Files.isDirectory(path)) {
            return executableInHome(path);
        }
        return path;
    }

    private static Path executableInHome(Path home) {
        if (home == null) {
            return null;
        }
        Path direct = home.resolve("bin").resolve(javaName());
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path mac = home.resolve("Contents").resolve("Home").resolve("bin").resolve(javaName());
        if (Files.isRegularFile(mac)) {
            return mac;
        }
        return null;
    }

    private static String javaName() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java";
    }

    private static void addPrismRuntimes(Set<Path> candidates) {
        Path userHome = userHome();
        if (userHome == null) {
            return;
        }
        addRuntimesUnder(candidates, userHome.resolve("AppData").resolve("Roaming").resolve("PrismLauncher").resolve("java"));
        addRuntimesUnder(candidates, userHome.resolve(".local").resolve("share").resolve("PrismLauncher").resolve("java"));
        addRuntimesUnder(candidates, userHome.resolve("Library").resolve("Application Support").resolve("PrismLauncher").resolve("java"));
        addRuntimesUnder(candidates, userHome.resolve(".local").resolve("share").resolve("MultiMC").resolve("java"));
        addRuntimesUnder(candidates, userHome.resolve("Library").resolve("Application Support").resolve("MultiMC").resolve("java"));
    }

    private static void addRuntimesUnder(Set<Path> candidates, Path root) {
        if (root == null || !Files.isDirectory(root)) {
            return;
        }
        File[] children = root.toFile().listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child != null && child.isDirectory()) {
                Path executable = executableInHome(child.toPath());
                if (executable != null) {
                    candidates.add(executable);
                }
            }
        }
    }

    private static void addCommonInstallDirs(Set<Path> candidates) {
        Path userHome = userHome();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            addRuntimesUnder(candidates, Paths.get("C:\\Program Files\\Java"));
            addRuntimesUnder(candidates, Paths.get("C:\\Program Files\\Eclipse Adoptium"));
            addRuntimesUnder(candidates, Paths.get("C:\\Program Files\\Microsoft"));
            addRuntimesUnder(candidates, Paths.get("C:\\Program Files\\BellSoft"));
            addRuntimesUnder(candidates, Paths.get("C:\\Program Files\\Zulu"));
            if (userHome != null) {
                addRuntimesUnder(candidates, userHome.resolve(".jdks"));
                addRuntimesUnder(candidates, userHome.resolve("AppData").resolve("Local").resolve("Programs").resolve("Eclipse Adoptium"));
            }
        } else if (os.contains("mac")) {
            addRuntimesUnder(candidates, Paths.get("/Library/Java/JavaVirtualMachines"));
            if (userHome != null) {
                addRuntimesUnder(candidates, userHome.resolve("Library").resolve("Java").resolve("JavaVirtualMachines"));
            }
        } else {
            addRuntimesUnder(candidates, Paths.get("/usr/lib/jvm"));
            addRuntimesUnder(candidates, Paths.get("/usr/java"));
            if (userHome != null) {
                addRuntimesUnder(candidates, userHome.resolve(".jdks"));
                addRuntimesUnder(candidates, userHome.resolve(".sdkman").resolve("candidates").resolve("java"));
            }
        }
    }

    private static Path userHome() {
        String home = System.getProperty("user.home");
        return home == null || home.isEmpty() ? null : Paths.get(home);
    }

    public static boolean isJava17Plus(Path executable) {
        int major = detectMajor(executable);
        return major >= 17;
    }

    public static int detectMajor(Path executable) {
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(executable.toString(), "-version");
            builder.redirectErrorStream(true);
            process = builder.start();
            StringBuilder output = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            try {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                    if (output.length() > 4096) {
                        break;
                    }
                }
            } finally {
                try {
                    reader.close();
                } catch (Throwable ignored) {
                }
            }
            if (!process.waitFor(8, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return -1;
            }
            Matcher matcher = VERSION_PATTERN.matcher(output.toString());
            if (!matcher.find()) {
                return -1;
            }
            int first = Integer.parseInt(matcher.group(1));
            if (first == 1 && matcher.group(2) != null) {
                return Integer.parseInt(matcher.group(2));
            }
            return first;
        } catch (Throwable ignored) {
            return -1;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
