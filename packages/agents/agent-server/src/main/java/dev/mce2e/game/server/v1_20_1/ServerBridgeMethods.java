package dev.mce2e.game.server.v1_20_1;

class ServerBridgeMethods {
    public static synchronized void start(MinecraftServer server) {
        if (active != null) {
            return;
        }
        Path file = server.getServerDirectory().toPath().resolve(Protocol.SERVER_DISCOVERY_FILE);
        BridgeSettings settings = BridgeSettings.fromEnvironment("server", Protocol.ENV_SERVER_PREFIX, file);
        BridgeHttpServer bridge = new BridgeHttpServer(settings, "mce2e120", "0.2.0");
        try {
            registerServerCommands(server);
            registerRoutes(bridge, server);
            int port = bridge.start();
            active = bridge;
            LogUtils.getLogger().info("mc-e2e server bridge listening on {}:{} (discovery file: {})", Protocol.HOST, port, file);
        } catch (Exception e) {
            bridge.stop();
            throw new IllegalStateException("Failed to start mc-e2e server bridge", e);
        }
    }

    private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        if (dispatcher.getRoot().getChild("test") == null) {
            TestCommand.register(dispatcher);
        }
        TickFreeze.register(dispatcher);
    }

    private static CommandSourceStack commandSource(CommandSourceStack base, CommandSource collector) {
        return base.withSource(collector);
    }

    private static Api.CommandResult executeCommand(MinecraftServer server, String command) {
        List<String> output = Collections.synchronizedList(new ArrayList<>());
        AtomicBoolean success = new AtomicBoolean(false);
        AtomicInteger result = new AtomicInteger(0);
        CommandSourceStack base = server.createCommandSourceStack();
        if (base == null) {
            throw BridgeException.conflict(Protocol.NO_SERVER, "Server command source is not available");
        }
        CommandSource collector = new CommandOutput(output);
        CommandSourceStack source = commandSource(base, collector)
                .withCallback((context, ok, value) -> {
                    success.set(ok);
                    result.set(value);
                });
        perform(server, source, command);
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

    private static void registerServerCommands(MinecraftServer server) {
        registerCommands(server.getCommands().getDispatcher());
    }
}
