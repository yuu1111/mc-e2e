package dev.mce2e.v1_19_2.game.client;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

class ClientBridgeMethods {
    private static void connect(TitleScreen title, Minecraft minecraft, String address) {
        ConnectScreen.startConnecting(title, minecraft, ServerAddress.parseString(address),
                new ServerData(address, address, false));
    }

    static Path savesDirectory(Minecraft minecraft) {
        return minecraft.getLevelSource().getBaseDir();
    }

    private static void registerWorldRoutes(BridgeHttpServer server, Minecraft minecraft) {
        server.register("POST", "/world/create", new IntegratedWorldCreator(minecraft)::create);
        MainThreadExecutor mainThread = new MainThreadExecutor(minecraft::execute, 120_000L);
        server.register("POST", "/world/join", request -> {
            int port = optionalInt(request, "port", 0, 1, 65535);
            if (port == 0) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Missing port");
            }
            return mainThread.call(() -> {
                TitleScreen title = idleTitle(minecraft);
                String address = Protocol.HOST + ":" + port;
                connect(title, minecraft, address);
                return Map.of("connecting", true);
            });
        });
        server.register("POST", "/world/open", request -> {
            String name = requiredString(request, "worldName");
            if (!name.matches("[A-Za-z0-9._-]+") || name.endsWith(".")) {
                throw BridgeException.badRequest(Protocol.INVALID_REQUEST, "Invalid worldName");
            }
            return mainThread.call(() -> {
                TitleScreen title = idleTitle(minecraft);
                Path saves = savesDirectory(minecraft);
                Path world = saves.resolve(name);
                if (Files.isSymbolicLink(saves) || Files.isSymbolicLink(world)) {
                    throw BridgeException.conflict("UNSAFE_SAVE_DIRECTORY", "Refusing a linked save directory");
                }
                if (!Files.isRegularFile(world.resolve("level.dat"), LinkOption.NOFOLLOW_LINKS)) {
                    throw BridgeException.notFound("WORLD_NOT_FOUND", "Missing saved world");
                }
                openWorld(minecraft, title, name);
                return Map.of("opened", true);
            });
        });
    }

    private static TitleScreen idleTitle(Minecraft minecraft) {
        if (!(minecraft.screen instanceof TitleScreen title) || minecraft.getOverlay() != null
                || minecraft.level != null || minecraft.getSingleplayerServer() != null) {
            throw BridgeException.conflict("WORLD_NOT_IDLE", "World loading requires an idle title screen");
        }
        return title;
    }

    private static void openWorld(Minecraft minecraft, TitleScreen title, String name) {
        minecraft.createWorldOpenFlows().loadLevel(title, name);
    }

    private static boolean press(Minecraft minecraft, GuiEventListener element, double x, double y) {
        return element.mouseClicked(x, y, 0);
    }

    private static void focus(Screen screen, EditBox editBox) {
        if (screen.getFocused() instanceof EditBox previous && previous != editBox) {
            previous.setFocus(false);
        }
        screen.setFocused(editBox);
        editBox.setFocus(true);
    }
}
