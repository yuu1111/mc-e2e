# mc-e2e

Minecraft Java Edition 向け E2E / agent テスト基盤（開発中）。

## Stage 3 の範囲

Client 側のスクリーンショット撮影と golden diff を実装した。外部ランナー（CLI）はまだ実装していない。

- Gradle マルチプロジェクト化（`protocol` / `agent-client` / `agent-server`）
- Client / Server を別々の Mod とエンドポイントに分離
- loopback HTTP + トークン認証 + 発見用ファイル
- Client: `/health` `/state` `/screen` `/click` `/text` `/key` `/screenshot`
- Server: `/health` `/state` `/command`
- シングルプレイ（統合サーバー）では Client と Server の両ブリッジが同居する
- 実描画のスクリーンショット取得（PNG バイナリ返却）と、`protocol` モジュールの golden diff ユーティリティ／CLI／Gradle タスク
- Stage 2 レビュー改善: 空ラベルの入力エラー化、UI ツリーの `labelKey` / `labelType` 追加、ネストクラス名を含む `type`、protocol の単体テスト
- 画像証拠はリポジトリに残さず、`docs/stage3/` のメタ情報 JSON を証拠とする（`docs/stage2/` の実レスポンス JSON も継続して保存）

## 構成

```text
mc-e2e/
├─ protocol/       # ゲームクラスを含まない共有プロトコル・HTTP 基盤
├─ agent-client/   # クライアント側 Mod（mod id: mce2e_client）
├─ agent-server/   # サーバー側 Mod（mod id: mce2e_server）
├─ docs/stage2/    # Stage 2 の実レスポンスサンプル（JSON）
├─ docs/stage3/    # Stage 3 のスクリーンショット／diff メタ情報（JSON、画像なし）
├─ gradlew / gradlew.bat / gradle/wrapper/
├─ build.gradle / settings.gradle / gradle.properties
├─ LICENSE
└─ README.md
```

### モジュールと side の分け方

- **protocol**: プロトコルバージョン、成功／エラーエンベロープ、DTO、HTTP サーバー、Bearer 認証、発見用ファイル、メインスレッド実行ヘルパーを置く。Minecraft / NeoForge のクラスは一切含まない。
- **agent-client**: `mce2e_client`。`@Mod(dist = Dist.CLIENT)` で物理クライアントにだけロードされる。クライアントスレッドで UI ツリー・入力操作を実行する。
- **agent-server**: `mce2e_server`。side 制限を付けず、`ServerStartedEvent` でブリッジを起動し、`ServerStoppingEvent` で停止する。専用サーバーでもシングルプレイの統合サーバーでも、サーバーが動いている間だけ有効になる。クライアント側のコードは含まない。

Mod id を 2 つに分けた理由:

- 専用サーバーには `agent-server` の jar だけ、クライアントだけの環境には `agent-client` の jar だけを配置できる。
- Client と Server で責務・実行環境・セキュリティ境界が違うため、ロード条件と失敗の影響範囲を分けた。
- シングルプレイでは両方の jar を入れる。クライアント側のブリッジは常時、サーバー側のブリッジはワールドに入って統合サーバーが起動した時だけ動く。

`agent-client` の `runClient` は開発用に `agent-server` のソースセットもロードする。専用サーバー用の `runServer` は `agent-server` だけをロードする。

### バージョン

| 項目 | バージョン | 出典 |
| --- | --- | --- |
| Minecraft | 26.4.1 | 公式 MDK `gradle.properties`（[MDK-26.4.1-ModDevGradle](https://github.com/NeoForgeMDKs/MDK-26.4.1-ModDevGradle)） |
| NeoForge | 26.4.1.5-beta | [NeoForge Maven metadata](https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml) の latest / release |
| Java | 25（検証環境: Temurin 25.0.4.1 LTS） | 公式 MDK の toolchain 設定 |
| Gradle | 9.2.1 | 公式 MDK 同梱の Gradle Wrapper |
| ModDevGradle | 2.0.151 | [NeoForge Maven metadata](https://maven.neoforged.net/releases/net/neoforged/moddev-gradle/maven-metadata.xml) / [Gradle Plugin Portal](https://plugins.gradle.org/m2/net/neoforged/moddev/net.neoforged.moddev.gradle.plugin/maven-metadata.xml) |
| foojay-resolver-convention | 1.0.0 | 公式 MDK `settings.gradle` |
| Gson | 2.15.0 | Minecraft 26.4.1 の解決済み依存（Minecraft が同梱するため jar には含めない） |
| JUnit Jupiter / Platform | 6.1.3 | [Maven Central metadata](https://repo1.maven.org/maven2/org/junit/jupiter/junit-jupiter/maven-metadata.xml) の安定版（Stage 3 で追加） |
| mc-e2e protocol | 1 | 本リポジトリの `Protocol.VERSION` |
| Mod バージョン | 0.2.0 | `gradle.properties` |

Stage 1 から Minecraft / NeoForge / Java / Gradle / ModDevGradle のバージョンは変更していない。Stage 3 で protocol の単体テスト用に JUnit 6.1.3 を追加した。

## 使い方

```powershell
# 全モジュールをビルド
.\gradlew.bat build

# クライアント（シングルプレイ検証用に client + server 両 Mod をロード）
.\gradlew.bat :agent-client:runClient

# 専用サーバー（agent-server のみ）
.\gradlew.bat :agent-server:runServer
```

専用サーバーの初回起動には `agent-server/run/eula.txt` に `eula=true` が必要。
`runServer` は `--nogui` 付き。成果物は `agent-client/build/libs/mce2e-client-0.2.0.jar` と `agent-server/build/libs/mce2e-server-0.2.0.jar`（`protocol` は jar-in-jar で同梱）。

再現性のため、`runClient` は既定で `--width 1280 --height 720` を渡す（`-Pmce2eWindowWidth=...` / `-Pmce2eWindowHeight=...` で上書き可能）。GUI スケール・言語・スプラッシュ表示は `agent-client/run/options.txt` で固定する。詳細は「スクリーンショット撮影」を参照。

```powershell
# 単体テスト（Minecraft なしで protocol モジュールを検証）
.\gradlew.bat test
```

## ブリッジ共通仕様

### バインドと認証

- bind は `127.0.0.1` のみ。外部インターフェースには公開しない。
- すべてのエンドポイント（`/health` を含む）で `Authorization: Bearer <token>` が必要。
- トークンは定数時間比較し、ログやレスポンスには出さない。

### ポートとトークンの渡し方

環境変数で指定できる。未指定時は空きポートとランダムトークンを自動で使う。

| ブリッジ | ポート | トークン |
| --- | --- | --- |
| client | `MCE2E_CLIENT_PORT` | `MCE2E_CLIENT_TOKEN` |
| server | `MCE2E_SERVER_PORT` | `MCE2E_SERVER_TOKEN` |

- ポート未指定または `0` の場合は OS が割り当てた空きポートを使う。
- トークン未指定の場合は `SecureRandom` で 32 バイトを生成し、URL-safe Base64 で文字列化する。
- 起動後、実効ポートとトークンを実行ディレクトリの発見用ファイルに書く。
  - Client: `<ゲームディレクトリ>/mce2e-client.json`（開発時は `agent-client/run/mce2e-client.json`）
  - Server: `<サーバーディレクトリ>/mce2e-server.json`（開発時は `agent-server/run/mce2e-server.json`。シングルプレイの統合サーバーでは `agent-client/run/mce2e-server.json`）
- 発見用ファイルの形式:

```json
{
  "protocolVersion": "1",
  "side": "client",
  "modId": "mce2e_client",
  "modVersion": "0.2.0",
  "host": "127.0.0.1",
  "port": 60246,
  "token": "<secret>",
  "pid": 12345,
  "startedAt": "2026-12-25T12:46:09Z"
}
```

発見用ファイルはトークンを含むため Git 管理対象外（`.gitignore` 済み）。通常停止時は、自分が書いたトークンと一致する場合だけ削除する。POSIX 環境では `rw-------` を設定し、Windows では owner-only を試みる（ベストエフォート）。

### レスポンス形式

成功時:

```json
{ "ok": true, "data": { } }
```

エラー時:

```json
{
  "ok": false,
  "error": {
    "code": "ELEMENT_NOT_FOUND",
    "message": "No element with label 'x'",
    "details": { }
  }
}
```

`details` は必要なエラーでのみ付く。主な HTTP ステータス: `400` 不正なリクエスト、`401` 認証失敗、`404` パス／要素なし、`405` メソッド不一致、`409` 画面なしなどの状態競合、`413` ボディ過大、`422` 要素指定・操作の意味エラー、`503` ゲームスレッドが受け付けない、`504` ゲームスレッドのタイムアウト、`500` 内部エラー。

例外として、`POST /screenshot` の成功レスポンスは JSON エンベロープではなく `image/png` のバイナリを直接返す。`/screenshot` のエラーは常に上記の JSON 形式。詳細は「スクリーンショット撮影」を参照。

### スレッド設計

- HTTP サーバーはブリッジごとにデーモン固定スレッド 2 本で動く。ゲームスレッドとは分離している。
- `/health` はゲーム状態を読まず HTTP スレッド上で応答する。
- ゲーム状態を読む／操作する処理は `MainThreadExecutor` でゲームスレッドに投入し、`CompletableFuture` で結果を待つ。
  - Client: `Minecraft.execute(Runnable)` でクライアントスレッドへ
  - Server: `MinecraftServer.execute(Runnable)` でサーバースレッドへ
- タイムアウトは Client 5 秒、Server 10 秒。超過時は `504 GAME_THREAD_TIMEOUT`。
- タイムアウト後も、すでにゲームスレッドで実行中の操作自体は完了しうる。リトライする場合は冪等性を確認すること。
- ゲームスレッドがタスクを拒否した場合は `503 GAME_THREAD_UNAVAILABLE`。操作内の例外はエラーとして返し、想定外の例外は `500 INTERNAL_ERROR` にする（詳細はゲームログのみ）。

## エンドポイント

### Client（`agent-client`）

| メソッド | パス | 内容 |
| --- | --- | --- |
| GET | `/health` | プロトコルバージョン、side、Mod 情報 |
| GET | `/state` | ワールドに入っているか、現在の画面、プレイヤー、ディメンション、統合サーバーか |
| GET | `/screen` | 現在の画面の UI ツリー。画面がなければ `409 NO_SCREEN` |
| POST | `/click` | 要素を指定してクリック |
| POST | `/text` | テキスト入力欄の値を設定 |
| POST | `/key` | 現在の画面にキー入力を送る |
| POST | `/screenshot` | 現在の画面／HUD を実描画で撮影し、PNG バイナリを返す |

#### UI ツリーと要素の特定

`GET /screen` は `Screen.children()` を再帰的にたどったツリーを返す。ルートは画面自身で `path` は `screen`。子は `screen/0`、孫は `screen/0/1` のように、親からの 0 始まりのインデックスを `/` でつなぐ。

各ノードの主なフィールド: `path`, `type`, `kind`（`screen` / `button` / `text_input` / `slider` / `widget` / `container` / `element`）, `label`（表示文字列）, `labelKey`（取得できる場合の翻訳キー）, `labelType`（`translatable` / `literal` / `other`）, `x`, `y`, `width`, `height`, `enabled`, `visible`, `focused`, `value`（EditBox のみ）, `children`。

`type` はネストクラスなら `Button$Plain` のように外側のクラス名を `$` でつないだ名前、匿名クラスなら `...$Anonymous` を付けた名前にする。Stage 2 の `Plain` のような短い名前は使わない。

`path` は同じ画面スナップショット内で安定しているが、画面遷移やウィジェット追加・削除でインデックスは変わる。操作前に `/screen` を取り直して使うこと。`label` は表示中の言語での文字列（`Component.getString()`）と完全一致で照合する。

安定した識別子として、`Component` が翻訳コンテンツを持つ場合は翻訳キーを `labelKey` に入れる（例: `menu.singleplayer`）。`labelKey` は表示言語に依存しないが、同じキーを複数要素が使う場合があるため一意ではない。要素の特定には `path`、または一意な `labelKey` / `label` を使う。リテラル文字列（例: `TW`）には翻訳キーがないため `labelKey` は省略され、`labelType` は `literal` になる。

`/click` と `/text` の要素指定は `path` か `label` のどちらか一方を指定する（両方または両方なしは `400 INVALID_REQUEST`）。`label` が空文字列または空白のみ、`path` が空白のみの場合も `400 INVALID_REQUEST` とし、複数一致エラーにはしない。

- `path` が見つからない → `404 ELEMENT_NOT_FOUND`
- `label` が 0 件 → `404 ELEMENT_NOT_FOUND`
- `label` が複数件 → `422 AMBIGUOUS_TARGET`（`details.matches` に該当 `path` の一覧）
- 対象が無効／非表示 → `422 ELEMENT_DISABLED`
- クリック対象でない、またはクリックに反応しない → `422 NOT_CLICKABLE`
- テキスト入力欄でない → `422 NOT_TEXT_INPUT`

#### リクエスト例

```json
// POST /click
{ "label": "Singleplayer" }
{ "path": "screen/0" }

// POST /text（値を置き換える）
{ "path": "screen/1", "text": "mc-e2e-test" }

// POST /key
{ "key": "escape" }
{ "key": "tab", "modifiers": ["shift"], "repeat": false }
```

`/key` の `key` は `escape`, `tab`, `enter`/`return`, `space`, `backspace`, `delete`, `up`, `down`, `left`, `right`, `home`, `end`, `page_up`/`pageup`, `page_down`/`pagedown`, `insert`, `a`-`z`, `0`-`9`。`modifiers` は `shift`, `ctrl`/`control`, `alt`, `super`/`meta`。

`/click` は対象の中心座標で左クリックを合成する（`InputType.MOUSE` に切り替え、`mouseClicked` を呼ぶ）。画面が変わらなかった場合だけフォーカスと `mouseReleased` を行う。`/key` は `Screen.keyPressed` を呼ぶ。キーリリースと画面外（HUD）への生入力は未実装。

#### `/state` の例

```json
{
  "ok": true,
  "data": {
    "inWorld": false,
    "screen": "TitleScreen",
    "screenTitle": "Title Screen",
    "integratedServer": false
  }
}
```

ワールド内では `inWorld: true`, `player`, `dimension` が入り、画面がなければ `screen` は省略される。

### Server（`agent-server`）

| メソッド | パス | 内容 |
| --- | --- | --- |
| GET | `/health` | プロトコルバージョン、side、Mod 情報 |
| GET | `/state` | tick、ディメンション、プレイヤー一覧、時刻、天候 |
| POST | `/command` | サーバーコンソールとしてコマンドを実行し、出力を返す |

#### `/state` のフィールド

- `tick`: `MinecraftServer.getTickCount()`
- `dimension`: overworld のディメンション ID
- `dimensions`: サーバーが持つ全ディメンション ID
- `players`: `name`, `uuid`, `dimension`, `x`, `y`, `z` の配列
- `time`: `gameTime`（overworld のゲーム時間）, `dayTime`（overworld の時計時間）
- `weather`: `raining`, `thundering`, `rainLevel`, `thunderLevel`

#### `/command`

```json
{ "command": "time query gametime" }
```

`createCommandSourceStack()` のサーバーコンソール相当（owner 権限）で、サーバースレッド上で実行する。先頭の `/` は付けても付けなくてもよい。出力は `Component.getString()` を配列にしたもの。

```json
{
  "ok": true,
  "data": {
    "success": true,
    "result": 2026,
    "output": ["The game time is 2026 tick(s)"]
  }
}
```

存在しないコマンドなどは HTTP 200 のまま `success: false` とエラー出力を返す。空文字は `400 INVALID_REQUEST`。

## スクリーンショット撮影

### エンドポイントとレスポンス形式

`POST /screenshot`（Client のみ）。認証・loopback・エラー形式は既存ブリッジと共通。

リクエストボディ（省略可、`{}` 可）:

| フィールド | 既定 | 内容 |
| --- | --- | --- |
| `settleFrames` | 1 | 撮影前に待つフレーム数（0〜120）。画面遷移直後やアニメーションの落ち着きを待つ |
| `freezePanorama` | false | true のとき、タイトル画面のパノラマ回転を `Panorama.holdSpin()` で止めてから撮影する。止めた状態は新しい `TitleScreen` が作られるまで続く |

成功時は HTTP 200、`Content-Type: image/png` の PNG バイナリを直接返す。レスポンスヘッダーに撮影メタデータを付ける:

- `X-Mce2e-Protocol-Version`
- `X-Mce2e-Width`, `X-Mce2e-Height`（PNG／フレームバッファのピクセル数）
- `X-Mce2e-Window-Width`, `X-Mce2e-Window-Height`
- `X-Mce2e-Gui-Scale`, `X-Mce2e-Gui-Scaled-Width`, `X-Mce2e-Gui-Scaled-Height`
- `X-Mce2e-Language`
- `X-Mce2e-Screen`（画面クラス名、画面なしのときは `none`）
- `X-Mce2e-Sha256`（PNG バイト列の SHA-256、小文字 hex）
- `X-Mce2e-Captured-At`（UTC ISO-8601）
- `X-Mce2e-Settle-Frames`, `X-Mce2e-Freeze-Panorama`

バイナリを選んだ理由: base64 の 33% 増と JSON 全体のメモリコピーを避けられ、`curl -o` でそのままファイルにできるため。大きい画像は PNG が 16 MiB（`Protocol.MAX_SCREENSHOT_BYTES`）を超えた場合に HTTP 422 `SCREENSHOT_TOO_LARGE` の JSON エラーを返す（`details.bytes` と `details.limit`）。リクエストボディは 1 MiB 上限。撮影が 15 秒（`Protocol.SCREENSHOT_TIMEOUT_MS`）以内に完了しない場合は `504 GAME_THREAD_TIMEOUT`。同時に 2 本目の撮影が来た場合は `409 SCREENSHOT_IN_PROGRESS`。失敗時は `500 SCREENSHOT_FAILED`（詳細はゲームログのみ）。

### 撮影方式とタイミング

- 実描画の `gameRenderer.mainRenderTarget()` を Minecraft 標準の `Screenshot.takeScreenshot` で読み出す。LWJGL のスタブやダミー画像は使わない。タイトル画面の Screen でも、ワールド内の HUD でも、同じメインレンダーターゲットに描画されたフレームが対象になる。
- 撮影はクライアント／レンダースレッドの `RenderFrameEvent.Post`（`GameRenderer.render()` の後、スワップチェーンへの blit の前）で行う。HTTP ハンドラーはゲームスレッドを待たず、`CompletableFuture` で撮影結果を待つ。
- `Screenshot.takeScreenshot` は GPU のコピー完了後に `NativeImage` を返す。PNG エンコードは一時ファイル（リポジトリ外の OS 一時ディレクトリ）へ行い、読み出したら削除する。画像はレスポンスとともにメモリ上にだけ存在する。
- フレームの揺れ対策:
  - 撮影タイミングを `RenderFrameEvent.Post` に固定。
  - `settleFrames` で画面遷移直後のフレームを待てる。
  - タイトル画面は `freezePanorama: true` でパノラマ回転を止め、`options.txt` の `hideSplashTexts:true` でスプラッシュテキストの伸縮アニメーションを消す。
  - ワールド内 HUD は `/command` で `/tick freeze`、`/time set 6000`、`/weather clear` などを実行して状態を固定してから撮る。
  - それでも GPU の丸め差などで 1 チャンネル差が出ることがあるため、golden diff はチャンネル閾値と許容ピクセル割合で判定する（下記）。

### 解像度・GUI スケール等の固定方法

検証プロファイル（`docs/stage3/capture-profile.json`）:

- ウィンドウ: `runClient` のプログラム引数 `--width 1280 --height 720`（既定。`-Pmce2eWindowWidth` / `-Pmce2eWindowHeight` で上書き）。`agent-client/run/options.txt` の `overrideWidth` / `overrideHeight` は dev 起動では効かなかったため、run 構成の引数で固定する。
- GUI スケール: `agent-client/run/options.txt` に `guiScale:2`（1280x720 で GUI 640x360）
- 言語: `lang:en_us`
- フルスクリーン: `fullscreen:false`
- スプラッシュ: `hideSplashTexts:true`
- フォーカス喪失時: `pauseOnLostFocus:false`

`agent-client/run/options.txt` は run ディレクトリ（Git 管理外）に置く。本番ランチャーでは同等のウィンドウ引数／設定を使う。ブリッジは設定を勝手に変更せず、実際の値を上記ヘッダーで返す。golden 比較の前に、ヘッダーの width/height/guiScale/language/screen が期待プロファイルと一致することをランナーが確認する。ここが異なる画像は比較対象にしない。

## golden diff

### 実装の場所と選んだ理由

`protocol` モジュールの `dev.mce2e.protocol.golden.GoldenDiff`（JDK の `ImageIO` / `BufferedImage` のみ、Minecraft 非依存）に比較ロジックを置き、単体テスト `GoldenDiffTest` と小さな CLI `GoldenDiffMain`、Gradle タスク `:protocol:goldenDiff` を用意した。外部ランナー CLI はまだ作らないが、将来のランナーから同じユーティリティをそのまま呼べるようにするため protocol に置いた。Gradle タスクは検証用の入口で、失敗時は exit code 1 を返す。

### 比較方式と既定値

- 画像サイズが違う場合は即不一致（`match:false`, `sameDimensions:false`, `diffPixels = golden の全画素`, `diffPixelRatio = 1.0`, `maxChannelDelta = 255`）。
- 同じサイズなら全画素を比較し、ARGB 各チャンネルの絶対差の最大値 `delta` を求める。
- `delta > channelThreshold` の画素を差分画素として数える。
- `diffPixelRatio = diffPixels / totalPixels`、`match = diffPixelRatio <= maxDiffPixelRatio`。
- `maxChannelDelta` は閾値以下でも含めた全画素の最大チャンネル差。
- 既定値: `channelThreshold = 8`、`maxDiffPixelRatio = 0.001`（0.1%）。
- 結果は JSON で `match`, `sameDimensions`, 各画像サイズ, `totalPixels`, `diffPixels`, `diffPixelRatio`, `maxChannelDelta`, 使用した閾値を返す。
- `--diff-out <path>` を指定すると差分画像（一致画素はグレースケール、差分画素は赤）を書き出す。出力先はリポジトリ外にする。
- CLI exit code: 0 一致、1 不一致、2 引数・読み込みエラー。

### 使い方

```powershell
.\gradlew.bat :protocol:goldenDiff --args="--golden C:\temp\golden.png --actual C:\temp\actual.png"
.\gradlew.bat :protocol:goldenDiff --args="--golden C:\temp\golden.png --actual C:\temp\actual.png --channel-threshold 4 --max-diff-ratio 0.0 --diff-out C:\temp\diff.png"
```

Gradle タスクは不一致時にビルドを失敗させる（exit code 1）。JSON だけを機械的に取りたい場合は `-q` を付けると stdout に結果 JSON が出る（不一致時は exit code 1）。`GoldenDiffMain` は `--channel-threshold`、`--max-diff-ratio`、`--diff-out` を受け付ける。

## curl / PowerShell の例

```powershell
$d = Get-Content agent-client/run/mce2e-client.json -Raw | ConvertFrom-Json
$h = @{ Authorization = "Bearer $($d.token)" }
$base = "http://127.0.0.1:$($d.port)"

Invoke-RestMethod "$base/health" -Headers $h
Invoke-RestMethod "$base/state" -Headers $h
Invoke-RestMethod "$base/screen" -Headers $h
Invoke-RestMethod "$base/click" -Method Post -Headers $h -ContentType 'application/json' -Body '{"label":"Singleplayer"}'
Invoke-RestMethod "$base/text" -Method Post -Headers $h -ContentType 'application/json' -Body '{"path":"screen/1","text":"mc-e2e-test"}'
Invoke-RestMethod "$base/key" -Method Post -Headers $h -ContentType 'application/json' -Body '{"key":"escape"}'

# PNG をリポジトリ外へ保存（メタ情報はレスポンスヘッダー）
Invoke-WebRequest "$base/screenshot" -Method Post -Headers $h -ContentType 'application/json' -Body '{"settleFrames":2,"freezePanorama":true}' -OutFile "$env:TEMP\shot.png"
```

```bash
D=agent-client/run/mce2e-client.json
TOKEN=$(jq -r .token "$D")
PORT=$(jq -r .port "$D")
curl -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$PORT/state"
curl -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"label":"Singleplayer"}' "http://127.0.0.1:$PORT/click"
curl -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"settleFrames":2,"freezePanorama":true}' -o /tmp/shot.png "http://127.0.0.1:$PORT/screenshot"
```

サーバーは `agent-server/run/mce2e-server.json` を読み、`/state` と `/command` を呼ぶ:

```bash
S=agent-server/run/mce2e-server.json
TOKEN=$(jq -r .token "$S")
PORT=$(jq -r .port "$S")
curl -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$PORT/state"
curl -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"command":"time query gametime"}' "http://127.0.0.1:$PORT/command"
```

## セキュリティ境界と注意点

- 両ブリッジとも `127.0.0.1` にのみ bind する。ポートを外部公開したり、リバースプロキシで中継したりしない。
- トークンは発見用ファイルに平文で入る。リポジトリにコミットしない。ゲームの実行ディレクトリは信頼できる場所に置く。
- `/command` はサーバーコンソール（owner 権限）で任意のコマンドを実行できる。トークンを取得できるローカルプロセスはサーバーを完全に操作できると考える。
- 認証は `Authorization: Bearer` のみ。CORS ヘッダーは返さない。ブラウザからの利用は想定しない。
- リクエストボディは 1 MiB 上限。スクリーンショットのレスポンスは PNG で 16 MiB 上限。
- スクリーンショットの PNG と golden diff の画像はリポジトリ外に置き、コミットしない。差分画像を生成する場合も同様。

## Stage 2 レビュー改善

- **空ラベル**: `/click`・`/text` で `label` が `""`（または空白のみ）の場合は、複数一致として扱わず `400 INVALID_REQUEST` の入力エラーにする。`path` が空白のみの場合も同様。
- **安定識別子**: UI ツリーの各ノードに `labelKey`（`TranslatableContents` の翻訳キー）と `labelType`（`translatable` / `literal` / `other`）を追加した。翻訳キーは表示言語に依存しないが一意ではないため、要素特定には `path` と併用する。リテラル文字列には翻訳キーがないため `labelKey` は省略する。
- **type 名**: `Class.getSimpleName()` だけでは `Plain` のような短い名前になるため、外側のクラス名を `$` でつないだ名前にした（例: `Button$Plain`）。匿名クラスは `...$Anonymous` を付ける。
- **protocol 単体テスト**: `./gradlew test` で実行できる JUnit テストを追加した。認証・エラー形式・バイナリレスポンス・発見用ファイル・トークン生成・環境変数設定・メインスレッド実行・golden diff を Minecraft なしで検証する。

## 検証結果（2026-12-25）

- `./gradlew build` 成功。`agent-client/build/libs/mce2e-client-0.2.0.jar` と `agent-server/build/libs/mce2e-server-0.2.0.jar` を生成。
- `./gradlew :agent-server:runServer` で `/health`, `/state`, `/command`（`time query gametime`）を取得できた。
- `./gradlew :agent-client:runClient` で `mce2e_client` と `mce2e_server` の両 Mod がロードされ、タイトル画面で `/health`, `/state`, `/screen` を取得できた。
- `/click` で `Singleplayer` をクリックし、`TitleScreen` から `SelectWorldScreen`（ワールドが無い場合は `CreateWorldScreen`）へ遷移できた。
- `/text` で `EditBox` の値を変更し、`/screen` で変更後の値を確認できた。`/key` の `escape` でタイトル画面へ戻れた。
- シングルプレイでワールドに入ると、`agent-client` のクライアントブリッジと `agent-server` の統合サーバーブリッジが両方起動し、それぞれ `/state` を取得できた。
- トークンなし／誤ったトークンは 401。存在しない要素、無効な要素、曖昧なラベル指定も所定の JSON エラーを返した。
- クライアントの正常終了時、および専用サーバーを `/command` の `stop` で停止したときに発見用ファイルが削除されることを確認した。

### Stage 3 の検証（2026-12-25）

- `./gradlew test` 成功（`BridgeSettingsTest`, `MainThreadExecutorTest`, `BridgeHttpServerTest`, `GoldenDiffTest`）。
- `./gradlew build` 成功。
- 固定プロファイル（1280x720, GUI scale 2, `en_us`, `hideSplashTexts:true`）で `runClient` を起動し、タイトル画面とワールド内 HUD の両方で `POST /screenshot` が PNG を返すことを確認した。
- タイトル画面を `freezePanorama:true` で 2 回撮影: どちらも 1,152,948 bytes、SHA-256 `22a12bd1172d8a0cfa5b07568a8f10e91aa5721b41f26b11bedebe0182e893c7`。diff は `match:true`, `diffPixels:0/921600`, `diffPixelRatio:0`, `maxChannelDelta:0`。
- ワールド内 HUD を `/tick freeze`・`/time set 6000`・`/weather clear` 後に 2 回撮影: 409,163 bytes / 407,888 bytes、SHA-256 `d163b600da8dac9fdbadd3e0b707d1891771a889298d3e3823baa14fa9d87c5a` / `f94fcf15fee55d09aa6c24d7862b2831e64293354849129b23d9b4735fe1221b`。diff は `match:true`, `diffPixels:0/921600`, `diffPixelRatio:0`, `maxChannelDelta:1`（PNG バイト列は 1 チャンネル差で異なるが、閾値内のため一致）。
- タイトル画面から `Singleplayer` をクリックして `SelectWorldScreen` へ遷移させ、その画面を撮影（523,251 bytes、SHA-256 `3d9981f5fd9c4bbb0956eb2266a41f2eafa918446cb5e6213bb433f988a7e38b`）。タイトル画面との diff は `match:false`, `diffPixels:802515/921600`, `diffPixelRatio:0.8707845052083333`（87.08%）, `maxChannelDelta:255`。
- 空ラベルの `/click` と `/text` は `400 INVALID_REQUEST` を返すことを確認した。
- UI ツリーの `type` が `Button$Plain` のようになり、`labelKey` に `menu.singleplayer` などの翻訳キーが入ることを確認した。
- 検証画像はリポジトリ外（OS 一時ディレクトリ）に置き、リポジトリには画像を残していない。差分画像もリポジトリ外にのみ生成した（不一致 diff 画像 68,428 bytes）。

Stage 3 のメタ情報は `docs/stage3/` に保存している（画像・トークンは含まない）:

- `capture-profile.json`
- `screenshot-title-1.json`, `screenshot-title-2.json`, `screenshot-selectworld-1.json`, `screenshot-world-1.json`, `screenshot-world-2.json`
- `diff-title-identical.json`, `diff-world-identical.json`, `diff-title-vs-selectworld.json`
- `error-empty-label.json`

Stage 2 の実レスポンスは `docs/stage2/` に保存している（トークンは含まない）:

- `client-health.json`, `client-state-title.json`, `client-screen-title.json`
- `client-click-singleplayer.json`, `client-state-selectworld.json`, `client-screen-selectworld.json`
- `client-text.json`, `client-screen-selectworld-after-text.json`, `client-key-escape.json`
- `client-screen-mods.json`, `client-click-back-by-path.json`
- `client-state-singleplayer.json`, `client-screen-in-world-error.json`
- `singleplayer-server-health.json`, `singleplayer-server-state.json`, `singleplayer-server-command-time-query.json`
- `server-health.json`, `server-state.json`, `server-command-time-query.json`, `server-command-unknown.json`
- `error-unauthorized.json`, `error-ambiguous-target.json`, `error-element-disabled.json`, `error-element-not-found.json`, `error-not-text-input.json`

## 未解決点・制約・次の段階への申し送り

- 外部ランナー CLI と `scenarios` は未実装（Stage 3 の範囲外）。
- `/key` は現在の `Screen` に対する `keyPressed` のみ。キーリリース、マウス移動・スクロール、画面のない HUD 状態でのゲーム入力は未実装。
- UI ツリーは `Screen.children()` のインタラクティブ要素が対象で、装飾用の描画要素は含まない。`labelKey` は翻訳コンテンツを持つ要素にのみ付き、リテラル文字列には付かない。`path` はインデックスベースなので画面変化後に再取得が必要。
- スクリーンショットはウィンドウ全体のフレームバッファ（ワールド＋HUD＋Screen）を対象とし、クロップや GUI 非表示のオプションはない。成功レスポンスは PNG バイナリのみで、JSON／base64 モードはない。
- `freezePanorama:true` はタイトル画面のパノラマ回転を止めたままにする（新しい `TitleScreen` が作られるまで）。`hideSplashTexts` などの固定は `options.txt` 側で行う。
- ウィンドウサイズは開発用 `runClient` のプログラム引数で固定している。`options.txt` の `overrideWidth` / `overrideHeight` は dev 起動では効かなかった。本番ランチャーでの同等設定は未検証。
- golden diff は画像全体のピクセル比較のみで、比較領域のマスクやテキスト／画像の意味比較はない。GPU 差により同一画面でも `maxChannelDelta` が 1 になる場合がある（既定の閾値 8 では一致扱い）。
- サーバーの `dimension` / `time` / `weather` は overworld 基準。プレイヤーごとのディメンションは `players` に含む。
- 発見用ファイルのパーミッション制限はベストエフォート。Windows の ACL を厳密に保証するものではない。
- 環境変数によるポート／トークン上書きは `BridgeSettings` の単体テストで確認した。実プロセスの環境変数を設定した `runClient` / `runServer` 起動は未確認。
- 検証環境は Windows 11 + NVIDIA GeForce RTX 3060（Vulkan）のみ。Linux / macOS や他 GPU バックエンドは未検証。
- 本番ランチャーへの jar 配置（シングルプレイでの 2 jar 同時導入を含む）は未検証。確認したのは開発用の `runClient` / `runServer`。
- NeoForge 26.4.1.5-beta は beta 版。Gradle は公式 MDK 固定の 9.2.1 のまま（公式の現行版は 9.9.4）。

## ライセンス

MIT License（[LICENSE](LICENSE)）。Gradle Wrapper とビルド設定の雛形は公式 [NeoForge MDK](https://github.com/NeoForgeMDKs/MDK-26.4.1-ModDevGradle) を基にしており、その MIT ライセンスは `TEMPLATE_LICENSE.txt` に含む。
