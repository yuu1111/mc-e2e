package dev.mce2e.game.server.v1_12_2;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.CommandHandler;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;

class TickFreezeMethods {
    private static ClientboundCustomPayloadPacket packet(FriendlyByteBuf data) {
        return new ClientboundCustomPayloadPacket(CHANNEL.toString(), data);
    }

    static void register(CommandHandler dispatcher) {
        if (dispatcher.getCommands().containsKey("tick")) {
            return;
        }
        dispatcher.registerCommand(new CommandBase() {
            @Override
            public String getName() {
                return "tick";
            }

            @Override
            public String getUsage(ICommandSender sender) {
                return "tick freeze|unfreeze|step <ticks>";
            }

            @Override
            public int getRequiredPermissionLevel() {
                return 3;
            }

            @Override
            public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
                TickFreeze freeze = TickFreeze.of(server);
                if (args.length == 1 && ("freeze".equals(args[0]) || "unfreeze".equals(args[0]))) {
                    freeze.setFrozen("freeze".equals(args[0]));
                } else if (args.length == 2 && "step".equals(args[0])) {
                    if (!freeze.frozen) {
                        throw new CommandException("Server is not frozen");
                    }
                    freeze.steps = parseInt(args[1], 1, MAX_STEPS);
                } else {
                    throw new WrongUsageException(getUsage(sender));
                }
            }
        });
    }
}
