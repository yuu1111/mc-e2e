# Stage 5 verification samples

Stage 5 のワールドフィクスチャ、Void テンプレート、実行ごとの分離、snapshot コミットの検証で実際に出力したレポート。画像・トークン・発見用ファイルは含めない。

## 対象

- `packages/scenario/fixtures/new-normal.json`（新規生成）
- `packages/scenario/fixtures/template-void.json`（Void テンプレート）
- `packages/scenario/fixtures/new-void.json`（テンプレート再生成用の新規生成）
- `packages/scenario/fixtures/templates/void/`（Void ワールドセーブ）
- `packages/scenario/examples/title-smoke.json`（新規生成フィクスチャ）
- `packages/scenario/examples/fixture-template-void.json`（テンプレートフィクスチャ）
- `packages/scenario/examples/title-screen.json`（フィクスチャなし）
- `packages/scenario/examples/regenerate-void-template.json`（テンプレート再生成）

## 実行コマンド

```powershell
# 新規生成フィクスチャ
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\title-smoke.json

# Void テンプレート
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\fixture-template-void.json

# タイトル画面
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\title-screen.json

# Void テンプレート再生成
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\regenerate-void-template.json `
  --template-output void
```

## Files

| File | 内容 |
| --- | --- |
| `title-smoke-result.json` | 新規生成フィクスチャ成功時の `result.json` 実物 |
| `title-smoke-junit.xml` | 同 JUnit XML |
| `title-smoke-bridge.json` | 生成ポートと発見用ファイル照合結果（トークンは redacted） |
| `title-smoke-fixture.json` | `fixture.json` 実物（`applyRequest`、適用後の client/server state） |
| `fixture-template-void-result.json` | Void テンプレート成功時の `result.json` 実物 |
| `fixture-template-void-junit.xml` | 同 JUnit XML |
| `fixture-template-void-bridge.json` | 同 bridge metadata |
| `fixture-template-void-fixture.json` | 同 `fixture.json` |
| `title-screen-result.json` | タイトル画面成功時の `result.json` 実物 |
| `title-screen-junit.xml` | 同 JUnit XML |
| `title-screen-bridge.json` | 同 bridge metadata |
| `regenerate-void-template-result.json` | テンプレート再生成成功時の `result.json` 実物 |
| `regenerate-void-template-junit.xml` | 同 JUnit XML |
| `regenerate-void-template-bridge.json` | 同 bridge metadata |
| `regenerate-void-template-fixture.json` | 同 `fixture.json` |
| `repeats.json` | 3 シナリオ × 5 回の実行結果（duration、exit code、artifact path） |
| `parallel.json` | 2 シナリオ同時実行の wall time、overlap、ポート、seed |
| `parallel-title-smoke-*` / `parallel-fixture-template-void-*` | 並列実行の result / bridge / fixture / JUnit XML |
| `snapshot-metadata.json` | コミット済み snapshot のサイズ・SHA-256・比較結果 |
| `build-test-summary.json` | `./gradlew build` と `./gradlew test` の結果 |
| `void-template-metadata.json` | `packages/scenario/fixtures/templates/void.json` のコピー |

## サンプル実行結果

### 新規生成フィクスチャ（new-normal）

- exit code: 0、duration: 39,556 ms
- state で確認: `seed=1234567890`, `generateStructures=true`, `bonusChest=false`, `difficulty=normal`, `defaultGameMode=survival`, `allowCommands=true`, `hardcore=false`, `tickFrozen=true`
- gamerule: `advance_time=false`, `advance_weather=false`, `spawn_mobs=false`, `keep_inventory=true`, `mob_griefing=false`
- spawnPoint: `(7, 69, -6)`, player: `(7.5, 100.0, -5.5)`, yaw 0, pitch 90, health 20, food 20, saturation 5, selectedSlot 0
- inventory: `hotbar.0=minecraft:stone 64`, `hotbar.1=minecraft:diamond_pickaxe`
- snapshot `packages/scenario/examples/title-smoke-snapshots/world.png`: 99,614 bytes、SHA-256 `a3c7d33e7397057e07d2b2b5e21fe2868d64a77c4df5cce7805a69f9e8441528`、`match=true`, `diffPixels=0`, `maxChannelDelta=1`

### Void テンプレート（template-void）

- exit code: 0、duration: 28,550 ms
- state で確認: `seed=0`, `generateStructures=false`, `bonusChest=false`, `difficulty=normal`, `defaultGameMode=survival`, `allowCommands=true`, `hardcore=false`, `tickFrozen=true`
- spawnPoint: `(2, 100, 2)`, player: `(2.5, 100.0, 2.5)`, yaw 0, pitch 90, health 20, food 20, saturation 5, selectedSlot 0
- snapshot `packages/scenario/examples/fixture-template-void-snapshots/world.png`: 103,747 bytes、SHA-256 `bfb1b5b4fed8854c88744a3817adcb002e4751bdfc9635b1a71bffb06d54902f`、`match=true`, `diffPixels=0`, `maxChannelDelta=3`

### タイトル画面（title-screen）

- exit code: 0、duration: 23,709 ms
- snapshot `packages/scenario/examples/title-screen-snapshots/title.png`: 1,033,835 bytes、SHA-256 `864a24ea1e52009a20fcd0918a4acf458beb5744c792f3ef9544fef5b12d00bf`、`match=true`, `diffPixels=0`, `maxChannelDelta=0`

### テンプレート再生成（regenerate-void-template）

- exit code: 0、duration: 38,271 ms
- `new-void` フィクスチャで Void ワールドを作成し、`commands` で 5×5 の石プラットフォームを作成
- `--template-output void` で `packages/scenario/fixtures/templates/void/` を更新
- state で `seed=0`, `generateStructures=false`, `bonusChest=false` を確認

## 5 回反復

| scenario | 成功 | 平均 | 最小 | 最大 |
| --- | --- | --- | --- | --- |
| `title-smoke` | 5/5 | 37,977 ms | 35,738 ms | 41,198 ms |
| `fixture-template-void` | 5/5 | 29,197 ms | 28,550 ms | 29,782 ms |
| `title-screen` | 5/5 | 22,586 ms | 20,883 ms | 24,960 ms |

15 回すべて exit code 0。snapshot はすべて一致した。

## 並列実行

- `title-smoke` と `fixture-template-void` を同時に起動した。
- wall time: 42,863 ms、2 プロセスの実行時間は重なっている（`overlap=true`）。
- 両方 exit code 0。`title-smoke` は 42,524 ms、`fixture-template-void` は 37,965 ms。
- ポート: title-smoke は client 60975 / server 60976、template-void は client 60977 / server 60978 で重複なし。
- seed も title-smoke は 1234567890、template-void は 0 で、別 profile／別 artifacts に出力された。

## フレーク分析と対策

### 一人称の構えとレシピトースト

最初の `title-smoke` 5 回反復では、ワールド snapshot が 5/5 不一致になった（`diffPixels` 12,831〜48,078）。差分は画面右下の持ち物／腕の構えと、レシピ通知の表示に集中していた。

- クライアント state に `firstPersonSettled` を追加し、持ち物の構えアニメーションと攻撃クールダウンが落ち着くまで待つようにした。
- クライアント state に `notificationsClear` を追加し、レシピなどのトースト通知が表示待ち・キューを含めて空になるまで待つようにした。
- その後、最終コードで `title-smoke` は 5/5 一致した。

### タイトル画面のホバー

`title-screen` の 5 回反復では、5/5 が `diffPixels=1,744` で不一致になった。差分は Multiplayer ボタンのホバー枠で、実行時のマウス位置に依存していた。

- メニュー画面（Screen が開いている状態）の撮影前に、SDL でカーソルをウィンドウ左上の非 UI 位置へ移動するようにした。
- その後、最終コードで `title-screen` は 5/5 一致した。

### 並列実行

並列実行では次の 3 つが発生し、それぞれ対策した。

1. Gradle の configuration cache が異なるプロパティの実行間で混ざり、新規生成のはずのクライアントが別実行の quick play 引数で起動した。ランナーの Gradle 起動に `--no-configuration-cache` を追加した。
2. ウィンドウのフォーカス喪失で PauseScreen が開いた。クライアント起動時に `pauseOnLostFocus` を実行時 false にした。
3. OS のマウス移動でプレイヤーの yaw が変化した。クライアントは毎 tick マウスグラブを解放し、ゲームプレイ中のマウス回転を無効にした。

最終コードでは、並列 2 本が両方成功し、プロファイル・ポート・成果物が分離されていることを確認した。

## テスト

- `./gradlew build` 成功。
- `./gradlew test` 成功。
- 単体テスト 60 件成功（protocol 25、scenario 16、runner-cli 19）、失敗 0、スキップ 0。
- フィクスチャ定義のパース・バリデーション、テンプレート／既存ワールドのコピーと書き戻し、run ID 分離、quick play 引数、fixture state の検証をテストしている。

## 注意

- トークンは `bridge.json` で redacted されている。発見用ファイルとログはこのディレクトリに含めない。
- 画像はこのディレクトリに含めない。コミット対象の snapshot は `packages/scenario/examples/*-snapshots/` にある。
- ワールド撮影は、固定プラットフォームを見下ろす構図と条件待ちで安定させている。一般的なワールドの見た目を評価する用途ではない。
- 既存ワールド流用はコピーイン／コピーバック方式。クラッシュ時は変更が元のワールドに書き戻されない。
- データパック／リソースパックの適用は未実装（ルート README に設計のみ記載）。
