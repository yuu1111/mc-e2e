# mc-e2e drive — agent 用操作手順

Java 25 と Windows の GPU 環境を使う。リポジトリのルートで次を実行する。
`drive` は下記の PowerShell 関数。1 回の呼び出しで 1 操作し、ゲームは stop まで残る。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
function drive { java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar drive @args }
drive start --headless --json
drive list
drive wait --client '{"screen":"TitleScreen","overlay":null,"titleFadeComplete":true}' --timeout-ms 60000
drive screen
drive click --label-key menu.options
drive key --key escape
drive stop
```

## 接続と出力

- 例は接続先が 1 つのとき。複数なら各動詞の後に --run-id ID または --profile DIR を付ける。
  start が返す runId は再利用せず、毎回新しい ID を使う。--repo-root DIR で基準を変更できる。
- profile/drive/<ID> と packages/agent-{client,server}/run の発見ファイルを探す。
  --profile は client/ と server/ の親または単独のゲームディレクトリ。run と suite は自動選択しない。
  PID と認証付き /health を確認する。発見ファイルには秘密があるので表示・共有しない。
- 通常は整形表示。動詞の後に --json を付けると標準出力は JSON 1 個だけ。
  成功は {"ok":true,"data":{...}}、失敗は {"ok":false,"error":{"code":"...","message":"..."}}。
  終了コードは 0 成功、1 接続・操作・ファイルの失敗、2 引数エラー。警告は標準エラー。
- 引数は --名前 値。JSON オブジェクトや配列は 1 引数で渡す。PowerShell 7.4 以上を推奨。

## 動詞

- `skill` この手順を表示 (help, --help も可)
- `start` [--headless] [--server integrated|dedicated] [--fixture FILE] [--run-id ID]
- `list` 接続可能なプロファイルを列挙
- `state` 状態を取得する。例: `drive state` / `drive state --side server`
- `screen` 画面の要素ツリーを取得する。例: `drive screen`
- `click` path、label、label-key のいずれかでクリックする。例: `drive click --label-key menu.options`
- `text` click と同じ方法で入力欄を選び、文字を入力する。例: `drive text --path screen/0 --text hello`
- `key` キーを押す。例: `drive key --key escape` / `drive key --key w --mode hold --ticks 5`
- `mouse` 画面座標、または座標省略時は照準で操作する。例: `drive mouse --button left --x 100 --y 50`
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
- `shot` 画面を PNG で保存する。例: `drive shot --out artifacts/screen.png --settle-frames 2 --freeze-panorama`
- `logs` クライアントログを絞り込む。例: `drive logs --level WARN --limit 20`
- `bench` 指定フレーム数の描画性能を測る。例: `drive bench --frames 60 --timeout-ms 30000`
- `fixture` 現在のワールドに runtime を適用する。例: `drive fixture --file packages/scenario/fixtures/drive-runtime.json`
- `packs` 読み込み済みパックを取得する。例: `drive packs` / `drive packs --side server`
- `stop` 正常終了を要求し JVM 終了まで待つ
- `quit` stop と同じ。専用ではサーバーも停止

## ワールド操作例

```powershell
drive start --server integrated --headless --fixture packages/scenario/fixtures/gameplay.json
drive state --side server
drive look --yaw 0 --pitch 35
drive interact --target block --x 2 --y 100 --z 4
drive observe --target block --x 2 --y 100 --z 4
drive move --direction back --distance 1
drive wait --frames 3
drive shot --out "artifacts/drive/view-$(Get-Date -Format yyyyMMddHHmmss).png"
drive logs --level INFO --mod mce2e_client --limit 3
drive stop
```

- shot は新規 .png にのみ保存する。相対パスは --repo-root 基準。画像は artifacts/ 配下に置く。
- wait は状態の部分一致を待つ。--timeout-ms は 1～120000。frames は 1～10000。
  logs は --level TRACE|DEBUG|INFO|WARN|ERROR|FATAL、--mod ID、--limit 1～200。
- key / mouse は --mode press|release|hold。hold は --ticks 1～120。mouse の既定は click。
  --modifiers は JSON 配列。例: --modifiers '["shift"]'。key の繰り返しフラグは --repeat。
- move は forward/back/left/right、--distance は 0 超～10、--ticks は 1～60。
  interact / observe は --target block --x X --y Y --z Z または --target entity と
  --entity 種類 / --entity-id 整数。give / teleport は接続プレイヤーが 1 人のときだけ使う。
- 統合の既定はタイトル画面。ワールド操作には起動時に --fixture を渡す。専用は --server dedicated
  で既定の gameplay ワールドに接続する。専用は開発用のオフライン設定で EULA 同意を前提とする。
  --headless は非表示にするだけで GPU は必要。省略すれば通常表示。
- 生成設定やパックは起動時のみ。既存ワールドは起動対象外。fixture は接続中のワールドを変更する。
  command はサーバー権限。信頼できるコマンドとファイルだけを使う。
- screen に表示された path またはラベルを使う。GUI がない間は state を使う。移動や攻撃は
  メニューを閉じ、tick 凍結を解除して実行する。受付と効果を区別し wait / observe で確かめる。
  タイムアウトした操作は重複実行せず状態を調べる。終了時は必ず自分のセッションを stop する。
