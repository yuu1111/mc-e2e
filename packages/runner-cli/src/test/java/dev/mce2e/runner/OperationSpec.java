package dev.mce2e.runner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

final class OperationSpec {
    private static final String CLIENT = "agent-client/src/main/java/dev/mce2e/client/";

    static String render(Path root) throws IOException {
        Path packages = root.resolve("packages");
        Source input = new Source(packages, CLIENT + "input/GameInput");
        Source game = new Source(packages, CLIENT + "input/Gameplay");
        Source nav = new Source(packages, CLIENT + "input/Navigation");
        Source observation = new Source(packages, CLIENT + "observation/Observation");
        Source logs = new Source(packages, CLIENT + "observation/ClientLogs");
        Source video = new Source(packages, CLIENT + "recording/VideoRecorder");
        Source ticks = new Source(packages, "runner-cli/src/main/java/dev/mce2e/runner/execution/TickRecording");
        Source protocol = new Source(packages, "protocol/src/main/java/dev/mce2e/protocol/Protocol");
        Source nbt = new Source(packages, "agent-server/src/main/java/dev/mce2e/server/read/NbtProjection");
        String maxTicks = input.value("MAX_TICKS = #;");
        String settle = protocol.value("MAX_SETTLE_FRAMES = #;");
        return """
                ## 操作・観測の既定値と上限

                | 項目 | 既定値 | 指定範囲・上限 |
                | --- | ---: | --- |
                | `key` / `mouse` の `hold`、`move` の `ticks`、連続採掘 | — | 1～%s tick |
                | `mouse` の `drag`：点間の `ticks` | %s | 1 以上、始点を除く点数 × `ticks` は %s 以下 |
                | `move` で `distance` だけを指定したときの制限時間 | %s | tick |
                | `place` / `dig` の結果確認 | — | 最大 %s tick |
                | `attack` のダメージ確認 | — | 最大 %s tick |
                | `goto` の探索地点数 / 各経由点への移動 | — | %s 地点 / %s tick |
                | `goto` の `timeoutMs` | %s | %s ms |
                | `waitFrames` / `bench` の `frames` | 必須 | 1～%s 枚 |
                | `waitFrames` / `bench` の HTTP `timeoutMs` | %s |
                | `logs` の `limit` | %s |
                | `logs` の読み取り範囲 | — | 末尾 %s バイト |
                | `logs` の `level` / `mod` の長さ | — | 各 1～%s 文字 |
                | `logs` で `raw:false` のときの各文字列 | — | %s 文字を超えた分を `…` に置換 |
                | `read` の `maxBytes`（`--max-bytes`） | %s |
                | `read` の `maxDepth`（`--max-depth`） | %s |
                | `read` の `maxNodes`（`--max-nodes`） | %s |
                | `record` の `fps` | %s |
                | `record` の `frames` | 必須 | 1 回 %s 枚、累計 %s 枚まで |
                | `record` の `settleFrames` | `frames`: %s、`ticks`: %s | 0～%s 枚 |
                """.formatted(
                maxTicks, input.value("number(body, \"ticks\") : #;"), maxTicks,
                game.format("Math.ceil(distance * #), #, GameInput.MAX_TICKS)", "`ceil(distance × $1)` を $2～" + maxTicks + " に制限"),
                game.value("!matches && elapsed < #)"), game.value("!damaged && elapsed < # &&"),
                nav.value("MAX_VISITED = #;"), nav.value("++stepTicks > #)"),
                nav.value("integer(body, \"timeoutMs\") : #;"), nav.format("timeout < # || timeout > #)", "$1～$2"),
                observation.value("positiveInt(request, \"frames\", 1, #)"),
                observation.format("positiveInt(request, \"timeoutMs\", #, #)", "$1 | 1～$2 ms"),
                logs.format("positiveInt(request, \"limit\", #, #)", "$1 | 1～$2 件"),
                1L << Integer.parseInt(logs.value("MAX_BYTES = 1 << #;")),
                logs.value("getAsString().length() > #)"), logs.value("value.length() <= # ?"),
                nbt.limit("BYTES"), nbt.limit("DEPTH"), nbt.limit("NODES"),
                video.format("integer(request, \"fps\", #, #) : #;", "$3 | $1～$2"),
                video.format("integer(request, \"frames\", #, #)", "$1～$2"), video.value("hashes.size() + count > #)"),
                video.value("Protocol.MAX_SETTLE_FRAMES) : #;"), ticks.value("get(\"settleFrames\").getAsInt() : #);"), settle);
    }

    private record Source(String text, Path path) {
        Source(Path packages, String name) throws IOException {
            this(Files.readString(packages.resolve(name + ".java")), packages.resolve(name + ".java"));
        }

        String limit(String key) {
            return format("limit(request, " + key + ", #, #, #)", "$1 | $2～$3");
        }

        String value(String expression) {
            return format(expression, "$1");
        }

        String format(String expression, String replacement) {
            String regex = Pattern.quote(expression).replace("#", "\\E([0-9_]+)\\Q");
            var matches = Pattern.compile(regex).matcher(text);
            if (!matches.find()) throw new IllegalStateException(path + ": missing " + expression);
            String value = matches.group().replaceFirst(regex, replacement).replace("_", "");
            if (matches.find()) throw new IllegalStateException(path + ": ambiguous " + expression);
            return value;
        }
    }
}
