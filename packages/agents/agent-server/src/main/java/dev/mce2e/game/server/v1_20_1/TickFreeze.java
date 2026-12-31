package dev.mce2e.game.server.v1_20_1;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.netty.buffer.Unpooled;
import io.netty.util.NetUtil;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class TickFreeze {
    public static final ResourceLocation CHANNEL = new ResourceLocation("mce2e120", "tick_freeze");
    public static final int RESUME = 0, FREEZE = 1, STEP = 2, SUBSCRIBE_V1 = 3;
    public static final int MAX_STEPS = 1200;
    private static final String TRUSTED_SERVER = System.getenv("MCE2E_TICK_FREEZE_SERVER");
    private static final String ALLOW_REMOTE = System.getenv("MCE2E_TICK_FREEZE_REMOTE");

    public interface Subscriber {
        boolean mce2e$subscribed();
    }

    public interface Remote {
        boolean mce2e$pauseClientTick();
    }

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

    public static boolean trustsServer(SocketAddress address) {
        return address instanceof InetSocketAddress socket && !socket.isUnresolved()
                && (TRUSTED_SERVER == null ? socket.getAddress().isLoopbackAddress()
                        : TRUSTED_SERVER.equals(NetUtil.toSocketAddressString(socket)));
    }

    public static boolean allowsClient(SocketAddress address) {
        return address instanceof InetSocketAddress socket && !socket.isUnresolved()
                && (ALLOW_REMOTE == null ? socket.getAddress().isLoopbackAddress()
                        : "true".equals(ALLOW_REMOTE));
    }

    private static boolean connected(ServerPlayer player) {
        return player.connection.isAcceptingMessages();
    }

    public void sync(ServerPlayer player, boolean step) {
        if (!((Subscriber) player.connection).mce2e$subscribed() || !connected(player)) {
            return;
        }
        int state = !clientTick.frozen() ? RESUME : step ? STEP : FREEZE;
        FriendlyByteBuf data = new FriendlyByteBuf(Unpooled.buffer(1));
        data.writeByte(state);
        player.connection.send(packet(data));
    }

    public void beginTick(MinecraftServer server) {
        paused = frozen && steps == 0;
        if (clientTick.frozen() != frozen || steps > 0) {
            clientTick = new ClientTick(frozen, clientTick.steps() + (steps > 0 ? 1 : 0));
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                sync(player, steps > 0);
            }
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
                .then(Commands.literal("step").then(Commands.argument("ticks", IntegerArgumentType.integer(1, MAX_STEPS))
                        .executes(ctx -> {
                            TickFreeze freeze = of(ctx.getSource().getServer());
                            if (!freeze.frozen) {
                                throw new SimpleCommandExceptionType(new LiteralMessage("Server is not frozen")).create();
                            }
                            freeze.steps = IntegerArgumentType.getInteger(ctx, "ticks");
                            return freeze.steps;
                        }))));
    }

    private static ClientboundCustomPayloadPacket packet(FriendlyByteBuf data) {
        return new ClientboundCustomPayloadPacket(CHANNEL, data);
    }
}
