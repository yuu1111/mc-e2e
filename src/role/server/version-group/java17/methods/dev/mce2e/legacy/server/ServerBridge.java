package dev.mce2e.legacy.server;

import net.minecraft.network.chat.HoverEvent;

class ServerBridge {
    public static synchronized void start(MinecraftServer server) {
        if (active != null) {
            return;
        }
        Path file = server.getServerDirectory().toPath().resolve(Protocol.SERVER_DISCOVERY_FILE);
        BridgeSettings settings = BridgeSettings.fromEnvironment("server", Protocol.ENV_SERVER_PREFIX, file);
        BridgeHttpServer bridge = new BridgeHttpServer(settings, "mce2e120", "0.2.0");
        try {
            CommandDispatcher<CommandSourceStack> dispatcher = server.getCommands().getDispatcher();
            if (dispatcher.getRoot().getChild("test") == null) {
                TestCommand.register(dispatcher);
            }
            TickFreeze.register(dispatcher);
            registerRoutes(bridge, server);
            int port = bridge.start();
            active = bridge;
            LogUtils.getLogger().info("mc-e2e server bridge listening on {}:{} (discovery file: {})", Protocol.HOST, port, file);
        } catch (Exception e) {
            bridge.stop();
            throw new IllegalStateException("Failed to start mc-e2e server bridge", e);
        }
    }

    private static Api.CommandResult executeCommand(MinecraftServer server, String command) {
        List<String> output = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean success = new AtomicBoolean(false);
        AtomicInteger result = new AtomicInteger(0);
        CommandSourceStack base = server.createCommandSourceStack();
        if (base == null) {
            throw BridgeException.conflict(Protocol.NO_SERVER, "Server command source is not available");
        }
        CommandSource collector = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                output.add(message.getString());
                for (Component part : message.getSiblings()) {
                    HoverEvent hover = part.getStyle().getHoverEvent();
                    if (hover == null) {
                        continue;
                    }
                    Component detail = hover.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT);
                    if (detail != null) {
                        output.add(detail.getString());
                    }
                }
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        CommandSourceStack source = base.withSource(collector)
                .withCallback((context, ok, value) -> {
                    success.set(ok);
                    result.set(value);
                });
        server.getCommands().performPrefixedCommand(source, command);
        return new Api.CommandResult(success.get(), result.get(), List.copyOf(output));
    }

    static boolean frozen(MinecraftServer server) {
        return TickFreeze.isFrozen(server);
    }

    private static void freeze(MinecraftServer server, boolean value) {
        TickFreeze.of(server).setFrozen(value);
    }

    private static BlockPos spawn(LevelData weather) {
        return new BlockPos(weather.getXSpawn(), weather.getYSpawn(), weather.getZSpawn());
    }

    private static ResourceLocation itemId(String id) {
        return new ResourceLocation(id);
    }
}
