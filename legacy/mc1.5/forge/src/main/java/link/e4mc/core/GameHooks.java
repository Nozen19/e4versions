package link.e4mc.core;

import link.e4mc.E4mcClient;

import java.net.URL;

@SuppressWarnings("unused")
public class GameHooks {
    public static void onShareToLAN(String address) {
        E4mcClient.onLanOpened(address);
    }

    public static void onIntegratedServerStop() {
        E4mcClient.stopHostSession();
    }

    public static URL fixNativeLibraryResource(URL current, String path, ClassLoader loader) {
        if (current == null && loader != null) {
            return loader.getResource(path);
        }

        return current;
    }
}
