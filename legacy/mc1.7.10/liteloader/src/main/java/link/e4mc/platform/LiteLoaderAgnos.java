package link.e4mc.platform;

import com.mumfrey.liteloader.core.LiteLoader;
import link.e4mc.platform.services.Agnos;

import java.io.File;
import java.nio.file.Path;

public class LiteLoaderAgnos implements Agnos {
    @Override
    public boolean isClient() {
        return true;
    }

    @Override
    public Path configDir() {
        return new File(LiteLoader.getGameDirectory(), "config").toPath();
    }
}
