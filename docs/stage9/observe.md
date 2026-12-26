# 描画の待機・計測とクライアントログの確認

シナリオで画面の描画を待つには `waitFrames`、描画間隔を測るには `bench` を指定します。`logs` でクライアントが出力したログを絞り込めます。

## タイトル画面での確認手順

1. 次の JSON を `observe.json` として保存します。
2. ビルド済みのランナーで `java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run --scenario observe.json` を実行します。
3. `result.json` の各ステップの `details.result` を確認します。待機と計測の `frames` は順に 3、30 です。`logs` は `count` と `entries` の要素数が一致し、最大 5 件になります。

```json
{
  "name": "observe-title",
  "steps": [
    {"action":"waitForScreen","screen":"TitleScreen","timeoutMs":60000},
    {"action":"waitFrames","frames":3,"expect":{"frames":3}},
    {"action":"bench","frames":30,"expect":{"frames":30}},
    {"action":"logs","level":"INFO","mod":"mce2e_client","limit":5}
  ]
}
```

## フレーム数と計測値

クライアントの `POST /waitFrames` と `POST /bench` は、描画後のイベントを数えます。ゲームの tick 数や GPU の処理時間とは異なります。`frames` は 1～10000 の整数、`timeoutMs` は 1～120000 の整数で、既定の待ち時間は 10000 ミリ秒です。

- `waitFrames` は指定回数の描画後に成功します。画面の読み込み完了も条件にする場合は、`waitForState` などを併用します。
- `bench` は最初のイベントを起点に、続く `frames` 回の描画間隔を測ります。`elapsedMs` は合計時間、`fps` は計測回数を合計秒数で割った値です。平均、最小、95 パーセンタイル、最大の間隔はそれぞれ `avgFrameMs`、`minFrameMs`、`p95FrameMs`、`maxFrameMs` にミリ秒で記録します。
- 描画が進まず時間切れになると、`success: false`、`reason: "frame timeout"` と、それまでの `frames` を返します。

## ログの絞り込みと失敗診断

`POST /logs` はクライアントの `logs/latest.log` の末尾 1 MiB までを読みます。条件に合う直近の行を古い順に `entries` に格納します。対象が 0 件でも読み取りに成功すれば `success: true` です。

| 引数 | 指定方法 |
| --- | --- |
| `level` | `TRACE`（既定）、`DEBUG`、`INFO`、`WARN`、`ERROR`、`FATAL` の順で、指定したレベル以上を取得します。 |
| `mod` | Mod ID を指定すると、NeoForge がその Mod ファイルで検出したクラス名とロガー名を照合します。ロガー名の部分一致かマーカーの完全一致でも取得します。省略時は全 Mod が対象です。 |
| `limit` | 1～200 の整数で、既定は 40 件です。 |

同じファイルに複数の Mod がある場合は区別できません。独自のロガー名では Mod ID に一致しない場合があります。NeoForge の標準書式に合わない行や複数行の例外の続きは対象外です。`tailOnly: true` の場合、読み取り開始位置を含む先頭行も除外します。

認証情報や絶対パスと判定した項目は `[redacted]` に置き換え、長いメッセージは 1024 文字で切ります。独自の書式の秘密情報まで検出できるとは限らないため、レポートを共有する前に内容を確認してください。

失敗診断を確認するには、例の `waitFrames` の `expect.frames` だけを 4 に変更して再実行します。`diagnostics.json` の `clientLogs` に `WARN` 以上のログが最大 40 件入ります。クライアントと通信できないときは、従来の `recentClientLog` を確認します。
