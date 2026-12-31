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
        for (GameRuntime runtime : java.util.List.of(GameRuntime.MC111, GameRuntime.MC112)) {
            String legacy = DedicatedServerManager.serverProperties(fixture, 25565, runtime);
            assertTrue(legacy.contains("level-type=flat"));
            assertTrue(legacy.contains("generator-settings=3;minecraft:air;127;"));
            assertTrue(legacy.contains("gamemode=0"));
            assertTrue(legacy.contains("difficulty=3"));
            assertTrue(legacy.contains("hardcore=true"));
        }
        String forge25 = DedicatedServerManager.serverProperties(fixture, 25565, GameRuntime.MC113);
        assertTrue(forge25.contains("level-type=flat"));
        assertTrue(forge25.contains("generator-settings=minecraft:air;minecraft:the_void;"));
        assertTrue(forge25.contains("gamemode=0"));
        assertTrue(forge25.contains("difficulty=3"));
        assertTrue(forge25.contains("hardcore=true"));
        for (GameRuntime runtime : java.util.List.of(GameRuntime.MC114, GameRuntime.MC115)) {
            String legacy = DedicatedServerManager.serverProperties(fixture, 25565, runtime);
            assertTrue(legacy.contains("level-type=flat"));
            assertTrue(legacy.contains("\"structures\":{}"));
            assertFalse(legacy.contains("\"structures\":{\"structures\""));
        }
        for (GameRuntime runtime : java.util.List.of(GameRuntime.MC116, GameRuntime.MC117)) {
            String old = DedicatedServerManager.serverProperties(fixture, 25565, runtime);
            assertTrue(old.contains("level-type=flat"));
            assertFalse(old.contains("structure_overrides"));
            assertTrue(old.contains("\"structures\":{\"structures\":{}}"));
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
