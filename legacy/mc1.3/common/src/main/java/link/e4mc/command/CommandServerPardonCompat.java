package link.e4mc.command;

import net.minecraft.src.CommandServerPardon;
import net.minecraft.src.ICommandSender;

public class CommandServerPardonCompat extends CommandServerPardon {
    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        if (CommandPermissions.isServerOwner(sender)) {
            return true;
        }

        return super.canCommandSenderUseCommand(sender);
    }
}
