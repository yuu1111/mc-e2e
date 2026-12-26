# Stage 11 の実機検証（2026-12-26）

Windows 11、NVIDIA GPU、Vulkan、Java 25 で確認した。Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Gradle 9.2.1、ModDevGradle 2.0.151 を使用。コマンドはリポジトリのルートで実行する。仕様と制約は [README](../../README.md#stage-11イベントを観測し目的地まで歩く) を参照。

## 実測記録

- [統合](events-goto-integrated.json)・[専用](events-goto-dedicated.json)：headless で各 39 ステップ成功。全ステップの成否と所要時間、イベントと移動の応答を抜粋した。各 `success` はステップの合否。`details.result.success` は実操作の成否で、理由を検証する失敗ケースでは false が正しい。
- [drive](drive.json)：対話操作の引数、終了コード、応答の抜粋。`args` のほかに `--run-id` で `id` を指定し、`--json` を付けた。ログは件数と発生元、撮影はバイト数だけを残した。
- [失敗診断](failure.json)：統合で `say stage11diagnostic` の後、存在しない `missing` を `assertEvent` で要求した。想定どおり終了コード 1。診断からエラーと両側のイベントを抜粋した。
- [回帰試験](regression.json)：単体テスト、既存シナリオ、suite の実測。
- 時刻、UUID、送信者名などは公開用の抜粋から除外した。画像やゲームのプロファイルは含めていない。

## 再現コマンド

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$ex = "packages/scenario/examples"
foreach ($mode in "integrated", "dedicated") {
    java -jar $jar run --scenario "$ex/events-goto-$mode.json" --headless
}
```

統合は 26.004 秒、専用は 34.935 秒。ワールド入場、メニューへの遷移、チャット、石の設置と破壊、牛へのダメージと死亡、ダイヤモンドの拾得、進捗の達成をクライアントまたはサーバーの記録から確認した。別途 `drive` で、統合ではタイトルへ戻り、専用では切断した後、どちらも `world_leave` を取得した。

移動では X=4、Y=100～101、Z=0～2 を石で塞ぎ、X=7、Y=100、Z=1 に石を置いた。開始位置は (2.5, 100, 1.5)。統合・専用とも目標 (7, 101, 1) でサーバー上の実測は約 (7.722, 101, 1.532)、接地済み。画面を開いた状態で `screen_open`、壁の中を指定して `unreachable`、CLI で 1 ms を指定して `timeout` を確認した。

```powershell
function drive { java -jar $jar drive @args }
drive skill
drive start --headless --gradle-launch --run-id grad
drive start --headless --production-client artifacts/production9/client.args --run-id prod
foreach ($id in "grad", "prod") {
    drive state --run-id $id
    $seq = (drive events --tail --limit 1 --run-id $id --json | ConvertFrom-Json).data.next
    drive click --label-key menu.options --run-id $id
    drive events --type screen --after $seq --run-id $id
    drive stop --run-id $id
}
```

配布版の引数は Stage 9 で準備したものを再利用した。両方式とも CLI 終了後の再接続、画面遷移の差分取得、正常終了まで確認した。直接起動では統合・専用の両方で画面操作、実移動、レバー、撮影、ログ、計測、fixture 適用と停止を確認した。テスト専用の直接起動クライアントだけを強制停止し、対象側の省略が拒否されることも確認した。別の実子 JVM を使った自動テストで、所有記録なし・発見ファイルの改変・OS 開始時刻不一致のときに生存し続けることを確認した。

## 回帰試験

```powershell
foreach ($name in "title-smoke", "dedicated-title-smoke") {
    java -jar $jar run --scenario "$ex/$name.json"
    java -jar $jar run --scenario "$ex/$name.json" --headless
}
java -jar $jar run-suite --suite "$ex/mixed-suite.json" --headless
```

タイトルの 4 件はすべて画像差分 0 画素。混在 suite は 4 区間 5 件に成功。次の 2 コマンドは別端末から同時に起動し、統合・専用それぞれ 2 件に成功した。

```powershell
java -jar $jar run-suite --suite "$ex/title-smoke-suite.json" --headless
java -jar $jar run-suite --suite "$ex/dedicated-title-smoke-suite.json" --headless
```

追加の回帰試験では `gameplay-integrated` が初回だけ失敗した。診断に `minecraft:player_attack` のダメージ 0.84799993 があり、攻撃後の牛の体力が期待値 9 に対して 9.152 だった。統合・専用の両サンプルとも `players[].attackReady` を待ってから攻撃するように変更した。体力の期待値を緩めず統合 2 回、専用 1 回と新規 2 シナリオを再実行して成功した。通常・非表示の画像、suite、drive の数値はこのサーバー状態フィールド追加前の同じ Stage 11 での記録。

```powershell
foreach ($name in "gameplay-integrated", "gameplay-dedicated", "packs", "packs-dedicated", "survival-dig") {
    java -jar $jar run --scenario "$ex/$name.json" --headless
}
```

`build` と `test` は成功。protocol 31 件、scenario 20 件、runner-cli 66 件、計 117 件。カスタムイベントは HTTP ブリッジの自動テストで発行・認証・側の分離を確認した。独立した第三者 Mod を組み込んだ試験は行っていない。
