# mc-e2e

Minecraft Java Edition の Mod 開発向けに、実際のゲームを起動して操作と結果を確かめるローカル E2E テストツールです。ボタンなどの UI 要素・サーバーの状態・イベントを主に使い、画像は見た目の比較に使います。

## ビルドの準備

全バージョンをビルドするには JDK 8・16・17・21・25 が必要です。Gradle とランナーには Java 25 を使います。既定の Minecraft 26.4.1 には Vulkan、1.21.1・1.20.1・1.19.2・1.18.2・1.17.1・1.16.5・1.15.2・1.14.4・1.13.2・1.12.2・1.11.2・1.10.2 には OpenGL が必要です。`--headless` でウィンドウを隠しても描画は行います。

[mc-multiver](https://github.com/yuu1111/mc-multiver) を `../mc-multiver` にチェックアウトしてください。別の場所を使う場合は環境変数 `ORG_GRADLE_PROJECT_multiverRoot` に絶対パスを指定します。

Mojang が同じバージョンの配布情報を改訂したかどうかは、`python3 -m scripts.production.check_mojang` で確認できます。固定値は自動更新しません。改訂があれば終了コード 1、取得や検証に失敗した場合は 2 を返します。

1. `assetIndex`、`libraries`、クライアントとサーバー本体の差分を確認します。
2. 改訂の採用が承認されたら、`scripts/production/releases.py` で対象バージョンの `base_sha1` を表示された新しい SHA-1 に手動で変更します。
3. 下記の CI 手順で対応する各ローダーの配布版を検証します。`--track` には `1.10.2`、`1.11.2`、`1.12.2`、`1.13.2`、`1.14.4`、`1.15.2`、`1.16.5`、`1.17.1`、`1.18.2`、`1.19.2`、`1.20.1`、`26.4.1+1.21.1` のいずれかを指定します。通常のスモークだけを選ぶ場合は `--track smoke`（既定値）です。

## ソースの配置

`packages/` 直下の `runner-cli` は実行入口、`scenario` はシナリオとワールド資材、`protocol` は通信契約です。ゲーム側のコードと検証用の道具は次のように分けています。

| 配置 | 役割 |
| --- | --- |
| `agents/` | `agent-client`（接続同期を含む）と `agent-server` でクライアントとサーバーを操作 |
| `loaders/` | `fabric` と `forge`（MinecraftForge と NeoForged）のエントリーポイントとリソース |
| `fixture-mod/` | 実ゲーム検証用の Mod。機械の状態遷移は JUnit で単独でも検証 |

`scenario/cases/` に実行するシナリオ、`scenario/suites/` にその組み合わせを置きます。`scenario/worlds/` の下はワールド定義 (`definitions/`)、保存データ (`templates/`)、データパックとリソースパック (`packs/`) に分かれます。実行例は以下のコマンドを参照してください。機械の状態遷移は `:packages:fixture-mod:test --tests "*MachineStateTest"`、レシピ入力の判定は `:packages:agent-server:test --tests "*RecipeInputTypeTest"` で実行できます。

ゲーム側の Java は `src/main/java/dev/mce2e/` の直下を `common` と版 (`v1_20_1` など) に分けます。ローダーや用途を限定する場合は、版のすぐ下に `fabric`、`forge`、`neoforge`、`gametest` などの選択名を置き、その下に役割を置きます。ソースの package 宣言は配置に合わせ、import は合成後の名前を使います。リソースは `src/main/resources` が起点です。[設定](settings.gradle)の `modules` が各ノードで使う版別パッケージを、`compat` がインターフェースの実装を選びます。1.10.2 の `World.isValid` は非公開なので、[AT](src/main/access/v1_10_2/accesstransformer.cfg) でゲーム本体の境界判定を使います。接続同期は `agent-client` の一部です。1.17.1〜1.19.2 の両ローダーと 1.20.1 の NeoForge でのみ使います。

`--test-mod` は 1.17.1〜26.4.1 の両ローダーで利用できます。`fixture-mod` が機械・コンソール・プローブを提供します。1.16.5 以下には機械の動作を検証する GameTest API がありません。

基準版は 1.21.1 です。共通コードから新旧の版へ名前を変換し、動作の違いは `ClientHud` などのインターフェースで分けます。残る差は `*Methods.java` でメソッド単位に限定し、型全体の置き換えは最後の手段にします。

Knot の起動設定は [knot.gradle](gradle/knot.gradle)、一体型 JAR の設定は [minecraft.gradle](gradle/minecraft.gradle) にあります。出力先はルートの `build/packages/<プロジェクト名>/`、版ごとのプロジェクトは `build/packages/<版>/<ローダー>/` です。

## スクリプト

リポジトリ直下から実行します。配布環境は `production/`、実ゲーム操作は `drive/`、外部 Mod の取得は `external/`、トレースは `trace/`、Python テストは `tests/` にあります。レイヤーの画像比較には Pillow が必要です。

```sh
python3 -m unittest discover -s scripts/tests
python3 -m scripts.drive.check_drive --minecraft 1.18.2 --loader forge
python3 -m scripts.drive.check_layers --minecraft 1.21.1 --loader fabric
python3 -m scripts.external.fetch_mods --minecraft 26.4.1 --loader neoforge
```

## 利用上の制約

**信頼できるローカル環境のテストワールド専用です。** 専用サーバーはオフラインモードで起動し、ランナーが `eula=true` を書き込みます。Minecraft EULA に同意した場合にのみ実行してください。

- 操作用の HTTP ブリッジはループバック（`127.0.0.1`）でのみ待ち受け、Bearer トークンで認証します。トークンは接続情報ファイルに平文で保存されるため、実行ディレクトリへのアクセスを制限してください。
- サーバーのトークンがあれば、サーバーコンソールの権限でコマンドを実行でき、ブロックエンティティの保存 NBT も全項目が読み取り対象になります。応答はサイズなどの上限で省略されることがあります。
- ログやワールドの保存データには機密情報が含まれる場合があります。接続情報ファイルや `artifacts/`、`profile/` の内容は公開しないでください。

## タイトル画面で設定ボタンを確認する

リポジトリ直下でランナーをビルドし、[タイトル画面のシナリオ](packages/scenario/cases/smoke/title-screen.json) を実行します。1.10.2〜1.19.2 は MinecraftForge（`--loader forge`）、1.20.1 は NeoForged の旧版配布 47.1.106、1.21.1 と 26.4.1 は NeoForge（いずれも `--loader neoforge`）です。1.10.2・1.11.2・1.12.2・1.13.2 は MinecraftForge 専用です。1.14.4 以降の対応版で Fabric を使う場合は `run` に `--loader fabric` を追加してください。

Windows（PowerShell 7）

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = (Get-Item build/packages/runner-cli/libs/runner-cli-*-all.jar).FullName
java -jar $jar run --scenario packages/scenario/cases/smoke/title-screen.json --headless
```

Linux（Bash）

```bash
./gradlew build :packages:runner-cli:runnerJar
jar=(build/packages/runner-cli/libs/runner-cli-*-all.jar)
java -jar "$jar" run --scenario packages/scenario/cases/smoke/title-screen.json --headless
```

実行結果の JUnit XML と失敗時の記録は、既定では `artifacts/runs/<run-id>/` に保存されます。

## シナリオの実行と対話操作

`java -jar "$jar" --help` で起動オプションを確認できます。[シナリオ一覧](packages/scenario/cases) から 1 件を選ぶには `run --scenario <ファイル>`、複数を続けて実行するには `run-suite --suite packages/scenario/suites/mixed-suite.json` を使います。

起動したゲームを対話的に操作する場合は、各コマンドで同じ `--run-id` を指定します。次の例では、画面上の要素を読み取ってからゲームを終了します。

```sh
java -jar "$jar" drive start --headless --run-id demo
java -jar "$jar" drive screen --run-id demo
java -jar "$jar" drive stop --run-id demo
```

`java -jar "$jar" drive --help` で操作一覧を表示します。スクリプトから結果を読むには、操作に `--json` を付けてください。

1.10.2〜1.21.1 で実行する場合は、各コマンドで環境変数 `MCE2E_MINECRAFT` を同じ値に設定してください。`1.21.1` では `JDK21` に JDK 21 のルートを、`1.20.1`・`1.19.2`・`1.18.2` では `JDK17` に JDK 17 のルートを、`1.17.1` では `JDK16` に JDK 16 のルートを、`1.10.2`・`1.11.2`・`1.12.2`・`1.13.2`・`1.14.4`・`1.15.2`・`1.16.5` では `JDK8` に JDK 8 のルートを指定します。1.10.2・1.11.2・1.12.2・1.13.2・1.14.4・1.15.2・1.16.5 の MinecraftForge は通常の `run --loader forge` で開発用のクライアントと専用サーバーを起動できます。

## 保存済みのワールドをコピーして開く

ゲームを終了し、対象版で開けるワールドを `packages/scenario/worlds/templates/my-save/` にコピーします。直下に `level.dat` を置きます。統合サーバー用のシナリオで次のワールド定義を指定するか、`drive start --server integrated --fixture` にそのパスを渡します。

```json
{"source":"template","template":"my-save","worldName":"reopened"}
```

`run` と `drive` は起動ごとにプロファイルの `client/saves/reopened/` に複製します。`session.lock`、`logs`、`crash-reports` はコピーせず、リンクは拒否します。1.17.1・1.18.2・1.19.2 ではタイトル画面が操作可能になるまで待ってゲームの読み込み処理を呼び、1.20.1 以降では Quick Play を使います。

変更は終了後もプロファイル側に残り、テンプレートには書き戻しません。プロファイルを作り直すとコピーは消えるので、残したい場合は再利用前に退避してください。`run` の `source: existing` と `acknowledgeDestructive: true` の組み合わせは原本に書き戻す別の機能です。原本を保持する場合は `template` を使ってください。

## CI と同じ検証を実行する

Ubuntu 24.04 で `JAVA_HOME` と `PATH` の Java を 25 にし、`JAVA_HOME_8_X64`、`JAVA_HOME_16_X64`、`JAVA_HOME_17_X64` と `JAVA_HOME_21_X64` に各 JDK のルートを指定します。`MCE2E_MINECRAFT` は設定せず、リポジトリのルートで実行してください。描画ツールは `sudo apt-get` で導入します。

push と pull request では全ノードをビルドし、単体テストと実 JAR によるリネーム照合を行います。ゲーム起動は Vulkan の 26.4.1 NeoForge と OpenGL の 1.21.1 Fabric でタイトル画面とオプションボタンを確認するスモークに絞ります。

```sh
python3 scripts/ci.py
```

1.10.2（MinecraftForge 12.18.3.2511）と 1.11.2（13.20.1.2588）は LaunchWrapper 1.12 用の共通アダプター、1.13.2（25.0.223）は ModLauncher 2.1.5 用のアダプターで公式 Mixin を接続します。1.12.2（14.23.5.2859）は公式の LaunchWrapper 接続を使います。これら4版は GameTest と `runData` 非対応です。版別トラックでは [砂の落下](packages/scenario/cases/smoke/mc1.10.2-dedicated.json) と sample の AT・Mixin・翻訳を実配布環境で検証します。1.10.2 は天候サイクルのゲームルールがないため、[専用のワールド定義](packages/scenario/worlds/definitions/mc1.10.2-sand.json) で `weather clear` を実行します。

1.14.4（MinecraftForge 28.2.26 / Fabric API 0.28.5+1.14）、1.15.2（MinecraftForge 31.2.57 / Fabric API 0.28.5+1.15）と 1.16.5（MinecraftForge 36.2.34 / Fabric API 0.42.0+1.16）は、両ローダーとも GameTest 非対応です。Fabric Loader は 0.20.1 です。`python3 scripts/ci.py --track 1.14.4`、`--track 1.15.2` と `--track 1.16.5` は [専用サーバーのシナリオ](packages/scenario/cases/smoke/mc1.16.5-dedicated.json) でワールドのシードを確認し、石と砂を配置します。更新を再開した後、砂の着地と元の位置が空気になったことを検査します。

MinecraftForge 1.17.1 には GameTest 専用の起動設定がないため、`runGameTestServer` は通常の専用サーバーで Minecraft 本体の GameTest を実行します。CI は砂の落下テストと `MultipleTestTracker` の両方の成功ログを確認し、異常終了も失敗として扱います。

GitHub Actions で手動実行する場合は `track` で対象を選びます。`all`（既定値）は全12トラック、13版22構成を対象にします。GameTest・スイート・drive・保存ワールドの再開は対応するトラックでのみ検証します。ローカルでは下記から対象のコマンドを選びます。

```sh
python3 scripts/ci.py --track 26.4.1+1.21.1
python3 scripts/ci.py --track 1.20.1
python3 scripts/ci.py --track 1.19.2
python3 scripts/ci.py --track 1.18.2
python3 scripts/ci.py --track 1.17.1
python3 scripts/ci.py --track 1.16.5
python3 scripts/ci.py --track 1.15.2
python3 scripts/ci.py --track 1.14.4
python3 scripts/ci.py --track 1.13.2
python3 scripts/ci.py --track 1.12.2
python3 scripts/ci.py --track 1.11.2
python3 scripts/ci.py --track 1.10.2
```

1.17.1・1.18.2・1.19.2・1.20.1 の [ワールドの一時停止・再開](packages/scenario/cases/gameplay/tick-freeze.json) と [レシピ検索](packages/scenario/cases/gameplay/recipe.json) は同じシナリオで両ローダーを検証します。鍛冶は [1.17.1・1.18.2・1.19.2 の 2 スロット](packages/scenario/cases/gameplay/smithing-two-slot.json) と [1.20.1 のテンプレートを使う 3 スロット](packages/scenario/cases/gameplay/smithing-template.json) を別々に検証します。

1.17.1・1.18.2・1.19.2・1.20.1 の `tick freeze` はワールド更新を止めます。統合サーバーと同期対応の専用接続では、非プレイヤーの予測更新、パーティクルの更新・追加、ブロックの環境演出、雲と雨雪のアニメーション、雨音の新規発生も止めます。`tick step` は 1～1200 tick です。プレイヤー操作と通信は継続します。ブロックの破壊表示の期限管理や描画フレーム、Mod 独自のスレッドやタイマー、サーバー全体のイベントは止めないため、イベントから直接変更したブロックなどは反映されます。実時間を参照する Mod の演出や再生中の音まで固定する機能ではありません。

専用接続のクライアント同期は既定でループバック限定です。別ホスト間ではサーバーに `MCE2E_TICK_FREEZE_REMOTE=true`、クライアントに `MCE2E_TICK_FREEZE_SERVER=192.0.2.10:25565` のように接続先の数値 IP とポートを指定してください（IPv6 は `[2001:db8::1]:25565`）。設定時はループバックも同じ判定を受けます。接続先の指定は認証の代わりになりません。信頼できる環境でのみ使ってください。購読しない接続には同期しません。ランナーが起動する専用サーバーの待受は引き続きループバックのみです。

レシピの入力には最大 3×3 のスタックを指定できます。標準のクラフト・鍛冶・製錬・石切りのほか、入力型が `Container`、`SimpleContainer`、`CraftingContainer`、`TransientCraftingContainer` と確認できるレシピは実際に判定・組み立てます。`assembled` は組立結果、`remaining` は残るアイテムとセル位置です。専用の入力型は、`Recipe<C>` から `C` が確定し、公開された具象型なら `public C(ItemStack[])` にスタックのコピーを渡します。この公開コンストラクターがない場合だけ、型引数が正確に一致する `public C(List<ItemStack>)` に変更不可のリストを渡します。型引数のないリストやワイルドカードは対象外です。機械のエネルギーや流体、所有者などは補いません。サイズ、セルの順序・個数・タグ、クラフト枠の寸法が一致しない場合や、型が未確定、構築できない場合は `unsupported_recipe` を返します。

[MIT ライセンス](LICENSE)
