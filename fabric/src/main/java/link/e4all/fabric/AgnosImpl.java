package link.e4all.fabric;

import link.e4all.E4allClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

public class AgnosImpl {
    public static boolean isClient() {
        return FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT);
    }

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static Path jarPath() {
        return FabricLoader.getInstance().getModContainer(E4allClient.MOD_ID).get().getOrigin().getPaths().get(0);
    }

    public static boolean supportsGeyser() {
        try {
            String version = FabricLoader.getInstance().getModContainer("minecraft")
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("");
            if (version.isEmpty()) {
                return false;
            }
            String[] parts = version.split("[.\\-+]");
            int major = Integer.parseInt(parts[0]);
            if (major != 1) {
                return major > 1;
            }
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
            if (minor != 20) {
                return minor > 20;
            }
            return patch >= 5;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
