# Stage 14 実機検証

Windows 11、GeForce RTX 3060、Vulkan、Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Java 25、Gradle 9.2.1。すべて直接起動。並行実行時の負荷が異なるため、所要時間は性能比較には使えない。

## 新規シナリオ

| 例 | 統合 | 専用 | 検証内容 |
| --- | --- | --- | --- |
| バニラのチェスト | [23/23、22.031 秒](inferred-integrated.json) | [23/23、57.484 秒](inferred-dedicated.json) | 登録なしで操作し、保存 NBT で照合 |
| テスト Mod の機械 | [20/20、44.818 秒](nbt-integrated.json) | [20/20、67.038 秒](nbt-dedicated.json) | 明示 UI の優先と `/read` による照合 |

チェストはテスト Mod なしで起動した。まずワールド、プレイヤー、最寄りの牛を読み、ポーズ画面で `menu.options` を確認した。`ContainerScreen` のメニューは `minecraft:generic_9x3` で、チェストとプレイヤーの計 63 スロットが見えた。両構成で次の 3 行を取得した。座標は GUI 単位で、シナリオでは座標を固定していない。

| 表示内容 | 分類 | x | y |
| --- | --- | ---: | ---: |
| Chest | `text` | 240 | 102 |
| Diamond | `tooltip` | 260 | 110 |
| Stage14 | `tooltip` | 260 | 122 |

初回はホバー後の 2 行を通常の文字として扱い、両構成でツールチップの待機がタイムアウトした。遅延描画の実行中に分類するよう修正して再実行した。スロット 0 をクリックしてから 1 をクリックし、画面だけでなくサーバーの `Items` がスロット 1 のダイヤ 2 個だけになったことを確認した。

機械では `gauge` が `source:explicit` として見える。機械の操作後はイベントを待ち、`/inspect` を使わず `assertServer` で保存データを照合した。初期値は電力 0、出力 0。ダイヤ投入後は出力 4 で 10 tick 進み、電力 40、`running:0` になった。

## 再現方法

リポジトリ直下で Java 25 の PowerShell 環境を使う。API と取得対象の制限は [README](../../README.md) を参照。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$ex = "packages/scenario/examples"
foreach ($mode in "integrated", "dedicated") {
    java -jar $jar run --scenario "$ex/inferred-$mode.json" --headless
    java -jar $jar run --scenario "$ex/nbt-$mode.json" --headless --test-mod
}
```

[回帰結果](regression.json) は自動テスト 128 件（失敗・スキップなし）、個別実行 17 件、suite 3 本（計 9 件）。混在 suite では 4 区間を実行した。通常表示 2 件、非表示 15 件の個別実行はすべて成功し、画像を比較した 3 件はいずれも差分 0 画素だった。

[drive の結果](drive.json) は統合・専用ともに起動から停止まで 58 回。機械の電力 40 と進行度 10、チェストの移動先の個数 2 を確認した。録画は各 10 枚で、RGB24 に復号した 10 枚のハッシュはそれぞれの動画内ですべて異なった。今回は別実行間の映像一致を判定していない。

実行中にテスト設定と手順の説明を更新したため、一部の起動でビルドの鮮度に関する警告が出た。実機確認後に再ビルドし、`test --rerun-tasks` と `drive skill` で最終版を確認した。レポートは結果の抜粋で、動画、画像、絶対パス、認証情報は含めていない。

## 回帰の再現

次のコマンドはすべて非表示。通常表示の確認は `title-smoke` と `dedicated-title-smoke` だけ `--headless` を外して別に実行した。並列検証では、各 suite を別の PowerShell から同時に起動した。

```powershell
foreach ($name in "title-smoke", "dedicated-title-smoke", "title-mask", "hud-off", "gameplay-integrated", "gameplay-dedicated", "packs", "packs-dedicated", "events-goto-integrated", "events-goto-dedicated", "survival-dig") {
    java -jar $jar run --scenario "$ex/$name.json" --headless
}
foreach ($name in "console-integrated", "console-dedicated", "machine-integrated", "machine-dedicated") {
    java -jar $jar run --scenario "$ex/$name.json" --headless --test-mod
}
foreach ($name in "title-smoke-suite", "dedicated-title-smoke-suite", "mixed-suite") {
    java -jar $jar run-suite --suite "$ex/$name.json" --headless
}
```

## drive の再現

`drive` の各呼び出しは別プロセス。以下の例は他のセッションがない場合の手順で、実測では全呼び出しに `--run-id` と `--json` を付け、終了コードと `ok` を検査した。

```powershell
function drive { java -jar $jar drive @args; if ($LASTEXITCODE) { throw "drive failed: $args" } }
foreach ($mode in "integrated", "dedicated") {
    $id = "example-$mode-$(Get-Date -Format yyyyMMddHHmmss)"
    drive start --headless --test-mod --server $mode --fixture packages/scenario/fixtures/gameplay.json --run-id $id
    try {
        drive state
        drive state --side server
        drive packs
        drive packs --side server
        drive key --key escape
        drive screen
        drive infer --label-key menu.options
        drive key --key escape
        drive wait --frames 4
        drive read --target player
        drive read --target world
        drive read --target entity --entity minecraft:cow
        drive give --item mce2e_test:machine --slot 0
        drive observe --target hand
        drive place --x 0 --y 100 --z 2 --block mce2e_test:machine
        drive give --item minecraft:diamond --slot 1
        drive interact --target block --x 0 --y 100 --z 2
        drive screen
        drive infer --id gauge
        drive semantic --id gauge
        drive operate --id slider --op set --amount 4
        drive operate --id slot --op click
        drive inspect --x 0 --y 100 --z 2
        drive operate --id slot --op drag --target player
        drive operate --id slot --op click
        drive command --command "tick freeze"
        drive click --id power
        drive record --mode start --name drive --fps 10
        drive record --mode ticks --frames 10 --x 0 --y 100 --z 2 --id gauge --field phase --settle-frames 3
        drive record --mode stop
        drive command --command "tick unfreeze"
        drive read --target blockEntity --x 0 --y 100 --z 2 --fields "energy,phase,level,slot"
        drive semantic --id gauge
        drive key --key escape
        drive command --command "setblock 0 100 2 minecraft:chest"
        drive command --command "item replace block 0 100 2 container.0 with minecraft:diamond 2"
        drive interact --target block --x 0 --y 100 --z 2
        drive infer
        drive infer --op hover --slot 0
        drive infer --kind tooltip --text Diamond
        drive infer --op click --slot 0
        drive infer --op click --slot 1
        drive infer --slot 1
        drive key --key escape
        drive look --yaw 0 --pitch -70
        drive mouse --button right
        drive events --side server --type mce2e_test:changed
        drive teleport --x 2.5 --y 100 --z 1.5
        drive move --direction back --distance 1
        drive goto --x 6 --y 100 --z 1
        drive shot --out artifacts/drive/$id/test.png
        drive logs --limit 2
        drive bench --frames 4
        drive command --command "say stage14"
        drive events --side server --type chat
        drive fixture --file packages/scenario/fixtures/drive-runtime.json
    } finally { drive stop }
}
```
