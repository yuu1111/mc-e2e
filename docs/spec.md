# mc-e2e 仕様書

この文書が仕様の正本。`drive skill` はビルド時に同梱した本文を表示し、`drive skill --json` は `data.skill` に同じ本文を返す。相対リンクの起点はリポジトリの `docs/`。

[ゲームなしのテスト](#sim) · [対話操作](#drive) · [外部 Mod](#external) · [シナリオ実行](#runner) · [シナリオと fixture](#scenario) · [ゲーム操作](#operations) · [ブリッジとイベント](#bridge) · [画像比較](#snapshot) · [失敗の調査](#diagnostics) · [更新方法](#maintenance)

## 環境と構成

<!-- generated:environment -->

Minecraft 26.4.1 / NeoForge 26.4.1.7-beta / Fabric Loader 0.20.1 / Fabric API 0.170.1+26.4.1 / Java 25 / Gradle 9.9.4 / ModDevGradle 2.0.152。ランナーは `packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar`。

<!-- end:environment -->

[mc-multiver](https://github.com/yuu1111/mc-multiver/tree/7a6fa0645bd25b7e2eb9dcd7ef5f22208431f43d) の設定プラグイン `io.github.yuu1111.mcmultiver` を使う。リンク先のコミットを兄弟ディレクトリ `../mc-multiver` に置く。場所を変更する場合は `ORG_GRADLE_PROJECT_multiverRoot` に絶対パスを指定する。`./gradlew verifyAll build :packages:runner-cli:runnerJar` でノードの検査とランナーの組み立てを行う。`26.4.1-neoforge` は client・server・test-mod、`26.4.1-fabric` は Fabric の統合プロジェクトを `node` で束ねる。6 ノードとも `node` の第 3 引数に既存プロジェクトのリストを渡す。依存解決と Mod メタデータにはプロファイル由来の `nodeDependency` を使う。配布試験に対応した版では配布物の版とハッシュは独立して固定し、実効版と異なるときは仕様生成とテストで停止する。プロトコルとランナーはゲームに依存しない共有プロジェクト。

新しい版を追加するときは、先に mc-multiver のプロファイルと実 JAR のリネーム表を更新する。次に `settings.gradle` でローダー別にノードと専用プロジェクトを宣言し、共通処理からゲーム固有の引数や登録手順を互換 API に切り出す。名前の置換だけでは扱えない型・Mixin・メタデータは版別に置く。`node` の先頭プロジェクトには生成ノードと同じ共有ソース処理が入る。`src/main` の `ClientWorld` は `ResourceKey.identifier()` を使い、1.21.1 では記号解決後に `location()` に変換する。`SectionVisibility` は `src/version` の実装を `compat` で選ぶ。現行版は可視性も判定し、旧版はコンパイル済みかだけを返す。`ClientWorld` の描画キュー取得と目の位置の明るさ計算も共有する。1.21.1 では `sectionRenderDispatcher()` を `getSectionRenderDispatcher()` に、`Lightmap` を `LightTexture` に変換する。画面参照・通知消去・ビネット設定はフィールドとメソッドの違いに加えて所有オブジェクトが違うため、`ClientHud` の実装を `src/version` で切り替える。ローカルのソースと追加モジュールは書き換えない。IDE 用スタブは配布物に含めず、各モジュールの JAR と別途宣言したテスト Mod も検査する。新規環境で `verifyAll`、配布物比較、両ローダーのタイトル・統合・専用シナリオ、suite、drive を順に検証してから対応版を明記する。

<a id="bridge120"></a>
### Minecraft 1.20.1

1.20.1 では Java 17 と OpenGL を使う。Gradle とランナーは Java 25 のまま、`JDK17` または `JAVA_HOME_17_X64` に JDK 17 のルートを指定する。`run`・`run-suite`・`drive` の各呼び出しで `MCE2E_MINECRAFT=1.20.1` を設定する。

1.20.1 では `tickFreeze=true` と `read --target recipe` は使えない。専用サーバーに接続する際、NeoForge では TCP 接続直後に初回パケットを送るとプロトコルの初期化と競合するため、Netty のイベントループでチャネルの有効化を待つ。

[統合ワールド](../packages/scenario/1.20.1/integrated.json) と [専用サーバー](../packages/scenario/1.20.1/dedicated.json) のシナリオは、レバーと設置後の金ブロックを確認し、砂が落ちる GameTest `mce2e120.sandfalls` の成功イベントを待つ。このテストはブリッジに含まれるため `--test-mod` は付けない。NeoForge と Fabric の両方でクライアントと専用サーバーを配布版にする手順は[配布用 JAR での起動](#production)を参照。

ビルド後、次の例では Fabric の開発環境で[タイトル画面・統合・専用の suite](../packages/scenario/1.20.1/suite.json) を実行する。[drive の検査](../scripts/check-drive120.py) は `JAVA_HOME` の Java 25 でランナーを起動する。`--mode` には `title`、`integrated`、`dedicated` を指定できる。

```bash
export MCE2E_MINECRAFT=1.20.1
jar=(packages/runner-cli/build/libs/runner-cli-*-all.jar)
java -jar "$jar" run-suite --loader fabric --headless --suite packages/scenario/1.20.1/suite.json
python3 scripts/check-drive120.py --loader neoforge --mode title
```

クライアントを起動せずに砂の落下だけを調べる場合は、開発用 GameTest サーバーを使う。NeoForge は `net.neoforged:forge` を `legacyForge.enable` の `neoForgeVersion` で選び、Fabric は Loom の `fabric-api.gametest` を使う。どちらも `nodeDependency` で版を受け取る。

```sh
./gradlew :packages:bridge120:neo:runGameTestServer --no-configuration-cache
./gradlew :packages:bridge120:fabric:runGameTestServer --no-configuration-cache
```

両方で `mce2e120:sand_falls passed` と必須テストの成功を確認する。石の上に砂が落ち、元の位置から消えることを検査する。NeoForge は `pack_format` 15 の `pack.mcmeta` と `data/mce2e120/structures/` の空構造物、Fabric は API の空構造物を使う。クライアントの描画キュー取得は `getChunkRenderDispatcher()`、コンパイル済み判定は `isChunkCompiled()` を使い、Java 17 にない `Math.clamp` は版別に置く。

開発環境での直接起動には `packages/bridge120/build/direct/<loader>/` の `client.args` と `server.args` を使う。NeoForge では同じディレクトリの `mod-classes.txt` から `MOD_CLASSES` を設定する。`--gradle-launch` を指定すると、各モジュールの `runBridgeClient`・`runBridgeServer` を使う。

<a id="bridge121"></a>
### Minecraft 1.21.1

全版のビルドには JDK 17・21・25 が必要。Gradle とランナーには Java 25 を使う。`JDK21`（または `JAVA_HOME_21_X64`）に Java 21 の JDK ルートを指定し、Gradle が自動検出しない場合は `-Dorg.gradle.java.installations.fromEnv=JDK17,JDK21,JAVA_HOME` を付ける。1.21.1 は OpenGL を使う。`MCE2E_MINECRAFT=1.21.1` を `run`・`run-suite`・`drive` の各呼び出しで指定する。未設定または `26.4.1` が既定版。

```bash
./gradlew verifyAll build test :packages:runner-cli:runnerJar
jar=(packages/runner-cli/build/libs/runner-cli-*-all.jar)
export MCE2E_MINECRAFT=1.21.1
for loader in neoforge fabric; do
  for scenario in examples/smoke/title-screen 1.21.1/integrated 1.21.1/dedicated; do
    java -jar "$jar" run --loader "$loader" --headless --scenario "packages/scenario/$scenario.json"
  done
done
unset MCE2E_MINECRAFT
```

`packages/bridge121` の `neo`（NeoForge 21.1.269）と `fabric`（Fabric API 0.116.19+1.21.1）はそれぞれ両サイド用の JAR を生成する。プロトコル、フレーム計測、ログ、動画のソースを共有し、旧版の GUI・ワールド・サーバー操作を `src/main` に、起動点・登録・非表示化を `src/neo` と `src/fabric` に分ける。Fabric の配布物は remap 後の JAR。既定の direct と `--gradle-launch` は開発用引数を使う。後者では各モジュールの `runBridgeClient`・`runBridgeServer` タスクから Java 21 を起動する。

[統合](../packages/scenario/1.21.1/integrated.json) と [専用](../packages/scenario/1.21.1/dedicated.json) は同じ fixture でレバーと設置後のブロックを照合し、砂が落ちる GameTest の成功イベントを待つ。既存の `gameplay-integrated`・`gameplay-dedicated`、採掘、録画 3 例、タイトルの drive 操作も対象。
[パック試験](../packages/scenario/1.21.1/packs-integrated.json) はデータ形式 48、リソース形式 34 を指定し、ロード関数、部品の値による素材の受理・拒否、完成品を確認する。`--test-mod` は版別の機械・メニューと通信を有効にする。Fabric の開発環境では名前付き JAR、配布クライアントでは intermediary JAR を使う。

[描画推論](../packages/scenario/1.21.1/render-menu.json) は文字・スプライト・矩形・アイテム・ツールチップとスロット操作を検証する。[固定画像](../packages/scenario/1.21.1/visual.json) は両ローダーで同じ旧版専用の 1280×720 基準を読む。`drive shot --stage world` は地形描画後、`ui` は透過ターゲットへの GUI 再描画、`final` は合成後を取得する。`all` は同じフレームから 3 枚を保存する。UI はビネット・パノラマ・背景ぼかしを除く。UI 再描画中は描画スレッドで `getMainRenderTarget()` が透過先を返す。NeoForge の `ScreenEvent.Render.Post` と Fabric の `afterRender` も再生する。

[旧版の分離試験](../scripts/check-layers121.py) はテスト Mod の画面イベントと、描画先を毎回取得して `glScissor` と `glClear` を呼ぶ描画が UI と最終画像にだけ現れることを検査する。一方、以前保存したメインのフレームバッファへ直接書いた色は最終画像には残るが UI に入らない。コールバックごとに色を変える描画も、再描画時にもう一度呼ばれるため `all` 内の UI と最終画像で色が違う。参照の差し替えでは既存のハンドルや外部状態を巻き戻せない。背景との演算に依存するブレンドにも単独の UI としての再現保証はない。

[現行版の分離試験](../scripts/check-layers26.py) は Vulkan の GUI 描画範囲に登録したローダー別 HUD でクリップ・半透明・最終合成を確認する。範囲外の独自コマンドは対象外。両試験とも Pillow を用意し `python3 scripts/check-layers121.py --loader both` または `python3 scripts/check-layers26.py --loader both` を使う。

配布クライアントは次の手順で起動する。`--gradle-launch` とは併用しない。この例は統合ワールドで動かす。旧版の外部 Mod は 26.4.1 と別に保存する。JEI は両ローダー、Mekanism は公式の旧版配布がある NeoForge が対象。

```bash
export MCE2E_MINECRAFT=1.21.1
python scripts/prepare-external121.py
for loader in neoforge fabric; do
  python scripts/prepare-production.py --minecraft 1.21.1 --loader "$loader" --java "$JDK21/bin/java"
  dir=artifacts/production-1.21.1
  if [ "$loader" = fabric ]; then dir=artifacts/production-fabric-1.21.1; fi
  MCE2E_MODS_DIR="artifacts/mods-1.21.1/$loader" java -jar "$jar" run --headless --loader "$loader" \
    --production-client "$dir/client.args" --scenario packages/scenario/1.21.1/external-jei.json
done
unset MCE2E_MINECRAFT
```

以下の個別機能の説明は指定がない限り 26.4.1 を対象とする。

26.4.1 の起動には Java 25 と Vulkan 対応の描画環境が必要。`--headless` はウィンドウを隠すが、描画自体は行う。専用サーバーはループバックの開発用オフライン設定で起動し、`eula=true` を書き込む。Minecraft EULA に同意した環境でのみ実行する。

コマンドはリポジトリ直下から実行する。PowerShell 7 の例は Windows 向け。Bash では `./gradlew` を使い、次のように `drive` を定義できる。補助スクリプトには Python 3.11 以上を使う。環境によっては `python` を `python3` に読み替える。Perfetto による検査だけは `uv` も必要。

```bash
./gradlew build :packages:runner-cli:runnerJar
jar=(packages/runner-cli/build/libs/runner-cli-*-all.jar)
drive() { java -jar "$jar" drive "$@"; }
java -jar "$jar" run --scenario packages/scenario/examples/smoke/title-screen.json --headless
```

Mod の動作は意味情報、状態、イベントで確かめる。入力が受理されてもサーバーに反映されたとは限らない。画像比較は配置や色など見た目の検証に限る。コマンドにはサーバー権限があり、保存 NBT やログには機密情報が含まれ得る。信頼できるローカルのテストワールドだけを使う。

- **protocol**: プロトコルバージョン、成功／エラーエンベロープ、DTO、HTTP サーバー、Bearer 認証、発見用ファイル、メインスレッド実行ヘルパー、`SnapshotDiff` を置く。Minecraft / NeoForge のクラスは一切含まない。
- **agent-client**: NeoForge では `mce2e_client`。`@Mod(dist = Dist.CLIENT)` で物理クライアントにだけロードされる。クライアントスレッドで UI ツリー・入力操作・撮影を実行する。
- **agent-server**: NeoForge では `mce2e_server`。side 制限を付けず、`ServerStartedEvent` でブリッジを起動し、`ServerStoppingEvent` で停止する。専用サーバーでもシングルプレイの統合サーバーでも、サーバーが動いている間だけ有効になる。
- **scenario**: シナリオ JSON とワールドフィクスチャ JSON の型・パース・検証。`protocol` の `SnapshotDiff` と定数を参照する。
- **runner-cli**: profile と fixture を準備し、クライアントと必要な専用サーバーを起動する。ブリッジ経由でシナリオを実行し、結果を保存する。
- **test-mod**: `--test-mod` で読み込む操作・検証用のサンプル Mod。
- **sim-host**: Minecraft やローダーを使わずに状態遷移をテストする Java ライブラリ。

統合では物理クライアントに両エージェントを読み込み、専用ではゲームサーバーを別 JVM に分ける。ローダーに依存する処理はエージェントとサンプル Mod が担う。共通モジュールはゲームやローダーのクラスに依存しない。

<a id="loader"></a>
## ローダーの選択

`run`、`run-suite`、`drive start` に `--loader fabric` を指定する。省略時は `neoforge`。統合・専用の区別はローダーと独立で、suite 内のすべてのシナリオ、専用サーバーとそのクライアントには同じローダーを使う。起動済みのセッションには `--run-id` だけで接続できる。

```bash
java -jar "$jar" run --loader fabric --headless --test-mod --scenario packages/scenario/examples/test-mod/gametest-integrated.json
java -jar "$jar" run-suite --loader fabric --headless --suite packages/scenario/examples/suites/mixed-suite.json
drive start --loader fabric --headless --server dedicated --test-mod --fixture packages/scenario/fixtures/gameplay.json --run-id demo
drive state --run-id demo
drive stop --run-id demo
```

[Fabric Meta](https://meta.fabricmc.net/v2/versions/loader/26.4.1) と [Fabric API](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml) の対象版を固定する。[Fabric ビルド](../packages/fabric/build.gradle) は NeoFormRuntime が取得した未改変の Minecraft とアセットを使う。NeoForge のパッチ済みクラスを Fabric に渡さない。公式の [クライアント](https://meta.fabricmc.net/v2/versions/loader/26.4.1/0.20.1/profile/json)・[サーバー](https://meta.fabricmc.net/v2/versions/loader/26.4.1/0.20.1/server/json) 構成に合わせて Knot を直接起動する。`--gradle-launch` と `--production-client` は両ローダーで使える。併用はできない。

Fabric では `mce2e` に両エージェントと protocol を同梱し、クライアント専用の入口と Mixin を物理クライアントだけに適用する。`--test-mod` は別の `mce2e_test` を追加する。シナリオ、fixture、HTTP、意味 UI、推定、NBT、レシピ照合、GameTest の完了通知は共通。GUI の入力は NeoForge の ClientHooks または Fabric Screen API の許可・実行前・実行後の順に通す。ログの `mod` は Fabric でも `mce2e_client`、`mce2e_server` を指定できる。

[統合](../packages/scenario/examples/events/event-placement-integrated.json)・[専用](../packages/scenario/examples/events/event-placement-dedicated.json) の共通例で、入れ子の `say`、ベッド、扉、ハーフブロックの重ね置きを検証できる。

<a id="sim"></a>
## Minecraft を起動せずにロジックを検証する

[SimHost](../packages/sim-host/src/main/java/dev/mce2e/sim/SimHost.java) は Java 25 で状態を 1 tick ずつ進める。サーバーもクライアントも起動しない。ゲームが用意するクラスをモックに置き換えるのではなく、Mod の判定や計算を通常の Java クラスに分ける。ゲーム内とテストで同じコードを使う。

```powershell
.\gradlew.bat :packages:sim-host:test :packages:sim-host:machineExample
```

[機械の例](../packages/sim-host/src/test/java/dev/mce2e/sim/MachineExample.java) は [実機のブロックエンティティ](../packages/test-mod/src/main/java/dev/mce2e/testmod/machine/MachineEntity.java) と同じ [MachineState](../packages/test-mod/src/main/java/dev/mce2e/testmod/machine/MachineState.java) をコンパイルする。レベル 4・ページ 2 で起動し、10 tick 後にエネルギー 40、進行度 10、停止状態になることを確認する。`jvmToMainMs` は JVM 開始から main 到達まで、`setupNs` は初期化と入力、`advanceNs` は最初の 10 tick の所要時間。Gradle の準備や JVM の終了は含まない。

<!-- generated:sim -->

```java
var initial = MachineState.IDLE.control("slider", 4).orElseThrow()
        .control("scroll", 2).orElseThrow().control("power", 1).orElseThrow();
var host = new SimHost<>(initial, MachineState::tick);
var result = host.advance(10);
```

<!-- end:sim -->

自分の Mod では `:packages:sim-host:jar` で作成したライブラリをテスト側だけのクラスパスに置く。初期状態と、状態を受け取って次の状態を返す関数を渡す。時刻・乱数・外部サービスを使う場合は、入力値やテスト用の実装を自分で渡す。`advance(n)` は n 回、`advanceUntil(condition, maxTicks)` は初期状態から条件を調べ、成立するまで上限内で進める。上限で未成立なら最後の状態を保って `IllegalStateException` を送出する。`state()` と `ticks()` で現在の状態と実行回数を取得できる。

| 検証対象 | 使う方法 |
|---|---|
| 設定値の境界、停止条件、途中状態からの再開 | ゲームに依存しない関数を SimHost と JUnit で実行 |
| レジストリ、実ブロックやワールドに依存する判定 | 実サーバー上の GameTest または実機シナリオ |
| スロット、保存 NBT、パケット、描画・入力の同期 | [機械シナリオ](../packages/scenario/examples/test-mod/machine-integrated.json) などを実機で実行。起動をまとめるには suite や `drive` を使う |

任意の Mod jar は読み込まない。Minecraft のクラスを直接参照する処理には、ワールドやレジストリの初期化が必要なものがあり、共通の差し替え口もない。SimHost はゲームの tick 順序、物理、ネットワーク、イベント、描画を再現しない。GameTest の登録や起動も行わない。

### 実ワールドでの GameTest

[テスト Mod](../packages/test-mod/src/main/java/dev/mce2e/testmod/machine/MachineGameTest.java) は `mce2e_test:machine` を `TEST_FUNCTION` に登録する。[テスト定義](../packages/test-mod/src/main/resources/data/mce2e_test/test_instance/machine.json) と一緒に `runnerJar` でビルドし、使い捨てのワールドで実行する。

```powershell
.\gradlew.bat :packages:runner-cli:runnerJar
$jar = (Get-Item packages/runner-cli/build/libs/runner-cli-*-all.jar).FullName
java -jar $jar run --scenario packages/scenario/examples/test-mod/gametest-integrated.json --test-mod --headless
java -jar $jar run --scenario packages/scenario/examples/test-mod/gametest-dedicated.json --test-mod --headless
```

`drive read --target gametest` はサーバーの `TEST_INSTANCE` 登録 ID を昇順で `state.tests` に、件数を `state.matches` に返す。外部 Mod の変更や独自通知は不要。登録前の Java 関数、無効なパック、別のテスト基盤は含まない。

[統合](../packages/scenario/examples/test-mod/gametest-integrated.json)・[専用](../packages/scenario/examples/test-mod/gametest-dedicated.json) の例はバニラとテスト Mod の登録を照合する。`markEvents` の後に `execute as @p positioned 16 100 16 run test run mce2e_test:machine` を送り、サーバーの `gametest` イベントで `test`, `passed` を確かめる。機械の進行度 10、停止 2 tick 後の蓄電量 40 はテスト内で照合する。

終了した `GameTestInfo` ごとに成否と経過 `tick` を 1 回通知する。再試行は別の試行として数える。実行前の拒否やプロセス異常終了では通知が届かないため、コマンド受理だけで成功にせずタイムアウトを設ける。

<a id="drive"></a>
## drive：ゲームを起動したまま操作する

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = (Get-Item packages/runner-cli/build/libs/runner-cli-*-all.jar).FullName
function drive { java -jar $jar drive @args }
$id = "demo-$(Get-Date -Format yyyyMMddHHmmss)"
drive start --headless --run-id $id
if ($LASTEXITCODE) { throw "start failed" }
try {
    drive wait --client '{"screen":"TitleScreen","overlay":null,"titleFadeComplete":true}' --timeout-ms 60000 --run-id $id
    drive screen --run-id $id
    drive click --label-key menu.options --run-id $id
    drive wait --client '{"screen":"OptionsScreen"}' --run-id $id
} finally {
    drive stop --run-id $id
}
```

- 統合は既定でタイトル画面まで起動する。`--fixture` でワールドを用意する。専用は `drive start --server dedicated --headless` でサーバー、クライアントの順に起動し、既定では `gameplay` フィクスチャを使う。専用は EULA への同意が前提。通常表示なら `--headless` を省く。
- 新規とテンプレートを扱える。`source=existing` は対話セッションの異常終了で元ワールドへの書き戻しを保証できないため拒否する。起動後の `drive fixture --file ...` は実行時設定を適用するもので、ワールドの再生成は行わない。
- `drive list` で接続先を確認する。`profile/drive/<ID>/` と開発起動の `packages/agent-client/run/`、`packages/agent-server/run/`、`packages/fabric/run/client/`、`packages/fabric/run/server/` を探す。開発起動の各ディレクトリは独立した接続先として扱う。発見ファイルの PID、ループバックアドレス、認証と `/health` のバージョン・side を確認する。発見ファイルにはトークンが入るため共有しない。
- 有効な候補が 1 件なら自動選択する。複数なら `--run-id ID`（drive 専用）か `--profile DIR` で指定する。例：`drive state --profile profile/drive/demo --side server`。`--profile` は `client/` と `server/` の親、または単独のゲームディレクトリ。`run` や suite の実行先は誤操作を避けるため自動選択しない。
- `start --run-id demo` のように ID を指定できる。省略時は自動生成する。停止後も `profile/drive/<ID>/` と `artifacts/drive/<ID>/` を残し、同じ ID での上書きは拒否する。`quit` と `stop` は同じ操作。クライアントに終了を要求し、専用ではサーバーにも `stop` を送る。
- 動詞の後に `--json` を付けると、標準出力は成功時 `{"ok":true,"data":{...}}`、失敗時 `{"ok":false,"error":{"code":"...","message":"..."}}`。終了コードは成功 0、操作・接続失敗 1、引数エラー 2。通常は画面をツリー、ログを行ごとに表示する。

`--repo-root DIR` でリポジトリを指定できる。引数は `--名前 値`、配列・オブジェクトは JSON を 1 引数として渡す。警告は標準エラーに出る。タイムアウトした操作は盲目的に再送せず、先に現在の状態を調べる。

<!-- generated:drive -->

- `skill` この手順を表示 (help, --help も可)
- `start` [--loader neoforge|fabric] [--headless] [--test-mod] [--server integrated|dedicated] [--fixture FILE] [--config-from ID] [--run-id ID] [--gradle-launch | [--production-client FILE] [--production-server FILE]]
- `list` 接続可能なプロファイルを列挙
- `pages` --sprite 次ページの画像ID。先頭から最終ページまで進み、ページ別と合計のアイテム件数、素材別の推定件数とその他の GUI 描画件数を返す。
- `infer` セレクタなしで画面全体を読む。--kind / --sprite / --material / --fluid / --item / --inventory / --accepts / --narration / --type / --background / --cell / --count / --page / --slot / --label-key / --text / --id / --path / --x と --y で絞る。--op read|hover|click（既定 read）。--all で全一致、--index で 0 始まりの候補、--center で描画領域の中心を操作。
- `read` サーバーの状態を読む。--target player|world|blockEntity|entity|recipe|gametest。recipe は --recipe 登録ID（--input にクラフト入力 JSON）または --item 完成品ID。blockEntity は --x --y --z、entity は --entity minecraft:cow または --entity-id 数値を指定。--player でプレイヤーを指定でき、world, blockEntity, entity の対象では --dimension も指定できる。任意の上限は --max-bytes、--max-depth、--max-nodes。--fields は互換用で結果を絞らない。
- `stream` --out 新規 trace.json [--side both|client|server] [--source both|events|logs] [--after 連番]。記録時間は --timeout-ms。
- `frame` --op pause|step|resume|status。pause は --auto-resume-ms も指定できる。
- `resize` --width 幅 --height 高さ --gui-scale 倍率。反映後の実測値を返す。
- `inspect` サーバーの公開状態を取得。`drive inspect --x 0 --y 100 --z 2`
- `operate` `drive operate --id slider --op set --amount 4`。scroll は相対量、drag は --target ID、click は引数なし。
- `semantic` Mod の意味情報を ID で読む。`drive semantic --id power`。操作は `drive click --id power`。
- `record` `drive record --mode start --name demo --fps 10` → `drive record --mode frames --frames 5` → `drive record --mode stop`。frames または ticks で取り込む。
- `events` 連番の差分を取得。`drive events --side server --after 0 --type block_place --limit 50`。次回は next を after に渡す。dropped > 0 は欠落。直近は `drive events --tail --limit 10`。
- `goto` 足元の整数座標まで歩き、サーバーで着地を確認。例: `drive goto --x 6 --y 100 --z 1 --timeout-ms 15000`。画面を閉じて使う。失敗時は data.reason を確認。
- `state` 状態を取得する。例: `drive state` / `drive state --side server`
- `screen` 画面の要素ツリーを取得する。例: `drive screen`
- `click` path、label、label-key のいずれかでクリックする。例: `drive click --label-key menu.options`
- `text` click と同じ方法で入力欄を選び、文字を入力する。例: `drive text --path screen/0 --text hello`
- `key` キーを押す。例: `drive key --key escape` / `drive key --key w --mode hold --ticks 5`。フォーカス中の入力欄に文字を送るには `drive key --key type --text 'iron ore'`（press のみ）。
- `mouse` GUI 座標でクリックやドラッグ。例: `drive mouse --button left --x 100 --y 50`。ドラッグは --mode drag と --points 配列を指定。座標を省いたクリックは照準に向けて行う。
- `look` 視点を角度で指定する。例: `drive look --yaw 90 --pitch 30`
- `move` 方向と距離または tick 数を指定して移動する。例: `drive move --direction forward --distance 2`
- `interact` ブロックまたは個体を右クリックする。例: `drive interact --target block --x 7 --y 99 --z -6`
- `place` 手持ちのブロックを設置する。例: `drive place --x 8 --y 100 --z -6 --face up --block minecraft:stone`
- `dig` ブロックを掘る。例: `drive dig --x 8 --y 100 --z -6`
- `attack` 種類または ID で個体を選んで攻撃する。例: `drive attack --entity minecraft:zombie`
- `give` アイテムを渡す。例: `drive give --item minecraft:stone --count 2 --slot 0`
- `teleport` プレイヤーを移動する。例: `drive teleport --x 7.5 --y 100 --z -5.5`
- `observe` 手持ち、ブロック、個体の現状を読む。例: `drive observe --target hand` / `drive observe --target entity --entity-id 12`
- `command` サーバーでコマンドを実行する。例: `drive command --command 'time set day'`
- `wait` 指定した状態またはフレーム数を待つ。例: `drive wait --client '{"inWorld":true}' --server '{"tickFrozen":true}' --timeout-ms 30000` / `drive wait --frames 3`
- `shot` PNG を保存する。--stage final|world|ui|all、--region x,y,width,height（画素）。例: `drive shot --out artifacts/view.png --settle-frames 2 --freeze-panorama`
- `logs` クライアントログを絞り込む。上限は 4096 件。--raw は機密情報を含む可能性がある。例: `drive logs --level WARN --limit 20`
- `bench` 指定フレーム数の描画性能を測る。例: `drive bench --frames 60 --timeout-ms 30000`
- `fixture` 現在のワールドに runtime を適用する。例: `drive fixture --file packages/scenario/fixtures/drive-runtime.json`
- `packs` 読み込み済みパックを取得する。例: `drive packs` / `drive packs --side server`
- `stop` 正常終了を要求する。停止できないときだけ `drive stop --force --run-id ID --side client` または `--side server`。対象 1 JVM のみ。Gradle は対象外。未保存の変更は失われる。
- `quit` stop と同じ。専用ではサーバーも停止

<!-- end:drive -->

### 操作の待ち時間

<!-- generated:drive-timeout -->

| drive 操作 | 既定の応答待ち（ms） |
|---|---:|
| `wait`, `fixture`, `key`, `mouse`, `move`, `dig` | 30000 |
| `record` | 60000 |
| `shot` | 20000 |
| `command`, `goto` | 15000 |
| その他の操作 | 10000 |

`--timeout-ms` の範囲は 1～120000 ms。起動・停止やセッション探索は対象外。操作により通信の猶予時間が加わる。

<!-- end:drive-timeout -->

### セッションの停止

まず `drive stop --run-id ID` を使う。正常停止できない場合だけ、対象を明示して `drive stop --force --run-id ID --side client` または `--side server` を使う。**1 回に 1 JVM を即時終了するため、未保存の変更は失われる。** 統合では client のみ。`--profile` や自動選択による強制終了はできない。

ブリッジの準備が完了したら runner の直接の子で同じ Java 実行ファイルかを検査し、ゲームディレクトリに所有記録を新規作成する。強制停止時は記録、発見ファイル、OS のプロセス情報を照合する。PID・OS 開始時刻・実行ファイルの実パス、ゲームディレクトリ・side・ポート・トークンの SHA-256、ループバックホスト・プロトコル・発見時刻の範囲を検査する。HTTP 応答は不要。不一致、記録なし、既に終了、直接の子がゲーム JVM ではない Gradle 起動では拒否する。PID 単独では終了しない。書き換え可能なローカルファイルを使うため、信頼できるプロファイル内だけで実行する。

<a id="external"></a>
## 外部 Mod を使う例：JEI と Mekanism

Fabric では `python scripts/fetch-mods.py --loader fabric` で JEI、MezzConfig、MezzConfig GUI を `artifacts/mods-fabric` に取得する。`MCE2E_MODS_DIR=artifacts/mods-fabric` と `--loader fabric` を併用する。Loader と Fabric API はランナー側で用意する。ローダーの違う配布物を混ぜない。

画面名が `RecipesGui` でも、その画面の最初の描画前は素材が空になり得る。JEI のレシピ・用途を開くときは R または U の応答で画面名を確認し、2 フレームの完了を最長 5 秒待つ。その後に一度だけ推論し、画面名と打ち切りの有無、ツルハシの場合は素材セル・個数と出力も同じ結果から照合する。不一致時に再取得しない。

[JEI の操作例](../scripts/drive-jei-mekanism.py) は次のコマンドで実行する。棒の用途一覧は順序が固定されないため、アカシアの柵 3 個が見つかるまでページを送る。Mekanism を含む検証は NeoForge 専用。

```bash
python scripts/drive-jei-mekanism.py --loader fabric --server integrated
python scripts/drive-jei-mekanism.py --loader fabric --server dedicated
python scripts/drive-jei-mekanism.py --loader fabric --check-persistence
```

[取得スクリプト](../scripts/fetch-mods.py) は Modrinth のバージョン ID から配布 URL を取得し、SHA-256 が一致した jar だけを指定先（既定の NeoForge では `artifacts/mods20`） に置く。既存ファイルも検証し、不一致なら上書きせず停止する。配布物はリポジトリに含めない。各 Mod のライセンスは配布元で確認する。

<!-- generated:external-mods -->

| Modrinth 配布物（バージョン固定） | SHA-256 |
|---|---|
| [jei-26.4.1-neoforge-32.5.0.18.jar](https://api.modrinth.com/v2/version/dxwMsmOi) | `ae5669105d44e05e694433035717cbc97b38c80b6c3d5a01b141fb9a8fef06fc` |
| [Mekanism-26.4.1-10.8.0.89.jar](https://api.modrinth.com/v2/version/AAe7Bgtb) | `bb24c3d0161b71c16dc74879093edf32034a54d0b23d110e9c571d2ae98a788d` |
| [mezz_config-26.4.1-neoforge-0.7.6-standalone.jar](https://api.modrinth.com/v2/version/kfdIZlNI) | `28bf391066c7a8f7ee14da007f3022d33f1f4425934c5a720c17b97dd6fbaedf` |
| [mezz_config_gui-26.4.1-neoforge-mc26.4.1-0.6.8.jar](https://api.modrinth.com/v2/version/8dIqO7e8) | `8c1faa77411afc1345d25a30c095444d9d5e16a41ca7a2bf2993cf16fd78925a` |
| [mezz_config_gui-26.4.1-fabric-mc26.4.1-0.6.8.jar](https://api.modrinth.com/v2/version/oP5LtnbM) | `35be023728251b1908db191ba0ef47504d56c07060484807f8fef27e455af0d7` |
| [jei-26.4.1-fabric-32.5.0.18.jar](https://api.modrinth.com/v2/version/91ezNmj9) | `14f274c59977b786a181492bb1206604e45d1ad00cabfbafd982d0b859594f66` |
| [mezz_config-26.4.1-fabric-0.7.6.jar](https://api.modrinth.com/v2/version/KqcEYBc0) | `6b3c11ea83df96c6bcceca4e5cf08e4e57da77d1a1759c55f772fd5208b15243` |

<!-- end:external-mods -->

JEI には MezzConfig が必要。設定操作のため、任意依存の MezzConfig GUI 0.6.8 を `client/` に追加する。Mekanism 本体に追加の必須 Mod はない。JEI を併用する場合は 32.5.0.18 以上が必要。Mekanism が要求する NeoForge は 26.4.1.4-beta 以上。

`MCE2E_MODS_DIR` はリポジトリ直下を基準に解決する。`run`、`run-suite`、`drive start` は直下と `both/` の jar を共通、`client/` をクライアント（統合サーバーを含む）、`server/` を専用サーバーだけに配置する。全体が空ならエラー。同名で内容が同じ jar は 1 本にまとめ、同じ配置先で内容が異なる場合は拒否する。依存関係の `side` は jar 自体の動作側を保証しないため、自動判定や依存関係の自動解決はしない。

プロファイルを再生成すると両側の古い jar も消える。コピー元を再生成先に置かない。配置時に未指定または内容の違う jar があれば、勝手に削除せず起動を拒否する。`drive` の実行 ID は再利用できない。環境変数を解除しても実行中や保存済みの環境は変わらない。

Java 25 を PATH に置き、英語または日本語で実行する。以下は [統合](../packages/scenario/examples/mods/jei-mekanism-integrated.json) と [専用](../packages/scenario/examples/mods/jei-mekanism-dedicated.json) のシナリオを順に起動する。

```powershell
.\gradlew.bat build prepareDirectLaunch :packages:runner-cli:runnerJar
python scripts/fetch-mods.py
$jar = (Get-Item packages/runner-cli/build/libs/runner-cli-*-all.jar).FullName
$previous = $env:MCE2E_MODS_DIR
try {
    $env:MCE2E_MODS_DIR = "artifacts/mods20"
    foreach ($mode in "integrated", "dedicated") {
        java -jar $jar run --headless --scenario "packages/scenario/examples/mods/jei-mekanism-$mode.json" --run-id "mods-$mode-$(New-Guid)"
        if ($LASTEXITCODE) { throw $mode }
    }
} finally { $env:MCE2E_MODS_DIR = $previous }
python scripts/drive-jei-mekanism.py --server integrated --check-persistence
```

`--check-persistence` は英語の設定画面で「Hide Ingredients When Not Searching」を有効にし、終了後に保存値を確認する。次に `drive start --config-from <停止済みの実行 ID>` で新規セッションを起動し、空の検索欄で 0 件、検索後にツルハシ 1 件となることを確認する。コピー対象は元のクライアントの `config/` 以下の通常ファイルだけ。リンクはたどらず、ワールド・ブリッジの認証情報・jar は引き継がない。設定自体に秘密情報が含まれ得るため、信頼できるセッションだけを指定する。

[drive での再現手順](../scripts/drive-jei-mekanism.py) は取得と照合、起動、操作、停止までを行う。既定の Java が異なる場合は `--java` に Java 25 の実行ファイルを指定する。

```powershell
python scripts/drive-jei-mekanism.py --server integrated
python scripts/drive-jei-mekanism.py --server dedicated
```

JEI の検索欄は `kind:edit`、アイコンは `kind:sprite`、検索結果は `kind:item` で選ぶ。どちらのシナリオも GUI 座標は指定しない。チェストと機械を置くワールド座標は固定する。

先頭で `drive pages --sprite jei:icons/arrow_next_v2 --timeout-ms 60000` を実行すると、最後まで移動して `pages`、ページ別のアイテム件数 `counts`、合計 `items`、素材別の推定件数 `materials`、その他の GUI 描画数 `gpu` を返す。空のチェストで栞と履歴を隠して使う。ページ送り後のフレーム待機が失敗したら部分集計を返さずに終了する。固定構成の未検索時は Fabric が 15 ページでアイテム 2046 件、NeoForge が 19 ページでアイテム 2534 件、流体 21 件、化学物質 64 件。画面全体が対象で同じ ID も表示ごとに数える。各分類の単位が異なるため、合算して JEI 内部の登録総数とはみなせない。

各ページで画面の種類、唯一のページ表示、連番、総ページ数、`drawTruncated:false` を確認する。途中で条件が崩れれば合計を返さない。検索条件が変わってもページ数が変わらない場合は検知できないため、巡回中はほかの操作をしない。

```powershell
drive infer --kind text --page 1
drive infer --op click --kind sprite --sprite jei:icons/arrow_next_v2 --center
drive infer --op click --kind edit --center
drive key --key type --text "diamond pick|ダイヤ ツル"
drive key --key escape
drive infer --kind item --all
drive infer --op hover --kind item --item minecraft:diamond_pickaxe --center
drive key --key r
drive infer --kind item --background jei:slot --all
drive infer --kind item --background jei:output_slot
```

`key type` の `handled` は配送を示す。入力した文字列と検索結果は別に読む。Escape で検索欄のフォーカスを外してから R を押す。次はシナリオから抜き出したダイヤのツルハシの照合条件。中央のレシピと右の一覧には同じ完成品が出るため、背景も照合する。

<!-- generated:recipe -->

```json
[
  {
    "action": "waitForInferred",
    "kind": "item",
    "all": true,
    "background": "jei:slot",
    "expect": {
      "matches": 5,
      "drawTruncated": false,
      "elements": [
        {
          "cell": 0,
          "item": "minecraft:diamond",
          "count": 1
        },
        {
          "cell": 1,
          "item": "minecraft:diamond",
          "count": 1
        },
        {
          "cell": 2,
          "item": "minecraft:diamond",
          "count": 1
        },
        {
          "cell": 4,
          "item": "minecraft:stick",
          "count": 1
        },
        {
          "cell": 7,
          "item": "minecraft:stick",
          "count": 1
        }
      ]
    }
  },
  {
    "action": "waitForInferred",
    "kind": "item",
    "background": "jei:output_slot",
    "expect": {
      "element": {
        "source": "inferred",
        "item": "minecraft:diamond_pickaxe",
        "count": 1
      }
    }
  }
]
```

<!-- end:recipe -->

- 材料は上段のダイヤ 3 個、中央と下段中央の棒各 1 個。`cell` は背景の描画順なので、空きマスも数える。ここでは 3 × 3 の左上から行順だが、他の画面でも同じとは限らない。
- `diamond pick|ダイヤ ツル` と `@mine stick|@mine 棒` で日英両方の表示名に対応する。候補数は言語によって変わるため、棒は登録 ID で絞って 1 件と照合する。U を送り、PageDown を 2 回使って 3 ページ目まで進む。`#logs` は固定のタグと Mod 構成で 56 件。
- 原木に A を送り、栞と履歴を切り替える。設定アイコンは確認を挟んで 2 回押す。`ConfigScreen` で `mezz_config_gui.config.screen.search` を選び、`history` の入力と読み戻しを確認して戻る。永続化は `--check-persistence` で別に検証する。

- Mekanism：濃縮室を設置し、赤石制御を `high` にして砂 1 個とレッドストーンブロック 20 個を入れる。`low` に変えると蓄電量 900 を使い切って進行度 180 で止まる。3 個を追加し、機械側の砂利スロットと保存 NBT の `items`（`container:1`）で砂利 1 個、残量 35 を確認する。給電が空のときは `energy_container` が省略される。
- 濃縮室の入力先は `inventory:menu` と `accepts`、移動元は `inventory:player` と `item` で指定する。テストデータの投入先（選択中のホットバー 0 と予備の 1）と保存形式の `container:1` は、配置と保存先そのものを検証するため固定する。

<a id="runner"></a>
## run / run-suite：シナリオを実行する

`run` と `run-suite` は出力の再生成前に、プロファイル・成果物とシナリオ、fixture、パック、ワールド、外部 Mod などの入力パスが重ならないかを確認する。suite は後続グループも先に検査する。競合時は出力せず終了コード 2 を返す。無関係なファイルの保護までは行わないため、出力先には専用ディレクトリを使う。

```powershell
java -jar $jar run --scenario packages/scenario/examples/smoke/title-smoke.json --headless
java -jar $jar run --scenario packages/scenario/examples/test-mod/server/limits-dedicated.json --test-mod --headless
java -jar $jar run-suite --suite packages/scenario/examples/suites/mixed-suite.json --headless
```

[サンプル一覧](../packages/scenario/examples/)のうち、[テスト Mod 用のシナリオ](../packages/scenario/examples/test-mod/)には `--test-mod` を付ける。`--headless` を省くとウィンドウが開く。終了コードは成功 0、実行失敗 1、引数や定義の不備 2。

<!-- generated:runner -->

```text
Usage: runner-cli run --scenario <file> [options]
       runner-cli run-suite --suite <file> [options]
       runner-cli drive skill | drive <verb> [options] [--json]
Options:
  --loader neoforge|fabric  Select mod loader (default: neoforge)
  --suite <file>            Restart when the fixture or server mode changes
  --production-client <file> Load agents from jars using a trusted production Java argument file
  --production-server <file> Launch the dedicated server from jars using a trusted Java argument file
  --gradle-launch           Use Gradle run tasks instead of direct Java launch
  --continue-on-failure       Continue remaining suite scenarios after a failure
  --update-snapshots        Create or overwrite missing/mismatched snapshots
  --test-mod                Install the example console mod in the launch profile
  --headless                Hide the client window and disable focus, mouse warp, and audio
  --repo-root <dir>         Repository root (default: current directory)
  --profile-dir <dir>       Generated profile directory (default: <repo>/profile/runs/<run-id>)
  --artifacts-dir <dir>     JUnit XML and failure artifacts directory (default: <repo>/artifacts/runs/<run-id>)
  --run-id <id>             Run identifier for default profile/artifacts directories (default: generated)
  --template-output <name>  Save the newly generated world as <repo>/packages/scenario/fixtures/templates/<name>
  --startup-timeout-ms <ms> Timeout waiting for the client bridge (default: 180000)
```

<!-- end:runner -->

シナリオと suite ファイルの指定は現在のディレクトリ基準。`--profile-dir` と `--artifacts-dir` はリポジトリ基準で、ルートや祖先、互いに同じ場所や親子のパスは指定できない。**プロファイルは再生成されるため、既存データのある場所を指定しない。** 並列実行には異なる run ID と保存先を使う。

### 起動と停止

既定は Java の直接起動。ビルド時に、NeoForge では各エージェントの `build/direct/launch.args`、Fabric は `packages/fabric/build/direct/` の `client.args` と `server.args` を準備する。起動時に再コンパイルはしない。ソース・設定・依存関係・配置を変更したときや `[WARN] stale` が出たときは、全セッションを止めてから再ビルドする。`--gradle-launch` は開発用タスクを使う代替手段で、自動フォールバックはしない。

`run`、`run-suite`、`drive start` で `--gradle-launch` を付けると、Fabric は `:packages:fabric:runServer`（専用のみ）と `:packages:fabric:runClient` を使う。クライアント側の再ビルドが起動中のサーバーのクラス読み込みを壊さないよう、各ゲームディレクトリの `.mce2e-launch/` にエージェントを複製する。テスト Mod を使うときは事前にビルドする。

```bash
java -jar "$jar" run --loader fabric --gradle-launch --headless --test-mod --scenario packages/scenario/examples/test-mod/gametest-dedicated.json
```

`drive start` の応答、`timings.json`、`suite.json` は `launchMode` と別に `loader`（`neoforge` または `fabric`）を記録する。HTTP ブリッジと専用ゲームサーバーはポート 0 でバインドし、OS が割り当てたポートを使う。これで、空き確認から起動までの間に別のプロセスが同じポートを使う競合を避ける。ランナーは発見情報のトークン、side、ホスト、プロトコルを照合して HTTP ポートを固定する。専用の接続先はサーバーの `GET /state` の `minecraftServerPort` に入る。統合では 0。

- 専用サーバーでは、サーバーのブリッジ起動後にクライアントを `--quickPlayMultiplayer 127.0.0.1:<minecraftServerPort>` で接続する。終了時はクライアントへ `/quit`、サーバーへ `stop` コマンドを送り、クライアント→サーバーの順に正常停止する。
- 統合サーバーでは、`source=template` / `source=existing` は `--quickPlaySingleplayer <worldName>` でワールドに直接入り、`source=new` はタイトル画面で `/world/create` を呼び出す。専用サーバーではクライアントを `--quickPlayMultiplayer 127.0.0.1:<minecraftServerPort>` で接続し、`source=new` はサーバー側の `server.properties` で生成する。

### 非表示実行

headless は SDL ウィンドウを隠す方式で、GPU を使わないオフスクリーン描画ではない。表示を抑止し、非表示・フォーカス不可を確認する。入力フォーカス、マウスの grab・capture・相対モード、全画面は許可しない。SDL のマウス位置だけでは失敗としない。

- 音声は子プロセスの `ALSOFT_DRIVERS=null` と `SDL_AUDIODRIVER=dummy` で無効化する（ログは `OpenAL Soft on No Output`）。
- headless 時のみ、クリップボード、メッセージボックス、URL open、`MouseHandler` のキャプチャを Mixin で抑止する。
- 起動時に `Window.show` 抑止、Mixin 適用マーカー、クリップボードの往復プローブ、ウィンドウの hidden／input focus／mouse grab／mouse relative mode／fullscreen フラグを検証し、満たさなければ起動を失敗させる。`MCE2E_HEADLESS_FORCE_FAIL=1` はこの失敗経路の確認用フック。

通常表示では撮影時にマウスを左上へ移す。非表示時はゲーム内の座標だけを動かす。OS 全体を隔離する機能ではない。

<a id="production"></a>
### 配布用 JAR での起動

Windows / Linux x64、Python 3.11 以上、Java 25 で、リポジトリルートから次を実行する。[配布環境の準備スクリプト](../scripts/prepare-production.py) は既定で公式 NeoForge インストーラと依存ライブラリを取得・検証し、配布環境用の Java 引数を生成する。起動用の Minecraft メタデータはインストーラの取得時期で変わるため、両ローダーとも SHA-1 で固定した公式 URL から取得し、ハッシュを照合する。既定の Java が異なる場合は `--java` で Java 25 の実行ファイルを指定する。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
python scripts/prepare-production.py
java -jar $jar run `
  --scenario packages/scenario/examples/smoke/title-smoke.json --headless `
  --production-client artifacts/production/client.args

python scripts/prepare-production.py --loader fabric
java -jar $jar run --loader fabric --headless --test-mod `
  --scenario packages/scenario/examples/test-mod/gametest-integrated.json `
  --production-client artifacts/production-fabric/client.args
```

26.4.1 では、ランナーはプロファイルの `client/mods/` に NeoForge なら両 Mod、Fabric なら両エージェントをまとめた jar をコピーする。Fabric は公式プロファイルの可変日時を除いた内容と各配布物のハッシュを照合し、独立した Minecraft、Loader、ライブラリで KnotClient を起動する。Fabric API は引数ファイルから読み込む。DevLaunch や Mod のクラスディレクトリを使わない。アセットのみ開発環境のキャッシュを再利用する。指定ファイルは Java の起動オプションを含むため、自分で生成したものだけを使う。公式ランチャーの GUI、アカウント認証、オンライン接続は検証しない。`--production-server` を省略した専用サーバーは開発環境の直接起動になる。NeoForge の配布環境では `neoforge.enableGameTest` だけではテストが進まない。NeoForge が GameTest を進めない場合に限り、サーバーエージェントが通常進行中の tick の末尾で `GameTestTicker` を呼ぶ。

`--production-server FILE` は専用サーバーだけを配布版で起動する。`--production-client FILE` を併記すれば両側とも配布版になる。`--gradle-launch` とは排他。専用シナリオを含まない実行ではサーバー指定を拒否し、混合 suite では専用グループだけに適用する。`drive start` では `--server dedicated` と併用する。Java 引数ファイルはコードの実行を許すため、自分で準備したものだけを指定する。専用サーバーの起動には Minecraft EULA への同意が必要。

次の例では、ビルド後に Java 25 を既定とし、`JDK17` と `JDK21` にそれぞれの JDK ルートを指定する。NeoForge では公式インストーラからサーバーを構築する。Fabric ではサーバー用プロファイル・公式バンドル・API を使い `KnotServer` を起動する。

プロファイルの `server/mods` には 26.4.1 の NeoForge ならサーバー用 JAR、他の構成ならクライアントとサーバーをまとめた JAR を置く。26.4.1 と 1.21.1 では `--test-mod` でテスト用 JAR も追加する。1.21.1 の Fabric 配布版では intermediary 版を使う。

```bash
set -e
jar=(packages/runner-cli/build/libs/runner-cli-*-all.jar)
for mc in 26.4.1 1.21.1 1.20.1; do
  test_mod=(--test-mod)
  case "$mc" in
    26.4.1) jdk=java; suffix=; scenario=examples/test-mod/gametest-dedicated ;;
    1.21.1) jdk="$JDK21/bin/java"; suffix=-$mc; scenario=$mc/dedicated ;;
    1.20.1) jdk="$JDK17/bin/java"; suffix=-$mc; scenario=$mc/dedicated; test_mod=() ;;
  esac
  for loader in neoforge fabric; do
    dir=artifacts/production
    if [ "$loader" = fabric ]; then dir=$dir-fabric; fi
    dir=$dir$suffix
    prepare=(python3 scripts/prepare-production.py --loader "$loader" --minecraft "$mc" --java "$jdk")
    "${prepare[@]}"
    "${prepare[@]}" --server
    MCE2E_MINECRAFT=$mc java -jar "$jar" run --loader "$loader" "${test_mod[@]}" --headless \
      --production-server "$dir/server.args" --production-client "$dir/client.args" \
      --scenario "packages/scenario/$scenario.json"
  done
done
```

1.21.1 では開発環境で有効になるテスト登録と tick が配布環境で働かない場合がある。起動時に不足したテストだけを補い、Fabric の空構造物には名前空間を明示する。本体がテストを進めていない通常 tick に限ってサーバー側でテストを進める。

### ワールド設定をまとめて試す

リポジトリ直下で `python scripts/generate-preset-suites.py --server integrated` を実行すると、[プリセット生成スクリプト](../scripts/generate-preset-suites.py) が地形5種類とゲームモード5種類を組み合わせ、`artifacts/presets-integrated/` に25組の fixture とシナリオ、地形ごとの suite を生成する。専用では `--server dedicated` を使う。同名ファイルは上書きされる。ゲームは起動しない。実行例は `java -jar $jar run-suite --suite artifacts/presets-integrated/flat-suite.json --headless`。

<a id="scenario"></a>

<!-- generated:scenario -->

## シナリオ・fixture・suite の JSON 仕様

### JSON のキーと型

| オブジェクト | キーと型（`?` は省略可。条件付きの必須項目は後述） |
| --- | --- |
| シナリオ | `name?: String`, `description?: String`, `fixture?: String`, `server?: String`, `steps: Array` |
| fixture | `name?: String`, `description?: String`, `source: String`, `worldName: String`, `template?: String`, `existingWorld?: String`, `acknowledgeDestructive?: Boolean`, `generation?: Object`, `runtime?: Object`, `hudStabilize?: Boolean` |
| generation | `seed: Long`, `worldType: String`, `structures: Boolean`, `bonusChest: Boolean`, `gameMode: String`, `difficulty: String`, `allowCheats: Boolean` |
| runtime | `gamerules?: Object`, `commands?: Array`, `time?: Long`, `weather?: String`, `tickFreeze?: Boolean`, `spawnPoint?: Object`, `player?: Object`, `difficulty?: String`, `allowCommands?: Boolean`, `defaultGameMode?: String`, `dataPacks?: String[]`, `resourcePacks?: String[]` |
| runtime.spawnPoint | `x: Int`, `y: Int`, `z: Int`, `yaw?: Float`, `pitch?: Float` |
| runtime.player | `position?: Object`, `rotation?: Object`, `gameMode?: String`, `health?: Double`, `food?: Int`, `saturation?: Double`, `selectedSlot?: Int`, `inventory?: Object`, `clearInventory?: Boolean` |
| runtime.player.position | `x: Double`, `y: Double`, `z: Double` |
| runtime.player.rotation | `yaw: Float`, `pitch: Float` |
| suite（オブジェクト形式） | `name`, `scenarios` |

### 列挙値

| キー | 指定できる文字列 |
| --- | --- |
| `server` | `integrated`, `dedicated` |
| `source` | `new`, `template`, `existing` |
| `worldType` | `normal`, `flat`, `void`, `large_biomes`, `amplified` |
| `generation.gameMode` | `survival`, `creative`, `hardcore`, `adventure`, `spectator` |
| `difficulty` | `peaceful`, `easy`, `normal`, `hard` |
| `weather` | `clear`, `rain`, `thunder` |
| `runtime.defaultGameMode`, `runtime.player.gameMode` | `survival`, `creative`, `adventure`, `spectator` |

### ステップ一覧

| `action` | 引数と処理 | `timeoutMs` の既定値 | `expect` |
| --- | --- | ---: | --- |
| `waitForScreen` | `screen` と画面名が一致するまで待つ | 30000 | — |
| `waitForState` | `client` または `server` の状態が一致するまで待つ | 30000 | — |
| `waitForElement` | セレクターで指定した要素が操作可能になるまで待つ | 30000 | — |
| `click` | 要素を待ってクリックする | 10000 | — |
| `type` | 入力欄を待って `text` を入力する（空文字可） | 10000 | — |
| `key` | `key` を入力する。拡張入力では `mode`、`ticks`、`expect` を使える。`key: type` は空でない `text` を送る拡張入力（`press` のみ。`ticks`、`repeat`、`modifiers` 不可） | 10000 / 拡張 30000 | 任意 |
| `waitForInferred` | 推定要素の応答が一致するまで待つ | 30000 | 任意 |
| `assertInferred` | 推定要素を即時照合する | 10000 | 任意 |
| `clickInferred` | 推定要素をクリックする | 10000 | 任意 |
| `hover` | 推定要素にポインターを移す | 10000 | 任意 |
| `assertServer` | `target` のサーバー情報が一致するまで待つ | 30000 | 任意 |
| `inspect` | 整数座標 `x`, `y`, `z` の公開値または保存 NBT が一致するまで待つ | 10000 | 任意 |
| `operate` | `id` で指定した仮想要素を `op` で操作する | 10000 | 任意 |
| `record` | `mode` に従って録画を開始、収録、終了する | 60000 | 任意 |
| `waitForSemantic` | `id` に対応する意味情報が一致するまで待つ | 10000 | 任意 |
| `assertSemantic` | `id` に対応する意味情報を即時照合する | 10000 | 任意 |
| `clickSemantic` | `id` に対応する意味情報を照合してクリックする | 10000 | 任意 |
| `goto` | 整数座標 `x`, `y`, `z` まで歩き、到着をサーバーで確認する | 15000 | 任意 |
| `markEvents` | `side` の最新イベント連番を保存する | 10000 | — |
| `waitForEvent` | `type` が該当するイベントを待つ | 10000 | 任意 |
| `assertEvent` | `type` が該当するイベントを即時照合する | 10000 | 任意 |
| `look` | `yaw`, `pitch` で視線を変える | 10000 | 任意 |
| `move` | `direction` に `distance` または `ticks` を指定して移動する | 30000 | 任意 |
| `interact` | `target` のブロックまたは個体を右クリックする | 10000 | 任意 |
| `place` | `x`, `y`, `z` に設置する。任意で `face` と `block` を指定する | 10000 | 任意 |
| `dig` | `x`, `y`, `z` を採掘する。任意で `face` を指定する | 30000 | 任意 |
| `attack` | `entity` または `entityId` で指定した個体を攻撃する | 10000 | 任意 |
| `give` | `item` を付与する。`count` は既定で 1、`slot` は空きスロット | 10000 | 任意 |
| `teleport` | `x`, `y`, `z` に移動する。`yaw`, `pitch` の省略時は向きを保つ | 10000 | 任意 |
| `observe` | `target` のブロック、個体、手持ちの状態が一致するまで待つ | 10000 | 任意 |
| `mouse` | `mode` と `button` に従ってマウスを操作する | 30000 | 任意 |
| `resize` | `width`, `height`, `guiScale` を変更し反映を待つ | 10000 | 任意 |
| `frame` | `op` は pause / step / status / resume。pause は `autoResumeMs` を指定可能 | 10000 | 任意 |
| `waitFrames` | `frames` 回の描画を待つ | 10000 | 任意 |
| `logs` | `level`, `mod`, `limit`, `raw` でログの抽出条件を指定する | 10000 | 任意 |
| `bench` | `frames` 回の描画間隔を測る | 10000 | 任意 |
| `command` | サーバーで `command` を実行する。`allowFailure: true` で失敗を許容する | 15000 | — |
| `assertState` | `client` または `server` の状態を即時照合する | — | — |
| `expectScreenshot` | `name` の基準画像と比較する | — | — |

### 推定要素とサーバー照合の引数

推定要素の検索条件: `kind`, `sprite`, `item`, `narration`, `type`, `inventory`, `accepts`, `material`, `fluid`, `background`, `cell`, `count`, `page`, `index`, `center`, `all`, `slot`, `labelKey`, `text`, `id`, `path`, `x`, `y`。

| `assertServer.target` | 指定できる引数（`action`, `expect`, `timeoutMs` を除く） |
| --- | --- |
| `gametest` | `target`, `maxBytes`, `maxDepth`, `maxNodes` |
| `recipe` | `target`, `recipe`, `item`, `input`, `maxBytes`, `maxDepth`, `maxNodes` |
| `player` | `target`, `fields`, `maxBytes`, `maxDepth`, `maxNodes`, `player` |
| `world` | `target`, `fields`, `maxBytes`, `maxDepth`, `maxNodes`, `player`, `dimension` |
| `blockEntity` | `target`, `fields`, `maxBytes`, `maxDepth`, `maxNodes`, `player`, `dimension`, `x`, `y`, `z` |
| `entity` | `target`, `fields`, `maxBytes`, `maxDepth`, `maxNodes`, `player`, `dimension`, `entity`, `entityId` |

読取上限の指定範囲（整数）: `maxBytes` 256〜67108864、`maxDepth` 1〜256、`maxNodes` 1〜1000000。

<!-- end:scenario -->

### シナリオの書き方

シナリオは UTF-8 の JSON オブジェクトで、`steps` に 1 件以上のステップを実行順に並べる。各ステップに文字列 `action` が必要で、未知の名前は読み込み時にエラーになる。次の例はタイトル画面でオプションボタンが操作可能になるまで待つ。

```json
{
  "name": "title-options",
  "steps": [
    {"action":"waitForScreen", "screen":"TitleScreen"},
    {"action":"waitForElement", "labelKey":"menu.options"},
    {"action":"assertState", "client":{"inWorld":false}}
  ]
}
```

シナリオと fixture の `name` を省略するか空白にすると、拡張子を除くファイル名を使う。`description` は説明文。`server` の既定値は `integrated`。`fixture` を省略するとタイトル画面から始まる。`dedicated` には空白でない `fixture` パスが必要で、ランナーが専用サーバーとクライアントを起動する。相対パスはシナリオ、fixture、suite のいずれでもリポジトリルートを基準にする。

`timeoutMs` は正の整数（ミリ秒）。`expect` 欄が「任意」の操作と `markEvents` では最大 120000。`key` は拡張入力の場合だけこの上限を適用する。`command` の `allowFailure` は真偽値で既定は `false`。

### 状態・要素・イベントの照合

- `waitForState` と `assertState` には `client` と `server` の少なくとも一方をオブジェクトで指定する。両方を指定すると両方の一致が必要になる。
- 状態と `expect` は、指定したキーだけを再帰的に照合する。期待値 `null` はキーの欠落にも一致する。配列は長さと順序も照合し、数値は値で比較する。
- `expect` は照合用のオブジェクトで、操作の引数としては送らない。意味情報とイベントを除き、`success` を省略すると `true` を期待する。拒否の例は `{"action":"give","item":"minecraft:dirt","slot":0,"expect":{"success":false,"reason":"slot_occupied"}}`。
- `waitForElement`、`click`、`type` のセレクターには、ツリーの `path`、表示文字列の `label`、翻訳キーの `labelKey` のどれか一つを指定する。空文字や空白だけの値は使えない。ラベルはルート画面を除いて完全一致で探す。複数一致したら `"path":"screen/0/1"` のようにパスで指定する。
- 推定要素では検索条件を組み合わせられる。`slot`, `count`, `index`, `cell` は非負の整数、`page` は正整数、`all` と `center` は真偽値、`x` と `y` は整数の組、ほかは空白でない文字列。`clickInferred` と `hover` には検索条件が必要。`op` は `action` で決まるため指定できない。推定要素と `assertServer` は一覧にない引数を拒否する。
- `assertServer` には `target` が必要。`blockEntity` は整数の `x`, `y`, `z`、`entity` は種類 `entity`（文字列）と個体番号 `entityId`（整数）のどちらか一つを指定する。`player` はプレイヤー名、`dimension` はディメンション ID。`fields` は配列として受け付けるが、サーバーは返却項目を絞り込まない。
- イベントの `side` は `client`（既定）か `server`。`waitForEvent` と `assertEvent` は `type` にイベント名を指定し、イベントの `data` を `expect` と照合する。`after` は指定した連番より後を検索する非負整数で、省略時は同じ側の `markEvents` の連番、未記録なら 0 を使う。

[推定要素の例](../packages/scenario/examples/ui/inferred-integrated.json)・[サーバー照合の例](../packages/scenario/examples/test-mod/server/full-read-integrated.json)・[イベントの例](../packages/scenario/examples/events/events-goto-integrated.json)

### 入力・撮影で追加する引数

`key` の通常入力では `modifiers` に修飾キーの配列（`shift`, `ctrl` / `control`, `alt`, `super` / `meta`）、`repeat` に真偽値（既定 `false`）を指定できる。`mode`, `ticks`, `expect` のいずれかを書くと拡張入力になる。その他の入力・移動・観測条件は[操作仕様](#operations)を参照。

`expectScreenshot` では `name`、整数 `settleFrames`、真偽値 `freezePanorama` がすべて必須。`channelThreshold` は整数 0〜255、`maxDiffPixelRatio` は 0〜1 の範囲で指定する。[HUD 比較の例](../packages/scenario/examples/smoke/title-smoke.json)と[画像比較の判定方法](#snapshot)を参照。

`record` は `mode: start` で開始し、`frames` または `ticks` で 1 回以上収録してから `stop` で AVI を確定する。`name` は `[a-zA-Z0-9_-]{1,64}`。録画の入れ子と終了の省略はできない。

### fixture の生成条件と保存先

`worldName` はセーブフォルダー名。`template` と同じく `[A-Za-z0-9._-]+` に一致し、`.` と `..` は使えない。`source` ごとに次の設定だけを組み合わせる。

| `source` | 必要な設定 | ワールドの扱い |
| --- | --- | --- |
| `new` | `generation` | 指定した条件で新規生成する。`--template-output <name>` を使えるのはこの形式だけ |
| `template` | `template` | `packages/scenario/fixtures/templates/` にある指定名のワールドをコピーする。原本は変更しない |
| `existing` | `existingWorld` と `acknowledgeDestructive: true` | `level.dat` があるディレクトリを相対パスまたは絶対パスで指定する。実行後に変更を元のワールドへ書き戻す |

`existing` では同じワールドを並列に使わない。準備時に `.mce2e-backup` と `.mce2e-journal.json` を作る。書き戻し中に停止した場合は次回の準備時にバックアップから復元する。実行中に停止した場合は原本を変更せず、作業コピーを `.mce2e-recovery-<timestamp>-<suffix>` に退避する。

`generation` では 64 ビット整数の `seed`、地形 `worldType`、構造物の生成 `structures`、ボーナスチェスト `bonusChest`、ゲームモード `gameMode`、難易度 `difficulty`、コマンド許可 `allowCheats` をすべて指定する。`hardcore` はサバイバルかつ難易度ハードで開始する。`template` と `existing` ではワールドの生成条件を引き継ぐので `generation` を指定できない。

### fixture の初期状態

任意の `runtime` にワールドとプレイヤーの初期状態を指定する。次は [新規ワールドの設定例](../packages/scenario/fixtures/new-normal.json) と同じ生成条件で、時刻を固定し、ホットバーに石を入れる例。

```json
{
  "source": "new",
  "worldName": "test-world",
  "generation": {
    "seed": 1234567890, "worldType": "normal", "structures": true,
    "bonusChest": false, "gameMode": "survival", "difficulty": "normal", "allowCheats": true
  },
  "runtime": {
    "time": 6000, "gamerules": {"advance_time": false},
    "player": {"inventory": {"hotbar.0": "minecraft:stone 64"}, "selectedSlot": 0}
  }
}
```

- `gamerules` はルール ID をキーとし、文字列、数値、真偽値を値とする。`minecraft:` は省略できる。省略の有無だけが異なる同一 ID は併記できない。Mod の名前空間も使える。
- `time` は 0〜2147483647 tick、`weather` は天候。`tickFreeze: true` で tick を止める。移動などゲームの更新が必要な操作には `false` を使う。`difficulty`、`allowCommands`、`defaultGameMode` は難易度、コマンド許可、既定ゲームモードを上書きする。
- `commands` は空白でないサーバーコマンドの文字列配列。スポーン地点 `spawnPoint` を設定した後、`player.position` に移動する前に配列順で実行する。
- `spawnPoint` の `yaw` と `pitch` は既定でともに 0。`player.rotation` では両方が必要。いずれも `yaw` は −180〜180 度、`pitch` は −90〜90 度。
- `player` の `health` は 0 より大きく 1024 以下で、最大体力を超えると最大体力に丸める。`food` は 0〜20、`saturation` は 0 以上。`selectedSlot` はホットバーの番号 0〜8。
- `player.inventory` のキーは `hotbar.0`〜`hotbar.8`、`inventory.0`〜`inventory.26`、`armor.head`、`armor.chest`、`armor.legs`、`armor.feet`、`offhand`。値は `namespace:path` に空白区切りで個数を付けた文字列。構文上は 1〜99 で、省略すると 1。`clearInventory: true` なら設定前に所持品を消去する。省略時は `inventory` がある場合だけ消去する。
- `dataPacks` と `resourcePacks` には、ルートに `pack.mcmeta` があるディレクトリまたは ZIP を相対パスの配列で指定する。`/` 区切りの各部分は `[A-Za-z0-9._-]+` に一致し、末尾の `.` は不可。同じ配列では末尾の名前を大文字と小文字を区別せずに比較し、重複を拒否する。ステップ開始前に読み込みを確認する。[パック指定例](../packages/scenario/examples/fixtures/packs.json)

fixture 直下の `hudStabilize` は真偽値で、既定は `true`。`false` ではトーストの消去と画面周辺の明るさの補正を行わず、通知が自然に消えるのを待つ。一人称の構えと通知の確認はどちらの設定でも行う。

### suite の形式と実行順

suite にはシナリオのファイルパスを文字列の配列で 1 件以上指定する。配列だけでも、次のように `scenarios` と任意の `name` を持つオブジェクトでもよい。名前は空白不可で、省略時はファイル名から末尾の `.json` を除いた値を使う。

```json
{
  "name": "world-checks",
  "scenarios": [
    "packages/scenario/examples/smoke/title-smoke.json",
    "packages/scenario/examples/smoke/title-smoke-state.json"
  ]
}
```

ランナーは全シナリオを読み込み、成果物用に変換したシナリオ名が大文字と小文字を区別せずに重複すると実行を拒否する。配列の順序は変えず、`server` と正規化後の fixture パスが同じシナリオが連続する間は、同じプロセスと状態を引き継ぐ。fixture の準備はグループの先頭でだけ行う。どちらかが変わると新しいグループで起動し直す。[複数グループの例](../packages/scenario/examples/suites/mixed-suite.json)

既定では失敗後のシナリオをスキップする。`--continue-on-failure` で後続を実行できるが、安全に再起動できない場合は後続グループもスキップする。

<a id="operations"></a>

<!-- generated:operations -->

## 操作・観測の既定値と上限

| 項目 | 既定値 | 指定範囲・上限 |
| --- | ---: | --- |
| `key` / `mouse` の `hold`、`move` の `ticks`、連続採掘 | — | 1～400 tick |
| `mouse` の `drag`：点間の `ticks` | 1 | 1 以上、始点を除く点数 × `ticks` は 400 以下 |
| `move` で `distance` だけを指定したときの制限時間 | `ceil(distance × 6)` を 60～400 に制限 | tick |
| `place` / `dig` の結果確認 | — | 最大 20 tick |
| `attack` のダメージ確認 | — | 最大 30 tick |
| `goto` の探索地点数 / 各経由点への移動 | — | 4096 地点 / 40 tick |
| `goto` の `timeoutMs` | 15000 | 1～120000 ms |
| `waitFrames` / `bench` の `frames` | 必須 | 1～10000 枚 |
| `waitFrames` / `bench` の HTTP `timeoutMs` | 10000 | 1～120000 ms |
| `logs` の `limit` | 40 | 1～4096 件 |
| `logs` の読み取り範囲 | — | 末尾 1048576 バイト |
| `logs` の `level` / `mod` の長さ | — | 各 1～128 文字 |
| `logs` で `raw:false` のときの各文字列 | — | 1024 文字を超えた分を `…` に置換 |
| `read` の `maxBytes`（`--max-bytes`） | 4194304 | 256～67108864 |
| `read` の `maxDepth`（`--max-depth`） | 64 | 1～256 |
| `read` の `maxNodes`（`--max-nodes`） | 100000 | 1～1000000 |
| `record` の `fps` | 10 | 1～60 |
| `record` の `frames` | 必須 | 1 回 1～120 枚、累計 600 枚まで |
| `record` の `settleFrames` | `frames`: 1、`ticks`: 2 | 0～120 枚 |

<!-- end:operations -->

## 画面の読み取りと操作

### UI ツリーと入力欄

`GET /screen`（`drive screen`）で現在のツリーを調べる。`POST /click` と `POST /text` では、空白だけでない `path`、`label`、`labelKey` のいずれか一つを指定する。`path`（例：`screen/0/1`）は操作時に最新のツリーで解決する。表示名 `label` と翻訳キー `labelKey` はルート画面を除いて完全一致で検索する。複数の要素が一致したら、報告されたパスから選び直す。

`/text`（シナリオの `type`）は有効な `EditBox` にフォーカスし、`text` で内容を置き換える。空文字で消去できる。入力欄が受け付けた値を応答で確認する。`/click` ではセレクタの代わりに登録済みの `id` も使える。

### 自動推定と明示登録

クライアントの `POST /infer` に `{}` を渡すと、画面クラス、タイトル、メニュータイプと `elements` の一覧を返す。セレクタを指定すると一致する `element` を返す。`source:inferred` は自動取得、`source:explicit` は `SemanticUi` で登録した情報。登録済みの要素では明示情報を優先する。安定した ID や独自操作が必要な場合だけ登録すればよい。

`drive infer --op hover --slot 0` のように操作を指定する。`op` は `read`（既定）、`hover`、`click` のいずれか。次は[チェストの例](../packages/scenario/examples/ui/inferred-integrated.json)でスロットを操作する手順。

```json
[
  {"action":"waitForInferred","kind":"slot","slot":0,"expect":{"element":{"item":"minecraft:diamond","count":2}}},
  {"action":"hover","slot":0},
  {"action":"waitForInferred","kind":"tooltip","text":"Diamond"},
  {"action":"clickInferred","slot":0},
  {"action":"clickInferred","slot":1},
  {"action":"assertInferred","slot":0,"expect":{"element":{"count":0}}}
]
```

`waitForInferred` は条件を満たすまで待つ。`assertInferred` は即時照合、`clickInferred` と `hover` は 1 回だけ操作する。`expect` は応答全体に対する部分一致で、`success:true` が既定。配列は長さと順序も照合する。文字列は言語設定で変わるため、選べるなら `labelKey` や `id` を使う。

要素は `kind`, `type`, `inventory`, `accepts`, `narration`, `sprite`, `material`, `fluid`, `item`, `count`, `background`, `cell`, `page`, `slot`, `labelKey`, `text`, `id`, `path`, `x` と `y` で絞り込む。条件はすべて完全一致。候補が複数なら明示登録を優先し、操作時は操作可能な候補があればそれに絞る。明示登録が操作を禁じた要素を自動取得した要素で代用しない。それでも複数なら `ambiguous` を返す。`slot` はメニュー全体での通し番号で、プレイヤーのインベントリ内の番号とは限らない。`hover` とクリックに座標だけを指定すると、その GUI 座標に直接入力する。操作結果の `element` は操作前の値なので、効果は別の読み取りで確認する。

`inventory` はプレイヤー自身のインベントリと同じコンテナなら `player`、それ以外なら `menu`。`accepts` は指定 ID の既定スタック 1 個をアクティブなスロットの `mayPlace` に渡す。空き容量や個別コンポーネント付きの投入成功は保証しない。座標だけの操作に `index` を足すことはできない。

可視の標準 Widget がナレーションを提供すれば `narration` に全文を返す。音声出力は行わない。`--narration` は操作説明や現在値を含めた完全一致なので、翻訳キーがあれば `--label-key` を優先する。空・非表示・取得例外や描画だけの要素では省略する。入力内容も含み得る。

- `all:true`（`--all`）は読み取り専用。`elements` と一致数 `matches` を返す。0 件も成功なので、存在確認では件数も照合する。`index`（`--index`）は絞り込み後の 0 始まりの番号。`all:true` と併用できない。
- `kind:text` で `現在/総数` の形をした行には `page` と `pages` を付ける。正整数で現在値が総数以下のときに限る。分数や残量と区別できないので画面も確認する。
- `kind:item` は標準のアイテム描画から `item`（登録 ID）、`count`（スタック数）、描画領域を返す。直前の名前付き背景スプライトが領域を含む場合、`background` と同じ背景の連続描画番号 `cell` を付ける。装飾など別の描画が挟まっても、同じ大きさの同一背景が右隣か次の行の先頭に続く場合は連番を維持する。これは配置の推定で、内部のレシピやスロット情報ではない。`matches` は別ページを含まず、同じアイテムが複数の場所にあれば別々に数える。
- `kind:edit` は標準の EditBox を描画した位置、クラス名 `type` とフォーカス `focused` を返す。入力値はこの要素に含めない。`item` と `edit` も `draw/番号` を使い、変換とクリップ後の領域を返す。
- `kind:sprite` のタイル描画では、直前に参照した流体モデルと静止画像が一致すると `material:fluid` と登録 ID `fluid` を付ける。例：`drive infer --fluid mekanism:heavy_water`。水の画像だけで水と断定しない。化学物質用の共有画像は `chemical`、明示的な `gas/` パスは `gas` と推定する。共通画像だけでは気体かどうかや物質の ID を確定できない。
- `kind:gpu` は矩形・画像に分類できない GUI 描画状態や画面内の別描画（Picture in Picture）の型名 `type` と領域を返す。装飾も含み、描画 API を直接呼ぶものや領域が取れないものは拾えない。

`Screen.children()` からたどれる Widget と `SlotWidget` を対象にする。`kind:text` と `kind:tooltip` は直近の画面で標準の文字描画処理を通った行で、座標は変換後の描画原点を GUI 単位で丸めた値。ツールチップは遅延描画された行を区別する。完全にクリップされた行は除くが、後の描画で覆われたかは判定しない。文字の描画位置だけではクリック可能とは判断しない。ログイン画面など入力値や機密情報を含む画面での取得・結果の共有は避ける。

`kind:rect` と `kind:sprite` は画面が標準 GUI に渡した描画命令で、明示登録は不要。`x`, `y`, `width`, `height` は変換とクリップ後の GUI 座標。`color` は符号付き 32 bit ARGB。矩形には終端色 `color2`、画像には元の UV 範囲、タイルには `tileWidth`, `tileHeight` も含む。`sprite` は取得できたときだけリソース ID を返す。`--sprite` でも絞り込める。`path` の `draw/番号` はそのフレーム内の番号で、固定 ID ではない。

<!-- generated:draw-limit -->

描画命令は `8192` 件まで。全件・単独読み取りの `drawTruncated` が上限超過を示す。

<!-- end:draw-limit -->

`drawTruncated:true` では一致件数や不在を確定できない。上限は画面ごとに毎フレーム適用し、超過分を捨てる。これは描画命令の欠落を示し、サーバー応答の `truncated` とは別。独自の GPU 描画やゲーム自身の描画制限による欠落は検出できない。

- [バニラのチェスト](../packages/scenario/examples/ui/inferred-integrated.json) は上下で同じテクスチャを使うため、`sprite` と左上座標を併用する。
- [テスト Mod の例](../packages/scenario/examples/test-mod/console-integrated.json) は `--test-mod` で実行する。未登録の [メーター画面](../packages/test-mod/src/main/java/dev/mce2e/testmod/console/MeterScreen.java) でハートのアイコンを確認し、`Charge` ボタンを押して塗りの幅が 25 から 50 に変わることを調べる。標準プロファイルの GUI は 640 × 360。

```powershell
java -jar $jar drive infer --kind sprite --sprite minecraft:hud/heart/full
java -jar $jar drive infer --kind rect --x 270 --y 168
```

描画命令は既定で読み取り専用。`clickInferred` と `hover` で `center:true`（drive では `--center`）と `kind` を指定すると、`sprite`, `rect`, `item`, `edit` の描画範囲の中心に入力できる。文字やツールチップは対象外。矩形の幅だけから単位や最大値、クリック可否は決められない。画像化された文字はリソース ID と描画範囲までで、文字列には復元しない。標準 GUI を通らない独自の GPU 描画、シェーダー内で生成される図形、後から覆われる部分は判定できない。安定した意味や操作が必要なら `SemanticUi` を使う。

スクリーンショットや録画では撮影時にカーソルを左上に移す。`hovered` やツールチップは撮影前に確認する。

### Mod から意味情報を付ける

[SemanticUi](../packages/protocol/src/main/java/dev/mce2e/protocol/SemanticUi.java) の引数にはローダーや Minecraft の型を使わない。クライアント側で `Screen.children()` からたどれる要素に登録する。描画だけの領域には `virtual` を使う。外部 Mod は protocol をコンパイル時に参照し、実行時は agent と同じ API クラスを使う。別のコピーを jar に埋め込まない。

```java
SemanticUi.describe(button, () -> new SemanticUi.Info(
    "power", "switch", "Power", Map.of("checked", power.enabled),
    power.enabled ? "on" : "off", true));
```

`id` は画面内で一意かつ言語に依存しない識別子。続く引数は役割、名前、状態、値、操作可能かどうか。状態は JSON で表現できる小さな値にする。読み取り時にゲームスレッドで評価するため、副作用や通信は避ける。キーは弱参照だが、提供関数が要素や画面を保持すると解放できない。独立した状態だけを参照するか、破棄時に `SemanticUi.remove(button)` を呼ぶ。

`GET /screen` と `drive screen` はツリーに `semantic` を併記する。意味情報があれば優先し、なければ `labelKey`、表示名、パスの順で選ぶ。`POST /semantic` に `{"id":"power"}` を送ると `semantic` と現在の `path` が返る。未検出なら `success:false, reason:not_found`。重複 ID はエラー。`POST /click` も `id` を受け付け、クリック時に再解決する。無効・非表示または `actionable:false` の要素は ID でクリックできない。

`expect` は意味情報の部分一致。`clickSemantic` では操作前に照合し、操作の効果は別に確認する。非同期で変わる場合は `assertSemantic` の代わりに `waitForSemantic` を使う。

### Widget のない画面を操作する

[MachineScreen](../packages/test-mod/src/main/java/dev/mce2e/testmod/machine/MachineScreen.java) は `SemanticUi.virtual(screen, supplier)` で `Region` の一覧を登録し、画面を閉じるときに `SemanticUi.remove(screen)` で解除する。各領域は `Info`、GUI 座標の矩形、操作関数から成る。関数は `(op, amount, target)` を受け取り、受付時は `null`、拒否時は理由の文字列を返す。表示専用なら `actionable=false` とし、関数を省略できる。

`GET /screen` のルート直下に `kind:virtual` として表示する。`click` では `virtual/<id>` のパスも使える。意味操作では一意の `id` を指定する。`POST /semantic` に `op` を加えると操作し、省略すると読み取る。シナリオでは `operate` に同じ引数を渡す。

通常の Widget に対する意味操作は `click` のみ。仮想領域では `set` と `scroll` に整数の `amount`、`drag` に移動先の `target` を指定する。次の ID と値の範囲は[テスト Mod の機械](../packages/scenario/examples/test-mod/machine-integrated.json)に固有のもの。

| ID | drive の例 | 操作 |
| --- | --- | --- |
| `slot` | `drive operate --id slot --op click` | ダイヤを 1 個投入 |
| `slot` → `player` | `drive operate --id slot --op drag --target player` | プレイヤーに戻す |
| `list` | `drive operate --id list --op scroll --amount 2` | 相対移動。ページは 0～3 |
| `slider` | `drive operate --id slider --op set --amount 4` | 出力を 0～10 の整数で指定 |
| `power` | `drive click --id power` | 機械を起動 |
| `gauge` | `drive semantic --id gauge` | 電力・進行度・個数・設定値・ページを表示 |

`operate` のドラッグは始点と終点の ID を指定する。マウスの軌跡は生成しない。テスト Mod では手動入力と同じ領域の処理を呼ぶ。バニラの全スロットやスライダーを自動操作する仕組みではない。`not_actionable`、`out_of_range`、`target_not_found`、`invalid_target`、`unsupported_action` などは `success:false` の `reason` に返る。拒否を検証する場合は `expect` で両方を指定する。

### サーバーの値を直接読む

`operate` が成功しても、まだサーバーが操作を受理したとは限らない。テスト Mod では各ローダーのカスタムペイロードで操作を送り、サーバー側でプレイヤーの操作権限、距離などを調べる。処理後は `mce2e_test:changed` イベントを照合し、次に `inspect` で実際の機械の値を読む。最後に `waitForSemantic` でクライアントへの反映を待つ。

```json
[
  {"action":"operate","id":"slider","op":"set","amount":4},
  {"action":"waitForEvent","side":"server","type":"mce2e_test:changed","expect":{"op":"slider"}},
  {"action":"inspect","x":0,"y":100,"z":2,"expect":{"state":{"level":4}}},
  {"action":"waitForSemantic","id":"gauge","expect":{"state":{"level":4}}}
]
```

### キー、マウスとドラッグ

`POST /key` の `mode` は `press`（既定）、`release`、`hold`。`POST /mouse` では `click`（既定）と `drag` も使える。`button` は `left`（既定）、`right`、`middle` から選ぶ。`hold` は `ticks` の間押し続け、解放後に応答する。`handled` は入力を受け付けたかどうかを示す。操作の効果は画面や対象の状態で確認する。

GUI では `x,y` を GUI 座標で指定する。HUD では座標を省き、照準に向けて操作する。HUD のキーは `KeyboardHandler`、マウスは `KeyMapping` を通し、`release` 以外は少なくとも 1 tick 押してから解放する。

`mode:drag` は GUI 専用。始点と空でない `points` の全点を検査してから始点で押す。点ごとに `ticks` だけ待ち、`mouseDragged` に座標と前の点からの差を渡す。終点で離し、その応答を `handled` に返す。ドラッグ中に画面を切り替えたり、ほかの入力や撮影を並行させたりしない。

```json
{"action":"mouse","mode":"drag","x":223,"y":199,"points":[{"x":262,"y":199},{"x":301,"y":199},{"x":339,"y":199}],"ticks":1,"expect":{"handled":true,"points":3,"ticks":3}}
```

指定点の間は補間せず、実時間や OS のマウス状態、デバイスのポーリング周期は再現しない。途中の効果は `waitForEvent`、最終状態は `assertServer` などで確認する。

## ワールド操作と観測

### 操作の結果とサーバーへの反映

[統合](../packages/scenario/examples/gameplay/gameplay-integrated.json)と[専用](../packages/scenario/examples/gameplay/gameplay-dedicated.json)の例は `tickFreeze:false` で実行する。移動や攻撃にはゲームの更新が必要になる。クライアントの `POST /gameplay` に `action` と引数を送る。シナリオでは `data` の `success:true` を既定で期待する。拒否を試す場合は `"expect":{"success":false,"reason":"slot_occupied"}` のように指定する。

| 操作 | 引数 | 判定 |
| --- | --- | --- |
| `look` | `yaw`, `pitch` | 適用後の角度を読み直す。上下は −90～90 度 |
| `move` | `direction`（`forward`, `back`, `left`, `right`）、`distance` または `ticks` | 開始時の向きに基づき指定方向への移動量を測る。距離は正の有限値。併記した `ticks` は制限時間。時間だけなら終了時に指定方向へ進んでいることを確認する。未達は `distance_not_reached` |
| `place` | 設置先 `x,y,z`、支持面 `face`、任意 `block` | メインハンドのブロックを空きセルに置き、設置後の ID を確認する。`block` は手持ちの照合に使う |
| `dig` | `x,y,z`、任意 `face` | 破壊後に空気になったことを確認する。採掘の中断は `mining_interrupted`、制限時間超過は `mining_timeout` |
| `interact` | `target:block` と座標、または `target:entity` と `entity` / `entityId` | 右クリックを受け付けた後に対象を読み直す |
| `attack` | `entity` または `entityId` | 攻撃前の `healthBefore` からの体力減少または死亡を確認する。最大ダメージの検査前にはサーバーの `players[].attackReady` を待つ |
| `give` | `item`、任意 `count`（既定 1）、`slot`（0～35） | 省略時は空きスロットを使う。既存のスタックと種類や構成要素が異なる場合や、追加後に上限を超える場合は `slot_occupied` |
| `teleport` | `x,y,z`、任意 `yaw`, `pitch` | 同じディメンション内で移動し、移動後の座標を返す |

`give` と `teleport` はローカルのサーバーブリッジに中継し、接続プレイヤーが 1 人の場合だけ実行する。ほかの操作では GUI を閉じる。ブロックや個体への操作は距離と視線を確認する。`entity` は自分を除く最寄りの生存個体を種類で選ぶ。特定の個体には実行時 ID の `entityId` を使う。

操作は再送しない。シナリオの `observe` は条件が一致するまでクライアントの `POST /observe` を繰り返す。`target:hand` は `item` と `count`、`block` は座標にあるブロックの ID と文字列の `properties`、`entity` は個体の種類、ID、位置、生存状態などを返す。クライアントの予測と区別するため、サーバーでの確定は `read` や `execute if block` でも確認する。

### goto の到達条件

クライアントの `POST /goto`、シナリオの `goto`、`drive goto` で同じ処理を使う。目的地は床の上に立ったプレイヤーの足元のブロック座標。例えば床が Y=100 なら Y=101 を指定する。

```json
{"action":"goto","x":7,"y":101,"z":1,"timeoutMs":15000,"expect":{"serverConfirmed":true}}
```

- 読み込み済みの地形を A* で探索する。東西南北、上下差 1 まで。支持面、衝突、ジャンプ時の頭上の空間を調べる。視点を変え、前進と必要なときだけジャンプを入力する。座標の書き換えやテレポートはしない。
- クライアントで目標中心から水平 0.25 未満、高さ差 0.05 未満に着地して減速後、サーバーの `/gameplay` に `{"action":"position"}` を送り、接地と XYZ を切り下げたブロック座標を確認する。接続プレイヤーは 1 人が前提。`serverConfirmed:true` と `server` の実座標が成功の証拠になる。
- `timeoutMs` は移動に適用する。別途サーバー反映を約 1 秒再確認する（HTTP 応答待ちは別）。`server_unconfirmed` はサーバー側で確認できなかった場合。`unreachable` は経路なし、探索上限、または 経由点に制限時間内に到達できなかった場合。`timeout` は時間切れ、`screen_open` は GUI が開いている場合。
- 期待する失敗は `"expect":{"success":false,"reason":"unreachable"}` と書く。CLI は失敗時に終了コード 1、`--json` では `data.reason` を返す。
- 通常の陸上歩行が対象。泳ぎ、飛行、はしご、ドアの開閉、ブロックを掘る・積む操作、危険地形の評価、動的な再探索は行わない。特殊な当たり判定の Mod ブロックや動く障害物では停止する場合がある。

ドアは `interact` で明示的に開き、`observe` で状態を確認してから `goto` を再実行する。

### フレーム計測とログ

`POST /waitFrames` は `RenderFrameEvent.Post` の回数で待つ。`POST /bench` は最初の描画を起点に次の `frames` 回の間隔を測る。総時間 `elapsedMs`、`avgFrameMs`、`minFrameMs`、`p95FrameMs`、`maxFrameMs`、`fps` を返す。ゲーム tick や GPU 単体の処理時間とは異なる。

`POST /logs` はクライアントの `logs/latest.log` から、条件に一致する最新 `limit` 件を古い順で `entries` に返す。`count` は件数、`tailOnly:true` は末尾だけを読んだことを表す。ログ形式に合わない行やスタックトレースの続きは含まない。

`level` は `TRACE`（既定）、`DEBUG`、`INFO`、`WARN`、`ERROR`、`FATAL` の順で指定以上を抽出する。`mod` は Mod のクラス名とロガー名の一致、ロガー名の部分一致、マーカーの一致のいずれかで絞り込む。共有ロガーでは出力元を断定できない。

既定では秘密情報やパスの疑いがある項目を `[redacted]` に置換し、長い値は短縮する。`raw:true`（`drive logs --raw`）で両方を解除する。結果をそのまま共有しない。失敗時の自動診断では取得可能な WARN 以上をマスクし、`diagnostics.json` の `clientLogs` に記録する。

## サーバーの公開状態と保存 NBT

### BlockEntity の公開状態

`POST /inspect` に `x,y,z` を指定する。[Inspectable](../packages/protocol/src/main/java/dev/mce2e/protocol/Inspectable.java) を実装した BlockEntity では `inspectState()` の値を返す（`source:explicit`）。それ以外の BlockEntity では保存 NBT を返す（`source:nbt`、`truncated` を確認）。接続が 1 人なら現在の次元、それ以外は overworld の読み込み済み座標だけを調べる。次元や読み取り上限を指定するには `read` を使う。`drive inspect` は一度読み、シナリオの `inspect` は `expect` の部分一致を待つ。

### サーバーの保存データを読む

`POST /read` は認証済みの読み取り専用 API。サーバースレッドで取得し、未ロードのチャンクを新たに読み込まない。全項目とは Minecraft と Mod が保存 API に出力した内容を指す。任意の Java フィールド、ディスク上のファイル全体、未ロードのエンティティは対象外。

**信頼できるローカルの開発環境でのみ使う。** ループバックとトークン認証は接続を制限するが、取り出したデータを匿名化しない。Mod が保存した秘密情報、プレイヤー識別子、座標などが CLI 出力、結果 JSON、失敗時のログに含まれ得る。テスト専用ワールドを使い、レポート共有時は必要な値だけを抜き出す。

キー名や文字列の内容で保存データを除外しない。`fields` を指定しても全項目が対象になる。`target:player` と `dimension` の併記はできない。

`player`（`--player`）に名前または UUID を指定できる。省略時は接続が 1 人ならその人を基準にする。`target:player` で基準が決まらなければ `single_player_required`、指定した人がいなければ `player_not_found`。`entity`、`world`、`blockEntity` は `dimension`（`--dimension`）、基準プレイヤーの現在地、overworld の順に選ぶ。存在しない次元は `dimension_not_found`。同じ次元に基準がないときの種類検索は候補が 1 体なら成功し、複数なら `ambiguous_entity`。その場合は `entityId` を指定する。

| `target` | 指定 | `state` の内容 |
| --- | --- | --- |
| `blockEntity` | `x`, `y`, `z` | 同じディメンションの指定座標にある BlockEntity の保存 NBT を直下に展開 |
| `entity` | `entityId` または `entity` | 実行時 ID または最寄りの同種個体。種類、座標、生存状態などと `nbt` |
| `player` | なし | プレイヤーの `nbt` とゲームモード、食料、選択スロットなど |
| `world` | なし | ワールドの保存メタデータ `nbt`、現在のディメンション、難易度、tick の凍結、時刻。保存時刻などは取得ごとに変わり得る |
| `recipe` | `recipe`（登録 ID）または `item`（完成品 ID）の一方 | `matches` と登録 ID 順の `recipes` |
| `gametest` | なし | 登録数 `matches` と ID 一覧 `tests` |

`drive read --target recipe --recipe minecraft:stick` は読み込み済みのサーバー定義から `id`、`type`、`serializer`、`result`、`ingredients` を返す。各 `cell` は配置定義内の 0 始まりで空きマスを数える。定形の `width` と `height` はレシピ自体の寸法。`alternatives` は各材料が列挙する全アイテム ID を重複なく昇順にしたもの。この構成の棒では上下とも板材 13 種。`drive read --target recipe --item minecraft:diamond_pickaxe` は完成品から検索する。大きな結果では `truncated` を必ず確認する。

`--item` は標準の定形・不定形・単一材料加工・鍛冶変換で、固定出力と配置が取れるものを検索する。登録 ID が分かる場合は `--recipe` を使う。`definition` はサーバーが `Recipe.DIRECT_CODEC` で再出力した定義で、元ファイルと表現が異なる場合がある。例：`drive read --target recipe --recipe mekanism:enriching/conversion/sand_to_gravel` は入力 `#c:sands` と出力 `minecraft:gravel` を返す。該当なしは `recipe_not_found`、変換に失敗すると `serialization_failed`。

クラフトレシピでは `--input`（シナリオは `input`）に幅・高さ各 1～3 と行順の `stacks` を渡せる。空きは `null`、他は `id` と必要に応じて `count`, `components` を指定する。次は損傷値 200 の鉄のツルハシ 2 本から、損傷値 138 の 1 本を得る例。

```powershell
drive read --target recipe --recipe minecraft:repair_item --input '{"width":2,"height":1,"stacks":[{"id":"minecraft:iron_pickaxe","components":{"minecraft:damage":200}},{"id":"minecraft:iron_pickaxe","components":{"minecraft:damage":200}}]}'
```

実際の `matches` の結果が `matched`。一致して空でなければ `assemble` の結果を `assembled` に含める。持ち物を消費しない。`ingredients[].accepts` は配置定義の同じ添字のスタックを `Ingredient.test` に渡す。余白・反転・順不同を含む全体の成否は `matched` を使う。[条件付き材料](../packages/scenario/fixtures/packs/mce2e-data/data/mce2e/recipe/worn_pickaxe.json) は同じ ID でも損傷値 200 と 199 を区別する。

機械の入力や実行条件には共通のクラフト格子がないため、クラフト以外への `input` は `unsupported_recipe`。JEI だけにある表示にはサーバー登録 ID がない。GUI からは表示中の材料と出力を読めるが、非表示の候補や登録との一意な対応までは判断できない。JEI の API は使わない。

`target:entity` の `entityId` と `entity` はどちらか一つだけを指定する。同距離なら実行時 ID が小さい個体を選ぶ。範囲外または未ロードの座標は `not_loaded`、保存処理の失敗は `serialization_failed`。

```json
{"action":"assertServer","target":"blockEntity","x":0,"y":100,"z":2,"maxDepth":96,"expect":{"truncated":false,"state":{"phase":10,"energy":40}}}
```

`assertServer` は応答が一致するまで待つ。`drive read` は 1 回だけ読む。`/inspect` は登録した意味値を優先して読む別の API で、保存値と異なる計算結果の検証などに使える。

### 保存 NBT の変換と切り捨て

[変換処理](../packages/agent-server/src/main/java/dev/mce2e/server/read/NbtProjection.java) は HTTP 応答の JSON 全体を UTF-8 バイト数で制限する。NBT ルートを深さ 0 とし、ルート以外のキーの値と配列・リストの各要素を数える。キーの形式、文字列、リスト単体の件数には別の制限を設けない。NBT の型幅を保持する SNBT 形式ではなく、数値は JSON 数値、配列は JSON 配列として返す。

PowerShell 7 で機械向け出力を扱う場合は `drive read --target world --json | ConvertFrom-Json -AsHashtable -Depth 280` を使う。通常の `ConvertFrom-Json` は実際のワールドに共存する `version` と `Version` を区別できない。

応答の外枠と切り捨て理由の領域を先に確保するため、実際のサイズは上限より小さくなる場合がある。JSON で表せない非有限数は `"NaN"`、`"Infinity"`、`"-Infinity"`、終端タグは `"END"` の文字列になる。64 ビット整数の精度が必要な場合は、大きな整数を丸めない JSON パーサーを使う。

上限や循環参照に達すると `truncated:true` を返し、`truncationReasons` に `maxBytes`、`maxDepth`、`maxNodes`、`cycle` の該当理由を示す。部分結果では、キーが見えなくても元データにないとは判断できない。完全な取得が必要なら `expect` に `truncated:false` を含める。上限は保存 NBT 生成後の変換に適用され、Mod の保存処理自体の負荷を制限しない。

## 録画

### 指定枚数の撮影と保存

クライアントの `POST /record` を `start` → `frames`（繰り返し可）→ `stop` の順に呼ぶ。録画中は `status` で進捗を確認できる。次は[コンソールの例](../packages/scenario/examples/test-mod/console-integrated.json)でスイッチの操作前後を記録する手順。

```json
[
  {"action":"waitForSemantic","id":"power","expect":{"role":"switch","actionable":true}},
  {"action":"record","mode":"start","name":"console","fps":10},
  {"action":"record","mode":"frames","frames":5,"settleFrames":2},
  {"action":"clickSemantic","id":"power","expect":{"value":"off"}},
  {"action":"assertSemantic","id":"power","expect":{"state":{"checked":true}}},
  {"action":"record","mode":"frames","frames":5,"settleFrames":2},
  {"action":"record","mode":"stop","expect":{"frames":10}}
]
```

`frames` は各撮影前に `settleFrames` 回の描画を見送り、指定枚数を書き終えてから応答する。タイトル画面では `freezePanorama:true` を指定できる。操作中やコマンド間の待ち時間は収録しない。無音の MJPEG / AVI を描画解像度のまま出力し、録画中の解像度変更は受け付けない。ファイルサイズは 2 GiB 未満。

- 名前は半角英数字、`_`、`-` を使う。シナリオと `drive` は 1～64 文字に制限する。Windows の予約名は不可。`artifacts/runs/<run-id>/video/<name>.avi` または `artifacts/drive/<run-id>/video/<name>.avi` に保存する。`--artifacts-dir` がリポジトリの `artifacts/` 外の場合、動画だけ `artifacts/recordings/<run-id>/video/` に置く。同じ suite 内でも名前の再利用は不可。
- `stop` は枚数、解像度、fps、ファイル名、圧縮前の各 PNG の SHA-256（`frameHashes`）を返す。JPEG は非可逆なので、復号後の画素とは別に比較する。
- 常時録画は描画やディスクへの負荷が大きく、意図しない画面も保存するため、失敗前後の自動収録はしない。明示的な録画中にステップが失敗した場合、取得済みのフレームだけで終了を試みる。空の録画・取得や書き込みの失敗では動画を破棄する。`drive` ではセッション停止前に録画を終了する。異常終了時には `.part` が残り得る。

### サーバーを 1 tick ずつ進めて録画する

機械の準備を終え、起動ボタンを押す前に tick を止める。次は `$jar` に runner のパスを設定し、機械の GUI を開いた状態からの例。

```powershell
function drive { java -jar $jar drive @args }
drive command --command "tick freeze"
try {
    drive click --id power
    drive record --mode start --name cycle --fps 10
    try {
        drive record --mode ticks --frames 10 --id gauge --field phase --x 0 --y 100 --z 2 --settle-frames 3
    } finally { drive record --mode stop }
} finally { drive command --command "tick unfreeze" }
```

`record` の `ticks` は runner が制御する。ブリッジに `ticks` を直接送る方式ではない。開始時に録画中であることとサーバーの凍結を確認し、`field` で指定した整数の初期値をサーバーと画面で照合する。以後は `tick step 1` → 両側の値が 1 増えるまで待機 → 描画を `settleFrames` 回見送る → 1 枚撮影、を指定枚数だけ繰り返す。初期値のフレームは含めない。`fps` は再生速度で、実行時間とは独立している。

対象には、毎 tick 必ず 1 増え、`x,y,z` で選ぶ `/inspect` と `id` で選ぶ `/semantic` の両方の `state` に同じ名前で公開される整数が必要。停止や飛び越しはタイムアウトになる。別の操作で tick を進めないこと。描画時計、パーティクル、外部通信まで固定されない。比較にはサーバーの値から描く不透明な GUI が適している。通知はその上に重なるので、サンプルでは凍結前に `notificationsClear:true` を待つ。機械だけを比較する場合はゲージと操作部を含む矩形に絞る。

[光沢](../packages/scenario/examples/recording/record-glint.json)と[粒子](../packages/scenario/examples/recording/record-particles.json)の録画は収録の動作確認用で、画素やフレームハッシュの一致を合否に使わない。光沢の描画時計と粒子の生成・描画はサーバーの tick だけでは決まらない。比較には同じ進行度のフレームからゲージなどの不透明な領域を切り出す。

<a id="bridge"></a>

<!-- generated:bridge -->

## ブリッジとイベント

[プロトコル](../packages/protocol/src/main/java/dev/mce2e/protocol/Protocol.java) バージョン `1`。接続先は `127.0.0.1`、認証ヘッダーは `Authorization: Bearer <token>`。

| 側 | ポート | トークン | 発見用ファイル | ゲームスレッドの既定待ち時間（ms） |
|---|---|---|---|---:|
| client | `MCE2E_CLIENT_PORT` | `MCE2E_CLIENT_TOKEN` | `mce2e-client.json` | 5000 |
| server | `MCE2E_SERVER_PORT` | `MCE2E_SERVER_TOKEN` | `mce2e-server.json` | 10000 |

POST 本文の上限は `1048576` バイト、スクリーンショットの PNG の上限は `16777216` バイト。撮影の待ち時間は `15000` ms。

### HTTP ルート一覧

| 登録元 | 対象 | メソッドとパス |
|---|---|---|
| [BridgeHttpServer](../packages/protocol/src/main/java/dev/mce2e/protocol/http/BridgeHttpServer.java) | 共通 | `GET /health` |
| [EventRoutes](../packages/protocol/src/main/java/dev/mce2e/protocol/event/EventRoutes.java) | 共通 | `POST /events`、`POST /stream` |
| [ClientBridge](../packages/agent-client/src/main/java/dev/mce2e/client/ClientBridge.java) | client | `GET /packs`、`GET /state`、`POST /gameplay`、`POST /goto`、`POST /hud/vignette/settle`、`POST /key`、`POST /mouse`、`POST /observe`、`POST /quit`、`POST /resize`、`POST /screenshot`、`POST /toasts/clear`、`POST /world/create` |
| [UiActions](../packages/agent-client/src/main/java/dev/mce2e/client/ui/UiActions.java) | client | `GET /screen`、`POST /click`、`POST /infer`、`POST /semantic`、`POST /text` |
| [FrameControl](../packages/agent-client/src/main/java/dev/mce2e/client/observation/FrameControl.java) | client | `POST /frame` |
| [Observation](../packages/agent-client/src/main/java/dev/mce2e/client/observation/Observation.java) | client | `POST /bench`、`POST /logs`、`POST /waitFrames` |
| [VideoRecorder](../packages/agent-client/src/main/java/dev/mce2e/client/recording/VideoRecorder.java) | client | `POST /record` |
| [ServerBridge](../packages/agent-server/src/main/java/dev/mce2e/server/ServerBridge.java) | server | `GET /packs`、`GET /state`、`POST /command`、`POST /fixture/apply`、`POST /gameplay`、`POST /inspect`、`POST /read`、`POST /save` |

### 状態レスポンス

[API](../packages/protocol/src/main/java/dev/mce2e/protocol/Api.java) の型とフィールド名を示す。`ClientState` と `ServerState` は各側の `GET /state` の `data` に入る。

| 型 | フィールド（Java 型と名前） |
|---|---|
| `Success` | `boolean ok`、`Object data` |
| `Failure` | `boolean ok`、`Error error` |
| `Error` | `String code`、`String message`、`Map<String, Object> details` |
| `Health` | `String status`、`String protocolVersion`、`String side`、`String modId`、`String modVersion` |
| `ClientState` | `boolean inWorld`、`String screen`、`String screenTitle`、`String player`、`String dimension`、`boolean integratedServer`、`String overlay`、`Double playerX`、`Double playerY`、`Double playerZ`、`Float yaw`、`Float pitch`、`Integer loadedChunks`、`Integer maxChunks`、`Integer renderDistance`、`Integer expectedChunks`、`Boolean chunksLoaded`、`Boolean sectionQueueEmpty`、`Boolean playerSectionCompiled`、`Boolean footingSectionRendered`、`Boolean titleFadeComplete`、`Boolean firstPersonSettled`、`Boolean notificationsClear`、`Boolean headless`、`Boolean windowHidden`、`Boolean windowFocused`、`Boolean windowMouseGrabbed`、`Boolean windowMouseRelativeMode` |
| `ServerState` | `int minecraftServerPort`、`int tick`、`String dimension`、`List<String> dimensions`、`List<PlayerInfo> players`、`TimeInfo time`、`WeatherInfo weather`、`long seed`、`String worldType`、`boolean generateStructures`、`boolean bonusChest`、`String difficulty`、`boolean allowCommands`、`boolean hardcore`、`String defaultGameMode`、`boolean tickFrozen`、`Map<String, String> gameRules`、`SpawnPoint spawnPoint` |
| `PlayerInfo` | `String name`、`String uuid`、`String dimension`、`double x`、`double y`、`double z`、`float yaw`、`float pitch`、`String gameMode`、`float health`、`boolean attackReady`、`int food`、`float saturation`、`int selectedSlot`、`Map<String, String> inventory` |
| `TimeInfo` | `long gameTime`、`long dayTime` |
| `WeatherInfo` | `boolean raining`、`boolean thundering`、`float rainLevel`、`float thunderLevel` |
| `SpawnPoint` | `int x`、`int y`、`int z`、`float yaw`、`float pitch` |

### 組み込みイベント

| 発行元 | `type` | `data` のキー |
|---|---|---|
| [ClientEventSink](../packages/agent-client/src/main/java/dev/mce2e/client/event/ClientEventSink.java) | `chat` | `message`、`system` |
| [ClientEventSink](../packages/agent-client/src/main/java/dev/mce2e/client/event/ClientEventSink.java) | `world_enter` | `dimension` |
| [ClientEventSink](../packages/agent-client/src/main/java/dev/mce2e/client/event/ClientEventSink.java) | `world_leave` | なし |
| [ClientEventSink](../packages/agent-client/src/main/java/dev/mce2e/client/event/ClientEventSink.java) | `screen` | `from`、`to` |
| [ServerEventSink](../packages/agent-server/src/main/java/dev/mce2e/server/event/ServerEventSink.java) | `chat` | `sender`、`message` |
| [ServerEventSink](../packages/agent-server/src/main/java/dev/mce2e/server/event/ServerEventSink.java) | `damage` | `entity`、`uuid`、`source`、`amount` |
| [ServerEventSink](../packages/agent-server/src/main/java/dev/mce2e/server/event/ServerEventSink.java) | `death` | `entity`、`uuid`、`source` |
| [ServerEventSink](../packages/agent-server/src/main/java/dev/mce2e/server/event/ServerEventSink.java) | `block_place` | `x`、`y`、`z`、`block` |
| [ServerEventSink](../packages/agent-server/src/main/java/dev/mce2e/server/event/ServerEventSink.java) | `block_break` | `x`、`y`、`z`、`block` |
| [ServerEventSink](../packages/agent-server/src/main/java/dev/mce2e/server/event/ServerEventSink.java) | `item_pickup` | `player`、`item`、`count` |
| [ServerEventSink](../packages/agent-server/src/main/java/dev/mce2e/server/event/ServerEventSink.java) | `advancement` | `player`、`advancement` |
| [GameTestInfoMixin](../packages/agent-server/src/main/java/dev/mce2e/server/mixin/GameTestInfoMixin.java) | `gametest` | `test`、`passed`、`tick` |

### イベントの上限

[GameEvents](../packages/protocol/src/main/java/dev/mce2e/protocol/GameEvents.java) は各側で最大 `4096` 件、種類と JSON データを合わせて `33554432` 文字まで保持する。種類は空白だけの値を除き 1～4096 文字。データが JSON で 65536 文字を超えると `{"truncated":true}` に置き換える。`POST /events` の `limit` は 1～512 件（既定 100 件）。

<!-- end:bridge -->

### イベントとログの逐次取得

```powershell
drive stream --run-id demo --timeout-ms 10000 --out artifacts/live.json
uv run scripts/check-trace.py --path artifacts/live.json
```

`drive stream` はクライアントとサーバーのイベント、クライアントのログを並列に購読する。タイトル画面などサーバーがない場合は `--side client` を指定する。`--source events` でログを除外できる。`--source logs` はクライアントのみ。Chrome Trace Event 形式で新規ファイルに書き、終了時に件数と各配信の `next`, `dropped` を返す。単一配信なら `--after` に同じセッションの `next` を渡して続きから読める。上の検査は `uv` で Perfetto 0.60.0 と公式 trace processor を取得し、ローカルで SQL 集計した件数を種別ごとに原本と比較する。

認証付き `POST /stream` は `source`（`events` または `logs`）、任意の `after` と `durationMs`（1～120000、HTTP 既定 5000、drive の `--timeout-ms` 既定 10000）を受け取る。ブリッジごとに 4 接続まで。超過は `503 STREAM_LIMIT`。保持分から始め、接続中は追加のたびに NDJSON を送る。`kind` は `event`, `log`, `dropped`, `heartbeat`, `end`。無通信時は約 1 秒ごとに生存を通知する。無期限の接続は残さず、切断時に `end` がなければ CLI は失敗する。

配信ごとに `seq` を振り、同文の連続も別件として扱う。保持上限（4096 件または 32 Mi 文字）を越えて未読分が消えた場合は欠落数を記録する。通知のない連番の飛びは失敗。ログはブリッジ登録後に Log4j のルートに届いたものが対象で、メッセージなどにマスクと長さ制限を適用する。起動初期の記録や別の出力先は含まない。イベントには機密情報を書かない。

フレーム間隔も調べる場合は以下のポーリング版を使う。 `python scripts/test-trace.py` でゲームを起動せずに差分処理を検査できる。
ゲーム内のセッションに対して `python scripts/trace.py --run-id demo --samples 3 --frames 2 --out artifacts/trace.json` を実行する。標準出力は 1 行 1 件の JSON、ファイルは Chrome Trace Event 形式（Perfetto 用）。`--sides client` でサーバーを除外できる。イベントの内容はローカルで扱う。

`drive wait --frames` で指定回数の描画を待つたび、各側のイベントを独立した連番で読み、クライアントのマスク済みログ末尾の差分を出す。初回は保持分を含む。`dropped` はイベント欠落、`possible gap` はログの重なりがない場合。ログに通し番号がなく、同じ行だけで窓が入れ替わると判別できない。時刻はイベントの発生時とログ取得時で異なり、待ちの時間には CLI 起動も含む。

### 描画の停止と単一フレーム送り

`drive frame --op pause` は通常描画を止める。`--op step` は次の描画完了まで HTTP 側で待ち、停止を維持する。`--op status` は完了した描画の通し番号 `frame`、`paused`、残り時間 `remainingMs` を返す。`--op resume` で再開する。停止中以外の送りは `not_paused`。

入力や通信を受け付けるため、ゲームスレッドや tick は停止しない。`--auto-resume-ms`（1～120000、既定 30000）は停止時のみ指定できる。期限満了やロード時などの特殊な再描画では自動解除する。時間を固定して再生する機能ではない。`shot`、録画、リサイズ、描画待ちは再開後に行う。

### 接続と認証

両ブリッジはループバックにのみバインドする。ポートを外部に公開したり、リバースプロキシで中継したりしない。`GET /health` を含む全ルートでトークンを定数時間で比較する。CORS ヘッダーは返さない。

ポートの環境変数が未指定か空白、または値が `0` なら、OS が空きポートを割り当てる。トークンが未指定か空白なら、`SecureRandom` で生成した 32 バイトを URL セーフな Base64 に変換し、末尾の `=` を除く。

起動時に、クライアントはゲームディレクトリ、サーバーはサーバーディレクトリに実効ポートとトークンを含む発見用ファイルを書く。統合サーバーではクライアントと同じディレクトリを使う。通常停止時にはファイルのトークンが自分のものと一致する場合だけ削除する。

**サーバーのトークンを読めるプロセスは、`/command` でサーバーコンソールの権限を使える。** 発見用ファイルはトークンを平文で含む。実行ディレクトリへのアクセスを制限し、発見用ファイルや診断結果、失敗時の画像、`artifacts/`、`profile/` はコミットしない。

信頼できるローカル環境で、テスト専用のデータだけを使う。ループバックと Bearer 認証は、同じユーザー権限で動くプロセスやゲーム内の Mod からデータを隔離する仕組みではない。Mod、シナリオ、配布環境用の引数は出所と内容を確認してから実行する。

`/read` は保存 NBT の全項目を読み取り対象とし、出力上限は機密情報の除去を保証しない。ログ、保存データ、トレース、設定、診断結果にはトークン以外の秘密情報やプレイヤー識別子も含まれ得る。共有時は必要な項目だけを抜き出し、CI でも実行ディレクトリ全体をアップロードしない。

### リクエストとレスポンス

POST 本文は UTF-8 の JSON オブジェクトとし、空の本文は `{}` として扱う。成功時は HTTP 200 で `{"ok":true,"data":{}}` の形で結果を返す。例外は `POST /screenshot`（PNG または ZIP）と `POST /stream`（`application/x-ndjson`）。エラー時は撮影を含め、次の形式で返す。

```json
{"ok":false,"error":{"code":"INVALID_REQUEST","message":"Request body must be a JSON object","details":{}}}
```

主な HTTP ステータスは `400` リクエスト不正、`401` 認証失敗、`404` パスや要素が見つからない、`405` メソッド不一致、`409` 状態の競合、`413` 本文の上限超過、`422` 要素や操作の指定に問題がある場合、`500` 内部エラー。

各ブリッジは HTTP 用のデーモンスレッドを 2 本持つ。`/health` と `/events` はゲームスレッドを待たない。`MainThreadExecutor` は処理を各側のゲームスレッドに渡し、受け付けを拒否されたら `503 GAME_THREAD_UNAVAILABLE`、待ち時間を超えたら `504 GAME_THREAD_TIMEOUT` を返す。`/world/create` では最大 120 秒待つ。

### 状態の読み方

`GET /state` では値が `null` のフィールドを省略する。クライアントの `screen` と `overlay` はクラス名、`screenTitle` は表示中のタイトル。`headless` は起動時の指定を示す。実際の非表示、フォーカス、マウスの捕捉、相対移動モードは `window` で始まる各フィールドで確認する。

- `chunksLoaded`：`loadedChunks` が `expectedChunks`（`(2 * renderDistance + 1)²`）以上。描画待ちにはセクション処理のキューが空かを示す `sectionQueueEmpty` と、プレイヤー位置のセクションの描画準備を示す `playerSectionCompiled` も使える。
- `footingSectionRendered`：プレイヤーのブロック位置の一つ下を含むセクションが、直近の不透明地形描画で可視リストにあり、更新待ちでない `SOLID` メッシュを使ったことを示す。キューが空でも処理中のタスクは残り得る。`playerSectionCompiled` には空のメッシュも含まれる。新しいメッシュが描画後に転送された場合は次の描画を待つ。これはセクション単位の判定で、個々のブロックの種類や遮蔽は判定しない。空中・透明な足場では一律に要求しない。
- `titleFadeComplete`：タイトル画面のフェードが終了したか、タイトル画面以外を表示している。
- `firstPersonSettled`：両手の構えが安定し、腕振り、攻撃のクールダウン、持ち物名の表示が終わっている。プレイヤーがいない場合も `true`。
- `notificationsClear`：表示中と待機中のトースト通知がない。

サーバーの `tick` はサーバーの tick 数。`dimension`、`seed`、`worldType`、`time` はオーバーワールドの値で、`dimensions` は全ディメンションの ID 一覧。`time.gameTime` はゲーム時間、`time.dayTime` は時計の時刻を示す。`gameRules` はルール ID から現在値の文字列への対応表。`players` の各要素では `attackReady` が攻撃の回復状態を示す。`inventory` は空きスロットを除き、スロット名に `namespace:path` または `namespace:path count` を対応させる。個数が 1 なら省略する。

### イベントの差分取得

`POST /events` で `{"after":12,"type":"block_place","limit":50}` を送ると、連番 12 より後で種類が完全一致するイベントを古い順に取得する。`after` は 0（既定）から最新の連番までの 64 ビット整数。`type` を省くと全種類が対象になる。直近だけなら `{"tail":true,"limit":10}` を使う。`tail` を指定するときは `after` と `type` を省く。

`data.events` の各要素は連番 `seq`、記録時の Unix 時刻 `timeMs`（ミリ秒）、種類 `type`、内容 `data` を持つ。読み取りで記録は消えない。次のページでは検索条件を変えずに `data.next` を `after` に渡す。`data.latest` は最新の連番なので、これを渡すと未読分を飛ばしてしまう。

上限を超えると最古の記録から捨てる。`oldest` は保持範囲の先頭、`dropped` は要求位置から欠けた件数を種類で絞る前に数えた値。`tail` で意図して省いた分は数えない。欠落があれば「発生しなかった」と判断せずに操作を再現する。

連番は JVM 内でクライアントとサーバーがそれぞれ 1 から付ける。統合サーバーでも両側の連番は比較できない。同じ JVM でワールドを切り替えても履歴は残る。再起動後は連番を取り直す。

### イベントが示す範囲

- サーバーの `chat` は両ローダーとも `say` の配信処理を呼び終えた時点で実行主体と本文を記録する。`execute … run say` も対象。解析だけでは通知しない。個別の受信はクライアント側で確認する。
- `screen` は tick 終了時の画面の変化を記録し、画面がないときは `none` とする。同じ tick 内の中間画面は残らない。`world_enter` と `world_leave` はログインとログアウトを表し、次元間の移動は含まない。
- `damage` の `amount` は体力の減少量。`item_pickup` の `count` は拾った個数で、`give` による付与は拾得に含まない。
- `block_place` はサーバーの `BlockItem` 使用中に同じレベルの `Level.setBlock` を通った変更を、操作が受理された後に照合する。空気・置換可能なブロックへの設置と、クリック位置での同種ブロックの重ね置きが対象。最初の書き込み順で座標ごとに 1 回通知し、空気になった座標や元の状態に戻った座標は除く。独自 Mod が同じ操作中に行う副次設置も含み得る。別のアイテム、直接のチャンク書き換え、後続 tick は対象外。
- `block_break` は破壊通知後の tick 終了時にチャンクが読み込まれ、元の種類のブロックがなくなった場合だけ記録する。`setblock` や同じ種類への即時復元を検証するには、`observe` や `assertState` で最終状態も確認する。

### Mod 独自のイベント

コンパイル時には [protocol](../packages/protocol/) を参照し、実行時には agent が同梱する `GameEvents` を使う。クラスを複製しない。統合サーバーでも発行先を明示し、種類には Mod ID を付けると他の Mod と区別できる。

```java
import dev.mce2e.protocol.GameEvents;
import java.util.Map;

GameEvents.emit("example:charged", Map.of("x", 7, "energy", 80));
GameEvents.emitClient("example:panel", Map.of("tab", "energy"));
```

`emit` はサーバー側、`emitClient` はクライアント側に記録する。データは発行時に JSON に変換してコピーする。チャットや独自データは診断結果に残るため秘密情報を含めない。

### サーバーコマンドと保存

`POST /command` に `{"command":"time query gametime"}` のように渡す。`createCommandSourceStack()` のサーバーコンソール相当（owner 権限）で、サーバースレッド上で実行する。先頭の `/` は付けても付けなくてもよい。出力は `Component.getString()` を配列にしたもの。
存在しないコマンドなどは HTTP 200 のまま `success: false` とエラー出力を返す。空文字は `400 INVALID_REQUEST`。 シナリオでは `allowFailure:true` の場合を除き、コマンド失敗で停止する。

`/fixture/apply` では `gamerule` / `time` / `weather` が「すでにその値」と返しても成功とする。プレイヤー設定の適用時に誰も接続していなければ `409 NO_PLAYER`。

`POST /save` は統合サーバーでも利用できる。テンプレート保存や既存ワールドへの書き戻しの前に使う。

<a id="snapshot"></a>
## 撮影と画像比較

起動時にプロファイルを作り直す。次はパック適用前の標準設定。ウィンドウの幅と高さは起動引数でも指定する。

標準は 1280×720・倍率 2・英語。`MCE2E_LANGUAGE` でインストール済みの言語コードを指定する。例えば `ja_jp` と 3840×2160・倍率 4 で日本語の JEI を検証できる。環境変数は起動時に読む。

`drive resize --width 1600 --height 900 --gui-scale 3` は実行中のウィンドウを変更する。`width`, `height` は SDL の論理サイズ、`framebufferWidth`, `framebufferHeight` は描画先の画素数。実際の倍率、GUI の寸法、選択言語 `language` も返す。全画面は対象外。反映結果が指定と違えば `resize_mismatch` となり、自動では元に戻さない。画面の再構築でフォーカスが外れることがある。JEI の検索欄では変更前に入力を終え、変更後に検索語と結果を読み直す。

`MCE2E_WINDOW_WIDTH`, `MCE2E_WINDOW_HEIGHT`, `MCE2E_GUI_SCALE` はそれぞれ正整数で個別に上書きできる。未設定・空白は既定値。画面サイズに対して大きすぎる倍率はゲームが補正することがある。次は別の PowerShell で実行する例。標準解像度の画像比較には適用しない。

```powershell
$env:MCE2E_WINDOW_WIDTH = 1600
$env:MCE2E_WINDOW_HEIGHT = 900
$env:MCE2E_GUI_SCALE = 3
python scripts/drive-jei-mekanism.py --server dedicated
```

<!-- generated:profile -->

```text
version:5141
graphicsPreset:"custom"
onboardAccessibility:false
panoramaScrollSpeed:0.0
renderDistance:2
simulationDistance:5
chunkSectionFadeInTime:0.0
maxFps:30
tutorialStep:none
guiScale:2
lang:en_us
fullscreen:false
hideSplashTexts:true
pauseOnLostFocus:false
overrideWidth:1280
overrideHeight:720
```

比較の既定値は `channelThreshold = 8`、`maxDiffPixelRatio = 0.001`。タグや文字の意味は比較しない。

<!-- end:profile -->

`POST /screenshot` はクライアント専用。認証とエラー形式は他のルートと共通。

リクエストボディ（省略可、`{}` 可）:

<!-- generated:screenshot -->

`settleFrames` は撮影前に待つフレーム数（0～120、既定 1）。`freezePanorama` が true ならタイトルの回転を止める（既定 false）。`stage` は `final`、`world`、`ui`、`all`（既定 `final`）。

<!-- end:screenshot -->

単独撮影の成功時は HTTP 200、`Content-Type: image/png` の PNG バイナリを直接返す。レスポンスヘッダーに撮影メタデータを付ける:

- `X-Mce2e-Protocol-Version`
- `X-Mce2e-Width`, `X-Mce2e-Height`（返却する PNG の大きさ）
- `X-Mce2e-Stage`, `X-Mce2e-Source-Width`, `X-Mce2e-Source-Height`, `X-Mce2e-Region-X`, `X-Mce2e-Region-Y`
- `X-Mce2e-Window-Width`, `X-Mce2e-Window-Height`
- `X-Mce2e-Gui-Scale`, `X-Mce2e-Gui-Scaled-Width`, `X-Mce2e-Gui-Scaled-Height`
- `X-Mce2e-Language`
- `X-Mce2e-Screen`（画面クラス名、画面なしのときは `none`）
- `X-Mce2e-Sha256`（応答本体（PNG または ZIP）の SHA-256、小文字 hex）
- `X-Mce2e-Captured-At`（UTC ISO-8601）
- `X-Mce2e-Settle-Frames`, `X-Mce2e-Freeze-Panorama`

`shot` は新規 PNG だけを保存する。タイトルの回転停止とマウス移動は撮影後に元に戻さない。各呼び出しは別のフレームを撮影する。同じフレームが必要なら `--stage all` を使う。

| `--stage` | 撮影対象 |
|---|---|
| `final` | 既定。ワールド、手持ち、HUD、開いている画面を合成した最終結果 |
| `world` | ワールド描画直後。手持ち、画面効果、GUI、後処理の前。ワールドを描画しない場合は `SCREENSHOT_FAILED` |
| `ui` | 透明な描画先に GUI を再描画し、アルファを保持して PNG に変換する。不透明な黒は残す。背景依存の色、ぼかし、独自の合成は最終画面と異なり、3D パノラマは含まない |
| `all` | 同一フレームから `world`、`ui`、`final` を取得する。必要な描画段階がなければ一式をエラーにする |

`all` の HTTP 応答は `application/zip`。各 PNG に個別のサイズ上限がある。`--out artifacts/view.png` では `view-world.png`、`view-ui.png`、`view.png` を保存し、`paths` に各パスを返す。`region` は共通。

```powershell
java -jar $jar drive shot --stage world --out artifacts/world.png
java -jar $jar drive shot --stage ui --region 540,336,100,16 --out artifacts/meter.png
java -jar $jar drive shot --stage all --out artifacts/view.png
```

`--region x,y,width,height` は左上原点、元の描画対象の画素単位。`POST /screenshot` では `{"stage":"ui","region":{"x":540,"y":336,"width":100,"height":16}}`。標準の GUI スケール 2 ではメーターの GUI 座標 (270,168) が PNG の (540,336) に当たる。座標は非負整数、幅・高さは正の整数で、領域全体が画像内に収まる必要がある。`region` を省略すると全体を返す。`expectScreenshot` の `region` は比較範囲であり、PNG の切り出しではない。録画とシナリオの画像比較は従来どおり `final` を使う。

### 基準画像と差分

<!-- generated:snapshots -->

基準画像（1 枚）: [smoke/title-smoke-snapshots/world.png](../packages/scenario/examples/smoke/title-smoke-snapshots/world.png)

<!-- end:snapshots -->

`title-smoke` で画像を使うのは一人称 HUD の見た目だけ。入場は `world_enter`、足場は `observe`、体力や所持品は状態で照合する。ハート、満腹度、ホットバー、照準、手持ちモデルの位置や重なりはこれらの値だけでは検出できないため、石の足場を見下ろし `footingSectionRendered:true` を待って全画面を比較する。[タイトル画面](../packages/scenario/examples/smoke/title-screen.json) はロゴの画素ではなく、画面名、フェード完了、オプションボタンの操作可否、未入場の状態を確認する。

- 保存先: シナリオファイルと同じディレクトリの `<scenario-basename>-snapshots/`。
- ファイル名: `<name>.png`。`name` は `[A-Za-z0-9._-]+`、`.` / `..` 不可。
- `expectScreenshot` の `region` は比較する矩形、`masks` は除外矩形の配列。矩形は左上を原点とする PNG の画素単位で `{"region":{"x":0,"y":0,"width":320,"height":180},"masks":[{"x":8,"y":8,"width":32,"height":16}]}` のように指定する。GUI 座標とは異なる。範囲外・空の矩形、全画素の除外はエラー。省略時は画像全体を比較する。
- `--update-snapshots` で作成・上書き。snapshot が無い場合は、フラグなしでは失敗する。並列実行中に `--update-snapshots` を使わない。
- 画像サイズが違う場合は即不一致（`match:false`, `sameDimensions:false`, `diffPixels = snapshot の全画素`, `diffPixelRatio = 1.0`, `maxChannelDelta = 255`）。
- 同じサイズなら指定領域からマスクを除いた画素を比較し、ARGB 各チャンネルの絶対差の最大値 `delta` を求める。
- `delta > channelThreshold` の画素を差分画素として数える。
- `diffPixelRatio = diffPixels / totalPixels`、`match = diffPixelRatio <= maxDiffPixelRatio`。
- `maxChannelDelta` は閾値以下でも含めた比較対象画素の最大チャンネル差。

単体比較は `.\gradlew.bat :packages:protocol:snapshotDiff --args="--snapshot expected.png --actual actual.png --diff-out diff.png"`。入力はタスクの作業ディレクトリ基準。`--channel-threshold` と `--max-diff-ratio` で既定値を上書きできる。差分は赤、一致部分はグレースケール。終了コードは一致 0、不一致 1、引数・読込エラー 2。

<a id="diagnostics"></a>
## 失敗の調査と成果物

- 固定 sleep ではなく、200ms 間隔の条件ポーリングで画面名・state・要素の出現を待つ。タイトル撮影は `titleFadeComplete: true`、ワールド撮影は `chunksLoaded` / `sectionQueueEmpty` / `playerSectionCompiled` / `firstPersonSettled` / `notificationsClear` を待つ。`firstPersonSettled` には HUD の選択アイテム名ツールチップが消えていることも含まれる。
- タイムアウト時は失敗メッセージに加えて、現在の画面、クライアント state、サーバー state、直近のクライアントログ（専用サーバーではサーバーログも）を標準エラーと `diagnostics.json` に出す。
- 子プロセスの予期しない終了では、対象側、PID、終了コード（10 進と 16 進）、検出時刻を報告する。
- ステップは最初の失敗で停止し、後続ステップは実行しない。
- 失敗時はクライアント／サーバーを停止する前に state / screen / screenshot / diagnostics を収集し、停止後に両方のログをコピーする。停止はクライアント→サーバーの順。 サーバーの `stop` コマンドが応答前に HTTP 接続を閉じるのを防ぐため、サーバー側ブリッジは停止時に処理中の応答を最大 1 秒待つ。コマンドの拒否や通信エラーは引き続き報告する。

#### 子プロセスが途中で終了したとき

`run`、`run-suite`、`drive start` はブリッジ起動、タイトル画面、ワールドやプレイヤーの準備、ステップの条件待ちで子プロセスの終了を確認する。専用サーバーでは待機対象と反対側の終了も調べる。停止処理に入る前は終了コード 0 でも失敗とし、自動で再試行しない。停止中の正常終了とランナーが強制終了した結果は障害として記録しない。`drive start` が成功してランナーが終了した後は監視しない。

最初に終了を検出した時点で、実行プロファイル直下に `client-exit.json` または `server-exit.json` を保存する。複数区間の suite は `groups/<番号>/` ごとに分かれる。`run` と suite の失敗時はログと一緒に成果物にもコピーする。ランナーまで同時に停止した場合や書き込みに失敗した場合は記録が残らないことがある。

- `pidKind` が `game` ならゲーム、`gradle-launcher` なら Gradle 起動プロセスの PID と終了コード。後者をゲームの障害コードとして扱わない。`startedAt`（取得できた場合）と `detectedAt` は UTC。後者は例外発生時刻ではなく、ランナーが終了を検出した時刻。
- `phase` は起動、タイトル待ち、フィクスチャ、ステップ、停止のどこで検出したかを示す。ローダー、起動方式、headless、テスト Mod の指定、外部 Mod ディレクトリ指定の有無、OS、ランナーの Java、論理 CPU 数、取得できた総メモリと空きメモリも記録する。空きメモリは終了検出後の値で、障害時のピークや VRAM ではない。
- `jvmCrashFile` はゲームディレクトリ直下の `hs_err_pid*.log` の有無。`launcherTail` と `latestTail` は各ログ末尾 64 KiB の最大 20 行を既知の分類名か `[masked]` で示す。`startupMarkers` は同じ範囲に残る既知の起動時刻（起動要求からのミリ秒）。対応する書式があれば Vulkan、GPU ベンダー、ドライバー、SDL の情報も抽出する。引数、トークン、ログ本文はこの JSON に転記しない。元ログやダンプの共有前には秘密情報を確認する。

`timings.json` の `firstFrameAfterLaunchMs` は最初の描画処理への進入、`firstPresentAfterLaunchMs` は最初の `GpuSurface.present()` からの復帰、`firstTickAfterLaunchMs` はエージェントの初回 tick、`resourcesReadyAfterLaunchMs` は初期ロード完了処理への最初の進入を示す。`onGameLoadFinished` が複数回呼ばれても、`resources-ready` はクライアントの起動ごとに初回だけ記録する。画面表示の成功や操作可能な状態は時刻だけでは判定しない。

#### Windows での切り分け

1. 実行 ID、PID、起動時刻と終了検出時刻を控え、ゲームログと起動ログを保存する。時刻の基準を揃え、イベント ビューアーの Application（Application Error、Windows Error Reporting）と System（ディスプレイ、リソース不足）、WER のレポート、JVM のクラッシュログを照合する。PID は再利用されるため、時刻も照合する。
2. `0xC000013A`（`STATUS_CONTROL_C_EXIT`）が複数ジョブで重なったら、共通のコンソール制御、ホストの停止やキャンセルを先に調べる。コードだけでは送信元やメモリ不足は分からない。ブリッジの待ち受け前の `BindException` はポートの問題として分ける。
3. `0xC000041D` では Vulkan 拡張の列挙後、SDL ウィンドウ作成の記録前に終了した例がある。一方 `0xC0000005`（アクセス違反）と `0xC0000409`（高速失敗）では、SDL ウィンドウ作成とブリッジ待ち受けの記録後、OpenAL 初期化の記録前に終了した例がある。最後のログ行は例外を起こしたモジュールを示すものではない。
4. 元の証拠を残し、対象 PID の停止を確認して別 ID で単独起動する。外部 Mod なしの `title-screen` を基準に、並列数、通常表示と headless、起動方式、ローダー、追加 Mod を一つずつ変える。負荷が高いときは直列化し、RAM・コミット量と VRAM も記録する。直列や通常表示でも再発し得る。

Windows 11、RTX 3060、NVIDIA 617.42 では、外部 Mod なしの Fabric direct・headless の 3 並列で 9 回中 1 回が `0xC0000005` で終了した。デバッガ付きでは 15 回、OBS と Overwolf の Vulkan レイヤーの既定条件と無効条件では各 12 回とも再発しなかった。Epic のレイヤー定義読み込みエラーは成功時にも出た。該当する Windows 障害記録や JVM クラッシュログは確認できず、WER サービスも無効だった。ドライバー、レイヤー、Mixin、ブリッジのいずれが原因かは特定できていない。

#### StackShadowPages の効果判定

Fabric の開発用クライアントは配布版と NeoForge に合わせて `-XX:StackShadowPages=32` を指定する。ランナーにまでこの指定を継承させると Windows の Java 25 で `Process.onExit()` の補助スレッドが `StackOverflowError` になる例があるため、`JDK_JAVA_OPTIONS` で一律に指定しない。

**再発しなかった場合は「今回の条件で再発なし」と記録する。** 設定によって直ったとは断定しない。再発時は最初の失敗を残し、`client-exit.json` と `server-exit.json` のうち出力されたものを調べる。`pidKind`、PID、検出時刻、終了コード、`phase`、`startupMarkers` をログと照合し、以前と同じ側・同じ段階での障害か判断する。専用サーバーの終了やランナーの停止をクライアント側の設定の効果に含めない。記録がなく原因を区別できない試行は判定保留とする。

必要に応じて、次の手順でゲーム JVM の設定だけを変えて比較できる。

1. 同じビルド、Java、GPU ドライバー、外部 Mod、表示方式、並列数で Fabric の direct 起動を使う。例えば外部 Mod なしの `title-screen` を headless で 3 並列にする。
2. ビルド後に `packages/fabric/build/direct/client.args` の原本を退避する。A は原本のまま、B は `"-XX:StackShadowPages=32"` の行だけを除いた内容にする。各組の起動前に同じファイルを切り替え、実行中は書き換えない。比較中は再ビルドせず、中断時も含めて終了後に原本を戻す。
3. 例として A と B を 3 起動ずつ交互に 10 組、各条件 30 起動ずつ試す。全起動に別の `--run-id` を付け、条件、実行 ID、結果、終了コード、検出段階を記録する。失敗を再試行の結果で上書きしない。
4. 条件ごとに「対象の異常終了件数 ÷ クライアント起動数」を件数と割合で示す（例：1/30、3.3%）。別の失敗、判定保留、クライアント起動前の中断は別に数える。試行回数は一例で、修正済みと判断する基準ではない。

#### 実行結果とログ

`artifacts/runs/<run-id>/<scenario-name>/`（scenario name はファイル名として安全な文字列に正規化）:

| ファイル | タイミング | 内容 |
| --- | --- | --- |
| `result.json` | 常時 | scenario、success、exitCode、durationMs、updateSnapshots、steps、error、diagnostics |
| `junit.xml` | 常時 | 1 シナリオ = 1 testcase。失敗時は `<failure>` と `<system-out>` |
| `bridge.json` | 常時 | `serverMode`、生成ポート、専用サーバーの `minecraftServerPort`、発見用ファイル照合結果（トークンなし） |
| `fixture.json` | フィクスチャ利用時 | `serverMode`、フィクスチャ定義、`/fixture/apply` に送った request、適用後の client/server state |
| `timings.json` | 常時 | profile 準備、fixture 準備（ワールド生成・ワールド ready・apply・state 検証などの内訳）、server/client 起動、JVM／Mod 初期化の相対時刻、steps、shutdown の所要時間 |
| `screenshot.png` | 失敗時 | 失敗時の画面、または snapshot 不一致時の actual |
| `diff.png` | snapshot 不一致時 | snapshot と actual の差分画像 |
| `state.json` / `screen.json` / `server-state.json` | 失敗時 | 取得できた state / UI tree |
| `diagnostics.json` | 失敗時 | エラー、現在画面、state、直近ログ |
| `client-exit.json` / `server-exit.json` | 予期しない終了の検出時 | プロセス、起動条件、検出段階、ログの分類と起動時刻 |
| `client.log` / `client-gradle.log` | 失敗時 | クライアントの Minecraft ログと Gradle 出力 |
| `server.log` / `server-gradle.log` | 失敗時（専用サーバー） | 専用サーバーの Minecraft ログと Gradle 出力 |

- suite では 1 区間なら実行ルート直下、複数なら profile と artifacts の各ルートの `groups/<1始まりの番号>/` に分離する。区間に `bridge.json`、適用時に `fixture.json`、実行したシナリオごとに `<name>/result.json`、`junit.xml`、`timings.json`、失敗時の診断を置く。
- `--template-output` は使用不可。各シナリオの `durationMs` は起動を含まない。`suite.json` の `groups[].timings` に区間別の起動・停止時間、`scenarios[].group` に所属区間、`totalMs` に全体の時間を記録する。

`artifacts/` と `profile/` は Git 管理外。基準画像だけをシナリオと一緒に管理する。失敗時の証拠画像・録画・実行レポートは `artifacts/` に残し、`docs/` に実行ごとの記録を追加しない。履歴は Git を参照する。

<a id="ci"></a>
## GitHub Actions

[CI](../.github/workflows/ci.yml) は push、pull request、手動実行で Ubuntu 24.04 x64 と Temurin 17・21・25 を使う。`./gradlew --no-daemon verifyAll build test :packages:runner-cli:runnerJar` で単体テスト・仕様の再生成との差分・同梱本文・リンクを検査する。CI で正本は書き換えない。Python の構文、トレース差分、プリセット生成も確認する。

GPU がない標準ランナーでは Mesa のソフトウェア Vulkan と Xvfb を使う。この版の Minecraft は既定で CPU デバイスを除外するため、ゲーム起動ステップだけ `JAVA_TOOL_OPTIONS=-Drenderpearl.vulkan.allowcpudevice=true` を指定する。`VK_DRIVER_FILES` は Mesa の Lavapipe ICD、`SDL_VIDEODRIVER` は `x11` に設定する。Xvfb だけでは Vulkan デバイスは用意できない。

[タイトル画面](../packages/scenario/examples/smoke/title-screen.json) を実際に開き、フェード完了、設定ボタンの翻訳キー、ワールド外の状態を照合する。両ローダーでタイトル画面、統合ワールド、専用サーバーへの接続と停止を検査する。統合・専用ともバニラとテスト Mod の GameTest 完了イベントを確認する。外部 Mod と画像比較はこのチェックに含めない。CI には秘密情報を渡さず、ワールドや診断データもアップロードしない。

[配布版の検査](../scripts/check-production.py) は同じビルドで生成した JAR を使い、26.4.1、1.21.1、1.20.1 のそれぞれで NeoForge と Fabric を試す。両側に配布版を指定し、専用サーバーへの参加と GameTest 成功に加え、実行記録の `serverMode=dedicated`、`launchMode=production`、ローダー名を照合する。26.4.1 は Lavapipe、1.21.1 と 1.20.1 は `LIBGL_ALWAYS_SOFTWARE=true` を指定した Mesa OpenGL で描画する。各構成は 1 回だけ実行し、準備や起動に失敗しても後続の構成を試す。1 件でも失敗したら CI を失敗にする。

1.20.1 では、さらに mc-multiver の `packages/sample/build/libs/hello-multiver-1.20.1-<loader>.jar` を配布クライアントに読み込む。タイトル画面の到達、`ResourceKey` への Mixin とアクセス変更（NeoForge は AT、Fabric は AW）のログ、言語プロバイダーが生成した `assets/hello_multiver/lang/en_us.json` の `hello_multiver.greeting` を照合する。

<a id="maintenance"></a>
## 仕様の更新

説明・例はこの文書の生成区間外で編集する。`generated:` から対応する `end:` までの区間は直接編集しない。実装を直した後、次のコマンドを順に実行し、差分を確認する。

```powershell
.\gradlew.bat :packages:runner-cli:updateSpec test build :packages:runner-cli:runnerJar
git diff -- docs/spec.md
```

[生成処理と一致テスト](../packages/runner-cli/src/test/java/dev/mce2e/runner/SpecificationTest.java)は設定・ヘルプ・動詞・プロファイル・比較閾値を読み、各分野の表を差し替える。テストは再生成との差分、同梱した本文、文書のローカルリンクを検査する。自由記述の意味は検査できないので、挙動変更時は説明とサンプルも照合する。

## ライセンス

[MIT License](../LICENSE)。
