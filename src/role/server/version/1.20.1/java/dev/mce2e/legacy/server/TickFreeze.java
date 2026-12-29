package dev.mce2e.legacy.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

public final class TickFreeze {
    public interface Access {
        TickFreeze mce2e$freeze();
    }

    private boolean frozen;
    private boolean paused;
    private int steps;
    private volatile ClientTick clientTick = new ClientTick(false, 0);

    public record ClientTick(boolean frozen, long steps) {}

    public static TickFreeze of(MinecraftServer server) {
        return ((Access) server).mce2e$freeze();
    }

    static boolean isFrozen(MinecraftServer server) {
        return of(server).frozen;
    }

    public boolean paused() {
        return paused;
    }

    public ClientTick clientTick() {
        return clientTick;
    }

    // Applying changes mid-tick would let dimensions advance by different amounts.
    public void beginTick() {
        paused = frozen && steps == 0;
        if (clientTick.frozen() != frozen || steps > 0) {
            clientTick = new ClientTick(frozen, clientTick.steps() + (steps > 0 ? 1 : 0));
        }
        if (steps > 0) {
            steps--;
        }
    }

    int setFrozen(boolean value) {
        frozen = value;
        steps = 0;
        return 1;
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        if (dispatcher.getRoot().getChild("tick") != null) {
            return;
        }
        dispatcher.register(Commands.literal("tick").requires(source -> source.hasPermission(3))
                .then(Commands.literal("freeze").executes(ctx -> of(ctx.getSource().getServer()).setFrozen(true)))
                .then(Commands.literal("unfreeze").executes(ctx -> of(ctx.getSource().getServer()).setFrozen(false)))
                .then(Commands.literal("step").then(Commands.argument("ticks", IntegerArgumentType.integer(1))
                        .executes(ctx -> {
                            TickFreeze freeze = of(ctx.getSource().getServer());
                            if (!freeze.frozen) {
                                throw new SimpleCommandExceptionType(Component.literal("Server is not frozen")).create();
                            }
                            freeze.steps = IntegerArgumentType.getInteger(ctx, "ticks");
                            return freeze.steps;
                        }))));
    }
}
