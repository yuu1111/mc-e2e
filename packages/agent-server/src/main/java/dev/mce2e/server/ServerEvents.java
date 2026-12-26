package dev.mce2e.server;

import dev.mce2e.protocol.GameEvents;
import java.util.ArrayDeque;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

final class ServerEvents {
    private record Broken(ServerLevel level, BlockPos pos, BlockState state) {}
    private static final ArrayDeque<Broken> pending = new ArrayDeque<>();

    private ServerEvents() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::chat);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::command);
        NeoForge.EVENT_BUS.addListener(ServerEvents::damage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::death);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::place);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::breakBlock);
        NeoForge.EVENT_BUS.addListener(ServerEvents::confirmBreaks);
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> pending.clear());
        NeoForge.EVENT_BUS.addListener(ServerEvents::pickup);
        NeoForge.EVENT_BUS.addListener(ServerEvents::advancement);
    }

    private static void chat(ServerChatEvent event) {
        GameEvents.emit("chat", Map.of("sender", event.getUsername(), "message", event.getMessage().getString()));
    }

    private static void command(CommandEvent event) {
        String command = event.getParseResults().commandString().stripLeading();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        if (command.startsWith("say ")) {
            String message = command.substring(4).stripLeading();
            if (!message.isEmpty()) {
                GameEvents.emit("chat", Map.of("sender", event.getExecutionContext().getTextName(), "message", message));
            }
        }
    }

    private static void damage(LivingDamageEvent.Post event) {
        var entity = event.getEntity();
        if (entity.level() instanceof ServerLevel) {
            GameEvents.emit("damage", Map.of(
                    "entity", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(),
                    "uuid", entity.getUUID().toString(),
                    "source", event.getSource().typeHolder().getRegisteredName(),
                    "amount", event.getHealthDamage()));
        }
    }

    private static void death(LivingDeathEvent event) {
        var entity = event.getEntity();
        if (entity.level() instanceof ServerLevel) {
            GameEvents.emit("death", Map.of(
                    "entity", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString(),
                    "uuid", entity.getUUID().toString(),
                    "source", event.getSource().typeHolder().getRegisteredName()));
        }
    }

    private static void place(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel)) {
            return;
        }
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (BlockSnapshot snapshot : multi.getReplacedBlockSnapshots()) {
                block("block_place", snapshot.getPos(), snapshot.getCurrentState());
            }
        } else {
            block("block_place", event.getPos(), event.getPlacedBlock());
        }
    }

    private static void breakBlock(BreakBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            pending.addLast(new Broken(level, event.getPos().immutable(), event.getState()));
        }
    }

    private static void confirmBreaks(ServerTickEvent.Post event) {
        // BreakBlockEvent alone is not proof of removal: another mod can still cancel it.
        while (!pending.isEmpty()) {
            Broken b = pending.removeFirst();
            if (b.level().hasChunkAt(b.pos()) && !b.level().getBlockState(b.pos()).is(b.state().getBlock())) {
                block("block_break", b.pos(), b.state());
            }
        }
    }

    private static void block(String type, BlockPos pos, BlockState state) {
        GameEvents.emit(type, Map.of(
                "x", pos.getX(), "y", pos.getY(), "z", pos.getZ(),
                "block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()));
    }

    private static void pickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer().level() instanceof ServerLevel) {
            ItemStack stack = event.getOriginalStack();
            GameEvents.emit("item_pickup", Map.of(
                    "player", event.getPlayer().getScoreboardName(),
                    "item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    "count", stack.getCount() - event.getCurrentStack().getCount()));
        }
    }

    private static void advancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity().level() instanceof ServerLevel) {
            GameEvents.emit("advancement", Map.of(
                    "player", event.getEntity().getScoreboardName(),
                    "advancement", event.getAdvancement().id().toString()));
        }
    }
}
