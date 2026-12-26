# Stage 10：drive CLI の検証記録（2026-12-26）

Windows 11 x64、NVIDIA GeForce RTX 3060、Vulkan、Java 25。Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Gradle 9.2.1、ModDevGradle 2.0.151 のまま検証した。

- [agent 用手順](skill.md) は `drive skill` の出力。動詞一覧は CLI が受け付ける 27 件と同じ定義から生成する。`DriveTest` で必須の動詞と JSON 形式も検査する。
- [対話操作の実測](drive.json) は実行した引数と応答の抜粋。`starts` は起動結果、`list` は 2 セッション同時接続中の一覧、`screens` は画面ツリーの一部、`actions` は各操作、`afterStop` は停止後の一覧。PID、絶対パス、ログ本文、プレイヤー情報は省いた。
- [失敗時の実測](errors.json) は未起動、未知の動詞、要素なし、複数候補の例。
- [回帰試験](regression.json) は既存シナリオの結果と単体テストの集計。画像は記録に含めていない。

## ビルド

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test
$runner = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
function drive { java -jar $runner drive @args }
drive skill --json | ConvertFrom-Json
```

ビルドとテストは終了コード 0。protocol 28 件、scenario 20 件、runner-cli 65 件、計 113 件が成功し、失敗・エラー・スキップは 0 件。PowerShell でパイプに渡すと日本語が崩れたため、drive の標準出力と標準エラーを UTF-8 に固定した。修正後は `ConvertFrom-Json` を通しても日本語の見出しが一致し、ワールド名への `Stage 10 検証` の入力値も一致した。

## 操作の確認

実行ごとに CLI を終了し、次のコマンドで再接続した。以下は専用サーバーでの再現例。毎回別の ID を使う。

```powershell
$id = "demo-$(Get-Date -Format yyyyMMddHHmmss)"
drive start --headless --server dedicated --run-id $id --json
try {
    drive state --run-id $id --json
    drive key --key escape --run-id $id --json
    drive screen --run-id $id --json
    drive click --label-key menu.returnToGame --run-id $id --json
    drive teleport --x 2.5 --y 100 --z 2.5 --run-id $id --json
    drive wait --client '{"playerZ":2.5}' --server '{"tickFrozen":false}' --run-id $id --json
    drive look --yaw 0 --pitch 35 --run-id $id --json
    drive wait --frames 5 --run-id $id --json
    drive mouse --button right --run-id $id --json
    drive observe --target block --x 2 --y 100 --z 4 --run-id $id --json
    drive interact --target block --x 2 --y 100 --z 4 --run-id $id --json
    drive move --direction back --distance 1 --run-id $id --json
    drive shot --out "artifacts/drive/$id/world.png" --run-id $id --json
    drive logs --mod mce2e_client --limit 1 --run-id $id --json
    drive fixture --file packages/scenario/fixtures/drive-runtime.json --run-id $id --json
    drive wait --server '{"time":{"dayTime":6000}}' --run-id $id --json
} finally {
    drive stop --run-id $id --json
}
drive list --json
```

- 専用：`PauseScreen` の `screen/0` をクリックしてゲームに復帰した。レバーの `powered` は右クリック後に `true`、`interact` 後に `false`。後退は 6 tick で約 1.042 ブロック。撮影は 257,303 バイトで、同名への再保存は `ALREADY_EXISTS`。ログは指定した Mod から 1 件取得した。時刻は 6000 に変わった。停止後はクライアントと専用サーバーの両 JVM が終了した。
- 統合：タイトルから設定画面を開閉した。別の起動ではシングルプレイを選択し、`CreateWorldScreen` の `screen/4` に文字を入力した。`--fixture packages/scenario/fixtures/gameplay.json` では移動、レバーの切り替え、牛の体力 10 → 9、石 2 個の付与、設置、`execute if block` による確認、採掘後の空気を観測した。撮影は 1280 × 720。10 フレームの計測は平均 39.27 ms。
- 通常表示：統合と専用の両方で `--headless` を省いて起動し、状態取得、視点変更、レバー操作、後退、撮影、ログ取得、正常停止に成功した。
- 自動選択：接続先が 1 件のときだけ成功した。2 件のときは終了コード 1。`--profile profile/drive/s10-ui` と `--run-id` を使って区別できた。最後に `list` が空になった。
- 異常系：未起動の `state` と存在しないラベルの `click` は終了コード 1。未知の動詞は 2。いずれも標準出力を JSON として解析できた。

## 既存シナリオ

```powershell
$examples = "packages/scenario/examples"
foreach ($name in "title-smoke", "dedicated-title-smoke") {
    java -jar $runner run --scenario "$examples/$name.json"
    java -jar $runner run --scenario "$examples/$name.json" --headless
}
java -jar $runner run-suite --suite "$examples/mixed-suite.json" --headless
```

次の 2 件は端末を分けて同時実行した。

```powershell
java -jar $runner run-suite --suite "$examples/title-smoke-suite.json" --headless
java -jar $runner run-suite --suite "$examples/dedicated-title-smoke-suite.json" --headless
```

通常・非表示とも統合と専用の 4 件に成功した。統合と専用の並列 suite は各 2 件、混在 suite は 4 区間 5 件に成功した。修正中の初回にビルドの鮮度警告が出たため、上記の回帰結果には再ビルド後の実測を使った。

## 制約

- `drive start` は直接起動専用。配布版・Gradle 起動は `run` 側の機能。非表示でも GPU が必要で、Linux や macOS では試していない。
- 統合ではタイトル画面にサーバーがない。生成、テンプレート、パックは起動時に指定し、`fixture` はロード済みワールドの実行時設定だけを変更する。既存ワールドの書き戻しは行わない。
- 正常停止は HTTP の終了要求後に JVM ごとに最大 30 秒待つ。停止不能なプロセスを発見ファイルの PID だけで強制終了することはない。プロファイルと成果物は手元に残る。
- 結果は複数回の実行から採取した。統合の操作記録は文字コードとファイルエラー表示の修正前を含む。専用の一連の操作、日本語入力、通常・非表示の回帰試験は修正後のビルドで確認した。
