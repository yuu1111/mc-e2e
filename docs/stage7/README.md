# Stage 7 実装・検証レポート

Stage 7 では、Stage 6 の統合／専用サーバー経路と snapshot／診断を維持したまま、headless 実行、suite 実行、fixture 準備の計測と短縮を追加した。検証環境は Windows 11、Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Java 25、Gradle 9.2.1、ModDevGradle 2.0.151。

## 1. headless 実行

### 方式

1. Mod 初期化時に SDL hint でウィンドウの activate を抑止する。
2. `Window.show()` を Mixin で抑止し、ウィンドウ生成フラグに `SDL_WINDOW_NOT_FOCUSABLE` を追加する。
3. `ClientStartedEvent` で LWJGL SDL を直接呼び、フルスクリーン解除、非表示、非フォーカス化、マウスグラブ／相対モード解除を行う。
4. 毎クライアント tick で非表示・非フォーカス・マウス非キャプチャを維持し、崩れたらクライアントを停止する。
5. 音声は子プロセスの `ALSOFT_DRIVERS=null` と `SDL_AUDIODRIVER=dummy` で無効化する。

最初に LWJGL の `SDL_HideWindow` だけで試した。描画・スクリーンショット・UI 操作は継続できたが、`Window.show()` が先に実行されるため初期表示を抑止できず、SDL のフォーカス系フラグが立つ場合があった。そこで上記の Mixin を併用し、ウィンドウ生成時から非表示・非フォーカスとしている。javaagent ではなく Mod の Mixin を使う。

### 実行時検証と fail-closed

- `Window.show` が抑止されたことをフラグで確認し、抑止されていなければ起動を失敗させる。
- ウィンドウが hidden、input focus なし、mouse grab なし、mouse relative mode なし、fullscreen なしであることを SDL のフラグで検証する。
- `MouseHandler`、`ClipboardManager`、`Blaze3D`（URL open）、`MessageBox` の Mixin が適用されたことを、static initializer のマーカーとクリップボードの往復プローブで確認する。いずれかが欠けた場合は起動を失敗させる。
- `MCE2E_HEADLESS_FORCE_FAIL=1` は fail-closed の確認用フックで、headless 初期化を意図的に失敗させる。

`ClientState` に `headless`、`windowHidden`、`windowFocused`、`windowMouseGrabbed`、`windowMouseRelativeMode` を追加した。実行結果は次のとおり。

| 項目 | 通常実行 | headless 実行 |
| --- | --- | --- |
| `headless` | false | true |
| `windowHidden` | false | true |
| `windowFocused`（input focus） | false | false |
| `windowMouseGrabbed` | false | false |
| `windowMouseRelativeMode` | false | false |
| OpenAL | 通常デバイス | `OpenAL Soft on No Output` |

### OS 連携の抑止

headless 時のみ、次の Minecraft 側処理を Mixin で無効化する。

- クリップボードの読み書き（`ClipboardManager`）
- URL のオープン（`Blaze3D.openUri`）
- メッセージボックス（`MessageBox.error` / `errorWithContinue`）
- マウスのグラブ／解放（`MouseHandler.grabMouse` / `releaseMouse`）

Marrow 水準を目標に、SDL ウィンドウの非表示、フォーカス抑止、マウス抑止、音声無効化、クリップボード／URL／メッセージボックス抑止まで実装した。ただし、javaagent による SDL3/GLFW のグローバルパッチや専用の仮想ディスプレイ分離ではなく、Minecraft／NeoForge の Mod 内 Mixin と SDL hint、LWJGL 呼び出しによる実装である。OS 全体のフォーカスや他プロセスへの影響を完全に遮断するものではない。

## 2. suite 実行

`run-suite --suite <file>` で、同一 fixture・同一 server mode の複数シナリオを 1 クライアント／1 サーバー起動で順次実行する。

- suite ファイルは JSON オブジェクト（`name` は任意、`scenarios` は必須の文字列配列）または文字列配列。
- シナリオの相対パスはリポジトリルート基準。
- シナリオごとに `name` が一意であること、fixture が同一であること、server mode が同一であることを起動前に検証する。異なる場合はエラーにする。
- フィクスチャ準備は 1 回だけ行い、ワールド状態はシナリオ間で共有される。読み取り専用または自前で状態を戻すシナリオを順に並べる前提。
- シナリオごとに `result.json`、`junit.xml`、`timings.json`、失敗時の診断／ログを別ディレクトリへ出す。suite 全体は `suite.json` に保存する。
- 既定は失敗時に停止し、後続を `skipped` として記録する。`--continue-on-failure` を付けると後続も実行する。いずれの場合も 1 件でも失敗すれば終了コードは 1。
- `--template-output` は suite では使えない。

### 失敗時の挙動

一時シナリオ（`suite-pass-one`、`suite-fail`、`suite-pass-two`）で確認した。

- `suite-stop-on-failure`: pass → fail（状態タイムアウト）→ skip。終了コード 1。
- `suite-continue-on-failure`（`--continue-on-failure`）: fail → pass。終了コード 1。

## 3. fixture 準備の計測と短縮

### 内訳

`FixtureSetup` に次の段階別タイミングを追加した。

- `fixtureUiAutomationMs`: 統合サーバーの `CreateWorldScreen` 自動操作
- `fixtureWorldReadyMs`: ワールド／プレイヤー状態の ready 待ち
- `fixtureServerReadyMs`: サーバーブリッジとプレイヤー待ち（内訳に `fixtureServerBridgeWaitMs` / `fixturePlayerWaitMs`）
- `fixtureApplyMs`: `/fixture/apply`
- `fixtureServerVerifyMs` / `fixtureClientVerifyMs`: 適用結果の state 検証
- `fixtureToastClearMs`: トーストクリアと HUD 補正
- `fixtureReportMs`: `fixture.json` の書き出し

headless の `title-smoke` での実測（最適化前 → 最適化後）は次のとおり。合計 35,468 ms → 31,039 ms、fixture 準備 16,990 ms → 12,448 ms。

| 段階 | 最適化前 | 最適化後 |
| --- | ---: | ---: |
| `fixtureUiAutomationMs` | 7,633 | 7,539 |
| `fixtureWorldReadyMs` | 2,806 | 2,699 |
| `fixtureApplyMs` | 48 | 47 |
| `fixtureClientVerifyMs` | 6,406 | 2,024 |
| `fixtureToastClearMs` | 0 | 57 |
| その他（server verify / report / 待ち合わせ） | 97 | 82 |
| `fixtureSetupMs` | 16,990 | 12,448 |

fixture 適用そのものは約 50 ms で、約 15 秒の大半はワールド作成 UI、ワールド ready、クライアントの描画 ready 待ちだった。

### 短縮内容と snapshot の再生成

- fixture 準備の最後にトーストをクリアする `/toasts/clear` を追加した。従来はレシピトーストの消滅を待つためにクライアント検証が約 6 秒かかっていた。
- `Hud.vignetteBrightness` は実行時間で徐々に収束するため、fixture 準備時に現在の明るさから最終値へ即時設定する `/hud/vignette/settle` を追加した。これにより同じワールドでも待ち時間で見た目が変わらない。
- `firstPersonSettled` に HUD の選択アイテム名ツールチップの消滅待ちを追加し、一時的なツールチップを snapshot に含めないようにした。
- 上記の HUD 補正により見た目が変わるため、`title-smoke`、`fixture-template-void`、`dedicated-title-smoke` の snapshot を通常実行で再生成した。`title-screen` は変更なし。
- 現在の snapshot の SHA-256 は `snapshot-metadata.json` に記録した。

## 4. 起動コストの評価

クライアント／サーバーのログに、ランナー起動からの相対時刻を追加した。

- `clientJvmStartAfterLaunchMs` / `serverJvmStartAfterLaunchMs`
- `clientModInitAfterLaunchMs` / `serverModInitAfterLaunchMs`
- `clientStartedAfterLaunchMs` / `serverReadyAfterLaunchMs`

headless `title-smoke` の例:

| マーカー | 起動からの時間 |
| --- | ---: |
| JVM 起動 | 7,040 ms |
| クライアント Mod 初期化 | 14,713 ms |
| クライアントブリッジ開始 | 16,492 ms |
| サーバー ready | 24,157 ms |

Gradle Wrapper 経由の起動には約 7 秒かかっている。ModDevGradle の `runClient` は `net.neoforged.devlaunch.Main` と生成済み argfile、クラスパス、Mod ソースセットの環境に依存するため、直接 Java 起動に置き換える場合はこれらの管理と古いビルドの検出が必要になる。今回は安全性を優先して Gradle 経由を維持し、suite で起動を 1 回にまとめることで起動コストを償却した。

## 5. 検証結果

| 検証 | 実行 | 結果 |
| --- | --- | --- |
| 単体テスト | `./gradlew test` | 70 件成功（protocol 25、scenario 18、runner-cli 27） |
| 通常実行 `title-smoke` | `stage7-normal-title-smoke` | 成功、31,555 ms、snapshot 一致 |
| headless `title-smoke` | `stage7-headless-title-smoke` | 成功、31,039 ms、snapshot 一致 |
| headless `fixture-template-void` | `stage7-headless-template-void` | 成功、snapshot 一致 |
| headless `title-screen` | `stage7-headless-title-screen` | 成功、snapshot 一致 |
| headless 統合 suite | `stage7-parallel-integrated`（並列実行） | 2 シナリオ成功、42,480 ms |
| headless 専用 suite | `stage7-parallel-dedicated`（並列実行） | 2 シナリオ成功、56,944 ms |
| 統合 suite（単独） | 20261226-045650-dec605 | 2 シナリオ成功、32,400 ms |
| 専用 suite（単独） | 20261226-050146-56468f | 2 シナリオ成功、45,479 ms |
| suite 失敗時停止 | 一時シナリオ | pass → fail → skip、終了コード 1 |
| suite 失敗後継続 | 一時シナリオ | fail → pass、終了コード 1 |
| headless fail-closed | `MCE2E_HEADLESS_FORCE_FAIL=1` | クライアントが例外で終了、ランナー終了コード 1 |
| 並列 headless | 統合 suite + 専用 suite を同時実行 | 両方成功 |

通常の `title-smoke` は Stage 6 の記録 33,840 ms から 31,555 ms へ、headless は 31,039 ms になった。suite は 1 回の起動で 2 シナリオを実行し、単独実行を 2 回繰り返す場合（約 62〜64 秒）より短い。

### ドキュメント内の実レポート

- `normal-title-smoke-result.json` / `normal-title-smoke-timings.json`
- `headless-title-smoke-result.json` / `headless-title-smoke-junit.xml` / `headless-title-smoke-timings.json` / `headless-title-smoke-fixture.json`
- `headless-template-void-result.json` / `headless-template-void-junit.xml`
- `headless-title-screen-result.json` / `headless-title-screen-junit.xml`
- `integrated-suite-sequential.json` / `dedicated-suite-sequential.json`
- `integrated-suite-parallel.json` / `dedicated-suite-parallel.json`
- `integrated-suite-title-smoke-result.json` / `integrated-suite-title-smoke-junit.xml`
- `integrated-suite-title-smoke-state-result.json`
- `dedicated-suite-dedicated-title-smoke-result.json` / `dedicated-suite-dedicated-title-smoke-junit.xml`
- `dedicated-suite-dedicated-title-smoke-state-result.json`
- `fail-closed-result.json`（`MCE2E_HEADLESS_FORCE_FAIL=1` で失敗させた実行の生レポートを絶対パス除去したもの）
- `snapshot-metadata.json`

## 6. 制約と未完了

- 検証は Windows 11 と Vulkan のみ。Linux / macOS は未検証。
- headless は完全なオフスクリーン描画ではなく、SDL ウィンドウを生成して非表示・非フォーカス化する方式。GPU と Vulkan が必要。
- Mixin は Minecraft 26.4.1 / NeoForge 26.4.1.5-beta のクラス・メソッド名に依存する。バージョン更新時は Mixin の適用検証で失敗する可能性がある。
- クリップボードは往復プローブで実動作を確認した。URL open とメッセージボックスは Mixin の適用マーカーまで確認し、実際の OS ダイアログ／ブラウザ起動を伴う live テストはしていない。
- suite は同一 fixture・同一 server mode が必須で、ワールド状態はシナリオ間で共有される。fixture が異なる場合の自動再起動は行わない。
- Gradle 経由の起動オーバーヘッド（約 7 秒）は残している。direct launch は未実装。
- `--template-output` は suite では使えない。
- 並列実行では 2 suite 同時実行時に各 suite の終了時間が単独実行より約 10〜11 秒伸びる（リソース競合）。
