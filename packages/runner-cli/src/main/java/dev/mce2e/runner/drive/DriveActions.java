package dev.mce2e.runner.drive;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce2e.protocol.Protocol;
import dev.mce2e.protocol.snapshot.ShotOptions;
import dev.mce2e.protocol.snapshot.SnapshotDiff.Rect;
import dev.mce2e.runner.execution.ConditionPoller;
import dev.mce2e.runner.execution.JsonMatcher;
import dev.mce2e.runner.execution.StepFailure;
import dev.mce2e.runner.execution.TickRecording;
import dev.mce2e.runner.fixture.FixtureSetup;
import dev.mce2e.runner.runtime.BridgeClient.Screenshot;
import dev.mce2e.runner.runtime.BridgeClient;
import dev.mce2e.scenario.fixture.FixtureFormatException;
import dev.mce2e.scenario.fixture.WorldFixture;
import dev.mce2e.scenario.fixture.WorldFixtureParser;
import dev.mce2e.scenario.parser.ActionValidator;
import dev.mce2e.scenario.parser.ScenarioFormatException;
import dev.mce2e.scenario.step.ElementSelector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class DriveActions {
    private static final int MAX_INPUT_TICKS = 400;

    private DriveActions() {}

    static Map<String, String> usage() {
        Map<String, String> usage = new LinkedHashMap<>();
        usage.put("pages", "--sprite 次ページの画像ID。先頭から最終ページまで進み、ページ別と合計のアイテム件数、素材別の推定件数とその他の GUI 描画件数を返す。");
        usage.put("infer", "セレクタなしで画面全体を読む。--kind / --sprite / --material / --fluid / --item / --inventory / --accepts / --narration / --type / --background / --cell / --count / --page / --slot / --label-key / --text / --id / --path / --x と --y で絞る。--op read|hover|click（既定 read）。--all で全一致、--index で 0 始まりの候補、--center で描画領域の中心を操作。");
        usage.put("read", "サーバーの状態を読む。--target player|world|blockEntity|entity|recipe|gametest。recipe は --recipe 登録ID（--input にクラフト入力 JSON）または --item 完成品ID。blockEntity は --x --y --z、entity は --entity minecraft:cow または --entity-id 数値を指定。--player でプレイヤーを指定でき、world, blockEntity, entity の対象では --dimension も指定できる。任意の上限は --max-bytes、--max-depth、--max-nodes。--fields は互換用で結果を絞らない。");
        usage.put("stream", "--out 新規 trace.json [--side both|client|server] [--source both|events|logs] [--after 連番]。記録時間は --timeout-ms。");
        usage.put("frame", "--op pause|step|resume|status。pause は --auto-resume-ms も指定できる。");
        usage.put("resize", "--width 幅 --height 高さ --gui-scale 倍率。反映後の実測値を返す。");
        usage.put("inspect", "サーバーの公開状態を取得。`drive inspect --x 0 --y 100 --z 2`");
        usage.put("operate", "`drive operate --id slider --op set --amount 4`。scroll は相対量、drag は --target ID、click は引数なし。");
        usage.put("semantic", "Mod の意味情報を ID で読む。`drive semantic --id power`。操作は `drive click --id power`。");
        usage.put("record", "`drive record --mode start --name demo --fps 10` → `drive record --mode frames --frames 5` → `drive record --mode stop`。frames または ticks で取り込む。");
        usage.put("events", "連番の差分を取得。`drive events --side server --after 0 --type block_place --limit 50`。次回は next を after に渡す。dropped > 0 は欠落。直近は `drive events --tail --limit 10`。");
        usage.put("goto", "足元の整数座標まで歩き、サーバーで着地を確認。例: `drive goto --x 6 --y 100 --z 1 --timeout-ms 15000`。画面を閉じて使う。失敗時は data.reason を確認。");
        usage.put("state", "状態を取得する。例: `drive state` / `drive state --side server`");
        usage.put("screen", "画面の要素ツリーを取得する。例: `drive screen`");
        usage.put("click", "path、label、label-key のいずれかでクリックする。例: `drive click --label-key menu.options`");
        usage.put("text", "click と同じ方法で入力欄を選び、文字を入力する。例: `drive text --path screen/0 --text hello`");
        usage.put("key", "キーを押す。例: `drive key --key escape` / `drive key --key w --mode hold --ticks 5`。"
                + "フォーカス中の入力欄に文字を送るには `drive key --key type --text 'iron ore'`（press のみ）。");
        usage.put("mouse", "GUI 座標でクリックやドラッグ。例: `drive mouse --button left --x 100 --y 50`。ドラッグは --mode drag と --points 配列を指定。座標を省いたクリックは照準に向けて行う。");
        usage.put("look", "視点を角度で指定する。例: `drive look --yaw 90 --pitch 30`");
        usage.put("move", "方向と距離または tick 数を指定して移動する。例: `drive move --direction forward --distance 2`");
        usage.put("interact", "ブロックまたは個体を右クリックする。例: `drive interact --target block --x 7 --y 99 --z -6`");
        usage.put("place", "手持ちのブロックを設置する。例: `drive place --x 8 --y 100 --z -6 --face up --block minecraft:stone`");
        usage.put("dig", "ブロックを掘る。例: `drive dig --x 8 --y 100 --z -6`");
        usage.put("attack", "種類または ID で個体を選んで攻撃する。例: `drive attack --entity minecraft:zombie`");
        usage.put("give", "アイテムを渡す。例: `drive give --item minecraft:stone --count 2 --slot 0`");
        usage.put("teleport", "プレイヤーを移動する。例: `drive teleport --x 7.5 --y 100 --z -5.5`");
        usage.put("observe", "手持ち、ブロック、個体の現状を読む。例: `drive observe --target hand` / `drive observe --target entity --entity-id 12`");
        usage.put("command", "サーバーでコマンドを実行する。例: `drive command --command 'time set day'`");
        usage.put("wait", "指定した状態またはフレーム数を待つ。例: `drive wait --client '{\"inWorld\":true}' --server '{\"tickFrozen\":true}' --timeout-ms 30000` / `drive wait --frames 3`");
        usage.put("shot", "PNG を保存する。--stage " + String.join("|", ShotOptions.STAGES)
                + "、--region x,y,width,height（画素）。例: `drive shot --out artifacts/view.png --settle-frames 2 --freeze-panorama`");
        usage.put("logs", "クライアントログを絞り込む。上限は 4096 件。--raw は機密情報を含む可能性がある。例: `drive logs --level WARN --limit 20`");
        usage.put("bench", "指定フレーム数の描画性能を測る。例: `drive bench --frames 60 --timeout-ms 30000`");
        usage.put("fixture", "現在のワールドに runtime を適用する。例: `drive fixture --file packages/scenario/worlds/definitions/drive-runtime.json`");
        usage.put("packs", "読み込み済みパックを取得する。例: `drive packs` / `drive packs --side server`");
        return usage;
    }

    static JsonObject execute(String verb, JsonObject args, BridgeClient client, BridgeClient server, Path root) throws IOException {
        JsonObject body = args.deepCopy();
        int timeout = switch (verb) {
            case "wait", "fixture", "key", "mouse", "move", "dig" -> 30_000;
            case "record" -> 60_000;
            case "shot" -> 20_000;
            case "command", "goto" -> 15_000;
            default -> 10_000;
        };
        if (body.has("timeoutMs")) {
            timeout = integer(body, "timeoutMs", 1, 120_000);
            body.remove("timeoutMs");
        }
        switch (verb) {
            case "stream" -> {
                return DriveStream.execute(body, client, server, root, timeout);
            }
            case "resize", "frame" -> {
                try {
                    ActionValidator.validateDisplay(verb, body, "drive " + verb);
                } catch (ScenarioFormatException e) {
                    throw new IllegalArgumentException(e.getMessage(), e);
                }
                return require(client, "client").postData("/" + verb, body, timeout);
            }
            case "pages" -> {
                only(body, "sprite");
                return PageScan.count(require(client, "client"), string(body, "sprite"), timeout);
            }
            case "read", "infer" -> {
                boolean read = verb.equals("read");
                try {
                    if (read) {
                        ActionValidator.validateRead(body, "drive read");
                    } else {
                        ActionValidator.validateInfer(body, "drive infer");
                    }
                } catch (ScenarioFormatException e) {
                    throw new IllegalArgumentException(e.getMessage(), e);
                }
                return (read ? require(server, "server") : require(client, "client")).postData("/" + verb, body, timeout);
            }
            case "inspect" -> {
                only(body, "x", "y", "z");
                for (String axis : List.of("x", "y", "z")) {
                    integer(body, axis, Integer.MIN_VALUE, Integer.MAX_VALUE);
                }
                return require(server, "server").postData("/inspect", body, timeout);
            }
            case "operate" -> {
                string(body, "id");
                switch (string(body, "op")) {
                    case "set", "scroll" -> {
                        only(body, "id", "op", "amount");
                        integer(body, "amount", Integer.MIN_VALUE, Integer.MAX_VALUE);
                    }
                    case "drag" -> {
                        only(body, "id", "op", "target");
                        string(body, "target");
                    }
                    case "click" -> only(body, "id", "op");
                    default -> throw new IllegalArgumentException("Expected click, set, drag or scroll");
                }
                return require(client, "client").postData("/semantic", body, timeout);
            }
            case "semantic" -> {
                only(body, "id");
                string(body, "id");
                return require(client, "client").postData("/semantic", body, timeout);
            }
            case "record" -> {
                switch (string(body, "mode")) {
                    case "start" -> {
                        only(body, "mode", "name", "fps");
                        if (!string(body, "name").matches("[a-zA-Z0-9_-]{1,64}")) {
                            throw new IllegalArgumentException("Invalid recording name");
                        }
                        if (body.has("fps")) {
                            integer(body, "fps", 1, 60);
                        }
                    }
                    case "frames" -> {
                        only(body, "mode", "frames", "settleFrames", "freezePanorama");
                        integer(body, "frames", 1, 120);
                    }
                    case "ticks" -> {
                        only(body, "mode", "frames", "x", "y", "z", "field", "id", "settleFrames");
                        string(body, "field");
                        string(body, "id");
                        for (String axis : List.of("x", "y", "z")) {
                            integer(body, axis, Integer.MIN_VALUE, Integer.MAX_VALUE);
                        }
                        integer(body, "frames", 1, 120);
                        if (body.has("settleFrames")) {
                            integer(body, "settleFrames", 0, Protocol.MAX_SETTLE_FRAMES);
                        }
                        return TickRecording.capture(require(client, "client"), require(server, "server"), body, timeout);
                    }
                    case "stop" -> only(body, "mode");
                    default -> throw new IllegalArgumentException("Expected start, frames, ticks or stop");
                }
                return require(client, "client").postData("/record", body, timeout);
            }
            case "events" -> {
                only(body, "side", "after", "type", "limit", "tail");
                String side = body.has("side") ? body.remove("side").getAsString() : client == null ? "server" : "client";
                choice("side", side, "client", "server");
                if (body.has("limit")) {
                    integer(body, "limit", 1, 512);
                }
                if (body.has("after")) {
                    number(body, "after");
                    try {
                        if (body.get("after").getAsBigDecimal().longValueExact() < 0) {
                            throw new IllegalArgumentException("Negative --after");
                        }
                    } catch (ArithmeticException e) {
                        throw new IllegalArgumentException("Expected a 64-bit integer for --after", e);
                    }
                }
                if (body.has("tail") && (body.has("type") || body.has("after"))) {
                    throw new IllegalArgumentException("--tail excludes --type and --after");
                }
                return require(side.equals("server") ? server : client, side).postData("/events", body, timeout);
            }
            case "goto" -> {
                only(body, "x", "y", "z");
                for (String axis : List.of("x", "y", "z")) {
                    integer(body, axis, Integer.MIN_VALUE, Integer.MAX_VALUE);
                }
                body.addProperty("timeoutMs", timeout);
                return require(client, "client").postData("/goto", body, timeout + 12000L);
            }
            case "state", "packs" -> {
                only(body, "side");
                String side = body.has("side") ? string(body, "side") : client == null ? "server" : "client";
                return switch (side) {
                    case "client" -> require(client, side).getData("/" + verb, timeout);
                    case "server" -> require(server, side).getData("/" + verb, timeout);
                    default -> throw new IllegalArgumentException("--side must be client or server");
                };
            }
            case "screen" -> {
                only(body);
                return require(client, "client").getData("/screen", timeout);
            }
            case "shot" -> {
                only(body, "out", "settleFrames", "freezePanorama", "stage", "region");
                ShotOptions options = ShotOptions.parse(body);
                Path output = root.resolve(string(body, "out")).toAbsolutePath().normalize();
                if (output.getFileName() == null || !output.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
                    throw new IllegalArgumentException("--out requires a .png file");
                }
                body.remove("out");
                if (body.has("settleFrames")) {
                    integer(body, "settleFrames", 0, Protocol.MAX_SETTLE_FRAMES);
                }
                Screenshot screenshot = require(client, "client").postScreenshot(body, timeout);
                String stage = screenshot.header("x-mce2e-stage");
                boolean needsStage = body.has("stage") || body.has("region");
                if (stage == null ? needsStage : !stage.equals(options.stage())) {
                    throw new IOException("Client did not confirm the requested capture stage");
                }
                JsonObject result = new JsonObject();
                result.addProperty("path", output.toString());
                result.addProperty("bytes", screenshot.png().length);
                if (stage != null) {
                    result.addProperty("stage", stage);
                    int width = Integer.parseInt(screenshot.header("x-mce2e-width"));
                    int height = Integer.parseInt(screenshot.header("x-mce2e-height"));
                    Rect box = options.region();
                    if (box != null && (box.width() != width || box.height() != height
                            || box.x() != Integer.parseInt(screenshot.header("x-mce2e-region-x"))
                            || box.y() != Integer.parseInt(screenshot.header("x-mce2e-region-y")))) {
                        throw new IOException("Client did not confirm the requested capture region");
                    }
                    result.addProperty("width", width);
                    result.addProperty("height", height);
                    if (box != null) {
                        result.add("region", body.get("region"));
                    }
                }
                Files.createDirectories(output.getParent());
                if ("all".equals(stage)) {
                    ShotBundle.save(output, screenshot.png(), result);
                } else {
                    Files.write(output, screenshot.png(), java.nio.file.StandardOpenOption.CREATE_NEW);
                }
                return result;
            }
            case "fixture" -> {
                only(body, "file");
                try {
                    WorldFixture fixture = WorldFixtureParser.parse(root.resolve(string(body, "file")));
                    if (fixture.runtime() != null && (!fixture.runtime().dataPacks().isEmpty()
                            || !fixture.runtime().resourcePacks().isEmpty())) {
                        throw new IllegalArgumentException("Packs require drive start --fixture");
                    }
                    JsonObject request = FixtureSetup.buildApplyRequest(fixture.runtime(), null);
                    if (request.isEmpty()) {
                        throw new IllegalArgumentException("No applicable fixture runtime settings");
                    }
                    return require(server, "server").postData("/fixture/apply", request, timeout);
                } catch (FixtureFormatException e) {
                    throw new IllegalArgumentException(e.getMessage(), e);
                }
            }
            case "command" -> {
                only(body, "command");
                string(body, "command");
                return require(server, "server").postData("/command", body, timeout);
            }
            case "wait", "bench" -> {
                if (verb.equals("wait") && !body.has("frames")) {
                    return waitForState(body, client, server, timeout);
                }
                only(body, "frames");
                integer(body, "frames", 1, 10_000);
                body.addProperty("timeoutMs", timeout);
                String path = verb.equals("wait") ? "/waitFrames" : "/bench";
                return require(client, "client").postData(path, body, timeout + 2_000L);
            }
            case "logs" -> {
                only(body, "level", "mod", "limit", "raw");
                if (body.has("raw") && (!body.get("raw").isJsonPrimitive() || !body.getAsJsonPrimitive("raw").isBoolean())) {
                    throw new IllegalArgumentException("Expected boolean --raw");
                }
                if (body.has("level")) {
                    choice("level", string(body, "level").toUpperCase(Locale.ROOT),
                            "TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL");
                }
                if (body.has("limit")) {
                    integer(body, "limit", 1, 4096);
                }
            }
            case "click", "text" -> {
                if (verb.equals("click") && body.has("id")) {
                    only(body, "id");
                    string(body, "id");
                    return require(client, "client").postData("/click", body, timeout);
                }
                if (verb.equals("text")) {
                    only(body, "path", "label", "labelKey", "text");
                    if (!body.has("text")) {
                        throw new IllegalArgumentException("Missing --text");
                    }
                } else {
                    only(body, "path", "label", "labelKey");
                }
                new ElementSelector(optional(body, "path"), optional(body, "label"), optional(body, "labelKey"));
            }
            case "key", "mouse" -> {
                validateInput(verb, body);
                body.addProperty("timeoutMs", timeout);
                return require(client, "client").postData("/" + verb, body, timeout + 2_000L);
            }
            case "observe" -> validateTarget(verb, body);
            case "look", "move", "interact", "place", "dig", "attack", "give", "teleport" -> {
                validateGameplay(verb, body);
                body.addProperty("action", verb);
                if (server != null && (verb.equals("give") || verb.equals("teleport"))) {
                    return server.postData("/gameplay", body, timeout);
                }
                if (verb.equals("move") || verb.equals("dig")) {
                    body.addProperty("timeoutMs", timeout);
                    return require(client, "client").postData("/gameplay", body, timeout + 2_000L);
                }
                return require(client, "client").postData("/gameplay", body, timeout);
            }
            default -> throw new IllegalArgumentException("Unknown drive action: " + verb);
        }
        return require(client, "client").postData("/" + verb, body, timeout);
    }

    private static JsonObject waitForState(JsonObject expected, BridgeClient client, BridgeClient server, int timeout) {
        only(expected, "client", "server");
        if (expected.isEmpty()) {
            throw new IllegalArgumentException("wait requires --client, --server or --frames");
        }
        Map<String, BridgeClient> bridges = new LinkedHashMap<>();
        for (String side : expected.keySet()) {
            if (!expected.get(side).isJsonObject()) {
                throw new IllegalArgumentException("--" + side + " requires a JSON object");
            }
            bridges.put(side, require(side.equals("client") ? client : server, side));
        }
        JsonObject actual = new JsonObject();
        ConditionPoller.await("state " + expected, timeout, () -> {
            bridges.forEach((side, bridge) -> actual.add(side, bridge.getData("/state", timeout)));
            return JsonMatcher.matches(expected, actual);
        });
        return actual;
    }

    private static void validateInput(String verb, JsonObject body) {
        boolean mouse = verb.equals("mouse");
        String mode = optional(body, "mode");
        if (mouse) {
            only(body, "button", "x", "y", "mode", "ticks", "modifiers", "points");
            if (body.has("points") && !"drag".equals(mode)) {
                throw new IllegalArgumentException("--points requires --mode drag");
            }
            if (body.has("button")) {
                choice("button", string(body, "button"), "left", "middle", "right");
            }
            if (body.has("x") || body.has("y") || "drag".equals(mode)) {
                validatePosition(body);
            }
        } else {
            only(body, "key", "text", "repeat", "mode", "ticks", "modifiers");
            try {
                ActionValidator.validateKey(body, "drive key");
            } catch (ScenarioFormatException e) {
                throw new IllegalArgumentException(e.getMessage(), e);
            }
        }
        if (body.has("modifiers")) {
            if (!body.get("modifiers").isJsonArray()) {
                throw new IllegalArgumentException("--modifiers requires an array");
            }
            for (JsonElement item : body.getAsJsonArray("modifiers")) {
                if (!item.isJsonPrimitive()) {
                    throw new IllegalArgumentException("Invalid modifier");
                }
                choice("modifier", item.getAsString().toLowerCase(Locale.ROOT), "shift", "ctrl", "control", "alt", "super", "meta");
            }
        }
        if (mouse && "drag".equals(mode)) {
            if (!body.has("points") || !body.get("points").isJsonArray()) {
                throw new IllegalArgumentException("Expected --points array");
            }
            JsonArray points = body.getAsJsonArray("points");
            int ticks = body.has("ticks") ? integer(body, "ticks", 1, MAX_INPUT_TICKS) : 1;
            if (points.size() < 1 || points.size() > MAX_INPUT_TICKS / ticks) {
                throw new IllegalArgumentException("Expected 1.." + MAX_INPUT_TICKS + " ticks across all points");
            }
            for (JsonElement point : points) {
                if (!point.isJsonObject()) {
                    throw new IllegalArgumentException("Expected a point with x and y");
                }
                only(point.getAsJsonObject(), "x", "y");
                validatePosition(point.getAsJsonObject());
            }
        } else if ("hold".equals(mode)) {
            integer(body, "ticks", 1, MAX_INPUT_TICKS);
        } else {
            if (body.has("ticks")) {
                throw new IllegalArgumentException("--ticks requires --mode hold or drag");
            }
            if (mode != null && !(mouse && mode.equals("click"))) {
                choice("mode", mode, "press", "release");
            }
        }
    }

    private static void validatePosition(JsonObject point) {
        if (number(point, "x") < 0 || number(point, "y") < 0) {
            throw new IllegalArgumentException("Negative mouse position");
        }
    }

    private static void validateGameplay(String verb, JsonObject body) {
        switch (verb) {
            case "look", "teleport" -> {
                boolean look = verb.equals("look");
                if (look) {
                    only(body, "yaw", "pitch");
                } else {
                    only(body, "x", "y", "z", "yaw", "pitch");
                    for (String axis : List.of("x", "y", "z")) {
                        number(body, axis);
                    }
                }
                if ((look || body.has("yaw")) && !Float.isFinite((float) number(body, "yaw"))) {
                    throw new IllegalArgumentException("Invalid yaw");
                }
                if ((look || body.has("pitch")) && Math.abs(number(body, "pitch")) > 90) {
                    throw new IllegalArgumentException("Invalid pitch");
                }
            }
            case "move" -> {
                only(body, "direction", "distance", "ticks");
                choice("direction", string(body, "direction"), "forward", "back", "left", "right");
                if (body.has("ticks") || !body.has("distance")) {
                    integer(body, "ticks", 1, MAX_INPUT_TICKS);
                }
                if (body.has("distance")) {
                    double distance = number(body, "distance");
                    if (distance <= 0) {
                        throw new IllegalArgumentException("Expected positive distance");
                    }
                }
            }
            case "give" -> {
                only(body, "item", "count", "slot");
                string(body, "item");
                if (body.has("count")) {
                    integer(body, "count", 1, Integer.MAX_VALUE);
                }
                if (body.has("slot")) {
                    integer(body, "slot", 0, 35);
                }
            }
            default -> validateTarget(verb, body);
        }
    }

    private static void validateTarget(String verb, JsonObject body) {
        String target = switch (verb) {
            case "attack" -> "entity";
            case "dig", "place" -> "block";
            default -> string(body, "target");
        };
        switch (target) {
            case "hand" -> {
                if (!verb.equals("observe")) {
                    throw new IllegalArgumentException("hand requires observe");
                }
                only(body, "target");
            }
            case "entity" -> {
                if (verb.equals("attack")) {
                    only(body, "entity", "entityId");
                } else {
                    only(body, "target", "entity", "entityId");
                }
                if (body.has("entity") || !body.has("entityId")) {
                    string(body, "entity");
                }
                if (body.has("entityId")) {
                    integer(body, "entityId", Integer.MIN_VALUE, Integer.MAX_VALUE);
                }
            }
            case "block" -> {
                switch (verb) {
                    case "place" -> only(body, "x", "y", "z", "face", "block");
                    case "dig" -> only(body, "x", "y", "z", "face");
                    case "interact" -> only(body, "target", "x", "y", "z", "face");
                    default -> only(body, "target", "x", "y", "z");
                }
                for (String axis : List.of("x", "y", "z")) {
                    integer(body, axis, Integer.MIN_VALUE, Integer.MAX_VALUE);
                }
                if (body.has("face")) {
                    choice("face", string(body, "face"), "up", "down", "north", "south", "east", "west");
                }
            }
            default -> throw new IllegalArgumentException("Invalid target: " + target);
        }
    }

    private static BridgeClient require(BridgeClient bridge, String side) {
        if (bridge == null) {
            throw new StepFailure(side + " bridge is unavailable", null, null, null);
        }
        return bridge;
    }

    private static void only(JsonObject body, String... names) {
        List<String> allowed = List.of(names);
        for (String key : body.keySet()) {
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException("Unexpected argument: " + key);
            }
        }
    }

    private static void choice(String key, String value, String... options) {
        if (!List.of(options).contains(value)) {
            throw new IllegalArgumentException("Invalid " + key + ": " + value);
        }
    }

    private static String optional(JsonObject body, String name) {
        return body.has(name) ? string(body, name) : null;
    }

    private static String string(JsonObject body, String name) {
        JsonElement value = body.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank()) {
            throw new IllegalArgumentException("Expected non-empty string: " + name);
        }
        return value.getAsString();
    }

    private static double number(JsonObject body, String name) {
        JsonElement value = body.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber() || !Double.isFinite(value.getAsDouble())) {
            throw new IllegalArgumentException("Expected finite number: " + name);
        }
        return value.getAsDouble();
    }

    private static int integer(JsonObject body, String name, int min, int max) {
        double value = number(body, name);
        if (value != (int) value || value < min || value > max) {
            throw new IllegalArgumentException("Expected integer " + min + ".." + max + ": " + name);
        }
        return (int) value;
    }
}
