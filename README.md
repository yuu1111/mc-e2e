# mc-e2e

Minecraft Java Edition 向け E2E / agent テスト基盤（開発中）。

## Stage 2 の範囲

Client / Server 両方のゲーム内ブリッジの骨格を実装した。スクリーンショット撮影と外部ランナー（CLI）はまだ実装していない。

- Gradle マルチプロジェクト化（`protocol` / `agent-client` / `agent-server`）
- Client / Server を別々の Mod とエンドポイントに分離
- loopback HTTP + トークン認証 + 発見用ファイル
- Client: `/health` `/state` `/screen` `/click` `/text` `/key`
- Server: `/health` `/state` `/command`
- シングルプレイ（統合サーバー）では Client と Server の両ブリッジが同居する

Stage 1 のスクリーンショット `docs/stage1-title-screen.png` は削除した。以降、画像証拠はリポジトリに残さず、`docs/stage2/` の実レスポンス JSON を証拠とする。

## 構成

```text
mc-e2e/
├─ protocol/       # ゲームクラスを含まない共有プロトコル・HTTP 基盤
├─ agent-client/   # クライアント側 Mod（mod id: mce2e_client）
├─ agent-server/   # サーバー側 Mod（mod id: mce2e_server）
├─ docs/stage2/    # 実レスポンスのサンプル（JSON）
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
| mc-e2e protocol | 1 | 本リポジトリの `Protocol.VERSION` |
| Mod バージョン | 0.2.0 | `gradle.properties` |

Stage 1 から Minecraft / NeoForge / Java / Gradle / ModDevGradle のバージョンは変更していない。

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

#### UI ツリーと要素の特定

`GET /screen` は `Screen.children()` を再帰的にたどったツリーを返す。ルートは画面自身で `path` は `screen`。子は `screen/0`、孫は `screen/0/1` のように、親からの 0 始まりのインデックスを `/` でつなぐ。

各ノードの主なフィールド: `path`, `type`（クラス名）, `kind`（`screen` / `button` / `text_input` / `slider` / `widget` / `container` / `element`）, `label`（表示文字列）, `x`, `y`, `width`, `height`, `enabled`, `visible`, `focused`, `value`（EditBox のみ）, `children`。

`path` は同じ画面スナップショット内で安定しているが、画面遷移やウィジェット追加・削除でインデックスは変わる。操作前に `/screen` を取り直して使うこと。`label` は表示中の言語での文字列（`Component.getString()`）と完全一致で照合する。

`/click` と `/text` の要素指定は `path` か `label` のどちらか一方を指定する（両方または両方なしは `400 INVALID_REQUEST`）。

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
```

```bash
D=agent-client/run/mce2e-client.json
TOKEN=$(jq -r .token "$D")
PORT=$(jq -r .port "$D")
curl -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$PORT/state"
curl -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"label":"Singleplayer"}' "http://127.0.0.1:$PORT/click"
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
- リクエストボディは 1 MiB 上限。

## 検証結果（2026-12-25）

- `./gradlew build` 成功。`agent-client/build/libs/mce2e-client-0.2.0.jar` と `agent-server/build/libs/mce2e-server-0.2.0.jar` を生成。
- `./gradlew :agent-server:runServer` で `/health`, `/state`, `/command`（`time query gametime`）を取得できた。
- `./gradlew :agent-client:runClient` で `mce2e_client` と `mce2e_server` の両 Mod がロードされ、タイトル画面で `/health`, `/state`, `/screen` を取得できた。
- `/click` で `Singleplayer` をクリックし、`TitleScreen` から `SelectWorldScreen`（ワールドが無い場合は `CreateWorldScreen`）へ遷移できた。
- `/text` で `EditBox` の値を変更し、`/screen` で変更後の値を確認できた。`/key` の `escape` でタイトル画面へ戻れた。
- シングルプレイでワールドに入ると、`agent-client` のクライアントブリッジと `agent-server` の統合サーバーブリッジが両方起動し、それぞれ `/state` を取得できた。
- トークンなし／誤ったトークンは 401。存在しない要素、無効な要素、曖昧なラベル指定も所定の JSON エラーを返した。
- クライアントの正常終了時、および専用サーバーを `/command` の `stop` で停止したときに発見用ファイルが削除されることを確認した。

実レスポンスは `docs/stage2/` に保存している（トークンは含まない）:

- `client-health.json`, `client-state-title.json`, `client-screen-title.json`
- `client-click-singleplayer.json`, `client-state-selectworld.json`, `client-screen-selectworld.json`
- `client-text.json`, `client-screen-selectworld-after-text.json`, `client-key-escape.json`
- `client-screen-mods.json`, `client-click-back-by-path.json`
- `client-state-singleplayer.json`, `client-screen-in-world-error.json`
- `singleplayer-server-health.json`, `singleplayer-server-state.json`, `singleplayer-server-command-time-query.json`
- `server-health.json`, `server-state.json`, `server-command-time-query.json`, `server-command-unknown.json`
- `error-unauthorized.json`, `error-ambiguous-target.json`, `error-element-disabled.json`, `error-element-not-found.json`, `error-not-text-input.json`

## 未解決点・制約・次の段階への申し送り

- スクリーンショット撮影と外部ランナー CLI は未実装（Stage 2 の範囲外）。
- `/key` は現在の `Screen` に対する `keyPressed` のみ。キーリリース、マウス移動・スクロール、画面のない HUD 状態でのゲーム入力は未実装。
- UI ツリーは `Screen.children()` のインタラクティブ要素が対象で、装飾用の描画要素は含まない。ラベルは表示言語に依存する。`path` はインデックスベースなので画面変化後に再取得が必要。
- サーバーの `dimension` / `time` / `weather` は overworld 基準。プレイヤーごとのディメンションは `players` に含む。
- 発見用ファイルのパーミッション制限はベストエフォート。Windows の ACL を厳密に保証するものではない。
- 環境変数によるポート／トークン上書きは実装済みだが、検証は既定の自動割り当て（空きポート＋生成トークン＋発見用ファイル）経路で行った。
- 検証環境は Windows 11 + NVIDIA GeForce RTX 3060（Vulkan）のみ。Linux / macOS や他 GPU バックエンドは未検証。
- 本番ランチャーへの jar 配置（シングルプレイでの 2 jar 同時導入を含む）は未検証。確認したのは開発用の `runClient` / `runServer`。
- NeoForge 26.4.1.5-beta は beta 版。Gradle は公式 MDK 固定の 9.2.1 のまま（公式の現行版は 9.9.4）。

## ライセンス

MIT License（[LICENSE](LICENSE)）。Gradle Wrapper とビルド設定の雛形は公式 [NeoForge MDK](https://github.com/NeoForgeMDKs/MDK-26.4.1-ModDevGradle) を基にしており、その MIT ライセンスは `TEMPLATE_LICENSE.txt` に含む。
