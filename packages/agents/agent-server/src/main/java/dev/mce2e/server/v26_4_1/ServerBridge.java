package dev.mce2e.server.v26_4_1;

import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.execution.MainThreadExecutor;
import dev.mce2e.protocol.http.BridgeHttpServer;
import dev.mce2e.server.action.Gameplay;
import dev.mce2e.server.action.ServerCommands;
import dev.mce2e.server.fixture.ServerFixture;
import dev.mce2e.server.read.ServerPacks;
import dev.mce2e.server.read.ServerRead;
import dev.mce2e.server.read.ServerState;
import java.util.Map;
import net.minecraft.server.MinecraftServer;

final class ServerBridge {
    private ServerBridge() {}

    static void registerRoutes(BridgeHttpServer bridge, MinecraftServer server) {
        MainThreadExecutor mainThread = new MainThreadExecutor(server::execute, Protocol.SERVER_TIMEOUT_MS);
        bridge.register("GET", "/state", request -> mainThread.call(() -> ServerState.snapshot(server)));
        dev.mce2e.protocol.GameEvents.register(bridge, false);
        bridge.register("GET", "/packs", request -> mainThread.call(() -> ServerPacks.loaded(server)));
        bridge.register("POST", "/gameplay", request -> mainThread.call(() -> Gameplay.execute(server, request)));
        bridge.register("POST", "/inspect", request -> mainThread.call(() -> ServerRead.inspect(server, request)));
        bridge.register("POST", "/read", request -> mainThread.call(() -> ServerRead.read(server, request)));
        bridge.register("POST", "/command", request -> ServerCommands.handle(mainThread, server, request));
        bridge.register("POST", "/fixture/apply", request -> mainThread.call(() -> ServerFixture.apply(server, request)));
        bridge.register("POST", "/save", request -> mainThread.call(() -> Map.of("saved", server.saveEverything(false, true, true))));
    }
}
