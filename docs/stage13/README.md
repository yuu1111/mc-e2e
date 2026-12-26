# Stage 13 実機検証

Windows 11、GeForce RTX 3060、Vulkan、Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Java 25、Gradle 9.2.1 で検証した。実行を並行させたため、所要時間は起動方式の性能比較には使えない。

## サーバーと画面の照合

[統合の結果](machine-integrated.json) と [専用の結果](machine-dedicated.json) は各 44 ステップ。機械のスロットにダイヤを入れ、プレイヤーへドラッグで戻し、再投入した。操作の受付とは別に、サーバーイベント、BlockEntity の公開値、画面の意味情報を調べた。最終値は両側とも個数 1、ページ 2、出力 4、進行度 10、電力 40 だった。表示専用ゲージのクリック、出力 11、存在しないドラッグ先はそれぞれ `not_actionable`、`out_of_range`、`target_not_found` で拒否された。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test --rerun-tasks
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$ex = "packages/scenario/examples"
foreach ($mode in "integrated", "dedicated") {
    foreach ($n in 1, 2) {
        $id = "machine-$mode-$n"
        java -jar $jar run --scenario "$ex/machine-$mode.json" --headless --test-mod --run-id $id
        ffmpeg -v error -i "artifacts/runs/$id/video/machine.avi" -pix_fmt rgb24 -f framehash -hash sha256 -
    }
}
```

## 動画の再現性

[比較結果](recordings.json) は同じ構成の 2 回をフレーム番号ごとに比較したもの。`source` はエンコード前の PNG、`decoded.hashes` は MJPEG を RGB24 に復号した画素の SHA-256。両者を直接比べるのではなく、それぞれを別の実行の同じ形式と比べた。

| 構成 | 通知待ちなし・全画面 | 通知待ちなし・機械領域 | 通知待ちあり・全画面 | 待ちありの実行時間（秒） |
| --- | ---: | ---: | ---: | ---: |
| 統合 | 4/10 | 10/10 | 10/10 | 58.034、54.636 |
| 専用 | 2/10 | 10/10 | 10/10 | 84.827、60.461 |

待ちなしでは右上の通知領域に差が出た。復号時に `-vf crop=448:320:416:192` を指定すると機械領域はすべて一致した。現行例では `tick freeze` の前に `notificationsClear:true` を待つ。全画面の一致数は PNG と復号後で同じだった。専用の録画中に Windows の実行ジョブが中断したため、その試行は集計せず、非表示で再実行した。

録画は 1280×720、10 fps、1 秒、無音。進行度がサーバーと画面で 1 ずつ増えたことを確認し、描画を 3 回見送って毎回 1 枚撮った。各動画内の 10 枚はすべて異なる。同期対象は進行度 1～10 であり、描画時計や任意の背景アニメーションの一致は保証しない。

## Stage 12 の起動方式別検証

[起動結果](launch.json) の 4 ケースで各 24 ステップが成功した。独立 Mod のコンソールを開き、電源の off → on、サーバーイベント `mce2e_test:used`、動画 10 枚（異なる画面は 2 種類）を確認した。配布版は Stage 9 で準備した信頼済みのローカル引数ファイルを再利用した。専用構成で配布版を使うのはクライアントだけで、サーバーは開発用の直接起動。

```powershell
foreach ($mode in "integrated", "dedicated") {
    java -jar $jar run --scenario "$ex/console-$mode.json" --headless --test-mod --gradle-launch
    java -jar $jar run --scenario "$ex/console-$mode.json" --headless --test-mod --production-client artifacts/production9/client.args
}
```

## 回帰と drive

[回帰結果](regression.json) は自動テスト 122 件、個別実行 13 件、suite 3 本。統合・専用のタイトル例だけは通常表示と非表示の両方を試した。画像照合 3 件はいずれも差分 0 画素。統合・専用の suite は並列で、混在 suite は 4 区間に分けて実行した。再現コマンドは [前段の回帰手順](../stage12/README.md) と同じ。通常表示を避けるには `--headless` のないタイトル実行を省く。

[drive の実測](drive.json) は統合・専用でそれぞれ起動と停止を含む 43 回の CLI 呼び出しを確認した。機械を設置し、スロット操作、サーバー観測、意味情報の照合、同期録画、移動、停止まで実行した。どちらも復号した 10 枚がすべて異なった。個別の観測値はログが残った統合のみを掲載した。[操作例](../../README.md) と `java -jar $jar drive skill` を参照。

公開用の記録は実行結果の抜粋で、動画、証拠画像、個人識別子、ローカルの絶対パスは含めていない。
