package dev.mce2e.v26_4_1.neoforge.fixture;

import static dev.mce2e.fixture.registry.TestModIds.ID;

import dev.mce2e.fixture.console.ConsoleBlock;
import dev.mce2e.fixture.machine.MachineBlock;
import dev.mce2e.fixture.machine.MachineRegistration;
import dev.mce2e.fixture.probe.LayerProbe;
import dev.mce2e.fixture.probe.ProbeItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ID)
public final class TestMod {
    @EventBusSubscriber(modid = ID, value = Dist.CLIENT)
    public static final class Client {
        @SubscribeEvent
        public static void register(RegisterHudLayersEvent event) {
            if (LayerProbe.enabled()) {
                event.registerAboveAll(LayerProbe.ID, LayerProbe::draw);
            }
        }
    }

    public TestMod(IEventBus bus) {
        DeferredRegister.Items items = DeferredRegister.createItems(ID);
        DeferredRegister.Blocks blocks = DeferredRegister.createBlocks(ID);
        DeferredBlock<MachineBlock> machine = blocks.registerBlock("machine", MachineBlock::new);
        DeferredBlock<ConsoleBlock> console = blocks.registerBlock("console", ConsoleBlock::new);
        items.registerSimpleBlockItem(machine);
        items.registerSimpleBlockItem(console);
        items.registerItem("probe", ProbeItem::new);
        blocks.register(bus);
        items.register(bus);
        MachineRegistration.register(bus, machine);
    }
}
