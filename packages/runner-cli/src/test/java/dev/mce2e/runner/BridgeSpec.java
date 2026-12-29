package dev.mce2e.runner;

import dev.mce2e.protocol.Api;
import dev.mce2e.protocol.Protocol;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class BridgeSpec {
    private static final String PROTOCOL = "packages/protocol/src/main/java/dev/mce2e/protocol/";
    private static final String CLIENT = "packages/agent-client/src/main/java/dev/mce2e/client/";
    private static final String SERVER = "packages/agent-server/src/main/java/dev/mce2e/server/";

    private static final List<String> ROUTE_SOURCES = List.of(
            CLIENT + "ClientBridge", CLIENT + "ui/UiActions", CLIENT + "observation/FrameControl",
            CLIENT + "observation/Observation", CLIENT + "recording/VideoRecorder", SERVER + "ServerBridge");

    static String render(Path root) throws IOException {
        String http = Files.readString(root.resolve(PROTOCOL + "http/BridgeHttpServer.java"));
        String events = Files.readString(root.resolve(PROTOCOL + "event/EventBuffer.java"));
        StringBuilder out = new StringBuilder("## ブリッジとイベント\n\n");
        out.append("[プロトコル](../").append(PROTOCOL).append("Protocol.java) バージョン `")
                .append(Protocol.VERSION).append("`。接続先は `").append(Protocol.HOST)
                .append("`、認証ヘッダーは `").append(Protocol.AUTH_HEADER).append(": ")
                .append(Protocol.AUTH_PREFIX).append("<token>`。\n\n");
        out.append("| 側 | ポート | トークン | 発見用ファイル | ゲームスレッドの既定待ち時間（ms） |\n")
                .append("|---|---|---|---|---:|\n");
        settings(out, "client", Protocol.ENV_CLIENT_PREFIX, Protocol.CLIENT_DISCOVERY_FILE, Protocol.CLIENT_TIMEOUT_MS);
        settings(out, "server", Protocol.ENV_SERVER_PREFIX, Protocol.SERVER_DISCOVERY_FILE, Protocol.SERVER_TIMEOUT_MS);
        out.append("\nPOST 本文の上限は `").append(Protocol.MAX_BODY_BYTES)
                .append("` バイト、スクリーンショットの PNG の上限は `").append(Protocol.MAX_SCREENSHOT_BYTES)
                .append("` バイト。撮影の待ち時間は `").append(Protocol.SCREENSHOT_TIMEOUT_MS).append("` ms。\n\n");

        out.append("### HTTP ルート一覧\n\n| 登録元 | 対象 | メソッドとパス |\n|---|---|---|\n");
        routes(out, PROTOCOL + "http/BridgeHttpServer", "共通", http);
        routes(out, PROTOCOL + "event/EventRoutes", "共通", Files.readString(root.resolve(PROTOCOL + "event/EventRoutes.java")));
        for (String name : ROUTE_SOURCES) {
            routes(out, name, name.startsWith(CLIENT) ? "client" : "server", Files.readString(root.resolve(name + ".java")));
        }

        out.append("\n### 状態レスポンス\n\n[API](../").append(PROTOCOL).append("Api.java) の型とフィールド名を示す。")
                .append("`ClientState` と `ServerState` は各側の `GET /state` の `data` に入る。\n\n")
                .append("| 型 | フィールド（Java 型と名前） |\n|---|---|\n");
        for (var type : List.of(Api.Success.class, Api.Failure.class, Api.Error.class, Api.Health.class,
                Api.ClientState.class, Api.ServerState.class, Api.PlayerInfo.class, Api.TimeInfo.class,
                Api.WeatherInfo.class, Api.SpawnPoint.class)) {
            String fields = Arrays.stream(type.getRecordComponents())
                    .map(field -> "`" + field.getGenericType().getTypeName().replace("java.lang.", "")
                            .replace("java.util.", "").replace(Api.class.getName() + "$", "") + " " + field.getName() + "`")
                    .collect(Collectors.joining("、"));
            out.append("| `").append(type.getSimpleName()).append("` | ").append(fields).append(" |\n");
        }

        out.append("\n### 組み込みイベント\n\n| 発行元 | `type` | `data` のキー |\n|---|---|---|\n");
        eventTypes(out, root, CLIENT + "event/ClientEventSink");
        eventTypes(out, root, SERVER + "event/ServerEventSink");
        eventTypes(out, root, SERVER + "mixin/GameTestInfoMixin");
        String limit = capture(events, "number[(]body, \"limit\", ([0-9, ]+)[)]");
        String[] bounds = limit.split(", ");
        if (bounds.length != 3) throw new IOException("GameEvents: invalid limit " + limit);
        out.append("\n### イベントの上限\n\n[GameEvents](../").append(PROTOCOL).append("GameEvents.java) は各側で最大 `")
                .append(constant(events, "CAPACITY")).append("` 件、種類と JSON データを合わせて `")
                .append(constant(events, "CHAR_BUDGET")).append("` 文字まで保持する。種類は空白だけの値を除き 1～")
                .append(capture(events, "type[.]length[(][)] > ([0-9_]+)")).append(" 文字。データが JSON で ")
                .append(capture(events, "if [(]chars > ([0-9_]+)")).append(" 文字を超えると `{\"truncated\":true}` に置き換える。")
                .append("`POST /events` の `limit` は ").append(bounds[1]).append("～").append(bounds[2])
                .append(" 件（既定 ").append(bounds[0]).append(" 件）。\n");
        return out.toString();
    }

    private static void routes(StringBuilder out, String name, String side, String source) throws IOException {
        Pattern route = Pattern.compile("register[(]\"([A-Z]+)\", \"(/[^\"]+)\",");
        var entries = new TreeSet<String>();
        for (String line : source.lines().toList()) {
            if (line.contains("GameEvents.register(") || ROUTE_SOURCES.stream()
                    .anyMatch(path -> line.contains(path.substring(path.lastIndexOf('/') + 1) + ".register("))) continue;
            if (!line.stripLeading().matches("(?:\\w+[.])?register\\s*[(].*")) continue;
            Matcher m = route.matcher(line);
            if (!m.find()) throw new IOException(name + ": unknown route: " + line);
            entries.add("`" + m.group(1) + " " + m.group(2) + "`");
        }
        if (entries.isEmpty()) throw new IOException(name + ": no routes");
        out.append("| ").append(link(name)).append(" | ").append(side).append(" | ").append(String.join("、", entries)).append(" |\n");
    }

    private static void eventTypes(StringBuilder out, Path root, String name) throws IOException {
        String source = Files.readString(root.resolve(name + ".java"));
        Matcher emission = Pattern.compile("GameEvents[.]emit(?:Client)?\\s*[(]([^;]+);").matcher(source);
        Map<String, String> types = new LinkedHashMap<>();
        while (emission.find()) {
            String call = emission.group(1);
            String type = capture(call, "^([^,]+), Map[.]of[(]");
            String keys = Pattern.compile("\"([^\"]+)\"\\s*,").matcher(call.substring(type.length())).results()
                    .map(m -> "`" + m.group(1) + "`").collect(Collectors.joining("、"));
            if (keys.isEmpty() && !call.contains("Map.of()")) throw new IOException(name + ": invalid payload " + call);
            if (type.equals("type")) {
                Matcher block = Pattern.compile("\\bblock\\s*[(]\\s*\"([^\"]+)\"\\s*,").matcher(source);
                if (!block.find()) throw new IOException(name + ": no block events");
                do { types.put(block.group(1), keys); } while (block.find());
            } else {
                String event = capture(type, "^\"([^\"]+)\"$");
                if (!keys.equals(types.getOrDefault(event, keys))) throw new IOException(name + ": conflicting keys for " + event);
                types.put(event, keys);
            }
        }
        if (types.isEmpty()) throw new IOException(name + ": no events");
        types.forEach((type, keys) -> out.append("| ").append(link(name)).append(" | `").append(type)
                .append("` | ").append(keys.isEmpty() ? "なし" : keys).append(" |\n"));
    }

    private static String link(String name) {
        return "[" + name.substring(name.lastIndexOf('/') + 1) + "](../" + name + ".java)";
    }

    private static void settings(StringBuilder out, String side, String prefix, String file, long timeout) {
        out.append("| %s | `%s_PORT` | `%s_TOKEN` | `%s` | %s |\n".formatted(side, prefix, prefix, file, timeout));
    }

    private static long constant(String source, String name) throws IOException {
        String value = capture(source, "\\b" + name + " = ([^;]+);");
        long result = 1;
        for (String factor : value.split("[*]", -1)) {
            result = Math.multiplyExact(result, Long.parseLong(factor.strip().replace("_", "")));
        }
        return result;
    }

    private static String capture(String source, String regex) throws IOException {
        Matcher matcher = Pattern.compile(regex).matcher(source);
        if (!matcher.find()) throw new IOException("BridgeSpec: missing " + regex);
        return matcher.group(1);
    }
}
