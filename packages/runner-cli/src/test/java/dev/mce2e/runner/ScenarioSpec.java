package dev.mce2e.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class ScenarioSpec {
    private static final String SCENARIO = "packages/scenario/src/main/java/dev/mce2e/scenario/";
    private static final String SUITE = "packages/runner-cli/src/main/java/dev/mce2e/runner/scenario/SuiteDefinition.java";

    static String render(Path root) throws IOException {
        String parser = Files.readString(root.resolve(SCENARIO + "parser/ScenarioParser.java"));
        String fixture = Files.readString(root.resolve(SCENARIO + "fixture/WorldFixtureParser.java"));
        String runtime = Files.readString(root.resolve(SCENARIO + "fixture/RuntimeParser.java"));
        String models = Files.readString(root.resolve(SCENARIO + "Scenario.java"))
                + Files.readString(root.resolve(SCENARIO + "fixture/WorldFixture.java"));
        String suite = Files.readString(root.resolve(SUITE));
        var out = new StringBuilder("## シナリオ・fixture・suite の JSON 仕様\n\n");
        out.append("### JSON のキーと型\n\n| オブジェクト | キーと型（`?` は省略可。条件付きの必須項目は後述） |\n| --- | --- |\n");
        fields(out, "シナリオ", parser, "root", "`steps: Array`");
        fields(out, "fixture", fixture, "root", "");
        fields(out, "generation", method(fixture, "parseGeneration"), "object", "");
        fields(out, "runtime", method(runtime, "parseRuntime"), "object", "");
        fields(out, "runtime.spawnPoint", method(runtime, "parseSpawnPoint"), "object", "");
        String player = method(runtime, "parsePlayer");
        for (String object : List.of("object", "position", "rotation")) {
            fields(out, "runtime.player" + (object.equals("object") ? "" : "." + object), player, object, "");
        }
        out.append("| suite（オブジェクト形式） | ").append(keys(suite, "object\\.get\\(\"(\\w+)\"", 2)).append(" |\n");
        out.append("\n### 列挙値\n\n| キー | 指定できる文字列 |\n| --- | --- |\n");
        for (String type : List.of("ServerMode", "Source", "WorldType", "GameMode", "Difficulty", "Weather", "PlayerGameMode")) {
            String key = switch (type) {
                case "ServerMode" -> "server";
                case "GameMode" -> "generation.gameMode";
                case "PlayerGameMode" -> "runtime.defaultGameMode`, `runtime.player.gameMode";
                default -> Character.toLowerCase(type.charAt(0)) + type.substring(1);
            };
            String model = match(models, "(?ms)enum " + type + " \\{(.*?)^    }");
            String values = match(model, "(?s)switch \\(value\\) \\{(.*?)default");
            out.append("| `").append(key).append("` | ").append(keys(values, "case \"(\\w+)\"", values.split("case ", -1).length - 1)).append(" |\n");
        }
        steps(out, Files.readString(root.resolve(SCENARIO + "parser/StepParser.java")),
                Files.readString(root.resolve(SCENARIO + "parser/ActionValidator.java")));
        return out.toString();
    }

    private static void fields(StringBuilder out, String name, String source, String object, String extra) {
        var calls = Pattern.compile("(required|optional|packPaths)([A-Z]\\w*)?\\(" + object + ", \"(\\w+)\"").matcher(source);
        var fields = new ArrayList<String>();
        while (calls.find()) {
            String key = calls.group(3);
            String type = calls.group(2) == null ? "String[]" : calls.group(2);
            boolean optional = !calls.group(1).equals("required") || key.equals("hudStabilize");
            fields.add("`" + key + (optional ? "?" : "") + ": " + type + "`");
        }
        if (!extra.isEmpty()) {
            match(source, "root\\.get\\(\"(steps)\"");
            fields.add(extra);
        }
        int expected = switch (name) {
            case "シナリオ", "runtime.spawnPoint" -> 5;
            case "fixture" -> 10;
            case "generation" -> 7;
            case "runtime" -> 12;
            case "runtime.player" -> 9;
            case "runtime.player.position" -> 3;
            case "runtime.player.rotation" -> 2;
            default -> throw new IllegalArgumentException(name);
        };
        check(name, fields.size(), expected);
        out.append("| ").append(name).append(" | ").append(String.join(", ", fields)).append(" |\n");
    }

    private static void steps(StringBuilder out, String parser, String validator) {
        var constants = new LinkedHashMap<String, String>();
        var defs = Pattern.compile("(DEFAULT_\\w+_MS) = ([0-9_]+)L;").matcher(parser);
        while (defs.find()) constants.put(defs.group(1), defs.group(2).replace("_", ""));
        String operation = method(parser, "operation");
        var overrides = cases(operation);
        check("operation timeout overrides", overrides.size(), 8);
        String fallback = match(operation, "default -> (\\w+);");
        var actions = cases(method(parser, "parseStep"));
        check("parseStep", actions.size(), 39);
        out.append("\n### ステップ一覧\n\n| `action` | 引数と処理 | `timeoutMs` の既定値 | `expect` |\n| --- | --- | ---: | --- |\n");
        actions.forEach((action, body) -> {
            boolean op = body.contains("operation(step,");
            String timeout = "—";
            if (body.contains("timeout(step,")) {
                timeout = millis(constants, match(body, "timeout\\(step, (\\w+),"));
            }
            if (op) {
                String value = overrides.containsKey(action) ? match(overrides.get(action), "(\\w+);") : fallback;
                timeout = (timeout.equals("—") ? "" : timeout + " / 拡張 ") + millis(constants, value);
            }
            if (timeout.equals("—") && !List.of("assertState", "expectScreenshot").contains(action)) {
                throw new IllegalStateException("Cannot extract timeout: " + action);
            }
            out.append("| `").append(action).append("` | ").append(meaning(action)).append(" | ").append(timeout)
                    .append(" | ").append(op && !action.equals("markEvents") ? "任意" : "—").append(" |\n");
        });
        out.append("\n### 推定要素とサーバー照合の引数\n\n");
        String infer = match(method(validator, "validateInfer"), "only\\(body, context, (.*)\\);");
        out.append("推定要素の検索条件: ").append(keys(infer.replace("\"op\", ", ""), "\"(\\w+)\"", 23)).append("。\n\n");
        out.append("| `assertServer.target` | 指定できる引数（`action`, `expect`, `timeoutMs` を除く） |\n| --- | --- |\n");
        String read = method(validator, "validateRead");
        var targets = cases(read);
        check("assertServer", targets.size(), 6);
        targets.forEach((target, body) -> {
            String args = match(body, "only\\(body, context, (.*)\\);");
            out.append("| `").append(target).append("` | ").append(keys(args, "\"(\\w+)\"", args.split(",").length)).append(" |\n");
        });
        out.append("\n読取上限の指定範囲（整数）: ");
        var limits = Pattern.compile("readLimit\\(body, context, \"(\\w+)\", ([0-9_]+), ([0-9_]+)\\)").matcher(read)
                .results().map(m -> "`" + m.group(1) + "` " + m.group(2) + "〜" + m.group(3)).toList();
        check("readLimit", limits.size(), 3);
        out.append(String.join("、", limits).replace("_", "")).append("。\n");
    }

    private static String millis(Map<String, String> constants, String value) {
        if (value.matches("[0-9]+")) return value;
        if (!constants.containsKey(value)) throw new IllegalStateException("Unknown timeout: " + value);
        return constants.get(value);
    }

    private static Map<String, String> cases(String method) {
        var result = new LinkedHashMap<String, String>();
        var rows = Pattern.compile("(?ms)^ {12}case (.*?) ->(.*?)(?=^ {12}(?:case |default ))").matcher(method);
        while (rows.find()) {
            for (String key : rows.group(1).split(",")) {
                String name = match(key.strip(), "^\"(\\w+)\"$");
                if (result.put(name, rows.group(2)) != null) throw new IllegalStateException("Duplicate case: " + name);
            }
        }
        return result;
    }

    private static String method(String source, String name) {
        return match(source, "(?ms)^    (?:(?:public|private) )?static [\\w.]+ " + name + "\\(.*?\\{(.*?)^    }");
    }

    private static String match(String source, String regex) {
        var matcher = Pattern.compile(regex).matcher(source);
        if (!matcher.find()) throw new IllegalStateException("Cannot extract: " + regex);
        return matcher.group(1);
    }

    private static String keys(String source, String regex, int expected) {
        var values = Pattern.compile(regex).matcher(source).results().map(m -> "`" + m.group(1) + "`").toList();
        check(regex, values.size(), expected);
        return String.join(", ", values);
    }

    private static void check(String key, int size, int expected) {
        if (size == 0 || size != expected) {
            throw new IllegalStateException(key + ": expected " + expected + " entries, extracted " + size);
        }
    }

    private static String meaning(String action) {
        return switch (action) {
            case "waitForScreen" -> "`screen` と画面名が一致するまで待つ";
            case "waitForState" -> "`client` または `server` の状態が一致するまで待つ";
            case "waitForElement" -> "セレクターで指定した要素が操作可能になるまで待つ";
            case "click" -> "要素を待ってクリックする";
            case "type" -> "入力欄を待って `text` を入力する（空文字可）";
            case "key" -> "`key` を入力する。拡張入力では `mode`、`ticks`、`expect` を使える。"
                    + "`key: type` は空でない `text` を送る拡張入力（`press` のみ。`ticks`、`repeat`、`modifiers` 不可）";
            case "waitForInferred" -> "推定要素の応答が一致するまで待つ";
            case "assertInferred" -> "推定要素を即時照合する";
            case "clickInferred" -> "推定要素をクリックする";
            case "hover" -> "推定要素にポインターを移す";
            case "assertServer" -> "`target` のサーバー情報が一致するまで待つ";
            case "inspect" -> "整数座標 `x`, `y`, `z` の公開値または保存 NBT が一致するまで待つ";
            case "operate" -> "`id` で指定した仮想要素を `op` で操作する";
            case "record" -> "`mode` に従って録画を開始、収録、終了する";
            case "waitForSemantic" -> "`id` に対応する意味情報が一致するまで待つ";
            case "assertSemantic" -> "`id` に対応する意味情報を即時照合する";
            case "clickSemantic" -> "`id` に対応する意味情報を照合してクリックする";
            case "goto" -> "整数座標 `x`, `y`, `z` まで歩き、到着をサーバーで確認する";
            case "markEvents" -> "`side` の最新イベント連番を保存する";
            case "waitForEvent" -> "`type` が該当するイベントを待つ";
            case "assertEvent" -> "`type` が該当するイベントを即時照合する";
            case "look" -> "`yaw`, `pitch` で視線を変える";
            case "move" -> "`direction` に `distance` または `ticks` を指定して移動する";
            case "interact" -> "`target` のブロックまたは個体を右クリックする";
            case "place" -> "`x`, `y`, `z` に設置する。任意で `face` と `block` を指定する";
            case "dig" -> "`x`, `y`, `z` を採掘する。任意で `face` を指定する";
            case "attack" -> "`entity` または `entityId` で指定した個体を攻撃する";
            case "give" -> "`item` を付与する。`count` は既定で 1、`slot` は空きスロット";
            case "teleport" -> "`x`, `y`, `z` に移動する。`yaw`, `pitch` の省略時は向きを保つ";
            case "observe" -> "`target` のブロック、個体、手持ちの状態が一致するまで待つ";
            case "mouse" -> "`mode` と `button` に従ってマウスを操作する";
            case "frame" -> "`op` は pause / step / status / resume。pause は `autoResumeMs` を指定可能";
            case "resize" -> "`width`, `height`, `guiScale` を変更し反映を待つ";
            case "waitFrames" -> "`frames` 回の描画を待つ";
            case "logs" -> "`level`, `mod`, `limit`, `raw` でログの抽出条件を指定する";
            case "bench" -> "`frames` 回の描画間隔を測る";
            case "command" -> "サーバーで `command` を実行する。`allowFailure: true` で失敗を許容する";
            case "assertState" -> "`client` または `server` の状態を即時照合する";
            case "expectScreenshot" -> "`name` の基準画像と比較する";
            default -> throw new IllegalStateException("Missing description for action: " + action);
        };
    }
}
