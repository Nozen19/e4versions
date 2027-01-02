package link.e4mc;

import com.mumfrey.liteloader.LiteMod;
import com.mumfrey.liteloader.ServerCommandProvider;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ServerCommandManager;

import java.io.File;

public class LiteModE4mc implements LiteMod, ServerCommandProvider {
    @Override
    public String getName() {
        return "e4all Legacy";
    }

    @Override
    public String getVersion() {
        String version = LiteModE4mc.class.getPackage().getImplementationVersion();
        return version != null ? version : "3.2.2-beta";
    }

    @Override
    public void init(File configPath) {
        E4mcClient.init();
    }

    @Override
    public void upgradeSettings(String oldVersion, File oldConfig, File newConfig) {
    }

    @Override
    public void provideCommands(ServerCommandManager manager) {
        for (CommandBase command : E4mcClient.commands()) {
            manager.registerCommand(command);
        }
    }
}
