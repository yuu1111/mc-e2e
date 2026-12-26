# Stage 9 検証記録（2026-12-26）

Windows 11 x64、GeForce RTX 3060、Vulkan、Java 25 で実行した。Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Gradle 9.2.1、ModDevGradle 2.0.151 を使用。基準画像の更新オプションは使っていない。

## ビルドと再現手順

リポジトリのルートから PowerShell 7.4 以上で実行する。`java` には Java 25 を指定する。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test
$runner = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$examples = "packages/scenario/examples"
foreach ($name in "gameplay-integrated", "gameplay-dedicated", "survival-dig", "packs", "packs-dedicated", "title-mask") {
    java -jar $runner run --scenario "$examples/$name.json" --headless
    if ($LASTEXITCODE) { throw $name }
}
```

ビルドとテストはともに終了コード 0。JUnit は protocol 28 件、scenario 20 件、runner-cli 49 件の計 97 件で失敗、エラー、スキップは 0 件。最初のビルドではクライアント側の閉じ括弧の欠落と画面 API の違いが見つかった。括弧を補い、画面取得を `mc.gui.screen()` に直した。

## 操作の結果

| 実測 | 確認した内容 |
| --- | --- |
| [統合 30 ステップ](gameplay-integrated.json) / [専用 30 ステップ](gameplay-dedicated.json) | どちらも成功。テレポート後の両側の座標、視点、レバーの切替、牛の体力 10 → 9、石 2 個の同期、占有スロットの拒否を確認。石の設置と破壊はサーバーでも確認した |
| [サバイバル 14 ステップ](survival-dig.json) | 素手で土を連続採掘。牛を右クリックし、バケツが牛乳入りに変わったことを両側で確認。射程外、距離未達、画面表示中の拒否も期待した理由と一致 |
| [パック](packs.json) | 両方式で `file/mce2e-data` と `file/mce2e-resources` が読み込まれ、データパックの関数で `keep_inventory` が true になった。翻訳の表示内容までは検査していない |
| [矩形とマスク](title-mask.json) | タイトル画面の 960 × 288 画素から 384 × 184 画素を除外。比較対象 205,824 画素の差分は 0 |
| [診断の負例](negative.json) | タイトル画面で `look` を実行し、`not_in_world` で終了コード 1。停止前の `diagnostics.json` に WARN 以上のログ 11 件を確認した |

後退距離を 1 に指定すると両側で 6 tick 後に約 1.042 ブロック移動した。10 ブロックを 3 tick で進む指定では約 0.430 ブロックで止まり、`distance_not_reached` を返した。HUD の右クリックではレバーがオンになり、`interact` でオフに戻った。キーは W の長押しと解放に加え、E で `InventoryScreen` が開き、Escape で閉じることを確認した。

5 フレーム待機後に操作し、20 フレーム分の間隔も計測した。平均は統合 39.15 ms、専用 39.80 ms。上限 30 FPS の非表示実行で、他のゲームプロセスとの並列実行も含むため、性能の優劣は判断できない。`logs` は両側で `INFO` 以上、`mod: mce2e_client`、上限 1 件を指定し、該当するロガーの 1 件を取得した。

詳細：[ワールド操作](play.md)・[付与と移動](server.md)・[入力](input.md)・[描画とログ](observe.md)・[比較範囲](mask.md)・[パック](pack.md)

## 新規生成

[統合の実測](presets.json) では 5 種類の生成器と 5 種類のモードを組み合わせ、25 件すべてが成功した。サーバーの `worldType` は指定値の転記ではなく、稼働中のオーバーワールドの生成器を判定した結果。既定モードと接続プレイヤーのモードを両方検査した。ハードコアでは両方が survival、`hardcore: true`、難易度 hard になる。地形全体や構造物の配置は検査していない。

[専用の実測](dedicated-presets.json) は flat / survival、normal / creative、void / spectator、large_biomes / hardcore、amplified / adventure の 5 件。専用は生成器とモードごとの設定経路を一度ずつ通す範囲に絞った。残り 20 組は JVM を 2 台ずつ起動する費用を抑えるため未実施。組み合わせ固有の差は未確認。

```powershell
.\scripts\stage9\presets.ps1 -Server integrated
foreach ($t in "flat", "normal", "void", "large_biomes", "amplified") {
    java -jar $runner run-suite --suite "artifacts/presets-integrated/$t-suite.json" --headless --continue-on-failure
    if ($LASTEXITCODE) { throw $t }
}
.\scripts\stage9\presets.ps1 -Server dedicated
foreach ($n in "flat-survival", "normal-creative", "void-spectator", "large_biomes-hardcore", "amplified-adventure") {
    java -jar $runner run --scenario "artifacts/presets-dedicated/$n.json" --headless
    if ($LASTEXITCODE) { throw $n }
}
```

統合 25 件は連続採掘と手持ち観測を加える前のビルドで実行した。途中でクライアントのソースを変更すると次の直接起動で `[WARN] stale client artifacts or missing build record` が出た。起動は継続し、再ビルド後の回帰試験で警告は消えた。生成処理の変更はない。専用 5 件と操作・回帰試験は再ビルド後に実行した。[検出範囲](stale.md)

## 回帰試験と配布版

[回帰試験の結果](regression.json) には各実行の時間、画像比較、suite の結果、JUnit の集計を記載した。統合と専用の通常・非表示起動は全 4 件で差分 0 画素。混在 suite は 4 区間 5 件、並列起動した統合・専用の suite は各 2 件とも成功した。

```powershell
foreach ($name in "title-smoke", "dedicated-title-smoke") {
    java -jar $runner run --scenario "$examples/$name.json"
    java -jar $runner run --scenario "$examples/$name.json" --headless
}
java -jar $runner run-suite --suite "$examples/mixed-suite.json" --headless
```

並列実行は次の 2 行を別々の端末で同時に実行する。各端末で先に `$runner` と `$examples` を設定する。

```powershell
java -jar $runner run-suite --suite "$examples/title-smoke-suite.json" --headless
java -jar $runner run-suite --suite "$examples/dedicated-title-smoke-suite.json" --headless
```

[配布版の起動記録](production.json) は [準備手順](prod.md) に従い `--production-client artifacts/production9/client.args` で `title-smoke` を非表示実行した結果。NeoForge が両 Mod を `mods/` 内の jar から読み込んだことを起動ログで確認した。クライアントと統合サーバーのブリッジに接続し、状態検査と画像比較に成功した。所要 26,981 ms、差分 0 画素。公式ランチャーの GUI、認証、配布版専用サーバーは対象外。

公開用の JSON は実行結果から必要な項目を抽出した。起動ログのパスは `mods/` からの相対表記にし、診断やログの本文、認証情報、個人のパス、証拠画像は含めていない。負例の再現には [診断記録](negative.json) の `scenario` オブジェクトをシナリオとして保存する。
