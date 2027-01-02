package com.mumfrey.liteloader;

import com.mumfrey.liteloader.api.Listener;
import com.mumfrey.liteloader.modconfig.Exposable;

import java.io.File;

public interface LiteMod extends Exposable, Listener {
    String getVersion();
    void init(File configPath);
    void upgradeSettings(String oldVersion, File oldConfig, File newConfig);
}
