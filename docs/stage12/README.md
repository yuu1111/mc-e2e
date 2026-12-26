# Stage 12 実機検証

Windows 11、NVIDIA GeForce RTX 3060、Vulkan、Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Java 25、Gradle 9.2.1。直接起動を使用した。[操作方法と制約](../../README.md#stage-12mod-の画面を操作し指定したフレームを録画する) を参照。以下の JSON は実行結果の抜粋で、個人識別子、絶対パス、ログ本文、録画や証拠画像は含めていない。

## テスト Mod と録画

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$ex = "packages/scenario/examples"
foreach ($mode in "integrated", "dedicated") {
    foreach ($n in 1, 2) {
        $id = "console-$mode-$n"
        java -jar $jar run --scenario "$ex/console-$mode.json" --run-id $id --test-mod --headless
        if ($LASTEXITCODE) { throw $id }
        $movie = "artifacts/runs/$id/video/console.avi"
        ffprobe -v error -count_frames -select_streams v:0 -show_entries stream=codec_name,width,height,r_frame_rate,nb_read_frames,duration -of json $movie
        ffmpeg -v error -i $movie -map 0:v -pix_fmt rgb24 -f framehash -hash sha256 -
    }
}
```

FFmpeg と ffprobe は検証だけに使用した。再実行時は新しい run ID を使う。実測では各回の統合・専用を並列に起動した。

| 構成 | 1 回目 | 2 回目 | PNG 一致 | 復号後の RGB 一致 |
| --- | ---: | ---: | ---: | ---: |
| [統合](console-integrated.json) | 28.700 秒 | 26.737 秒 | 10/10 | 10/10 |
| [専用](console-dedicated.json) | 37.113 秒 | 35.004 秒 | 10/10 | 10/10 |

全 4 回で 24 ステップが成功した。設置後は `block_place` とブロック ID、クリック前後は `power` の `checked` が false から true に変わることを確認した。アイテムの使用はサーバーが発行した `mce2e_test:used` の `item` まで照合した。

[録画比較](recordings.json) の `source` は取得時の PNG、`decoded.hashes` は復号した RGB24 の SHA-256。4 本とも 1280×720、MJPEG、10 fps、1 秒。各構成で 1～5 枚目はオフ、6～10 枚目はオンで、5 枚目と 6 枚目は異なる。静止した不透明な画面での結果で、動的なワールドの再現性を示すものではない。

## 既存シナリオと異常系

[回帰結果](regression.json) に自動テスト 120 件、個別実行 13 件、suite 3 本と意図した失敗 1 件を記録した。統合と専用の suite は並列で実行した。混在 suite は 4 区間 5 件すべて成功した。

```powershell
foreach ($name in "title-smoke", "dedicated-title-smoke") {
    java -jar $jar run --scenario "$ex/$name.json"
    java -jar $jar run --scenario "$ex/$name.json" --headless
}
foreach ($name in "title-mask", "events-goto-integrated", "events-goto-dedicated", "gameplay-integrated", "gameplay-dedicated", "packs", "packs-dedicated", "survival-dig", "hud-off") {
    java -jar $jar run --scenario "$ex/$name.json" --headless
}
foreach ($name in "title-smoke-suite", "dedicated-title-smoke-suite", "mixed-suite") {
    java -jar $jar run-suite --suite "$ex/$name.json" --headless
}
```

| サンプル | 画像の扱い |
| --- | --- |
| `title-screen` | 全画面比較を削除。タイトルの表示完了、`menu.options`、未入場状態を確認。 |
| `fixture-template-void` / `dedicated-title-smoke` | 足場の画像を削除。設定・座標と入場先を確認し、足元の石を観測。 |
| `title-smoke` | 一人称 HUD の描画確認に残した。通常・非表示とも差分 0 画素。 |
| `title-mask` | 変動部分を除いたロゴ周辺の配置確認に残した。差分 0 画素。 |

失敗経路では `TitleScreen` を待ち、`record` の `start` と `frames:2` の後、`assertSemantic` に存在しない ID `absent` を指定した。予定した `stop` に達する前に終了コード 1 で失敗し、失敗処理が確定した AVI を 2 枚とも復号できた。

## drive

[CLI 実測](drive.json) は各呼び出しの成否と、意味情報・録画枚数・イベント・到達確認の抜粋。統合・専用ともに次の 38 回を別プロセスで実行した。以下は他のセッションがない場合の例。並列時は各呼び出しに `--run-id` を指定する。

```powershell
function drive { java -jar $jar drive @args }
foreach ($mode in "integrated", "dedicated") {
    drive start --headless --test-mod --server $mode --fixture packages/scenario/fixtures/gameplay.json
    try {
        drive state
        drive state --side server
        drive packs
        drive packs --side server
        drive key --key escape
        drive screen
        drive key --key escape
        drive wait --frames 4
        drive give --item mce2e_test:console --slot 0
        drive observe --target hand
        drive place --x 0 --y 100 --z 2 --block mce2e_test:console
        drive interact --target block --x 0 --y 100 --z 2
        drive screen
        drive semantic --id power
        drive record --mode start --name drive --fps 10
        drive record --mode frames --frames 3
        drive click --id power
        drive semantic --id power
        drive record --mode frames --frames 3
        drive record --mode stop
        drive key --key escape
        drive give --item mce2e_test:probe --slot 1
        drive key --key 2
        drive observe --target hand
        drive look --yaw 0 --pitch -70
        drive mouse --button right
        drive events --side server --type mce2e_test:used
        drive teleport --x 2.5 --y 100 --z 1.5
        drive move --direction back --distance 1
        drive goto --x 6 --y 100 --z 1
        drive shot --out "artifacts/drive/demo-$mode-$(Get-Date -Format yyyyMMddHHmmss).png"
        drive logs --limit 2
        drive bench --frames 4
        drive command --command "say stage12"
        drive events --side server --type chat
        drive fixture --file packages/scenario/fixtures/drive-runtime.json
    } finally {
        drive stop
    }
}
```

各構成でオフとオンを 3 枚ずつ収録し、停止後に 6 枚を復号した。`drive skill` の `semantic`、`record` と確認の優先順位を確認した。全試験終了後の `drive list` は空だった。
