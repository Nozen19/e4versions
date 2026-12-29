package link.e4mc.command;

import net.minecraft.src.CommandServerWhitelist;
import net.minecraft.src.ICommandSender;

public class CommandServerWhitelistCompat extends CommandServerWhitelist {
    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        if (CommandPermissions.isServerOwner(sender)) {
            return true;
        }

        return super.canCommandSenderUseCommand(sender);
    }
}
