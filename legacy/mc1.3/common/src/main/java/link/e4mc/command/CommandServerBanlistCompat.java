package link.e4mc.command;

import net.minecraft.src.CommandServerBanlist;
import net.minecraft.src.ICommandSender;

public class CommandServerBanlistCompat extends CommandServerBanlist {
    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        if (CommandPermissions.isServerOwner(sender)) {
            return true;
        }

        return super.canCommandSenderUseCommand(sender);
    }
}
