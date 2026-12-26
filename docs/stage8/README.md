# Stage 8 検証記録（2026-12-26）

開発用の実行環境で、既存の画像やシナリオを変えずに Gradle の起動待ちとワールド作成画面への依存を減らせるかを確認した。Windows 11、Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Java 25、Gradle 9.2.1、ModDevGradle 2.0.151 を使用した。

## 直接起動の比較

同じビルドの headless 実行を、統合と専用それぞれで直接起動、Gradle 経由の順に 1 回ずつ直列に測定した。単位は ms。合計には fixture 準備、画像比較、終了処理を含むが、事前ビルドは含まない。

| シナリオ | 起動方式 | サーバー JVM まで | クライアント JVM まで | 合計 |
| --- | --- | ---: | ---: | ---: |
| title-smoke | [Gradle](gradle-timings.json) | 同一 JVM | 7,077 | 30,286 |
| title-smoke | [直接](new-timings.json) | 同一 JVM | 57 | 23,369 |
| dedicated-title-smoke | [Gradle](server-gradle-timings.json) | 7,330 | 7,514 | 45,124 |
| dedicated-title-smoke | [直接](server-timings.json) | 55 | 68 | 29,973 |

各 JVM の時間はそれぞれの起動要求から測った。合計の差は統合 6,917 ms、専用 15,151 ms。専用はサーバーとクライアントの両方で Gradle を省ける。キャッシュや負荷を統制した反復試験ではない。

初回の専用直接起動では、起動と並行してクライアントを再コンパイルした際に `WindowMixin` が見つからず、ブリッジがタイムアウトした。表はビルド完了後に両方式を測り直した結果。直接起動の複数実行は可能だが、実行中にクラス出力を更新しないこと。

## HUD と統合ワールド

- [補正あり](hud-on-fixture.json)：`hudCalls` にトースト消去と周辺減光の収束を記録。[統合](hud-on-result.json) と [専用](dedicated-result.json) の画像はどちらも `diffPixels=0`。
- [補正なし](hud-off-fixture.json)：`hudStabilize=false`、`hudCalls={}`。`notificationsClear` と `firstPersonSettled` はどちらも true。[状態確認](hud-off-result.json) は成功。OFF の画像一致は要件にせず、[計測](hud-off-timings.json) ではクライアント状態の確認に 6,330 ms を要した。別の suite と同時に実行したため、直列測定との単純比較はできない。
- 統合の新規生成は `WorldOpenFlows.createFreshLevel` を使う。タイトル画面の準備待ちは残るが、ボタン操作はない。生成と入場後の待機は `fixtureWorldCreateMs` と `fixtureWorldReadyMs` に分けた。

## URL とメッセージボックス

headless の初期化で Minecraft の実メソッドを同期的に呼び、引数の同一性と Mixin のキャンセル、続行確認の戻り値を検査した。URL のタスク登録と SDL の両ダイアログ関数の直前にも停止条件を置いた。以下は `s8-new` のクライアントログから検証行だけを抜粋したもの。

```text
mc-e2e headless live probe: Blaze3D.openUri=cancelled MessageBox.error=cancelled MessageBox.errorWithContinue=cancelled(false) URL submissions=0 SDL dialogs=0
```

上記の経路ではブラウザやダイアログの起動要求が OS に渡らなかった。無関係のプロセスや他の Mod の動作を監視する検査ではない。

## 混在 suite

[混在 suite](mixed-suite.json) は 4 区間、再起動 3 回で 5 件すべて成功した（100,347 ms）。実行順は統合の `title-smoke` と `title-smoke-state` → [Void テンプレート](fixture-template-void-result.json) → 専用の `dedicated-title-smoke` → fixture なしの [タイトル](title-screen-result.json)。4 件の画像比較はいずれも `diffPixels=0`。時間は他の検証との並列実行を含む。

初回は最終区間で Multiplayer ボタンのホバー枠に 1,744 ピクセルの差が出た。headless の画面撮影時にゲーム内のマウス座標だけを左上に移してから再検証した。基準画像、比較範囲、許容値は変更していない。

## 既存サンプルと失敗時の挙動

| 条件 | 結果 |
| --- | --- |
| 通常表示・直接起動 | [統合](normal-result.json) 27,787 ms、[専用](normal-server-result.json) 38,338 ms。両方とも既存画像に一致し、OS 抑止の検査ログなし |
| headless・並列 | [統合 suite](parallel-i.json) 33,503 ms、[専用 suite](parallel-d.json) 43,547 ms。各 2 件成功 |
| 統合の新規 Void | [regenerate-void-template](new-void-result.json) で生成と状態検査に成功。既存テンプレートを変更しないよう `--template-output` は指定していない |
| [既定の停止](stop-suite.json) | failed → skipped → skipped、終了コード 1 |
| [失敗後も継続](continue-suite.json) | failed → passed → 再起動 → passed、終了コード 1 |

失敗検査では一時的に fixture なしで `inWorld: true` を要求する `assertState` を先頭に置き、`title-screen` と `title-smoke-state` を続けた。区間の準備自体が失敗する場合は、存在しないテンプレートを使う単体テストで `not-run` と `skipped` の違いを確認した。

## 再現手順

Java 25 を使い、リポジトリルートから PowerShell で実行する。比較は他のビルドやゲームを実行していない状態で行う。並列検査だけは最後の 2 行を別の端末で同時に実行する。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\gradlew.bat test
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$examples = "packages/scenario/examples"
foreach ($name in "title-smoke", "dedicated-title-smoke") {
    java -jar $jar run --scenario "$examples/$name.json" --headless
    java -jar $jar run --scenario "$examples/$name.json" --headless --gradle-launch
    java -jar $jar run --scenario "$examples/$name.json"
}
java -jar $jar run --scenario "$examples/hud-off.json" --headless
java -jar $jar run --scenario "$examples/regenerate-void-template.json" --headless
java -jar $jar run-suite --suite "$examples/mixed-suite.json" --headless
java -jar $jar run-suite --suite "$examples/title-smoke-suite.json" --headless
java -jar $jar run-suite --suite "$examples/dedicated-title-smoke-suite.json" --headless
```

ビルド成功。JUnit は protocol 25 件、scenario 19 件、runner-cli 33 件、計 77 件成功。失敗・エラー・スキップは 0 件。手順では自動生成の run ID を使用する。保存した実測では識別用に `--run-id` を指定した。

実レポートの相対パスは実行時の配置を示す。profile、ログ全体、認証情報、証拠画像は収録していない。Windows 以外の環境、全ワールドプリセット、本番ランチャーでは未検証。
