package dev.mce2e.scenario.fixture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class WorldFixtureParserTest {
    @Test
    void parsesNewNormalFixture() throws Exception {
        WorldFixture fixture = WorldFixtureParser.parse(Path.of("worlds/definitions/new-normal.json"));
        assertEquals("new-normal", fixture.name());
        assertTrue(fixture.hudStabilize());
        assertEquals(WorldFixture.Source.NEW, fixture.source());
        assertEquals("mce2e-new-normal", fixture.worldName());
        assertTrue(fixture.acknowledgeDestructive() == false);
        WorldFixture.Generation generation = fixture.generation();
        assertEquals(1234567890L, generation.seed());
        assertEquals(WorldFixture.WorldType.NORMAL, generation.worldType());
        assertTrue(generation.structures());
        assertFalse(generation.bonusChest());
        assertEquals(WorldFixture.GameMode.SURVIVAL, generation.gameMode());
        assertEquals(WorldFixture.Difficulty.NORMAL, generation.difficulty());
        assertTrue(generation.allowCheats());
        WorldFixture.Runtime runtime = fixture.runtime();
        assertEquals("false", runtime.gamerules().get("advance_time"));
        assertEquals("true", runtime.gamerules().get("keep_inventory"));
        assertEquals(java.util.List.of("fill 3 99 -10 11 99 -1 minecraft:stone"), runtime.commands());
        assertEquals(6000L, runtime.time());
        assertEquals(WorldFixture.Weather.CLEAR, runtime.weather());
        assertTrue(runtime.tickFreeze());
        assertEquals(7, runtime.spawnPoint().x());
        assertEquals(69, runtime.spawnPoint().y());
        assertEquals(-6, runtime.spawnPoint().z());
        WorldFixture.PlayerOptions player = runtime.player();
        assertEquals(7.5, player.x());
        assertEquals(100.0, player.y());
        assertEquals(-5.5, player.z());
        assertEquals(0.0F, player.yaw());
        assertEquals(90.0F, player.pitch());
        assertEquals(WorldFixture.PlayerGameMode.SURVIVAL, player.gameMode());
        assertEquals(20.0F, player.health());
        assertEquals(20, player.food());
        assertEquals(5.0F, player.saturation());
        assertEquals("minecraft:stone 64", player.inventory().get("hotbar.0"));
        assertEquals(0, player.selectedSlot());
        assertTrue(player.clearInventory());
    }

    @Test
    void rejectsNonBooleanHudStabilize() {
        FixtureFormatException error = assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse("""
                {"source":"template","worldName":"world","template":"void","hudStabilize":"false"}
                """, "fixture"));
        assertTrue(error.getMessage().contains("hudStabilize"));
    }

    @Test
    void parsesTemplateVoidFixture() throws Exception {
        WorldFixture fixture = WorldFixtureParser.parse(Path.of("worlds/definitions/template-void.json"));
        assertEquals(WorldFixture.Source.TEMPLATE, fixture.source());
        assertEquals("void", fixture.template());
        assertNull(fixture.generation());
        assertEquals(WorldFixture.Difficulty.NORMAL, fixture.runtime().difficulty());
        assertEquals(WorldFixture.PlayerGameMode.SURVIVAL, fixture.runtime().defaultGameMode());
        assertTrue(fixture.runtime().allowCommands());
    }

    @Test
    void parsesNewVoidFixture() throws Exception {
        WorldFixture fixture = WorldFixtureParser.parse(Path.of("worlds/definitions/new-void.json"));
        assertEquals(WorldFixture.WorldType.VOID, fixture.generation().worldType());
        assertEquals(WorldFixture.GameMode.CREATIVE, fixture.generation().gameMode());
        assertFalse(fixture.generation().structures());
        assertEquals(WorldFixture.PlayerGameMode.CREATIVE, fixture.runtime().player().gameMode());
    }

    @Test
    void requiresGenerationForNewAndTemplateForTemplate() {
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"new\",\"worldName\":\"w\"}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\"}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"generation\":{\"seed\":0,\"worldType\":\"normal\",\"structures\":true,\"bonusChest\":false,\"gameMode\":\"survival\",\"difficulty\":\"normal\",\"allowCheats\":true}}", "x"));
    }

    @Test
    void requiresExplicitAcknowledgementForExistingWorld() {
        String existing = "{\"source\":\"existing\",\"worldName\":\"w\",\"existingWorld\":\"saves/old\"}";
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(existing, "x"));
        String acknowledged = "{\"source\":\"existing\",\"worldName\":\"w\",\"existingWorld\":\"saves/old\",\"acknowledgeDestructive\":true}";
        WorldFixture fixture = WorldFixtureParser.parse(acknowledged, "x");
        assertEquals(WorldFixture.Source.EXISTING, fixture.source());
        assertEquals("saves/old", fixture.existingWorld());
        assertTrue(fixture.acknowledgeDestructive());
    }

    @Test
    void rejectsInvalidNamesAndRuntimeValues() {
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"../bad\",\"template\":\"void\"}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"gamerules\":{\"Bad-Rule\":true}}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"time\":-1}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"weather\":\"snow\"}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"player\":{\"position\":{\"x\":0,\"y\":64,\"z\":0},\"rotation\":{\"yaw\":0,\"pitch\":91}}}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"player\":{\"health\":0}}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"player\":{\"food\":21}}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"player\":{\"inventory\":{\"hotbar.9\":\"minecraft:stone\"}}}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"player\":{\"inventory\":{\"hotbar.0\":\"stone\"}}}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"player\":{\"inventory\":{\"hotbar.0\":\"minecraft:stone 100\"}}}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"commands\":[1]}}", "x"));
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(
                "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"commands\":[\"  \"]}}", "x"));
    }

    @Test
    void acceptsMultiDayClockTicksThroughTimeCommandMaximum() {
        String json = """
                {"source":"template","worldName":"w","template":"void","runtime":{"time":%d}}
                """;
        for (long time : new long[]{0, 24_001, Integer.MAX_VALUE}) {
            assertEquals(time, WorldFixtureParser.parse(json.formatted(time), "x").runtime().time());
        }
        assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(json.formatted(2_147_483_648L), "x"));
    }

    @Test
    void canonicalizesVanillaRulesButKeepsModNamespacesAndRejectsAliases() {
        String json = """
                {"source":"template","worldName":"w","template":"void","runtime":{"gamerules":{
                  "minecraft:advance_time":false,"%s":3}}}
                """;
        var rules = WorldFixtureParser.parse(json.formatted("demo-mod:custom/v2.rate"), "x").runtime().gamerules();
        assertEquals("false", rules.get("advance_time"));
        assertEquals("3", rules.get("demo-mod:custom/v2.rate"));
        for (String key : new String[]{"advance_time", "mod:", ":path", "a:b:c", "rule other"}) {
            assertThrows(FixtureFormatException.class, () -> WorldFixtureParser.parse(json.formatted(key), "x"), key);
        }
    }

    @Test
    void parsesOptionalRuntimeFieldsAndExtraWorldTypes() {
        String json = "{\"source\":\"template\",\"worldName\":\"w\",\"template\":\"void\",\"runtime\":{\"gamerules\":{\"keep_inventory\":true,\"random_tick_speed\":3},\"player\":{\"inventory\":{\"inventory.26\":\"minecraft:stick\"}}}}";
        WorldFixture fixture = WorldFixtureParser.parse(json, "fallback");
        assertEquals("fallback", fixture.name());
        assertEquals("true", fixture.runtime().gamerules().get("keep_inventory"));
        assertEquals("3", fixture.runtime().gamerules().get("random_tick_speed"));
        assertEquals("minecraft:stick", fixture.runtime().player().inventory().get("inventory.26"));
        assertNull(fixture.runtime().time());
        assertNull(fixture.runtime().tickFreeze());
        assertNull(fixture.runtime().player().clearInventory());

        String amplified = "{\"source\":\"new\",\"worldName\":\"w\",\"generation\":{\"seed\":1,\"worldType\":\"amplified\",\"structures\":true,\"bonusChest\":true,\"gameMode\":\"creative\",\"difficulty\":\"hard\",\"allowCheats\":false}}";
        assertEquals(WorldFixture.WorldType.AMPLIFIED, WorldFixtureParser.parse(amplified, "x").generation().worldType());
    }
}
