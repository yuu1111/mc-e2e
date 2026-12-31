package dev.mce2e.runner.fixture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce2e.runner.runtime.GameRuntime;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import org.junit.jupiter.api.Test;

class DedicatedServerManagerTest {
    @Test
    void mapsNewFixtureToServerProperties() {
        WorldFixture fixture = WorldFixtureParser.parse(
                "{\"source\":\"new\",\"worldName\":\"dedicated-world\",\"generation\":{\"seed\":123,\"worldType\":\"void\",\"structures\":false,\"bonusChest\":true,\"gameMode\":\"hardcore\",\"difficulty\":\"hard\",\"allowCheats\":true}}",
                "test");
        String properties = DedicatedServerManager.serverProperties(fixture, 25565, GameRuntime.CURRENT);
        for (GameRuntime runtime : java.util.List.of(GameRuntime.MC110, GameRuntime.MC111, GameRuntime.MC112)) {
            String flatPreset = DedicatedServerManager.serverProperties(fixture, 25565, runtime);
            assertTrue(flatPreset.contains("level-type=flat"));
            assertTrue(flatPreset.contains("generator-settings=3;minecraft:air;127;"));
            assertTrue(flatPreset.contains("gamemode=0"));
            assertTrue(flatPreset.contains("difficulty=3"));
            assertTrue(flatPreset.contains("hardcore=true"));
        }
        String mc1132 = DedicatedServerManager.serverProperties(fixture, 25565, GameRuntime.MC113);
        assertTrue(mc1132.contains("level-type=flat"));
        assertTrue(mc1132.contains("generator-settings=minecraft:air;minecraft:the_void;"));
        assertTrue(mc1132.contains("gamemode=0"));
        assertTrue(mc1132.contains("difficulty=3"));
        assertTrue(mc1132.contains("hardcore=true"));
        for (GameRuntime runtime : java.util.List.of(GameRuntime.MC114, GameRuntime.MC115)) {
            String flatJson = DedicatedServerManager.serverProperties(fixture, 25565, runtime);
            assertTrue(flatJson.contains("level-type=flat"));
            assertTrue(flatJson.contains("\"structures\":{}"));
            assertFalse(flatJson.contains("\"structures\":{\"structures\""));
        }
        for (GameRuntime runtime : java.util.List.of(GameRuntime.MC116, GameRuntime.MC117)) {
            String nestedStructures = DedicatedServerManager.serverProperties(fixture, 25565, runtime);
            assertTrue(nestedStructures.contains("level-type=flat"));
            assertFalse(nestedStructures.contains("structure_overrides"));
            assertTrue(nestedStructures.contains("\"structures\":{\"structures\":{}}"));
        }
        assertTrue(properties.contains("server-port=25565"));
        assertTrue(properties.contains("server-ip=127.0.0.1"));
        assertTrue(properties.contains("online-mode=false"));
        assertTrue(properties.contains("level-name=dedicated-world"));
        assertTrue(properties.contains("level-seed=123"));
        assertTrue(properties.contains("level-type=minecraft:flat"));
        assertTrue(properties.contains("generator-settings={\"biome\":\"minecraft:the_void\""));
        assertTrue(properties.contains("generate-structures=false"));
        assertTrue(properties.contains("gamemode=survival"));
        assertTrue(properties.contains("difficulty=hard"));
        assertTrue(properties.contains("hardcore=true"));
        assertTrue(DedicatedServerManager.bonusChest(fixture));
    }

    @Test
    void existingWorldDoesNotWriteGenerationProperties() {
        WorldFixture fixture = WorldFixtureParser.parse(
                "{\"source\":\"existing\",\"worldName\":\"existing-world\",\"existingWorld\":\"saves/old\",\"acknowledgeDestructive\":true}",
                "test");
        String properties = DedicatedServerManager.serverProperties(fixture, 25566, GameRuntime.CURRENT);
        assertTrue(properties.contains("level-name=existing-world"));
        assertFalse(properties.contains("level-seed="));
        assertFalse(properties.contains("generate-structures="));
        assertFalse(DedicatedServerManager.bonusChest(fixture));
    }
}
