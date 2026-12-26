# Stage 15 実機検証

Windows 11、GeForce RTX 3060、Vulkan。Minecraft 26.4.1 / NeoForge 26.4.1.5-beta / Java 25。画面は 1280×720、GUI スケール 2。以下の JSON は実測から必要な項目だけを抜粋した。プレイヤー識別子、サーバーの全応答、絶対パス、動画、画像は掲載していない。

## 保存データとドラッグ

[統合](full-read-integrated.json) 37/37（30.915 秒）、[専用](full-read-dedicated.json) 37/37（40.347 秒）。テスト Mod を有効にした headless で次の値を `assertServer` から確認した。

- ワールドの保存メタデータ `GameType:1`、プレイヤーと牛の `Tags` 内のテスト用文字列。
- 機械の `test:作業メモ.01` は `製造ライン A / β <試験> & "ok"`。設定直後と機械停止後で同じ値を読み戻した。最終値は `level:4`、`phase:10`、`energy:40`、`running:0`、ダイヤ 1 個。
- `maxDepth:1`、`maxNodes:1`、`maxBytes:256` は個別に試し、どれも `truncated:true` と指定した上限の名前が返った。通常の読み取りでは `truncated:false`。

1 tick 間隔のドラッグでは `2 → 4 → 6`、3 tick 間隔では `8 → 10 → 4` の順にサーバーイベントが発生した。どちらも押下から 3 点を通り、3 tick と 9 tick で解放した。経路と間隔を指定できることの確認で、同じ距離を異なる速度で動かしたときに Mod の応答が変わることを示す試験ではない。

## 別実行間での比較

同じシナリオを独立したプロセスで 2 回実行した。各 10 枚、再生 10 fps、`settleFrames:3`。機械は進行度 1～10 の同じ値、他は同じ収録順のフレームを組にした。`fps` は撮影間隔を固定しない。

| シナリオ | 撮影ハッシュ一致 | RGB 全画面一致 | 差分画素率 | 差が 8 を超えた画素率 |
| --- | ---: | ---: | ---: | ---: |
| [record-panorama](../../packages/scenario/examples/record-panorama.json) | 10/10 | 10/10 | 0.000% | 0.000% |
| [record-particles](../../packages/scenario/examples/record-particles.json) | 0/10 | 0/10 | 7.755% | 6.068% |
| [machine-integrated](../../packages/scenario/examples/machine-integrated.json) | 10/10 | 10/10 | 0.000% | 0.000% |
| [machine-dedicated](../../packages/scenario/examples/machine-dedicated.json) | 10/10 | 10/10 | 0.000% | 0.000% |
| [record-glint](../../packages/scenario/examples/record-glint.json) | 0/10 | 0/10 | 17.724% | 0.049% |

[フレーム別集計](recordings.json) の `sourceFramesEqual` は録画終了時に返された `frameHashes` の同一位置での一致数。動画は FFmpeg で RGB24 に復号した。各画素で RGB 各チャンネルの差の絶対値の最大を取り、0 超と 8 超の件数をそれぞれ 10 枚の総画素数で割った。`center` は左上 (320,180) の 640×360、`corner` は左上 (0,0) の 256×128。座標は GUI 単位ではなく復号後の画素。

- 機械は各動画内で 10 枚すべてが異なり、同一進行度なら別実行間で全画素が一致した。通知が消えてから tick を凍結し、サーバーと GUI の `phase` がそろうたびに不透明な画面を撮影した。
- タイトルはプロファイルの `panoramaScrollSpeed:0.0` により静止している。各動画内で異なるフレームは 1 枚しかなく、描画時計の同期を証明する結果ではない。
- そこで同じチェストに光沢の有無だけが違うダイヤの剣を並べた。各 24×24 の領域で、光沢あり (484,232) は 0/10、光沢なし (520,232) は 10/10 一致した。全画面には背景の変化も含まれるので、光沢の影響は剣の領域で比べた。
- 炎は毎回 `minecraft:flame` 100 個の表示を要求してから 1 枚ずつ撮影した。乱数や描画時刻は固定していない。粒子のあるシーン全体の差であり、すべてが粒子だけに起因するとは限らない。

この条件では、進行度を同期した不透明な GUI や静止した領域は比較に使える。粒子や光沢を含む全画面に完全一致は求めない。差のしきい値 8 は測定用で、合否の推奨値ではない。

## 再現コマンド（リポジトリ直下・PowerShell 7）

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test --rerun-tasks
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$ex = "packages/scenario/examples"
foreach ($mode in "integrated", "dedicated") {
    java -jar $jar run --scenario "$ex/full-read-$mode.json" --headless --test-mod
    1..2 | ForEach-Object { java -jar $jar run --scenario "$ex/machine-$mode.json" --headless --test-mod }
}
foreach ($scene in "panorama", "particles", "glint") {
    1..2 | ForEach-Object { java -jar $jar run --scenario "$ex/record-$scene.json" --headless }
}
ffmpeg -v error -i $video -pix_fmt rgb24 -f rawvideo $raw
```

`$video` は各実行で生成した AVI、`$raw` は作業用の新規出力先。復号結果を高さ 720、幅 1280、3 チャンネルの順で先頭から 10 枚に分ける。

## 既存サンプルと drive

[個別・並列の結果](regression.json) の `headless:false` は通常表示。通常表示は統合・専用各 1 回。テスト Mod は `console-*`、`machine-*`、`nbt-*`、`full-read-*` のみ有効。シナリオと suite の場所はリポジトリ直下からの相対パス。

```powershell
java -jar $jar run --scenario "$ex/title-smoke.json"
java -jar $jar run --scenario "$ex/dedicated-title-smoke.json"
foreach ($name in "title-smoke", "dedicated-title-smoke", "title-mask", "hud-off", "gameplay-integrated", "gameplay-dedicated", "packs", "packs-dedicated", "events-goto-integrated", "events-goto-dedicated", "survival-dig", "console-integrated", "console-dedicated", "machine-integrated", "machine-dedicated", "inferred-integrated", "nbt-integrated", "inferred-dedicated", "nbt-dedicated") {
    $flags = @("--headless")
    if ($name -match "^(console|machine|nbt)-") { $flags += "--test-mod" }
    java -jar $jar run --scenario "$ex/$name.json" @flags
}
"title-smoke-suite", "dedicated-title-smoke-suite", "mixed-suite" | ForEach-Object -Parallel {
    java -jar $using:jar run-suite --suite "$using:ex/$_.json" --headless
} -ThrottleLimit 3
```

[drive の成功した操作順](drive.json) は各構成で独立した CLI を 60 回起動した結果。終了コード 0 と `ok:true` を照合した。機械のドラッグでは 2 点を 2 tick 間隔で通過、通常の `read` では進行度とエネルギー、`--max-nodes 1` では切り捨て理由を確認した。動画は 10 fps、各 10 枚を復号し、すべて異なることを確認した。以下は読み取りだけを試す場合の例。

```powershell
foreach ($mode in "integrated", "dedicated") {
    java -jar $jar drive start --headless --test-mod --server $mode --fixture packages/scenario/fixtures/gameplay.json
    try {
        java -jar $jar drive read --target world --json | ConvertFrom-Json -AsHashtable -Depth 280
        java -jar $jar drive read --target player --max-nodes 1
    } finally { java -jar $jar drive stop }
}
java -jar $jar drive list
```

## 再試行の記録

- 光沢の初回はチェスト設置直後に `missing_block`。`observe` でクライアント側にも反映されたことを待つようにして 2 回とも成功した。
- drive の初回は PowerShell の `ConvertFrom-Json` が `version` と `Version` を区別できず停止した。`-AsHashtable` を指定し、どちらの値も除外せず再実行した。
- 一部の起動でテスト再ビルド後の `stale client artifacts` 警告が出た。`build :packages:runner-cli:runnerJar` で直接起動用の成果物を再同期した。
- 通常表示の起動と重なった `inferred-dedicated` で SDL の `HEADLESS_FAILED: window still has focus` が 1 回発生した。通常表示終了後、`inferred-dedicated` と後続の `nbt-dedicated` を順に実行し、両方成功した。原因は断定できず、フォーカスの安全チェックは変更していない。通常表示と headless は時間を分けて実行することを勧める。
