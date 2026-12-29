package dev.mce2e.scenario.step;

import com.google.gson.JsonObject;
import dev.mce2e.protocol.snapshot.SnapshotDiff;
import java.util.List;

public sealed interface ScenarioStep permits
        ScenarioStep.WaitForScreen,
        ScenarioStep.WaitForState,
        ScenarioStep.WaitForElement,
        ScenarioStep.Click,
        ScenarioStep.TypeText,
        ScenarioStep.Key,
        ScenarioStep.Operation,
        ScenarioStep.Command,
        ScenarioStep.AssertState,
        ScenarioStep.ExpectScreenshot {
    String action();

    record WaitForScreen(String screen, long timeoutMs) implements ScenarioStep {
        @Override
        public String action() {
            return "waitForScreen";
        }
    }

    record WaitForState(JsonObject client, JsonObject server, long timeoutMs) implements ScenarioStep {
        @Override
        public String action() {
            return "waitForState";
        }
    }

    record WaitForElement(ElementSelector selector, long timeoutMs) implements ScenarioStep {
        @Override
        public String action() {
            return "waitForElement";
        }
    }

    record Click(ElementSelector selector, long timeoutMs) implements ScenarioStep {
        @Override
        public String action() {
            return "click";
        }
    }

    record TypeText(ElementSelector selector, String text, long timeoutMs) implements ScenarioStep {
        @Override
        public String action() {
            return "type";
        }
    }

    record Key(String key, List<String> modifiers, boolean repeat, long timeoutMs) implements ScenarioStep {
        @Override
        public String action() {
            return "key";
        }
    }

    record Operation(String action, JsonObject request, JsonObject expect, long timeoutMs) implements ScenarioStep {}

    record Command(String command, long timeoutMs, boolean allowFailure) implements ScenarioStep {
        @Override
        public String action() {
            return "command";
        }
    }

    record AssertState(JsonObject client, JsonObject server) implements ScenarioStep {
        @Override
        public String action() {
            return "assertState";
        }
    }

    record ExpectScreenshot(
            String name,
            int settleFrames,
            boolean freezePanorama,
            int channelThreshold,
            double maxDiffPixelRatio,
            SnapshotDiff.Rect region,
            List<SnapshotDiff.Rect> masks
    ) implements ScenarioStep {
        public ExpectScreenshot(String name, int settleFrames, boolean freezePanorama, int channelThreshold, double ratio) {
            this(name, settleFrames, freezePanorama, channelThreshold, ratio, null, List.of());
        }

        @Override
        public String action() {
            return "expectScreenshot";
        }
    }
}
