package dev.mce2e.server;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;

final class ServerEvents {
    private record Broken(ServerLevel level, BlockPos pos, BlockState state) {}
    private static final ArrayDeque<Broken> pending = new ArrayDeque<>();

    private ServerEvents() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::chat);
        NeoForge.EVENT_BUS.addListener(ServerEvents::damage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::death);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerEvents::breakBlock);
        NeoForge.EVENT_BUS.addListener(ServerEvents::confirmBreaks);
        // The enableGameTest property cannot turn on the vanilla ticker in production.
        if (!GameTestHooks.isGametestEnabled()) {
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
                if (event.getServer().tickRateManager().runsNormally()) {
                    GameTestTicker.SINGLETON.tick();
                }
            });
        }
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> pending.clear());
        NeoForge.EVENT_BUS.addListener(ServerEvents::pickup);
        NeoForge.EVENT_BUS.addListener(ServerEvents::advancement);
    }

    private static void chat(ServerChatEvent event) {
        ServerEventSink.chat(event.getUsername(), event.getMessage().getString());
    }

    private static void damage(LivingDamageEvent.Post event) {
        LivingEntity entity = event.getEntity();
        if (entity.level() instanceof ServerLevel) {
            ServerEventSink.damage(entity, event.getSource(), event.getHealthDamage());
        }
    }

    private static void death(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level() instanceof ServerLevel) {
            ServerEventSink.death(entity, event.getSource());
        }
    }

    private static void breakBlock(BreakBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            pending.addLast(new Broken(level, event.getPos().immutable(), event.getState()));
        }
    }

    private static void confirmBreaks(ServerTickEvent.Post event) {
        while (!pending.isEmpty()) {
            Broken b = pending.removeFirst();
            if (b.level().hasChunkAt(b.pos()) && !b.level().getBlockState(b.pos()).is(b.state().getBlock())) {
                ServerEventSink.broken(b.pos(), b.state());
            }
        }
    }

    private static void pickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer().level() instanceof ServerLevel) {
            ItemStack stack = event.getOriginalStack();
            ServerEventSink.pickup(event.getPlayer(), stack.getItem(), stack.getCount() - event.getCurrentStack().getCount());
        }
    }

    private static void advancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity().level() instanceof ServerLevel) {
            ServerEventSink.advancement(event.getEntity(), event.getAdvancement());
        }
    }
}
