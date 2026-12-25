# Stage 6 verification samples

Stage 6 のモジュール再配置、専用サーバー自動起動、Stage 5 レビュー改善の検証で出力したレポート。画像・トークン・発見用ファイルは含めない。

## モジュール再配置

| 旧パス | 新パス |
| --- | --- |
| `protocol/` | `packages/protocol/` |
| `agent-client/` | `packages/agent-client/` |
| `agent-server/` | `packages/agent-server/` |
| `scenario/` | `packages/scenario/` |
| `runner-cli/` | `packages/runner-cli/` |

- `git mv` で移動したため、Git の履歴はリネームとして追える。
- `settings.gradle` の include と各 `build.gradle` の project 参照を `:packages:*` に変更した。
- ランナーの Gradle タスクは `:packages:agent-client:runClient` / `:packages:agent-server:runServer`。
- シナリオ例・フィクスチャ・テンプレートは `packages/scenario/examples/` と `packages/scenario/fixtures/` に残した。
- README と docs のモジュールパスを `packages/...` に更新した。

## 専用サーバー自動起動

シナリオ JSON のトップレベルに `"server": "dedicated"` を書くと、ランナーは専用サーバーとクライアントを起動する。省略時は従来どおり `integrated`。

### 起動と接続

1. `profile/runs/<run-id>/client/` と `profile/runs/<run-id>/server/` を用意する。
2. 専用サーバー用に `eula.txt`（`eula=true`）と `server.properties` を生成する。
3. `runServer` を起動し、`MCE2E_SERVER_PORT` / `MCE2E_SERVER_TOKEN` で渡したブリッジの発見用ファイルと `/health` を待つ。
4. クライアントを `runClient` で起動し、`--quickPlayMultiplayer 127.0.0.1:<minecraftServerPort>` で接続する。
5. クライアントのブリッジ起動後、`/fixture/apply` で実行時オプションを適用し、client/server state を検証する。
6. 終了時はクライアントへ `/quit` を送って終了を待ち、その後サーバーへ `stop` コマンドを送って終了を待つ。

### server.properties

- `server-ip=127.0.0.1`、`online-mode=false`、`enforce-secure-profile=false`、`white-list=false`、`max-players=4`。
- `server-port` は実行ごとに空きポートを割り当てる。ブリッジのポートとは別に 1 つ消費する。
- `level-name` はフィクスチャの `worldName`。
- `source=new` では `level-seed`、`level-type`、`generator-settings`、`generate-structures` を書き込む。
  - normal: `level-type=minecraft:normal`
  - flat: `level-type=minecraft:flat`、classic flat の generator-settings
  - void: `level-type=minecraft:flat`、`minecraft:the_void` の generator-settings
  - large_biomes: `level-type=minecraft:large_biomes`
  - amplified: `level-type=minecraft:amplified`
- `bonusChest` は `server.properties` に項目がないため、`runServer` に `--bonusChest` を渡す（Gradle プロパティ `mce2eBonusChest=true`）。
- `source=template` / `source=existing` は、事前にサーバーの `level-name` ディレクトリへワールドをコピーし、サーバーにそのワールドを読み込ませる。
- `gamemode` / `difficulty` / `hardcore` は生成時に設定し、`allowCommands` などは `/fixture/apply` でも適用する。
- EULA は開発環境向けに `eula=true` を自動生成する。オンライン認証を無効化したオフラインモードで動かすため、本番用途ではない。

### ポート・トークン・成果物

- クライアント／サーバーのブリッジは環境変数 `MCE2E_CLIENT_*` / `MCE2E_SERVER_*` を使う。
- 発見用ファイルはクライアントが `profile/runs/<run-id>/client/`、専用サーバーが `profile/runs/<run-id>/server/` に書く。
- `bridge.json` には `serverMode`、クライアント／サーバーのブリッジポート、専用サーバーの `minecraftServerPort`、発見用ファイルの照合結果を保存する。トークンは redacted。
- 失敗時はクライアントとサーバーの両方の state、ログ、Gradle ログ、診断 JSON を残す。
- 実行時間の内訳を `timings.json` に保存する。

## サンプルシナリオ

- `packages/scenario/examples/dedicated-title-smoke.json`: `new-normal` フィクスチャを専用サーバーで生成し、クライアントで接続、state 確認、snapshot 比較を行う。
- 実行コマンド:

```powershell
java -jar packages\runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages\scenario\examples\dedicated-title-smoke.json
```

## 最終検証結果

- `./gradlew build` 成功。
- `./gradlew test` 成功。単体テスト 68 件成功（protocol 25、scenario 18、runner-cli 25）、失敗 0、スキップ 0。
- 統合サーバーの既存サンプルは引き続き成功した。

| scenario | mode | duration | snapshot |
| --- | --- | --- | --- |
| `title-smoke` | integrated | 33,840 ms | `match=true`, `diffPixels=0`, `maxChannelDelta=2` |
| `fixture-template-void` | integrated | 29,451 ms | `match=true`, `diffPixels=0`, `maxChannelDelta=2` |
| `title-screen` | integrated | 22,374 ms | `match=true`, `diffPixels=0`, `maxChannelDelta=0` |
| `dedicated-title-smoke` | dedicated | 48,401 ms | `match=true`, `diffPixels=0`, `maxChannelDelta=0` |

### 起動時間の内訳

| scenario | profile | fixture準備 | server起動 | client起動 | fixture適用 | steps | shutdown | total |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `title-smoke` | 10 ms | 0 ms | - | 15,949 ms | 16,205 ms | 319 ms | 1,347 ms | 33,840 ms |
| `fixture-template-void` | 9 ms | 35 ms | - | 17,309 ms | 10,953 ms | 309 ms | 826 ms | 29,451 ms |
| `title-screen` | 9 ms | - | - | 17,368 ms | - | 4,332 ms | 657 ms | 22,374 ms |
| `dedicated-title-smoke` | 11 ms | 0 ms | 15,858 ms | 14,902 ms | 15,399 ms | 327 ms | 1,894 ms | 48,401 ms |

### 並列実行

- 統合サーバーの `title-smoke` と専用サーバーの `dedicated-title-smoke` を同時に実行した。
- 両方 exit 0。wall time 63,311 ms、実行時間は重複した。
- ポート: title-smoke は client 54913 / server 54914、dedicated は client 54915 / server 54916 / Minecraft 54917 で重複なし。
- profile と artifacts も run ごとに分離された。

### 専用サーバーの追加確認

一時シナリオで、サンプル以外の経路も確認した。

- 専用サーバー + `template-void`: 54,423 ms で成功。テンプレートのコピーと quick play multiplayer 接続を確認。
- 専用サーバー + `new-void`: 53,870 ms で成功。`level-type=minecraft:flat` と `generator-settings` による Void 生成を確認。
- 専用サーバー + `existing`: 42,680 ms で成功。コピーイン／コピーバック、変更の永続化、バックアップ／ジャーナルの後始末を確認。
- 専用サーバー + `new-normal`（`bonusChest=true`）: 45,457 ms で成功。server state の `bonusChest=true` を確認。

## Stage 5 レビュー改善

### 起動時間とクライアント使い回し

- 起動時間を `timings.json` に記録するようにした。上記のとおり、統合サーバーでは client 起動が約 16〜17 秒、fixture 適用が約 11〜16 秒、専用サーバーでは server 起動が約 16 秒、client 起動が約 15 秒、fixture 適用が約 15 秒。シナリオ本体の steps は約 0.3〜4.3 秒。
- クライアント使い回しは Stage 6 では実装していない。理由は、1 クライアントで複数シナリオを安全に再利用するには、同じフィクスチャ／同じワールド／同じサーバーモードであることが前提で、既存のサンプルは `new-normal`、`template-void`、フィクスチャなしの 3 種類に分かれているため。異なるフィクスチャを切り替えるにはワールドの切断・再読み込みかクライアント再起動が必要になる。
- 同じフィクスチャの複数シナリオを 1 クライアントで実行する `run-suite` 相当は今後追加できる。ただしシナリオ間でワールド・プレイヤー・gamerule が共有されるため、シナリオごとの状態リセット（fixture runtime の再適用やコマンドの冪等性確認）が必要。

### docs の絶対パス除去

- `docs/` と README の Windows 絶対パスを相対パスまたは `[absolute-path]` に置換した。
- ランナーの `result.json`、`junit.xml`、`fixture.json`、`diagnostics.json`、コピーするログに `ReportSanitizer` を適用し、リポジトリルート配下は相対パス、それ以外の Windows 絶対パスは `[absolute-path]` に置換するようにした。
- `bridge.json` のトークンは従来どおり redacted。
- 意図的に snapshot 不在のシナリオを実行し、`result.json` / `junit.xml` / `diagnostics.json` に Windows 絶対パスが残らず、JUnit XML が parse できることを確認した。

### 新規生成の CreateWorldScreen 依存

- 専用サーバーでは `server.properties` の `level-seed` / `level-type` / `generator-settings` / `generate-structures` と `--bonusChest` で新規ワールドを生成するようにした。CreateWorldScreen の自動操作を使わない。
- 統合サーバーの `source=new` は従来の CreateWorldScreen 自動操作を残している。理由は、`level.dat` を直接生成するには 26.4.1 の DataVersion・WorldGenSettings・プレイヤーデータ・レジストリ参照を含む NBT を正確に作る必要があり、バージョン依存が強いため。専用サーバーを一時的に起動して生成したワールドを統合サーバーへコピーする案もあるが、起動時間が増え、専用サーバー経路との差もなくなるため Stage 6 では採用しなかった。
- 専用サーバーの新規生成は normal / void / bonusChest で実機確認済み。

### 既存ワールドのクラッシュ復旧

- `source=existing` の準備時に、元ワールドのバックアップを `<existingWorld>.mce2e-backup` に作り、`<existingWorld>.mce2e-journal.json` に状態（`prepared` / `persisting` / `complete`）を記録する。
- コピーバックは一時ディレクトリに完全なコピーを作ってから元ワールドを置き換える。`persisting` 中にクラッシュした場合は、次回同じ既存ワールドを準備するときにバックアップから元ワールドを復元する。
- 実行中にクラッシュした場合、元ワールドは変更されていない。プロファイル側の変更は `<existingWorld>.mce2e-recovery-<timestamp>-<suffix>` に退避し、次回の準備時にバックアップ／ジャーナルを整理する。
- 復旧処理は `FixtureManagerTest` で、準備中ジャーナルと `persisting` 中ジャーナルの両方を検証した。
- 同じ既存ワールドの並列実行は引き続き禁止する。

## 制約

- 専用サーバーは開発環境向けに `online-mode=false` と `eula=true` を自動設定する。オンライン認証・本番運用向けではない。
- 専用サーバーの新規ワールド生成は `server.properties` の範囲に限定される。データパック／リソースパックの適用は未実装。
- 統合サーバーの `source=new` は CreateWorldScreen 自動操作に依存する。
- クライアント使い回し（1 クライアントで複数シナリオ）は未実装。上記のとおり調査結果と設計方針を記録した。
- 既存ワールドの復旧は次回の同じワールド準備時に自動実行される。手動で戻す場合はバックアップ／ジャーナル／リカバリディレクトリを確認する。
- CI 組み込みは行っていない。
- Linux / macOS は未検証。Windows 11 + Vulkan で検証した。

## ファイル

- `build-test-summary.json`: ビルド／テスト結果
- `snapshot-metadata.json`: コミット済み snapshot のサイズ・SHA-256・比較結果
- `startup-timings.json`: 最終サンプルの起動時間内訳
- `title-smoke-*`, `fixture-template-void-*`, `title-screen-*`, `dedicated-title-smoke-*`: result / JUnit / bridge / fixture / timings
- `parallel.json`, `parallel-title-smoke-*`, `parallel-dedicated-title-smoke-*`: 並列実行結果

画像とトークンはこのディレクトリに含めない。
