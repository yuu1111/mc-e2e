package dev.mce2e.scenario.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce2e.scenario.Scenario;
import dev.mce2e.scenario.step.ScenarioStep;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ScenarioParserTest {
    @Test
    void keepsLargeEventPositionsExactAndRejectsOverflow() {
        String prefix = "{steps:[{action:assertEvent,type:sample,after:";
        var s = ScenarioParser.parse(prefix + "9223372036854775807}]}", "large");
        assertEquals(Long.MAX_VALUE, ((ScenarioStep.Operation) s.steps().getFirst()).request().get("after").getAsLong());
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(prefix + "9223372036854775808}]}", "large"));
    }

    @Test
    void rejectsAmbiguousTargetsAndInputOnPollingSteps() {
        for (String step : java.util.List.of(
                "{action:waitForInferred,op:click,slot:1}",
                "{action:clickInferred}",
                "{action:hover,x:8}",
                "{action:assertServer,target:entity,entityId:2,entity:'minecraft:cow'}",
                "{action:assertServer,target:blockEntity,x:0,y:1}",
                "{action:assertServer,target:player,fields:'Items.0'}",
                "{action:assertServer,target:world,maxBytes:67108865}",
                "{action:assertServer,target:player,maxDepth:257}",
                "{action:assertServer,target:player,maxDepth:0}",
                "{action:assertServer,target:player,maxNodes:0}",
                "{action:assertServer,target:player,maxNodes:1000001}",
                "{action:assertServer,target:player,maxNodes:2.5}")) {
            assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse("{steps:[" + step + "]}", "query"), step);
        }
    }

    @Test
    void preservesDeepServerExpectationsAndTruncationChecks() {
        String state = "{slot:".repeat(256) + "1" + "}".repeat(256);
        var scenario = ScenarioParser.parse("{steps:[{action:assertServer,target:player,maxDepth:256,"
                + "maxBytes:67108864,maxNodes:1,fields:['Items.0'],expect:{truncated:true,state:" + state + "}}]}", "read");
        var step = assertInstanceOf(ScenarioStep.Operation.class, scenario.steps().getFirst());
        assertEquals(256, step.request().get("maxDepth").getAsInt());
        assertTrue(step.expect().get("truncated").getAsBoolean());
        assertFalse(step.request().has("expect"));
    }

    @Test
    void parsesFixtureSampleScenario() throws Exception {
        Scenario scenario = ScenarioParser.parse(Path.of("cases/smoke/title-smoke.json"));
        assertEquals("title-smoke", scenario.name());
        assertEquals("packages/scenario/worlds/definitions/new-normal.json", scenario.fixture());
        assertEquals(java.util.List.of("waitForState", "assertEvent", "observe", "expectScreenshot"),
                scenario.steps().stream().map(ScenarioStep::action).toList());
        assertEquals(Scenario.ServerMode.INTEGRATED, scenario.serverMode());
        ScenarioStep.WaitForState fixtureReady = assertInstanceOf(ScenarioStep.WaitForState.class, scenario.steps().get(0));
        assertEquals(7.5, fixtureReady.client().get("playerX").getAsDouble(), 0.0001);
        assertEquals(1234567890L, fixtureReady.server().get("seed").getAsLong());
        assertTrue(fixtureReady.client().get("footingSectionRendered").getAsBoolean());
        ScenarioStep.ExpectScreenshot world = assertInstanceOf(ScenarioStep.ExpectScreenshot.class, scenario.steps().getLast());
        assertEquals("world", world.name());
        assertEquals(2, world.settleFrames());
        assertFalse(world.freezePanorama());
    }

    @Test
    void parsesDedicatedServerMode() throws Exception {
        Scenario scenario = ScenarioParser.parse(Path.of("cases/smoke/dedicated-title-smoke.json"));
        assertEquals(Scenario.ServerMode.DEDICATED, scenario.serverMode());
        assertEquals("packages/scenario/worlds/definitions/new-normal.json", scenario.fixture());
    }

    @Test
    void rejectsUnknownServerMode() {
        ScenarioFormatException error = assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"server\":\"remote\",\"steps\":[{\"action\":\"waitForScreen\",\"screen\":\"TitleScreen\"}]}", "x"));
        assertTrue(error.getMessage().contains("server must be integrated or dedicated"));
    }

    @Test
    void parsesTitleScreenScenario() throws Exception {
        Scenario scenario = ScenarioParser.parse(Path.of("cases/smoke/title-screen.json"));
        assertNull(scenario.fixture());
        assertEquals(4, scenario.steps().size());
        assertInstanceOf(ScenarioStep.WaitForScreen.class, scenario.steps().get(0));
        ScenarioStep.WaitForState titleReady = assertInstanceOf(ScenarioStep.WaitForState.class, scenario.steps().get(1));
        assertTrue(titleReady.client().get("titleFadeComplete").getAsBoolean());
        var options = assertInstanceOf(ScenarioStep.WaitForElement.class, scenario.steps().get(2));
        assertEquals("menu.options", options.selector().labelKey());
        assertInstanceOf(ScenarioStep.AssertState.class, scenario.steps().get(3));
    }

    @Test
    void machineScenariosRequireExplicitDragTargetAndTickCounter() throws Exception {
        var scenario = ScenarioParser.parse(Path.of("cases/fixture-mod/machine-dedicated.json"));
        assertEquals(Scenario.ServerMode.DEDICATED, scenario.serverMode());
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse("""
                {"steps":[{"action":"operate","id":"slot","op":"drag"}]}
                """, "missing target"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse("""
                {"steps":[{"action":"record","mode":"start","name":"demo"},
                    {"action":"record","mode":"ticks","frames":3,"x":0,"y":100,"z":2,"id":"gauge"},
                    {"action":"record","mode":"stop"}]}
                """, "missing counter"));
    }

    @Test
    void rejectsUnfinishedAndEmptyClipsAndMissingSemanticIdentity() {
        for (String steps : java.util.List.of(
                "{\"action\":\"record\",\"mode\":\"start\",\"name\":\"demo\"}",
                "{\"action\":\"record\",\"mode\":\"frames\",\"frames\":2}",
                "{\"action\":\"record\",\"mode\":\"stop\"}",
                "{\"action\":\"assertSemantic\",\"expect\":{}}")) {
            assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse("{\"steps\":[" + steps + "]}", "test"));
        }
    }

    @Test
    void rejectsInvalidFrameCountsAndRectanglesBeforeLaunching() {
        for (String operation : java.util.List.of(
                "{\"action\":\"waitFrames\",\"frames\":0}",
                "{\"action\":\"bench\",\"frames\":10001}",
                "{\"action\":\"bench\",\"frames\":1.5}",
                """
                {"action":"expectScreenshot","name":"area","freezePanorama":false,"settleFrames":0,
                 "region":{"x":0,"y":0,"width":2147483648,"height":1}}
                """,
                """
                {"action":"expectScreenshot","name":"area","freezePanorama":false,"settleFrames":0,
                 "masks":[{"x":0,"y":0,"width":0,"height":2}]}
                """)) {
            assertThrows(ScenarioFormatException.class,
                    () -> ScenarioParser.parse("{\"steps\":[" + operation + "]}", "invalid"));
        }
    }

    @Test
    void appliesDefaults() {
        Scenario scenario = ScenarioParser.parse("""
                {
                  "steps": [
                    { "action": "waitForScreen", "screen": "TitleScreen" },
                    { "action": "click", "labelKey": "menu.singleplayer" },
                    { "action": "command", "command": "tick freeze" },
                    { "action": "expectScreenshot", "name": "title", "settleFrames": 0, "freezePanorama": false }
                  ]
                }
                """, "fallback");
        assertEquals("fallback", scenario.name());
        assertEquals(30_000L, ((ScenarioStep.WaitForScreen) scenario.steps().get(0)).timeoutMs());
        assertEquals(10_000L, ((ScenarioStep.Click) scenario.steps().get(1)).timeoutMs());
        assertEquals(15_000L, ((ScenarioStep.Command) scenario.steps().get(2)).timeoutMs());
        ScenarioStep.ExpectScreenshot screenshot = (ScenarioStep.ExpectScreenshot) scenario.steps().get(3);
        assertEquals(8, screenshot.channelThreshold());
        assertEquals(0.001, screenshot.maxDiffPixelRatio());
    }

    @Test
    void keepsTextEvenWithoutAnExplicitModeOrExpectation() {
        var scenario = ScenarioParser.parse("{steps:[{action:key,key:type,text:' '}]}", "typing");
        var step = assertInstanceOf(ScenarioStep.Operation.class, scenario.steps().getFirst());
        assertEquals("key", step.action());
        assertEquals(" ", step.request().get("text").getAsString());
    }

    @Test
    void rejectsMissingOrIncompatibleKeyTextBeforeLaunch() {
        for (String args : java.util.List.of("key:type", "key:type,text:42", "key:type,text:''",
                "key:type,text:x,mode:hold,ticks:2", "key:type,text:x,mode:release", "key:type,text:x,ticks:1",
                "key:type,text:x,modifiers:[]", "key:type,text:x,repeat:false", "key:escape,text:x")) {
            assertThrows(ScenarioFormatException.class,
                    () -> ScenarioParser.parse("{steps:[{action:key," + args + "}]}", "typing"), args);
        }
    }

    @Test
    void parsesWaitForElementKeyAndAssertState() {
        Scenario scenario = ScenarioParser.parse("""
                {
                  "name": "all-steps",
                  "steps": [
                    { "action": "waitForElement", "label": "Continue", "timeoutMs": 5000 },
                    { "action": "key", "key": "escape", "modifiers": ["shift"], "repeat": true },
                    { "action": "type", "path": "screen/1", "text": "" },
                    { "action": "assertState", "client": { "inWorld": true }, "server": { "dimension": "minecraft:overworld" } }
                  ]
                }
                """, "fallback");
        ScenarioStep.WaitForElement wait = (ScenarioStep.WaitForElement) scenario.steps().get(0);
        assertEquals("Continue", wait.selector().label());
        assertEquals(5000L, wait.timeoutMs());
        ScenarioStep.Key key = (ScenarioStep.Key) scenario.steps().get(1);
        assertEquals("escape", key.key());
        assertEquals("shift", key.modifiers().get(0));
        assertTrue(key.repeat());
        ScenarioStep.TypeText type = (ScenarioStep.TypeText) scenario.steps().get(2);
        assertEquals("screen/1", type.selector().path());
        assertEquals("", type.text());
        ScenarioStep.AssertState assertState = (ScenarioStep.AssertState) scenario.steps().get(3);
        assertEquals("minecraft:overworld", assertState.server().get("dimension").getAsString());
        assertNull(assertState.client().get("screen"));
    }

    @Test
    void rejectsUnknownAction() {
        ScenarioFormatException error = assertThrows(ScenarioFormatException.class,
                () -> ScenarioParser.parse("{\"steps\":[{\"action\":\"sleep\",\"ms\":1000}]}", "x"));
        assertTrue(error.getMessage().contains("unknown action"));
    }

    @Test
    void rejectsInvalidSelectors() {
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"click\"}]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"click\",\"label\":\"a\",\"labelKey\":\"b\"}]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"click\",\"label\":\"\"}]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"type\",\"path\":\"screen/0\",\"text\":\"x\",\"labelKey\":\"k\"}]}", "x"));
    }

    @Test
    void rejectsMissingExplicitScreenshotOptions() {
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"expectScreenshot\",\"name\":\"title\",\"freezePanorama\":true}]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"expectScreenshot\",\"name\":\"title\",\"settleFrames\":2}]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"expectScreenshot\",\"name\":\"../title\",\"settleFrames\":2,\"freezePanorama\":true}]}", "x"));
    }

    @Test
    void rejectsInvalidThresholdsAndEmptySteps() {
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"expectScreenshot\",\"name\":\"title\",\"settleFrames\":2,\"freezePanorama\":true,\"channelThreshold\":256}]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse(
                "{\"steps\":[{\"action\":\"expectScreenshot\",\"name\":\"title\",\"settleFrames\":2,\"freezePanorama\":true,\"maxDiffPixelRatio\":1.5}]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse("{\"steps\":[]}", "x"));
        assertThrows(ScenarioFormatException.class, () -> ScenarioParser.parse("{\"steps\":[{\"action\":\"waitForState\"}]}", "x"));
    }

    @Test
    void snapshotDirectoryIsAdjacentToScenario() {
        Path snapshotDir = ScenarioParser.snapshotDirectory(Path.of("packages/scenario/cases/smoke/title-smoke.json"));
        assertEquals("title-smoke-snapshots", snapshotDir.getFileName().toString());
        assertEquals(Path.of("packages/scenario/cases/smoke").toAbsolutePath().normalize(), snapshotDir.getParent());
    }
}
