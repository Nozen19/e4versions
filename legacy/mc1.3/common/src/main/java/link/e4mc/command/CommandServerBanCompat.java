package link.e4mc.command;

import net.minecraft.src.CommandServerBan;
import net.minecraft.src.ICommandSender;

public class CommandServerBanCompat extends CommandServerBan {
    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        if (CommandPermissions.isServerOwner(sender)) {
            return true;
        }

        return super.canCommandSenderUseCommand(sender);
    }
}
