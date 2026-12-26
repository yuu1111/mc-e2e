# mc-e2e

Minecraft Java Edition 向け E2E / agent テスト基盤（開発中）。

## Stage 16：非表示起動と操作・読み取りの制限を見直す

通常表示のクライアントと同時に起動したとき、SDL のマウス位置フラグだけで非表示起動を拒否していた。`MOUSE_FOCUS` と入力フォーカスを区別し、非表示・フォーカス不可・マウスの捕捉なしを起動後も検査する。通常表示にはこの判定を適用しない。

[統合](packages/scenario/examples/limits-integrated.json)・[専用](packages/scenario/examples/limits-dedicated.json) の例は `--headless --test-mod` を付けて実行する。未登録チェストの保存値、機械の仮想ボタンと長いドラッグ、素手での採掘、14 ブロックの歩行などを同じワールドで確かめる。[判断一覧と実測結果](docs/stage16/README.md)を参照。

## Stage 15：保存 NBT を全項目読み、ドラッグの途中経過を確かめる

`drive read`、シナリオの `assertServer`、サーバーの `POST /read` は、キー名や文字列の内容で保存データを除外しない。`fields` の指定は不要。古い指定を残しても同じ全項目が対象になる。読み取り方法と上限は[サーバーの保存データを読む](#サーバーの保存データを読む)を参照。

**信頼できるローカルの開発環境でのみ使う。** ループバックとトークン認証は接続を制限するが、取り出したデータを匿名化しない。Mod が保存した秘密情報、プレイヤー識別子、座標などが CLI 出力、結果 JSON、失敗時のログに含まれ得る。テスト専用ワールドを使い、レポート共有時は必要な値だけを抜き出す。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
foreach ($mode in "integrated", "dedicated") {
    java -jar $jar run --scenario "packages/scenario/examples/full-read-$mode.json" --headless --test-mod
}
```

[統合](packages/scenario/examples/full-read-integrated.json)・[専用](packages/scenario/examples/full-read-dedicated.json) の例では、ワールド、プレイヤー、牛の保存状態を照合する。機械には明示的な `data merge` コマンドで `test:作業メモ.01` を設定し、日本語、記号、引用符を含む値をそのまま読み戻す。`/read` 自体には書き込み操作がない。[実測記録と再現手順](docs/stage15/README.md) を参照。

### GUI でボタンを押したまま複数の座標を通る

```powershell
java -jar $jar drive mouse --mode drag --x 223 --y 199 --points '[{"x":262,"y":199},{"x":301,"y":199},{"x":339,"y":199}]' --ticks 1
```

```json
{"action":"mouse","mode":"drag","x":223,"y":199,"points":[{"x":262,"y":199},{"x":301,"y":199},{"x":339,"y":199}],"ticks":1,"expect":{"handled":true,"points":3,"ticks":3}}
```

`POST /mouse` の `mode:drag` は始点でボタンを押し、`points` の各点で `mouseDragged` に座標と前の点からの差を渡し、終点で離す。点数は始点を除いて 1～400。`ticks` は点間のクライアント tick 数（既定 1）で、点数との積は 400 以下。全点を押下前に検査する。GUI 座標で指定し、上の例は 1280×720、GUI スケール 2 の機械画面用。画面を切り替えたり、別の入力や撮影を並行させたりしないこと。

間隔と距離を変えて速度依存の挙動を調べられる。指定点の間は補間せず、実時間や OS のマウス状態、デバイスのポーリング周期は再現しない。`handled` は終点の解放イベントへの応答。移動途中の効果は `waitForEvent`、最終状態は `assertServer` などで確認する。`operate --op drag` は従来どおり ID 間の意味上の移動。

## Stage 14：Mod に手を加えずに画面とサーバーを調べる

まず `drive infer` で画面を調べる。登録がない画面でも、ボタンの翻訳キー、コンテナのスロット、描画された文字を確認できる。次に `drive read` でサーバー側の保存データと照合する。画像比較は配置や色など、見た目を検証するときに使う。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$ex = "packages/scenario/examples"
foreach ($mode in "integrated", "dedicated") {
    java -jar $jar run --scenario "$ex/inferred-$mode.json" --headless
    java -jar $jar run --scenario "$ex/nbt-$mode.json" --headless --test-mod
}
```

[チェストの例](packages/scenario/examples/inferred-integrated.json) はテスト Mod を使わない。ダイヤの名前と lore を読み、カーソルを合わせてツールチップを確認し、スロット 0 から 1 へ移す。最後にサーバーの `Items` で移動を確認する。[機械の例](packages/scenario/examples/nbt-integrated.json) では、操作には登録済みの UI を使い、状態の判定には `/inspect` ではなく保存 NBT を使う。[両構成の実測](docs/stage14/README.md) を参照。

### 自動推定と明示登録

クライアントの `POST /infer` に `{}` を渡すと、画面クラス、タイトル、メニュータイプと `elements` の一覧を返す。セレクタを指定すると一致する `element` を返す。`source:inferred` は自動取得、`source:explicit` は `SemanticUi` で登録した情報。登録済みの要素では明示情報を優先する。安定した ID や独自操作が必要な場合だけ登録すればよい。

`click` と `hover` では同名の Widget と描画文字が重なっても、操作に使える候補が 1 件ならそれを選ぶ。読み取り時や操作候補が複数あるときは `ambiguous`。明示登録が操作を禁止している場合は自動取得した別要素で代用しない。`click --path virtual/power` のように登録された仮想領域のパスも使える。

```powershell
function drive { java -jar $jar drive @args }
# チェストを開いているセッションで実行
drive infer --json
drive infer --slot 0
drive infer --op hover --slot 0
drive infer --kind tooltip --text Diamond
drive infer --op click --slot 0
drive infer --op click --slot 1
drive read --target blockEntity --x 0 --y 100 --z 2
```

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

要素は `kind`, `slot`, `labelKey`, `text`, `id`, `path`, `x` と `y` で絞り込む。条件はすべて完全一致。候補が複数なら明示登録を優先し、操作では対象にできない候補を除く。それでも複数なら `ambiguous` を返す。`slot` はメニュー全体での通し番号で、プレイヤーのインベントリ内の番号とは限らない。`hover` とクリックに座標だけを指定すると、その GUI 座標に直接入力する。操作結果の `element` は操作前の値なので、効果は別の読み取りで確認する。

`Screen.children()` からたどれる Widget と `SlotWidget` を対象にする。`kind:text` と `kind:tooltip` は直近の画面で標準の文字描画処理を通った行で、座標は変換後の描画原点を GUI 単位で丸めた値。ツールチップは遅延描画された行を区別する。完全にクリップされた行は除くが、後の描画で覆われたかは判定しない。画像化した文字や独自 GPU 描画は読めない。文字の描画位置だけではクリック可能とは判断しない。ログイン画面など入力値や機密情報を含む画面での取得・結果の共有は避ける。

独自描画の画面でも、標準の `GuiTextRenderState` を通った文字と通常の Widget は取得できる。一方、テクスチャ内の文字やシェーダーだけで描いたゲージには文字列や値の情報がない。OCR や色からの数値推定は行わず、Mod が公開できる場合は `SemanticUi`、できない場合は保存 NBT やイベントで状態を確認する。見た目の差だけを snapshot で検証する。

### サーバーの保存データを読む

`POST /read` は認証済みの読み取り専用 API。サーバースレッドで取得し、未ロードのチャンクを新たに読み込まない。全項目とは Minecraft と Mod が保存 API に出力した内容を指す。任意の Java フィールド、ディスク上のファイル全体、未ロードのエンティティは対象外。

`player`（`--player`）に名前または UUID を指定できる。省略時は接続が 1 人ならその人を基準にする。`target:player` で基準が決まらなければ `single_player_required`、指定した人がいなければ `player_not_found`。それ以外の対象は `dimension`（`--dimension`）、基準プレイヤーの現在地、overworld の順に選ぶ。存在しない次元は `dimension_not_found`。同じ次元に基準がないときの種類検索は候補が 1 体なら成功し、複数なら `ambiguous_entity`。その場合は `entityId` を指定する。

| `target` | 指定 | `state` の内容 |
| --- | --- | --- |
| `blockEntity` | `x`, `y`, `z` | 同じディメンションの指定座標にある BlockEntity の保存 NBT を直下に展開 |
| `entity` | `entityId` または `entity` | 実行時 ID または最寄りの同種個体。種類、座標、生存状態などと `nbt` |
| `player` | なし | プレイヤーの `nbt` とゲームモード、食料、選択スロットなど |
| `world` | なし | ワールドの保存メタデータ `nbt`、現在のディメンション、難易度、tick の凍結、時刻。保存時刻などは取得ごとに変わり得る |

```powershell
drive read --target entity --entity minecraft:cow
drive read --target blockEntity --x 0 --y 100 --z 2 --max-bytes 8388608 --max-depth 96 --max-nodes 200000
```

```json
{"action":"assertServer","target":"blockEntity","x":0,"y":100,"z":2,"maxDepth":96,"expect":{"truncated":false,"state":{"phase":10,"energy":40}}}
```

`assertServer` は応答が一致するまで待つ。`drive read` は 1 回だけ読む。`/inspect` は登録した意味値を優先して読む別の API で、保存値と異なる計算結果の検証などに使える。

| リクエスト / drive | 既定 | 指定範囲 |
| --- | ---: | ---: |
| `maxBytes` / `--max-bytes` | 4,194,304 | 256～67,108,864 |
| `maxDepth` / `--max-depth` | 64 | 1～256 |
| `maxNodes` / `--max-nodes` | 100,000 | 1～1,000,000 |

[変換処理](packages/agent-server/src/main/java/dev/mce2e/server/NbtProjection.java) は HTTP 応答の JSON 全体を UTF-8 バイト数で制限する。NBT ルートを深さ 0 とし、ルート以外のキーの値と配列・リストの各要素を数える。キーの形式、文字列、リスト単体の件数には別の制限を設けない。NBT の型幅を保持する SNBT 形式ではなく、数値は JSON 数値、配列は JSON 配列として返す。

PowerShell 7 で機械向け出力を扱う場合は `drive read --target world --json | ConvertFrom-Json -AsHashtable -Depth 280` を使う。通常の `ConvertFrom-Json` は実際のワールドに共存する `version` と `Version` を区別できない。

応答の外枠と切り捨て理由の領域を先に確保するため、実際のサイズは上限より小さくなる場合がある。JSON で表せない非有限数は `"NaN"`、`"Infinity"`、`"-Infinity"`、終端タグは `"END"` の文字列になる。64 ビット整数の精度が必要な場合は、大きな整数を丸めない JSON パーサーを使う。

上限や循環参照に達すると `truncated:true` を返し、`truncationReasons` に `maxBytes`、`maxDepth`、`maxNodes`、`cycle` の該当理由を示す。部分結果では、キーが見えなくても元データにないとは判断できない。完全な取得が必要なら `expect` に `truncated:false` を含める。上限は保存 NBT 生成後の変換に適用され、Mod の保存処理自体の負荷を制限しない。

### ホバーと録画の比較条件

`hover` でカーソルを移し、`hovered` や実際に描画されたツールチップを待てる。スクリーンショットと録画の撮影時はカーソルを左上に移すため、ホバー判定は撮影前に行う。`operate` の `drag` は引き続き始点と終点の意味上の移動で、押したまま通過した軌跡や速度は検証しない。

録画時のパーティクル一律無効化は見送った。表示量を最小にしてもすべての描画が止まるわけではなく、エフェクトそのものの不具合も見落とすため。比較する場合は、解像度、GUI スケール、言語、リソースをそろえ、通知が消えるのを待つ。同期する整数値から描く不透明な領域を切り出し、同じ進行度どうしで比べる。描画時計、背景の粒子、カーソル点滅などが混ざる場合、全画面のハッシュ一致を合否条件にしない。

[別プロセスでの再測定](docs/stage15/README.md) では、機械の同じ進行度で統合・専用とも全 10 フレームが一致した。チェストに並べた同じ剣の中央を比較すると、光沢なしは 10 枚とも一致し、光沢ありは 1 枚も一致しなかった。炎の粒子を表示した場面でも全画面が一致したフレームはなかった。

## Stage 13：機械の操作をサーバーと画面の両方で確かめる

[統合](packages/scenario/examples/machine-integrated.json) と [専用](packages/scenario/examples/machine-dedicated.json) の例では、`mce2e_test:machine` を設置し、ダイヤを入れ、出力を設定して 10 tick 動かす。GUI の受付、サーバーでの処理、画面への反映は別々に確認する。[実測記録と再現手順](docs/stage13/README.md) も参照。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
java -jar $jar run --scenario packages/scenario/examples/machine-integrated.json --headless --test-mod
java -jar $jar run --scenario packages/scenario/examples/machine-dedicated.json --headless --test-mod
```

### サーバーの値を直接読む

`operate` が成功しても、まだサーバーが操作を受理したとは限らない。テスト Mod では NeoForge のカスタムペイロードで操作を送り、サーバー側でプレイヤーの操作権限、距離などを調べる。処理後は `mce2e_test:changed` イベントを照合し、次に `inspect` で実際の機械の値を読む。最後に `waitForSemantic` でクライアントへの反映を待つ。

```json
[
  {"action":"operate","id":"slider","op":"set","amount":4},
  {"action":"waitForEvent","side":"server","type":"mce2e_test:changed","expect":{"op":"slider"}},
  {"action":"inspect","x":0,"y":100,"z":2,"expect":{"state":{"level":4}}},
  {"action":"waitForSemantic","id":"gauge","expect":{"state":{"level":4}}}
]
```

[Inspectable](packages/protocol/src/main/java/dev/mce2e/protocol/Inspectable.java) を実装した BlockEntity では `inspectState()` の値を返す（`source:explicit`）。それ以外の BlockEntity では保存 NBT を返す（`source:nbt`、`truncated` を確認）。接続が 1 人なら現在の次元、それ以外は overworld の読み込み済み座標だけを調べる。次元や読み取り予算を指定するには `read` を使う。`drive inspect` は一度読み、シナリオの `inspect` は `expect` の部分一致を待つ。

### Widget のない画面を操作する

[MachineScreen](packages/test-mod/src/main/java/dev/mce2e/testmod/MachineScreen.java) は `SemanticUi.virtual(screen, supplier)` で `Region` の一覧を登録し、画面を閉じるときに `SemanticUi.remove(screen)` で解除する。各領域は `Info`、GUI 座標の矩形、操作関数から成る。関数は `(op, amount, target)` を受け取り、受付時は `null`、拒否時は理由の文字列を返す。表示専用なら `actionable=false` とし、関数を省略できる。

`GET /screen` のルート直下に `kind:virtual` として表示する。`click` では `virtual/<id>` のパスも使える。意味操作では一意の `id` を指定する。`POST /semantic` に `op` を加えると操作し、省略すると読み取る。シナリオでは `operate` に同じ引数を渡す。

| ID | drive の例 | 操作 |
| --- | --- | --- |
| `slot` | `drive operate --id slot --op click` | ダイヤを 1 個投入 |
| `slot` → `player` | `drive operate --id slot --op drag --target player` | プレイヤーに戻す |
| `list` | `drive operate --id list --op scroll --amount 2` | 相対移動。ページは 0～3 |
| `slider` | `drive operate --id slider --op set --amount 4` | 出力を 0～10 の整数で指定 |
| `power` | `drive click --id power` | 機械を起動 |
| `gauge` | `drive semantic --id gauge` | 電力・進行度・個数・設定値・ページを表示 |

`operate` のドラッグは始点と終点の ID を指定する。マウスの軌跡は生成しない。テスト Mod では手動入力と同じ領域の処理を呼ぶ。バニラの全スロットやスライダーを自動操作する仕組みではない。`not_actionable`、`out_of_range`、`target_not_found`、`invalid_target`、`unsupported_action` などは `success:false` の `reason` に返る。拒否を検証する場合は `expect` で両方を指定する。

### サーバーを 1 tick ずつ進めて録画する

機械の準備を終え、起動ボタンを押す前に tick を止める。次はコンソールではなく機械の GUI を開いた状態からの例。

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

`record` の `ticks` は runner が制御する。ブリッジに `ticks` を直接送る方式ではない。開始時に録画中であることとサーバーの凍結を確認し、`field` で指定した整数の初期値をサーバーと画面で照合する。以後は `tick step 1` → 両側の値が 1 増えるまで待機 → 描画を `settleFrames` 回見送る（既定 2）→ 1 枚撮影、を指定枚数だけ繰り返す。初期値のフレームは含めない。`fps` は再生速度で、実行時間とは独立している。

対象には、毎 tick 必ず 1 増え、サーバーと意味情報の `state` に同じ名前で公開される整数が必要。停止や飛び越しはタイムアウトになる。別の操作で tick を進めないこと。描画時計、パーティクル、外部通信まで固定されない。比較にはサーバーの値から描く不透明な GUI が適している。通知はその上に重なるので、サンプルでは凍結前に `notificationsClear:true` を待つ。機械だけを比較する場合はゲージと操作部を含む矩形に絞る。

Stage 12 のコンソール例も、統合・専用ともに `--gradle-launch` と `--production-client artifacts/production9/client.args` をそれぞれ指定して再検証した。配布版は準備済みの信頼できる引数ファイルが必要で、専用サーバー側は開発用の直接起動を使う。

## Stage 12：Mod の画面を操作し、指定したフレームを録画する

**画面確認は意味・状態・イベントを優先する。** たとえば電源の切り替えは `checked`、アイテム使用の成否はサーバーのイベントを検証する。画像比較は文字の欠け、配色、配置など、見た目自体を調べるときに使う。録画の一致は操作が成功した証拠の代わりにはならない。

### 独立したテスト Mod で試す

[テスト Mod](packages/test-mod/) は NeoForge 用の別 jar。通常の agent や runner には同梱せず、`run` / `run-suite` / `drive start` に `--test-mod` を指定すると、起動する各ゲームの `mods` にコピーする。既定では毎回新しいプロファイルを使う。テスト用 jar が残ったプロファイルを通常起動に再利用しないこと。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$runner = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
java -jar $runner run --scenario packages/scenario/examples/console-integrated.json --headless --test-mod
java -jar $runner run --scenario packages/scenario/examples/console-dedicated.json --headless --test-mod
```

[統合](packages/scenario/examples/console-integrated.json) と [専用](packages/scenario/examples/console-dedicated.json) で同じ 24 ステップを使う。独自ブロック `mce2e_test:console` を置いて右クリックし、`ConsoleScreen` の電源を切り替える。このスイッチは画面内だけの状態で、開き直すとオフに戻る。画面を閉じ、独自アイテム `mce2e_test:probe` を空に向けて使うと、サーバーの `GameEvents.emit` が `mce2e_test:used` を発行する。[実測記録](docs/stage12/README.md) に前後の値を掲載した。

### Mod から意味情報を付ける

[SemanticUi](packages/protocol/src/main/java/dev/mce2e/protocol/SemanticUi.java) の引数にはローダーや Minecraft の型を使わない。クライアント側で `Screen.children()` からたどれる要素に登録する。描画だけの領域には Stage 13 の `virtual` を使う。外部 Mod は protocol をコンパイル時に参照し、実行時は agent と同じ API クラスを使う。別のコピーを jar に埋め込まない。

```java
SemanticUi.describe(button, () -> new SemanticUi.Info(
    "power", "switch", "Power", Map.of("checked", power.enabled),
    power.enabled ? "on" : "off", true));
```

`id` は画面内で一意かつ言語に依存しない識別子。続く引数は役割、名前、状態、値、操作可能かどうか。状態は JSON で表現できる小さな値にする。読み取り時にゲームスレッドで評価するため、副作用や通信は避ける。キーは弱参照だが、提供関数が要素や画面を保持すると解放できない。独立した状態だけを参照するか、破棄時に `SemanticUi.remove(button)` を呼ぶ。

`GET /screen` と `drive screen` は従来のツリーに `semantic` を併記する。意味情報があれば優先し、なければ `labelKey`、表示名、パスの順で選ぶ。`POST /semantic` に `{"id":"power"}` を送ると `semantic` と現在の `path` が返る。未検出なら `success:false, reason:not_found`。重複 ID はエラー。`POST /click` も `id` を受け付け、クリック時に再解決する。無効・非表示または `actionable:false` の要素は ID でクリックできない。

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

`expect` は意味情報の部分一致。`clickSemantic` では操作前に照合し、操作の効果は別に確認する。非同期で変わる場合は `assertSemantic` の代わりに `waitForSemantic` を使う。

### 録画の時間軸と保存先

`POST /record` は `start` → `frames`（繰り返し可）→ `stop` の順で呼ぶ。`drive` でも別プロセスから同じ録画を操作できる。次は上記の Mod を起動し、コンソールを開いた後の例。

```powershell
function drive { java -jar $runner drive @args }
drive screen
drive semantic --id power
drive record --mode start --name demo --fps 10
drive record --mode frames --frames 5 --settle-frames 2
drive click --id power
drive semantic --id power
drive record --mode frames --frames 5 --settle-frames 2
drive record --mode stop
```

`frames` モードでは出力フレーム数を固定する。`frames` の間に実際の描画を 1 枚ずつ取得し、指定枚数を書き終えてから応答する。操作中やコマンド間の待ち時間は収録しない。実時間の連続録画や、クライアントと専用サーバーの tick を同期して進める方式ではない。通信遅延、アニメーション、動く背景がある場合は同じフレーム番号でも絵が変わり得る。比較する場面では状態の確定を待ち、動く要素を避ける。

- 無音の MJPEG / AVI。ゲームの描画解像度をそのまま使う（既定 1280×720）。再生速度は 1～60 fps、既定 10。エンコードに外部ツールは不要。
- `frames` は 1 回 1～120 枚、累計 600 枚、ファイルは 2 GiB 未満。`settleFrames` は各撮影前に見送る描画回数（既定 1、0～120）。タイトル画面では `freezePanorama:true` を指定できる。録画中の解像度変更は不可。
- 名前は英数字、`_`、`-` で 1～64 文字を推奨。Windows の予約名は不可。`artifacts/runs/<run-id>/video/<name>.avi` または `artifacts/drive/<run-id>/video/<name>.avi` に保存する。`--artifacts-dir` がリポジトリの `artifacts/` 外の場合、動画だけ `artifacts/recordings/<run-id>/video/` に置く。同じ suite 内でも名前の再利用は不可。
- `stop` は枚数、解像度、fps、ファイル名、圧縮前の各 PNG の SHA-256（`frameHashes`）を返す。JPEG は非可逆なので、復号後の画素とは別に比較する。
- 常時録画は描画やディスクへの負荷が大きく、意図しない画面も保存するため、失敗前後の自動収録はしない。明示的な録画中にステップが失敗した場合、取得済みのフレームだけで終了を試みる。空の録画・取得や書き込みの失敗では動画を破棄する。`drive` ではセッション停止前に録画を終了する。異常終了時には `.part` が残り得る。

### 長時間の観測とドアの扱い

イベント保持数を各側 512 件から 4096 件に増やし、1 ページは最大 512 件のままにした。接続の長さより未読件数が重要なので、常時接続を要する NDJSON は採用しない。長時間の観測では `next` を保存し、`next` が `latest` に届くまで同じ条件で読み進める。シナリオの即時照合も保持中の複数ページを検索する。`dropped > 0` なら破棄済みの記録は復元できない。状態を取り直し、操作前に新しい印を付け、対象の操作を再現する。全件の永続保存は保証しない。

`goto` はドアを自動で開閉しない。鉄扉、権限付きの扉、Mod 独自の扉では、右クリックの効果や通行可否が異なる。経路探索が暗黙にワールドを変更しないよう、必要な操作は `interact` で明示し、`observe` で状態を確認してから `goto` を再実行する。

## Stage 11：イベントを観測し、目的地まで歩く

[統合サンプル](packages/scenario/examples/events-goto-integrated.json) と [専用サンプル](packages/scenario/examples/events-goto-dedicated.json) は、イベントの発生と最終状態を分けて検証する。両方とも `--headless` を指定する。[検証結果と実レポート](docs/stage11/README.md) も参照。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$runner = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
java -jar $runner run --scenario packages/scenario/examples/events-goto-integrated.json --headless
java -jar $runner run --scenario packages/scenario/examples/events-goto-dedicated.json --headless
```

### イベントの取得

クライアントとサーバーの両方に、既存の認証を使う `POST /events` を追加した。NDJSON ストリームでは接続の維持、低速な読者への対処、再接続時の再送が必要になる。短命の CLI とシナリオから同じ操作で読み直せるように、今回は連番による差分ポーリングを採用した。ストリーミングは提供しない。

```powershell
function drive { java -jar $runner drive @args }
$started = drive start --headless --fixture packages/scenario/fixtures/gameplay.json --json | ConvertFrom-Json
if (-not $started.ok) { throw $started.error.message }
$id = $started.data.runId
try {
    $seq = (drive events --side server --tail --limit 1 --run-id $id --json | ConvertFrom-Json).data.latest
    drive command --command "say stage11" --run-id $id
    drive events --side server --after $seq --type chat --run-id $id --json
    drive goto --x 6 --y 100 --z 1 --run-id $id --json
} finally {
    drive stop --run-id $id
}
```

- リクエスト例：`{"after":12,"type":"block_place","limit":50}`。`after` は排他的で既定 0。`type` は完全一致、省略すると全種類。`limit` は 1～512、既定 100。直近だけなら `{"tail":true,"limit":10}`。`tail` と `after` / `type` は併用しない。
- `data.events` は `{seq,timeMs,type,data}` の古い順の配列。`timeMs` は記録時の Unix 時刻（ミリ秒）。`oldest` は保持範囲の先頭、`latest` は最新の連番。ページを進めるときは同じ条件の `next` を次の `after` に渡す。`latest` を使うとページの残りを読み飛ばす。
- 論理側ごとに 最大 4096 件、種類と JSON データは合計 33,554,432 文字までをメモリに保持する。上限を超えると最古から捨て、`dropped` に要求位置から欠けた件数を返す。種類で絞る前の数で、`tail` では意図して省いた分は数えない。欠落時は「発生しなかった」と判断せず再現する。
- 連番は JVM 内の各側で 1 から始まる。統合でも両側の番号は比較できない。ワールド切り替えでは同じ JVM の履歴が残る。再起動後は読み直す。最新より先の `after` はエラー。`drive events` の既定はクライアント（サーバーだけがあるときはサーバー）。

| 種類 | 側 | 記録する内容 |
|---|---|---|
| `chat` | client / server | 受信本文と `system`、または送信者と本文。サーバーの直接の `say` は実行前の文字列で、配信成功の証明ではない |
| `damage` / `death` | server | `entity`、`uuid`、`source`。ダメージには体力の減少量 `amount` も入る |
| `screen` | client | tick 終了時の画面クラス名 `from` → `to`。画面なしは `none`。同一 tick 内の中間画面は残らない |
| `world_enter` / `world_leave` | client | ログインとログアウト。入場時は `dimension`。次元間の移動は別の入退場として数えない |
| `block_place` / `block_break` | server | `block` と `x,y,z`。設置通知と、破壊通知後の tick 終了時に元の種類がなくなったブロック。`setblock` や同じ種類への即時復元は対象外 |
| `item_pickup` | server | `player`、`item`、拾った `count`。`give` は拾得ではない |
| `advancement` | server | `player`、`advancement`（達成した進捗 ID） |

Mod 独自のブロックやアイテムもレジストリ ID で照合できる。通知だけでは他の Mod による取り消しや後続の変更を区別できない場合がある。必要なら `observe` や `assertState` でも結果を確認する。

### Mod 独自のイベントとシナリオ

テスト用 Mod のコンパイル時に `packages/protocol` を参照する。実行時は agent が同梱する `dev.mce2e.protocol.GameEvents` を使い、独自にクラスを複製しない。専用サーバーではサーバー側の Mod から `emit`、クライアント側では `emitClient` を呼ぶ。統合でも出力先は明示する。

```java
import dev.mce2e.protocol.GameEvents;
import java.util.Map;

GameEvents.emit("example:charged", Map.of("x", 7, "energy", 80));
GameEvents.emitClient("example:panel", Map.of("tab", "energy"));
```

`after` は 0 から最新までの 64 bit 整数。種類は 1～4096 文字。独自の種類には Mod ID の接頭辞を推奨する。データは文字列・数値・真偽値・リスト・マップなど JSON にできる小さな値を渡す。発行時にコピーし、JSON が 65536 文字を超えたら `{"truncated":true}` で置き換える。チャットや独自データはローカルの診断に残るので秘密を入れない。

```json
[
  {"action":"markEvents","side":"server"},
  {"action":"command","command":"say stage11"},
  {"action":"waitForEvent","side":"server","type":"chat","expect":{"message":"stage11"},"timeoutMs":5000},
  {"action":"assertEvent","side":"server","type":"chat","expect":{"message":"stage11"}}
]
```

`markEvents` はその側の最新連番を保存する。`waitForEvent` は約 200 ms ごとに確認し、`assertEvent` はその場で 1 回だけ確認する。`type` と `data` の部分一致条件 `expect` を満たす 1 件を探す。読み取りでは記録を消費しない。`side` は既定 `client`。`after` を明示するとマークより優先し、両方なければ 0 から読む。履歴欠落時は誤判定を防ぐため失敗する。suite 内で同じゲームを使い回すときは操作の直前にマークする。失敗時は応答する各側の直近 32 件を `diagnostics.json` の `events` に残す。

### goto の到達条件

クライアントの `POST /goto`、シナリオの `goto`、`drive goto` で同じ処理を使う。目的地は床の上に立ったプレイヤーの足元のブロック座標。例えば床が Y=100 なら Y=101 を指定する。

```json
{"action":"goto","x":7,"y":101,"z":1,"timeoutMs":15000,"expect":{"serverConfirmed":true}}
```

- 読み込み済みの地形を A* で最大 4096 地点探索する。東西南北、上下差 1 まで。支持面、衝突、ジャンプ時の頭上の空間を調べる。視点を変え、前進と必要なときだけジャンプを入力する。座標の書き換えやテレポートはしない。
- クライアントで目標中心から水平 0.25 未満、高さ差 0.05 未満に着地して減速後、サーバーの `/gameplay` に `{"action":"position"}` を送り、接地と XYZ を切り下げたブロック座標を確認する。接続プレイヤーは 1 人が前提。`serverConfirmed:true` と `server` の実座標が成功の証拠になる。
- `timeoutMs` は移動に対して 1～120000 ms、既定 15000 ms。別途サーバー反映を約 1 秒再確認する（HTTP 応答待ちは別）。`server_unconfirmed` はサーバー側で確認できなかった場合。`unreachable` は経路なし、探索上限、または waypoint に 40 tick 以内に到達できなかった場合。`timeout` は時間切れ、`screen_open` は GUI が開いている場合。
- 期待する失敗は `"expect":{"success":false,"reason":"unreachable"}` と書く。CLI は失敗時に終了コード 1、`--json` では `data.reason` を返す。
- 通常の陸上歩行が対象。泳ぎ、飛行、はしご、ドアの開閉、ブロックを掘る・積む操作、危険地形の評価、動的な再探索は行わない。特殊な当たり判定の Mod ブロックや動く障害物では停止する場合がある。

### drive の起動方式と残った JVM の停止

`drive start` の既定は直接起動。`--gradle-launch` を付けると Gradle で起動する。`--production-client artifacts/production9/client.args` なら[配布用 jar](#配布用-jar-での起動) を使う。両指定は排他。引数ファイルには自分で生成したものだけを使う。配布版での専用サーバー側は直接起動する。

まず `drive stop --run-id ID` を使う。正常停止できない場合だけ、対象を明示して `drive stop --force --run-id ID --side client` または `--side server` を使う。**1 回に 1 JVM を即時終了するため、未保存の変更は失われる。** 統合では client のみ。`--profile` や自動選択による強制終了はできない。

起動時に runner の直接の子で同じ Java 実行ファイルかを検査し、ゲームディレクトリに所有記録を新規作成する。強制停止時は記録、発見ファイル、OS のプロセス情報を照合する。PID・OS 開始時刻・実行ファイルの実パス、ゲームディレクトリ・side・ポート・トークンの SHA-256、ループバックホスト・プロトコル・発見時刻の範囲を検査する。HTTP 応答は不要。不一致、記録なし、既に終了、直接の子がゲーム JVM ではない Gradle 起動では拒否する。PID 単独では終了しない。書き換え可能なローカルファイルを使うため、信頼できるプロファイル内だけで実行する。

## Stage 10：起動したゲームを `drive` で操作する

シナリオを用意せずに、同じゲームへ端末から何度でも操作を送れる。`run` / `run-suite` は従来どおり終了時にゲームを停止する。`drive start` は準備が終わると CLI だけ終了し、ゲームは別の `drive stop` が来るまで動き続ける。

### 最初の操作（PowerShell 7.4 以上）

Java 25 を使い、リポジトリのルートで次を実行する。以下の `drive` は短縮用の関数で、常駐するシェルではない。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
function drive { java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar drive @args }
drive skill
drive start --headless
drive screen
drive click --label-key menu.options
drive state --json
drive key --key escape
drive stop
```

### ワールドに入って操作する

```powershell
$start = drive start --headless --fixture packages/scenario/fixtures/gameplay.json --json | ConvertFrom-Json
if (-not $start.ok) { throw $start.error.message }
$id = $start.data.runId
try {
    drive look --yaw 0 --pitch 35 --run-id $id
    drive interact --target block --x 2 --y 100 --z 4 --run-id $id
    drive observe --target block --x 2 --y 100 --z 4 --run-id $id
    drive move --direction back --distance 1 --run-id $id
    drive wait --frames 3 --run-id $id
    drive shot --out "artifacts/drive/$id/view.png" --run-id $id
    drive logs --level INFO --limit 3 --run-id $id
} finally {
    drive stop --run-id $id
}
```

- 統合は既定でタイトル画面まで起動する。`--fixture` でワールドを用意する。専用は `drive start --server dedicated --headless` でサーバー、クライアントの順に起動し、既定では `gameplay` フィクスチャを使う。専用は EULA への同意が前提。通常表示なら `--headless` を省く。
- 新規とテンプレートを扱える。`source=existing` は対話セッションの異常終了で元ワールドへの書き戻しを保証できないため拒否する。起動後の `drive fixture --file ...` は実行時設定を適用するもので、ワールドの再生成は行わない。
- `drive list` で接続先を確認する。`profile/drive/<ID>/` と開発起動の `packages/agent-client/run/`、`packages/agent-server/run/` を探す。発見ファイルの PID、ループバックアドレス、認証と `/health` のバージョン・side を確認する。発見ファイルにはトークンが入るため共有しない。
- 有効な候補が 1 件なら自動選択する。複数なら `--run-id ID`（drive 専用）か `--profile DIR` で指定する。例：`drive state --profile profile/drive/demo --side server`。`--profile` は `client/` と `server/` の親、または単独のゲームディレクトリ。`run` や suite の実行先は誤操作を避けるため自動選択しない。
- `start --run-id demo` のように ID を指定できる。省略時は自動生成する。停止後も `profile/drive/<ID>/` と `artifacts/drive/<ID>/` を残し、同じ ID での上書きは拒否する。`quit` と `stop` は同じ操作。クライアントに終了を要求し、専用ではサーバーにも `stop` を送る。
- 動詞の後に `--json` を付けると、標準出力は成功時 `{"ok":true,"data":{...}}`、失敗時 `{"ok":false,"error":{"code":"...","message":"..."}}`。終了コードは成功 0、操作・接続失敗 1、引数エラー 2。通常は画面をツリー、ログを行ごとに表示する。

`shot` は新しい `.png` ファイルにのみ保存し、既存ファイルは上書きしない。以下は同じワールドの時刻と天候を変える例。上の `try` 内で停止前に実行する。`--run-id` には起動時の ID を指定する。

```powershell
drive fixture --file packages/scenario/fixtures/drive-runtime.json --run-id $id
drive wait --server '{"time":{"dayTime":6000}}' --run-id $id
```

**agent 向けの手順は `drive skill` で表示する。** 起動、各動詞と引数、典型的な操作、終了、注意点をまとめた。`drive skill --json` なら `data.skill` から読み取れる。[agent 用手順の出力例](docs/stage10/skill.md)・[実機検証とレポート](docs/stage10/README.md) も参照。

## Stage 9：ワールド操作と観測

最初に Java 25 で `./gradlew build :packages:runner-cli:runnerJar` を実行する。次の例は統合サーバーでプレイヤーを動かし、レバーや設置したブロックの状態を検査する。

```powershell
java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario/examples/gameplay-integrated.json --headless
```

- [操作と応答](#ワールド操作と応答)・[入力と観測](#入力とフレーム観測)・[画像比較](#snapshot)・[パック](docs/stage9/pack.md)
- [起動前の確認](#起動前の確認)・[配布用 jar](#配布用-jar-での起動)・[状態の書き換え](#撮影と再現性のための状態変更)
- [Stage 9 の検証結果と実レポート](docs/stage9/README.md)

## Stage 8：起動とフィクスチャの安定化（履歴）

既定の起動方法は Java 25 からの直接起動。最初に `./gradlew build :packages:runner-cli:runnerJar` を実行する。Gradle 経由で比較するには `--gradle-launch` を付ける。統合ワールドはゲームの生成 API で作成し、suite は fixture または server mode が変わるたびに再起動する。

- [起動方式と前提](#起動方式と前提)・[headless 実行](#headless-実行)・[suite 実行](#suite-実行)・[HUD の補正と待機](#hud-の補正と待機)
- [Stage 8 の検証結果と実レポート](docs/stage8/README.md)

## Stage 7 の範囲（履歴）

Stage 7 では、Stage 6 のモジュール構成と統合／専用サーバー経路を維持したまま、ウィンドウを表示しない headless 実行、1 クライアント／サーバーで複数シナリオを実行する suite、fixture 準備の内訳計測と短縮を追加した。

- `--headless`: Mod の Mixin で `Window.show` を抑止し、生成フラグに `SDL_WINDOW_NOT_FOCUSABLE` を追加。LWJGL SDL で非表示・非フォーカス・マウス解放・フルスクリーン解除を固定する。`Window.show` 抑止、Mixin 適用、クリップボード、URL／メッセージボックス抑止を実行時に検証し、欠けたら起動を失敗させる
  - 音声は `ALSOFT_DRIVERS=null` と `SDL_AUDIODRIVER=dummy` で無効化する
  - 実行状態を `ClientState` の `headless` / `windowHidden` / `windowFocused` / `windowMouseGrabbed` / `windowMouseRelativeMode` で確認できる
- OS 連携: headless 時のみ、クリップボード、メッセージボックス、URL open、マウスキャプチャを Mixin で抑止する
- `run-suite --suite <file>`: 同一 fixture・同一 server mode の複数シナリオを 1 クライアント／1 サーバー起動で順次実行する。シナリオごとに `result.json` / `junit.xml` / `timings.json` / 失敗時の診断を分離し、`suite.json` に全体と起動時間を保存する。既定は失敗時に停止し、`--continue-on-failure` で後続を実行する
- fixture 準備の内訳を `timings.json` に追加し、トーストクリア・vignette の即時収束・HUD の一時表示待ちでクライアント検証を短縮した。この HUD 補正に合わせて 3 個の world snapshot を再生成した
- JVM 起動・Mod 初期化・ブリッジ開始の相対時刻を記録し、Gradle 起動コスト（実測約 7 秒）を計測した。起動を suite で 1 回にまとめることで償却する
- 実レポートは `docs/stage7/` に保存（画像なし、絶対パスなし）。詳細と制約は [docs/stage7/README.md](docs/stage7/README.md)

Stage 7 の実測結果（Windows 11、NVIDIA RTX 3060）:

| 項目 | 実測 |
| --- | ---: |
| 通常 `title-smoke` | 31,555 ms（Stage 6 記録 33,840 ms） |
| headless `title-smoke` | 31,039 ms |
| fixture 準備 `title-smoke` | 12,448 ms（Stage 6 記録 16,205 ms） |
| suite 2 シナリオ（統合、単独実行） | 32,400 ms |
| suite 2 シナリオ（専用、単独実行） | 45,479 ms |
| 並列 suite（統合 + 専用） | 42,480 ms / 56,944 ms、両方成功 |
| 単体テスト | 70 件成功 |

## Stage 6 の範囲

Stage 6 でモジュールを `packages/` 配下へ再配置し、ランナーが専用サーバー（`runServer`）とクライアント（`runClient`）を自動起動する経路を追加した。Stage 5 までの統合サーバー経路、ワールドフィクスチャ、snapshot、診断は維持している。

- モジュールを `packages/protocol`、`packages/agent-client`、`packages/agent-server`、`packages/scenario`、`packages/runner-cli` に移動
- シナリオの `server` で `integrated`（既定）／`dedicated` を選択
- 専用サーバーでは `eula.txt` と `server.properties` を生成し、新規ワールドは `server.properties` から生成、template／existing はサーバーの `level-name` にコピーする
- 専用サーバーのポートとトークンは環境変数で渡し、発見用ファイルと `/health` でクライアント／サーバー両方の起動完了を待つ
- 終了はクライアント→サーバーの順に正常停止する。失敗時は両方のログ・state・artifacts を残す
- 実行時間の内訳を `timings.json` に記録する
- docs の実レポートから Windows の絶対パスを除去し、今後のレポート生成でも絶対パスを出さない
- 既存ワールド流用はバックアップとジャーナルで復旧可能にした
- 実レポートは `docs/stage6/` に保存（画像は置かない）

## 構成

```text
mc-e2e/
├─ packages/protocol/       # ゲームクラスを含まない共有プロトコル・HTTP 基盤・snapshot diff
├─ packages/agent-client/   # クライアント側 Mod（mod id: mce2e_client）
├─ packages/agent-server/   # サーバー側 Mod（mod id: mce2e_server）
├─ packages/scenario/       # JSON シナリオのモデル・パーサ・サンプル
│  ├─ examples/    # サンプルシナリオとコミット対象の snapshot
│  └─ fixtures/    # ワールドフィクスチャ定義と Void テンプレート
├─ packages/runner-cli/     # 外部ランナー CLI（Java 25 アプリケーション）
├─ docs/stage2/    # Stage 2 の実レスポンスサンプル（JSON）
├─ docs/stage3/    # Stage 3 のスクリーンショット／snapshot diff メタ情報（JSON、画像なし）
├─ docs/stage4/    # Stage 4 の実レポート／検証サンプル（JSON/XML、画像なし）
├─ docs/stage5/    # Stage 5 の実レポート／検証サンプル（JSON/XML/Markdown、画像なし）
├─ docs/stage6/    # Stage 6 の実レポート／検証サンプル（JSON/XML/Markdown、画像なし）
├─ docs/stage7/    # Stage 7 の実レポート／検証サンプル（JSON/XML/Markdown、画像なし）
├─ docs/stage8/    # 起動時間、HUD、混在 suite の検証記録
├─ docs/stage9/    # 操作・パック・起動の検証記録
├─ gradlew / gradlew.bat / gradle/wrapper/
├─ build.gradle / settings.gradle / gradle.properties
├─ LICENSE
└─ README.md
```

### モジュールと side の分け方

- **protocol**: プロトコルバージョン、成功／エラーエンベロープ、DTO、HTTP サーバー、Bearer 認証、発見用ファイル、メインスレッド実行ヘルパー、`SnapshotDiff` を置く。Minecraft / NeoForge のクラスは一切含まない。
- **agent-client**: `mce2e_client`。`@Mod(dist = Dist.CLIENT)` で物理クライアントにだけロードされる。クライアントスレッドで UI ツリー・入力操作・撮影を実行する。
- **agent-server**: `mce2e_server`。side 制限を付けず、`ServerStartedEvent` でブリッジを起動し、`ServerStoppingEvent` で停止する。専用サーバーでもシングルプレイの統合サーバーでも、サーバーが動いている間だけ有効になる。
- **scenario**: シナリオ JSON とワールドフィクスチャ JSON の型・パース・検証。`protocol` の `SnapshotDiff` と定数を参照する。
- **runner-cli**: profile と fixture を準備し、クライアントと必要な専用サーバーを起動する。ブリッジ経由でシナリオを実行し、結果を保存する。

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
| Gson | 2.15.0 | Minecraft 26.4.1 の解決済み依存（Mod では Minecraft 同梱、ランナー fat jar では同梱） |
| JUnit Jupiter / Platform | 6.1.3 | [Maven Central metadata](https://repo1.maven.org/maven2/org/junit/jupiter/junit-jupiter/maven-metadata.xml) の安定版（Stage 3 で追加） |
| mc-e2e protocol | 1 | 本リポジトリの `Protocol.VERSION` |
| Mod バージョン | 0.2.0 | `gradle.properties` |

Stage 1 から Minecraft / NeoForge / Java / Gradle / ModDevGradle のバージョンは変更していない。

## 使い方

### ビルドと単体テスト

```powershell
# 全モジュールをビルド
.\gradlew.bat build

# ランナー fat jar を作る
.\gradlew.bat :packages:runner-cli:runnerJar

# 単体テスト（Minecraft なしで protocol / scenario / runner-cli を検証）
.\gradlew.bat test
```

成果物:

- `packages/agent-client/build/libs/mce2e-client-0.2.0.jar`
- `packages/agent-server/build/libs/mce2e-server-0.2.0.jar`
- `packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar`（`Main-Class: dev.mce2e.runner.Main`）

### サンプルシナリオを実行する

`runner-cli` は Java 25 でビルドされている。`java` が Java 25 を指していること（`java -version`）を確認する。

```powershell
# 新規生成フィクスチャ（new-normal）のサンプル
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\title-smoke.json

# ウィンドウを表示しない headless 実行
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\title-smoke.json --headless

# 同じ fixture と server mode が続く間は起動を共有する
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run-suite `
  --suite packages/scenario\examples\title-smoke-suite.json --headless

# 1 シナリオが失敗しても後続を実行する
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run-suite `
  --suite packages/scenario\examples\title-smoke-suite.json --headless --continue-on-failure

# fixture と server mode を切り替える
java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run-suite `
  --suite packages/scenario/examples/mixed-suite.json --headless

# HUD を書き換えずに待つ
java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario/examples/hud-off.json --headless

# Void テンプレートフィクスチャのサンプル
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\fixture-template-void.json

# フィクスチャなしのタイトル画面サンプル
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\title-screen.json

# 専用サーバー構成のサンプル（新規生成フィクスチャ）
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\dedicated-title-smoke.json

# snapshot を作り直す場合
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\title-smoke.json --update-snapshots
```

終了コード:

- `0`: シナリオ／suite 成功
- `1`: シナリオ／suite 失敗（ステップ失敗、起動失敗、snapshot 不一致、suite 内のいずれかの失敗など）
- `2`: 引数・設定・シナリオ JSON・フィクスチャ JSON・suite JSON のエラー

単一シナリオの成果物は既定で `artifacts/runs/<run-id>/<scenario-name>/` に出力される。成功時は `result.json`、`junit.xml`、`timings.json`、`bridge.json`、フィクスチャ利用時は `fixture.json`、失敗時は加えて `screenshot.png`、`state.json`、`screen.json`、`diagnostics.json`、`client.log`、`client-gradle.log`、必要なら `server-state.json`、`diff.png`。

suite 全体の結果は `artifacts/runs/<run-id>/suite.json` に保存する。区間別の配置は [suite 実行](#suite-実行) を参照。

### 手動でのクライアント／専用サーバー起動

```powershell
# クライアント（シングルプレイ検証用に client + server 両 Mod をロード）
.\gradlew.bat :packages:agent-client:runClient

# 専用サーバー（agent-server のみ）
.\gradlew.bat :packages:agent-server:runServer
```

専用サーバーの初回起動には `packages/agent-server/run/eula.txt` に `eula=true` が必要。`runServer` は `--nogui` 付き。
`runClient` は既定で `--width 1280 --height 720` を渡す（`-Pmce2eWindowWidth` / `-Pmce2eWindowHeight` で上書き可能）。ゲームディレクトリは `-Pmce2eClientGameDir` / `-Pmce2eServerGameDir` で変更できる。

## 外部ランナー CLI

### オプション

```text
runner-cli run --scenario <file> [options]
runner-cli run-suite --suite <file> [options]
```

| オプション | 既定 | 内容 |
| --- | --- | --- |
| `--scenario <file>` | `run` では必須 | シナリオ JSON。相対パスは現在のディレクトリ基準 |
| `--suite <file>` | `run-suite` では必須 | suite JSON。相対パスは現在のディレクトリ基準 |
| `--continue-on-failure` | false | suite で失敗後も後続シナリオを実行する |
| `--headless` | false | クライアントを headless 実行する |
| `--gradle-launch` | false | 直接起動の代わりに Gradle Wrapper の開発用タスクを使う |
| `--production-client <file>` | なし | 配布用クライアントの Java 引数ファイル。`--gradle-launch` とは併用不可 |
| `--update-snapshots` | false | 欠落または不一致の snapshot を作成・上書きする（suite では読み取り専用比較のみ推奨） |
| `--repo-root <dir>` | 現在のディレクトリ | `settings.gradle`、`packages/agent-client/`、Gradle Wrapper があるリポジトリルート |
| `--profile-dir <dir>` | `<repo>/profile/runs/<run-id>` | 生成する profile。相対パスはリポジトリルート基準 |
| `--artifacts-dir <dir>` | `<repo>/artifacts/runs/<run-id>` | 成果物ルート。相対パスはリポジトリルート基準 |
| `--run-id <id>` | 自動生成 | 既定の profile／artifacts ディレクトリに使う ID。`[A-Za-z0-9._-]+` |
| `--template-output <name>` | なし | 新規生成したワールドを `<repo>/packages/scenario/fixtures/templates/<name>/` に保存する。`source=new` のフィクスチャ専用で、suite では使えない |
| `--startup-timeout-ms <ms>` | 180000 | クライアント／サーバーブリッジ起動待ちのタイムアウト |

`--profile-dir` と `--artifacts-dir` はリポジトリルート自身やその祖先にはできない（実行時に検証する）。`--profile-dir` / `--artifacts-dir` を明示した場合は、並列実行で衝突しないパスを呼び出し側が指定する。 両ディレクトリが同じパスか親子関係にある場合も拒否する。

### headless 実行

`--headless` はクライアントをウィンドウ非表示・非フォーカスで起動する。`Window.show` の抑止と `SDL_WINDOW_NOT_FOCUSABLE` フラグの追加を Mod の Mixin で行い、LWJGL SDL で非表示・フルスクリーン解除・フォーカス不能化・マウスグラブ／相対モード解除を固定する。SDL hint で activate も抑止する。

- 音声は子プロセスの `ALSOFT_DRIVERS=null` と `SDL_AUDIODRIVER=dummy` で無効化する（ログは `OpenAL Soft on No Output`）。
- headless 時のみ、クリップボード、メッセージボックス、URL open、`MouseHandler` のキャプチャを Mixin で抑止する。
- 起動時に `Window.show` 抑止、Mixin 適用マーカー、クリップボードの往復プローブ、ウィンドウの hidden／input focus／mouse grab／mouse relative mode／fullscreen フラグを検証し、満たさなければ起動を失敗させる。`MCE2E_HEADLESS_FORCE_FAIL=1` はこの失敗経路の確認用フック。
- headless 起動時に `Blaze3D.openUri`（`.invalid` ドメイン）、`MessageBox.error`、`errorWithContinue` を実際に呼ぶ。各呼び出しのキャンセルと最後の戻り値 `false` を検証する。キャンセルが漏れても URL の非同期処理を登録する直前と SDL ダイアログ呼び出し直前で停止する。`client/logs/latest.log` の `mc-e2e headless live probe` で確認できる。対象はこの 3 経路で、OS 全体の監視ではない。
- `ClientState` に `headless`、`windowHidden`、`windowFocused`（input focus）、`windowMouseGrabbed`、`windowMouseRelativeMode` を追加した。シナリオの `waitForState` / `assertState` で検査できる。
- 完全なオフスクリーン描画ではなく、SDL ウィンドウを生成して非表示にする方式。GPU と Vulkan が必要で、検証は Windows 11 / NVIDIA のみ（Linux / macOS は未検証）。Mixin は Minecraft のクラス名・メソッド名に依存する。詳細と Marrow 水準との差は [docs/stage7/README.md](docs/stage7/README.md) を参照。

### suite 実行

suite は入力順を保つ。全シナリオと fixture を起動前に解析し、成果物用に正規化した名前の重複（大文字・小文字の違いを含む）と、専用サーバーでの fixture 省略を拒否する。

```json
{
  "name": "title-smoke-suite",
  "scenarios": [
    "packages/scenario/examples/title-smoke.json",
    "packages/scenario/examples/title-smoke-state.json"
  ]
}
```

- シナリオの相対パスはリポジトリルート基準。オブジェクト形式のほか、文字列配列も受け付ける。
- 正規化した fixture パス（指定なしも区別）と server mode が同じ連続区間だけ、起動と fixture 適用を共有する。区間内はワールドをリセットしない。A → B → A は 3 回起動する。
- 境界ではクライアント、専用サーバーの順に停止し、既存ワールドの保存処理を終えてから次の区間を起動する。
- 1 区間なら従来どおり実行ルート直下、複数なら profile と artifacts の各ルートの `groups/<1始まりの番号>/` に分離する。区間に `bridge.json`、適用時に `fixture.json`、実行したシナリオごとに `<name>/result.json`、`junit.xml`、`timings.json`、失敗時の診断を置く。
- 既定は失敗後の残りを `skipped` とする。`--continue-on-failure` ならステップ失敗後は同じ状態から次のシナリオへ進む。区間の準備失敗は区間内を `not-run` とし、継続指定時だけ次の区間を試す。停止未完了、割り込み、既存ワールドの書き戻し失敗時は継続しない。失敗を含む suite は終了コード 1。
- `--template-output` は使用不可。各シナリオの `durationMs` は起動を含まない。`suite.json` の `groups[].timings` に区間別の起動・停止時間、`scenarios[].group` に所属区間、`totalMs` に全体の時間を記録する。

サンプルは `packages/scenario/examples/title-smoke-suite.json` と `packages/scenario/examples/dedicated-title-smoke-suite.json`。 混在例は `packages/scenario/examples/mixed-suite.json`。

### 起動方式と前提

既定では `ProcessBuilder` がランナーと同じ `java.home/bin/java` を起動する。Java 25 でランナーを実行すること。

1. `build` または `:packages:runner-cli:runnerJar` が両 Mod の `prepareDirectLaunch` を実行する。ModDevGradle の `classpathProvider`、`-Dfml.modFolders`、VM 引数、DevLaunch の main class、NeoForge のゲーム引数を各 `packages/agent-{client,server}/build/direct/launch.args` に出力する。クラスパスはローカルの絶対パスなのでコミットしない。
2. 起動時は `java @<launch.args>` に profile の幅と高さ、必要な Quick Play 引数を追加する。専用サーバーには `--nogui` と必要時の `--bonusChest` を追加する。各区間の `client/` と `server/` が作業ディレクトリ。ポート、認証情報、`MCE2E_LAUNCH_EPOCH_MS` は子プロセスの環境変数で渡す。headless の環境変数はクライアントにだけ設定する。
3. 起動時に再コンパイルはしない。ソース、Gradle 設定、キャッシュ、リポジトリの場所が変わったら再ビルドする。実行中にビルドや clean を行わない。並列の直接起動では生成物を読み取るだけで、ワールド名や接続先を共有ファイルに書かない。

`--gradle-launch` は開発用タスクとの比較や生成物の問題の切り分け用に残した。失敗時の自動再試行は、ワールドを二重に変更するおそれがあるので行わない。以下は代替経路のコマンド。

- `--gradle-launch` では子プロセスとして Gradle Wrapper を起動する: `gradlew.bat --no-daemon --no-configuration-cache --console=plain -Pmce2eClientGameDir=<profile/client> -Pmce2eWindowWidth=1280 -Pmce2eWindowHeight=720 [-Pmce2eHeadless=true] [-Pmce2eQuickPlayWorld=<worldName>] :packages:agent-client:runClient`（POSIX では `gradlew`）。並列実行時に異なる Gradle プロパティの configuration cache が混ざらないよう、configuration cache は無効にしている。
- `--no-daemon` にして、ランナーが終了させたプロセスツリーだけが残るようにしている。正常終了時はブリッジ経由でクライアント／サーバーを止め、応答しない場合だけ `ProcessHandle.descendants()` で子（Gradle / Minecraft）を止める。
- `runClient` はクライアントと統合サーバーの両 Mod をロードする。`server: integrated` では統合サーバーのブリッジを使う。
- 専用サーバーでは `gradlew.bat --no-daemon --no-configuration-cache --console=plain -Pmce2eServerGameDir=<profile/server> [-Pmce2eBonusChest=true] :packages:agent-server:runServer` を起動する。クライアントには `-Pmce2eQuickPlayMultiplayer=127.0.0.1:<minecraftServerPort>` を渡す。
- どちらの方式でも `server: dedicated` はクライアントとサーバーを別プロセスで起動する。ランナーが `server.properties` と `eula.txt` を生成する。
- 専用サーバーでは、サーバーのブリッジ起動後にクライアントを `--quickPlayMultiplayer 127.0.0.1:<minecraftServerPort>` で接続する。終了時はクライアントへ `/quit`、サーバーへ `stop` コマンドを送り、クライアント→サーバーの順に正常停止する。
- 単一実行は 1 回で 1 シナリオ。suite は区間ごとに起動して複数シナリオを順次実行する。既定では実行ごとに `<repo>/profile/runs/<run-id>`、`<repo>/artifacts/runs/<run-id>`、空きポート（統合は 2 つ、専用はブリッジ 2 つ + Minecraft サーバー 1 つ）を使うため、既定設定のまま並列実行できる。`--profile-dir` / `--artifacts-dir` を明示した場合は衝突しないパスを指定する。
- snapshot はシナリオの隣で共有される。並列実行では読み取り専用の比較だけを行い、`--update-snapshots` を並列に実行しない。
- クライアントは自動テスト中の OS マウス入力による干渉を避けるため、マウスグラブを解放し、`pauseOnLostFocus` を実行時に false にする。メニュー画面の撮影時はカーソルを非 UI 位置へ移動する。headless ではさらに `MouseHandler` のグラブ／解放と撮影時のワープを抑止し、SDL のマウスグラブ／相対モードを tick ごとに解除する。
- HUD の書き換えは fixture の `hudStabilize` で制御する。
- `timings.json` の `launchMode` は `direct` または `gradle`。JVM 起動・Mod 初期化・ブリッジ開始時刻は各子プロセスの起動要求が基準。
- 統合サーバーでは、`source=template` / `source=existing` は `--quickPlaySingleplayer <worldName>` でワールドに直接入り、`source=new` はタイトル画面で `/world/create` を呼び出す。専用サーバーではクライアントを `--quickPlayMultiplayer 127.0.0.1:<minecraftServerPort>` で接続し、`source=new` はサーバー側の `server.properties` で生成する。
- ランナーは Java 25 が必要。Windows 11 で検証済み（Linux / macOS は未検証）。

### 起動前の確認

直接起動は前回のビルドを再利用する。ソース、Gradle 設定、起動引数、依存 jar のサイズ・更新日時などを照合し、古い可能性がある場合は標準エラーに `[WARN] stale` または `[WARN] possibly stale` を出す。警告が出た結果は変更後の検証に使わず、再ビルドして再実行する。同時実行中のプロセスが読み込むクラスを壊さないよう、自動再ビルドは行わない。[検出範囲と限界](docs/stage9/stale.md)

### 配布用 jar での起動

Windows x64、PowerShell 7.4 以上、Java 25 で、リポジトリルートから次を実行する。初回は公式 NeoForge インストーラと依存ライブラリをダウンロードする。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
.\scripts\stage9\prepare-production.ps1
java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario/examples/title-smoke.json --headless `
  --production-client artifacts/production9/client.args
```

ランナーはプロファイルの `client/mods/` に両 Mod の jar をコピーし、NeoForge の配布用クライアントを起動する。DevLaunch や Mod のクラスディレクトリを使わない。アセットのみ開発環境のキャッシュを再利用する。指定ファイルは Java の起動オプションを含むため、自分で生成したものだけを使う。公式ランチャーの GUI、アカウント認証、オンライン接続は検証しない。専用サーバー側は従来の直接起動になる。[配布版の準備と確認](docs/stage9/prod.md)

### 環境変数でポートとトークンを渡す

ランナーは空き loopback ポート（統合はブリッジ 2 つ、専用はブリッジ 2 つ + Minecraft サーバー 1 つ）とランダムトークンを生成し、子プロセスの環境変数に設定する。

| ブリッジ | ポート | トークン |
| --- | --- | --- |
| client | `MCE2E_CLIENT_PORT` | `MCE2E_CLIENT_TOKEN` |
| server | `MCE2E_SERVER_PORT` | `MCE2E_SERVER_TOKEN` |

クライアント／統合サーバーはこの環境変数を読み、発見用ファイル（`<profile>/client/mce2e-client.json`、`mce2e-server.json`）を書く。専用サーバーは `<profile>/server/mce2e-server.json` を書く。ランナーは発見用ファイルの `side` / `host` / `port` / `token` / `protocolVersion` が期待値と一致することを確認し、`/health` が期待する side と protocol version を返すまで待つ。

この経路は統合サーバー／専用サーバーの実プロセスで検証済み。`artifacts/runs/<run-id>/<scenario>/bridge.json` に生成ポートと照合結果を保存する（トークンは出力しない）:

```json
{
  "serverMode": "dedicated",
  "clientPort": 54371,
  "serverPort": 54372,
  "minecraftServerPort": 54373,
  "clientDiscoveryMatchedExpected": true,
  "serverDiscoveryMatchedExpected": true,
  "token": "<redacted>"
}
```

### 待機・タイムアウト・診断

- 固定 sleep ではなく、200ms 間隔の条件ポーリングで画面名・state・要素の出現を待つ。タイトル撮影は `titleFadeComplete: true`、ワールド撮影は `chunksLoaded` / `sectionQueueEmpty` / `playerSectionCompiled` / `firstPersonSettled` / `notificationsClear` を待つ。`firstPersonSettled` には HUD の選択アイテム名ツールチップが消えていることも含まれる。
- タイムアウト時は失敗メッセージに加えて、現在の画面、クライアント state、サーバー state、直近のクライアントログ（専用サーバーではサーバーログも）を標準エラーと `diagnostics.json` に出す。
- 起動待ちでクライアントプロセスが終了した場合は、終了コードとログ末尾を報告する。
- ステップは最初の失敗で停止し、後続ステップは実行しない。
- 失敗時はクライアント／サーバーを停止する前に state / screen / screenshot / diagnostics を収集し、停止後に両方のログをコピーする。停止はクライアント→サーバーの順。

### 成果物とレポート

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
| `client.log` / `client-gradle.log` | 失敗時 | クライアントの Minecraft ログと Gradle 出力 |
| `server.log` / `server-gradle.log` | 失敗時（専用サーバー） | 専用サーバーの Minecraft ログと Gradle 出力 |

suite の共通情報と区間別成果物は [suite 実行](#suite-実行) を参照。

`artifacts/`、`profile/`、発見用ファイル（`mce2e-client.json` / `mce2e-server.json`）は `.gitignore` 対象。シナリオの `*-snapshots/` はコミット対象。失敗時の証拠画像は `artifacts/` にのみ保存し、`docs/` には置かない。

## シナリオ

### 形式

シナリオは **JSON** にした。理由:

- `protocol` が既に Gson を使っており、追加依存なしでパースできる。
- モデル・パーサ・バリデーション・単体テストを分離しやすい。
- ステップごとのフィールドと既定値を明示でき、未知の action や不正な値を読み込み時に拒否できる。
- 独自 DSL / YAML を増やさず、標準的な JSON ツールで差分確認できる。

シナリオのトップレベルに任意の `fixture` を書ける。相対パスはリポジトリルート基準。省略した場合はフィクスチャを適用せず、タイトル画面から始まる。

トップレベルに任意の `server` も書ける。`integrated`（既定）または `dedicated`。`dedicated` はフィクスチャ必須で、ランナーが専用サーバーとクライアントを起動する。

```json
{
  "name": "title-smoke",
  "fixture": "packages/scenario/fixtures/new-normal.json",
  "steps": [
    {
      "action": "waitForState",
      "client": { "playerX": 7.5, "playerY": 100.0, "pitch": 90.0, "chunksLoaded": true, "firstPersonSettled": true, "notificationsClear": true },
      "server": { "seed": 1234567890, "generateStructures": true, "bonusChest": false, "difficulty": "normal", "tickFrozen": true },
      "timeoutMs": 30000
    },
    {
      "action": "expectScreenshot",
      "name": "world",
      "settleFrames": 2,
      "freezePanorama": false
    }
  ]
}
```

`fixture` があるシナリオは、ステップ実行前にフィクスチャの準備・ワールド作成／コピー・実行時オプション適用・適用結果の state 検証を行う。サンプルは `packages/scenario/examples/title-smoke.json`（新規生成・統合サーバー）、`packages/scenario/examples/fixture-template-void.json`（テンプレート・統合サーバー）、`packages/scenario/examples/dedicated-title-smoke.json`（新規生成・専用サーバー）、`packages/scenario/examples/title-screen.json`（フィクスチャなし）、`packages/scenario/examples/regenerate-void-template.json`（テンプレート再生成）にある。suite 用に `title-smoke-state.json`、`dedicated-title-smoke-state.json`、`title-smoke-suite.json`、`dedicated-title-smoke-suite.json` も置いている。

### ステップ一覧

| action | 必須／任意フィールド | 内容 |
| --- | --- | --- |
| `waitForScreen` | `screen`, 任意 `timeoutMs`（30000） | クライアント state の `screen` が一致するまで待つ |
| `waitForState` | `client` / `server` の少なくとも一方, 任意 `timeoutMs`（30000） | state の部分一致（subset）を待つ。期待値 `null` は missing / null の両方に一致 |
| `waitForSemantic` / `assertSemantic` / `clickSemantic` | `id`、任意 `expect` / `timeoutMs`（10000） | 意味情報を待機 / 即時照合 / 照合後クリック |
| `record` | `mode`: `start` / `frames` / `ticks` / `stop`、任意 `timeoutMs`（60000） | 録画開始 / 指定枚数の取り込み / tick ごとの同期収録 / AVI 確定 |
| `operate` | `id`, `op`, 操作により `amount` / `target` | 仮想要素の操作。拒否の検証には `expect` を指定 |
| `inspect` | 整数 `x`, `y`, `z`、任意 `expect` / `timeoutMs` | サーバーの公開値または保存 NBTの部分一致を待つ |
| `waitForInferred` / `assertInferred` / `clickInferred` / `hover` | `kind`, `slot`, `labelKey`, `text`, `id`, `path`, `x` と `y` など。任意 `expect`, `timeoutMs` | 要素の待機 / 即時照合 / クリック / マウス移動 |
| `assertServer` | `target`, 対象に応じた引数、任意 `player`, `dimension`（player 対象以外）, `maxBytes`, `maxDepth`, `maxNodes`, `expect`, `timeoutMs` | `/read` の応答が一致するまで待機 |
| `waitForElement` | selector, 任意 `timeoutMs`（30000） | `/screen` に要素が現れ、enabled になるまで待つ |
| `click` | selector, 任意 `timeoutMs`（10000） | 要素を待ってから `/click` を呼ぶ |
| `type` | selector, `text`, 任意 `timeoutMs`（10000） | テキスト入力欄を待ってから `/text` を呼ぶ。`text` は空文字可 |
| `key` / `mouse` | `key` / `button`、任意 `mode`, `ticks`（長押し時は必須） | 画面または HUD へ入力 |
| `markEvents` | 任意 `side` | 操作前の最新連番を保存 |
| `waitForEvent` / `assertEvent` | `type`、任意 `side` / `after` / `expect` / `timeoutMs` | イベントを待機 / 即時照合 |
| `goto` | 整数 `x` / `y` / `z`、任意 `expect` / `timeoutMs` | 陸上を歩き、サーバーで着地を確認 |
| `look` / `move` / `interact` / `place` / `dig` / `attack` / `give` / `teleport` | 下表の引数、任意 `expect` | ワールドを操作し、応答を検査 |
| `observe` | `target` と必要な引数、任意 `expect` | ブロック、個体、手持ちの状態を待つ |
| `waitFrames` / `bench` | `frames` | 描画の完了を待つ／描画間隔を測る |
| `logs` | 任意 `level`, `mod`, `limit`, `raw` | クライアントログを抽出する |
| `command` | `command`, 任意 `timeoutMs`（15000）, `allowFailure`（false） | サーバーブリッジを待ってから `/command` を呼ぶ |
| `assertState` | `client` / `server` の少なくとも一方 | 現在の state を即時検査する。不一致なら失敗 |
| `expectScreenshot` | `name`, `settleFrames`, `freezePanorama`, 任意 `channelThreshold`（8）, `maxDiffPixelRatio`（0.001）, `region`, `masks` | 撮影して snapshot と比較する。`settleFrames` は 0〜120 |

- `timeoutMs` は 1 以上。`timeoutMs` を省略した場合の既定値は上表のとおり。
- `expectScreenshot` の `settleFrames` と `freezePanorama` は省略不可（シナリオ側で明示する）。
- 未知の `action` は読み込みエラー。未知のフィールドは無視する。
- `assertState` / `waitForState` の `client` / `server` は JSON オブジェクト。部分一致で、配列は長さも一致している必要がある。数値は値で比較する。

### ワールド操作と応答

[統合](packages/scenario/examples/gameplay-integrated.json) と [専用](packages/scenario/examples/gameplay-dedicated.json) の例は同じ操作列を使う。操作用フィクスチャは `tickFreeze: false` とする。プレイヤーの移動や攻撃の結果はゲームの更新に依存するため、描画だけ進んでも成立しない。

```json
[
  {"action":"look","yaw":0,"pitch":0},
  {"action":"move","direction":"back","distance":1},
  {"action":"give","item":"minecraft:stone","count":2,"slot":0},
  {"action":"give","item":"minecraft:dirt","slot":0,"expect":{"success":false,"reason":"slot_occupied"}}
]
```

クライアントの `POST /gameplay` に `action` と引数を送る。ランナーは `expect` を送信せず、応答の `data` と部分一致で照合する。`success` の期待値は既定で `true`。拒否を確認する場合は例のように `false` と理由を指定する。入力形式や認証に問題がある場合は通常の HTTP エラーになる。

```json
{"ok":true,"data":{"success":false,"reason":"slot_occupied"}}
```

| 操作 | 主な引数 | 判定 |
| --- | --- | --- |
| `look` | `yaw`, `pitch` | 適用後の角度を読み直す。上下は −90〜90 度 |
| `move` | `direction`: `forward` / `back` / `left` / `right`、`distance` または `ticks` | 開始時の向きに沿った実移動量を測る。距離は正の有限値。1～400 tick、距離だけなら `ceil(distance × 6)` を 60～400 に収める。未達は `distance_not_reached`。経路探索はしない |
| `place` | 設置先 `x,y,z`、支持面 `face`、任意 `block` | メインハンドのブロックを設置し、対象セルの ID を確認 |
| `dig` | `x,y,z`、任意 `face` | 破壊後の空気を確認。連続採掘は最大 400 tick |
| `interact` | `target: block` と座標、または `target: entity` と `entity` / `entityId` | 右クリックをゲームが受け付けた後、対象を読み直す。目的の変化は `observe` で検査する |
| `attack` | 種類 `entity` または個体 `entityId` | 体力減少または死亡を最大 30 tick 待つ。最大ダメージを検査する場合は攻撃前にサーバーの `players[].attackReady` が true になるまで待つ |
| `give` | `item`、任意 `count`, `slot` | サーバーで所持品を更新する。別のアイテムが入ったスロットは拒否 |
| `teleport` | `x,y,z`、任意 `yaw`, `pitch` | サーバーで同じディメンション内に移動し、移動後の座標を返す |

操作は再送しない。`POST /observe` だけは期待した状態になるまでランナーが再取得する。ブロックの `properties` は文字列。例ではレバーの切替を観測し、設置・採掘をサーバーの `execute if block` でも照合する。クライアントの予測状態だけではサーバー上の確定を保証できない。`give` と `teleport` はランナーが設定したローカルのサーバーブリッジに中継し、接続プレイヤーが 1 人の場合だけ実行する。外部のサーバーを操作する仕組みではない。

`observe` の `target: hand` でクライアントの手持ち（`item`, `count`）が同期するまで待てる。サバイバルでの採掘、牛の搾乳、キーによるインベントリ表示は [survival-dig](packages/scenario/examples/survival-dig.json) を参照。

[操作の詳細](docs/stage9/play.md)・[サーバー操作](docs/stage9/server.md)

### 入力とフレーム観測

- `key` は `mode: press`（既定）/ `release` / `hold`、`mouse` はこれらに加え `click`（既定）と GUI の `drag`（経路 `points` 必須）に対応する。`hold` は `ticks: 1..400` を指定し、解放後に応答する。GUI のマウスには GUI 座標 `x,y`、HUD には照準を使う。`button` は `left` / `right` / `middle`。HUD のキーは `KeyboardHandler`、マウスは OS のグラブを避けるため `KeyMapping` の経路を使う。`handled` は入力受付であり、結果は画面や対象の状態で確認する。[入力の例と制限](docs/stage9/input.md)
- `waitFrames` は `RenderFrameEvent.Post` の回数で待つ。`bench` は最初の描画を起点に次の `frames` 回の間隔を測り、平均、最小、最大、p95（ms）と FPS を返す。どちらも `frames: 1..10000`。ゲーム tick や GPU 単体の処理時間とは異なる。
- `logs` はクライアントログ末尾 1 MiB から `level` 以上、`mod` に該当する最新 `limit` 件（既定 40、最大 4096）を取り出す。`raw:true`（`drive logs --raw`）でマスクと行の短縮を解除できる。秘密やパスが残り得るので、結果をそのまま共有しない。自動診断は従来どおりマスクする。Mod のクラス名、ロガー名、マーカーで照合するため、共有ロガーでは帰属を断定できない。失敗時は取得可能な WARN 以上を `diagnostics.json` の `clientLogs` に記録する。[観測 API の仕様](docs/stage9/observe.md)
- 新しい操作の `timeoutMs` は原則 10000 ms（`key` の拡張操作・`mouse`・`move`・`dig` は 30000 ms、`goto` は 15000 ms、`record` は 60000 ms）、上限 120000。ゲーム側にも個別の上限がある。ステップごとの応答は `result.json` の `steps[].details.result` に残す。

### 要素 selector

`path` / `label` / `labelKey` のうち **ちょうど 1 つ** を指定する。空文字・空白のみはエラー。

- `path`: UI ツリーのパス（例: `screen/0/1`）。`/screen` の最新ツリーに対して解決する。
- `label`: 表示文字列と完全一致。
- `labelKey`: 翻訳キー（例: `menu.singleplayer`）。表示言語に依存しない。
- ルート画面自身は `label` / `labelKey` の一致対象から除外する（画面タイトルとボタンが同じキーを持つ場合の曖昧一致を避けるため）。
- 複数一致した場合は失敗し、該当 path を報告する。ラベルと EditBox が同じキーを持つ場合があるため、必要なら `path` を使う（サンプルの seed 入力は `path: screen/6`）。

### snapshot

- 保存先: シナリオファイルと同じディレクトリの `<scenario-basename>-snapshots/`。
- ファイル名: `<name>.png`。`name` は `[A-Za-z0-9._-]+`、`.` / `..` 不可。
- 基準画像は `title-mask`（変動部分を除いたロゴ周辺の配置）と `title-smoke`（石の足場を背景にした一人称 HUD の見た目）の 2 枚だけを管理する。
- `expectScreenshot` の `region` は比較する矩形、`masks` は除外矩形の配列。矩形は左上を原点とする PNG の画素単位で `{"x":0,"y":0,"width":320,"height":180}` のように指定する。GUI 座標とは異なる。範囲外・空の矩形、全画素の除外はエラー。省略時は画像全体を比較する。[領域比較の例](docs/stage9/mask.md)
- `--update-snapshots` で作成・上書き。snapshot が無い場合は、フラグなしでは失敗する。並列実行中に `--update-snapshots` を使わない。
- 比較は `SnapshotDiff`。既定は `channelThreshold = 8`、`maxDiffPixelRatio = 0.001`（0.1%）。
- 不一致時は actual を `screenshot.png`、差分画像を `diff.png` として `artifacts/runs/<run-id>/<scenario>/` に保存する。
- 画像サイズが異なる場合は不一致。`match` は `diffPixelRatio <= maxDiffPixelRatio` で決まる。
- サンプルの `settleFrames` は 2。タイトルは `titleFadeComplete: true`、ワールドはチャンク／セクション readiness、一人称の構え、通知クリアを条件待ちしてから撮影する。`settleFrames` は残りのフレーム差を吸収するためだけに使う。vignette の時間依存を消すため、補正 ON の fixture 準備時に `Hud.vignetteBrightness` を最終値へ即時設定している。

### サンプルシナリオの内容

`packages/scenario/examples/title-smoke.json` は `fixtures/new-normal.json` を使う:

1. 新規ワールドを seed `1234567890`、normal、構造物あり、ボーナスチェストなし、Survival、Normal、チートありで作成する
2. セットアップコマンドで固定位置に石プラットフォームを作り、実行時オプションで gamerule・時刻・天候・tick 固定・スポーン地点・プレイヤー位置/回転/体力/空腹/インベントリを設定する
3. シナリオは seed・難易度・ゲームモード・gamerule・スポーン地点・プレイヤー state を確認し、一人称の構えと通知クリアを待つ
4. ワールド内 HUD を撮影する（`settleFrames: 2`）

`packages/scenario/examples/title-screen.json` はタイトルのフェード完了と `menu.options` の操作可能性、未入場の状態を確認する。

`fixture-template-void` と `dedicated-title-smoke` はワールド設定とプレイヤーの状態を待ち、`world_enter` のディメンションと足元の石を検証する。

`packages/scenario/examples/regenerate-void-template.json` は `fixtures/new-void.json` で Void ワールドを作成し、セットアップコマンドで足場を作る。`--template-output void` を付けて実行すると、`fixtures/templates/void/` を再生成できる。

ワールド撮影は、seed 固定だけでは消えないチャンク端の描画タイミング差を避けるため、**固定プラットフォームを真下に見下ろす構図**にしている。あわせて profile で描画距離・チャンクフェード・FPS を固定する（下記）。

## ワールドフィクスチャ

フィクスチャは「ワールドの生成条件」と「実行時の初期状態」を JSON で定義する。置き場所は `packages/scenario/fixtures/`、シナリオからは `fixture` で参照する。パース・バリデーションは `scenario` モジュール、準備・生成依頼・検証は `runner-cli`、実行時オプションの適用は `agent-server` の `POST /fixture/apply` が行う。

### HUD の補正と待機

fixture JSON のルートに `"hudStabilize": false` を指定すると、次の 2 件の書き換えを行わない。省略時は `true`。文字列や `null` は指定できない。

- `POST /toasts/clear` はレシピなどのトーストを消す。OFF では自然に消えるのを待つため、通知が続くとタイムアウトし得る。
- `POST /hud/vignette/settle` は現在の明るさから求めた収束値を `Hud.vignetteBrightness` に設定する。OFF では撮影時刻によって画面周辺の濃さが変わり、画像比較が不安定になり得る。

補正は `/fixture/apply` の適用時だけ行う。選択アイテム名の消滅待ち（`firstPersonSettled`）と通知がないことの確認（`notificationsClear`）は状態を読むだけなので OFF でも続ける。`fixture.json` の `hudCalls` は呼び出した API と応答を記録し、OFF なら `{}` になる。

### source

| source | 内容 |
| --- | --- |
| `new` | 統合サーバーでは `WorldOpenFlows.createFreshLevel` で新規生成する。専用サーバーでは `server.properties` から生成する。`generation` が必須 |
| `template` | 統合サーバーでは `profile/runs/<run-id>/client/saves/<worldName>` にコピーして quick play singleplayer で入る。専用サーバーでは `profile/runs/<run-id>/server/<worldName>` にコピーして quick play multiplayer で接続する |
| `existing` | `existingWorld` をプロファイル／サーバーのワールドとしてコピーし、実行後に変更をコピーバックする。`acknowledgeDestructive: true` が必須 |

- `worldName` はセーブフォルダ名。`[A-Za-z0-9._-]+` のみ。
- `template` はテンプレート名。`[A-Za-z0-9._-]+` のみ。
- `existingWorld` はリポジトリルート基準の相対パスまたは絶対パス。`level.dat` を含むワールドディレクトリであること。
- `existing` は破壊的変更が元のワールドに残る。コピーイン／コピーバック方式のため、正常終了後に変更が書き戻される。準備時にバックアップ（`<existingWorld>.mce2e-backup`）とジャーナル（`<existingWorld>.mce2e-journal.json`）を作り、コピーバック中のクラッシュでは次回の準備時にバックアップから元ワールドを復元する。実行中のクラッシュでは元ワールドは変更されず、プロファイル側の変更は `<existingWorld>.mce2e-recovery-<timestamp>-<suffix>` に退避される。同じ既存ワールドを並列実行しない。
- `template` は読み取り専用。テンプレート本体は変更しない。
- 統合の `source=new` はタイトル画面の準備後、クライアントのゲームスレッドで `WorldOpenFlows.createFreshLevel` に設定とレジストリから得たプリセットを渡す。画面のクリック、英語ラベル、ウィジェットの順序には依存しない。既存の保存先は上書きしない。生成失敗時は新しい profile で再実行する。
- `level.dat` の手書きは保存形式やレジストリ解決を再実装する必要があり、一時専用サーバー経由では別 JVM の起動とコピーが増える。ゲーム自身の生成 API なら両方を避けられる。ただし Minecraft の更新時は API とプリセットの互換性を再確認する。
- 専用サーバーの `source=new` は `CreateWorldScreen` を使わず、`server.properties` の `level-seed` / `level-type` / `generator-settings` / `generate-structures` と `--bonusChest` で生成する。
- 専用サーバーの `template` / `existing` は、サーバーのゲームディレクトリの `level-name` にワールドをコピーしてから起動する。
- `--template-output <name>` は `source=new` のときだけ指定できる。成功時に生成したワールドを `packages/scenario/fixtures/templates/<name>/` に保存する。

### 専用サーバーでのフィクスチャ

`server: dedicated` では、ランナーが `profile/runs/<run-id>/server/` に `eula.txt` と `server.properties` を生成する。

- `eula.txt` は `eula=true`。オンライン認証を無効化するため `online-mode=false`、`enforce-secure-profile=false`、`white-list=false`、`max-players=4`、`server-ip=127.0.0.1`。
- `server-port` は実行ごとの空きポート。ブリッジのポートとは別に 1 つ使う。
- `level-name` はフィクスチャの `worldName`。
- `source=new` の生成設定: `level-seed`、`level-type`、`generator-settings`、`generate-structures`。`worldType` は `normal` → `minecraft:normal`、`flat` → `minecraft:flat`、`void` → `minecraft:flat` + `minecraft:the_void` の generator-settings、`large_biomes` → `minecraft:large_biomes`、`amplified` → `minecraft:amplified`。
- `bonusChest` は `server.properties` に項目がないため、サーバー に `--bonusChest` を渡す。
- `gamemode` / `difficulty` / `hardcore` は生成時に設定し、`allowCommands` などは `/fixture/apply` でも適用する。
- `source=template` / `source=existing` は `profile/runs/<run-id>/server/<worldName>` にコピーしてからサーバーを起動する。
- EULA とオフラインモードは開発環境向けの設定。本番運用向けではない。

### generation（source=new のみ）

| フィールド | 必須 | 内容 |
| --- | --- | --- |
| `seed` | はい | 整数（long） |
| `worldType` | はい | `normal` / `flat` / `void` / `large_biomes` / `amplified` |
| `structures` | はい | 構造物生成の ON/OFF |
| `bonusChest` | はい | ボーナスチェストの ON/OFF |
| `gameMode` | はい | `survival` / `creative` / `hardcore` / `adventure` / `spectator` |
| `difficulty` | はい | `peaceful` / `easy` / `normal` / `hard` |
| `allowCheats` | はい | チート（コマンド）許可 |

- 統合の `void` は Flat の生成器を空気 1 層、バイオーム `minecraft:the_void` に差し替える。
- `hardcore` は Survival、難易度 Hard で作成する。
- 統合の `adventure` / `spectator` は作成時から指定したゲームモードを使う。
- `template` / `existing` はワールド側の生成設定を引き継ぐ。`generation` は書かない。

### runtime（任意）

| フィールド | 内容 |
| --- | --- |
| `gamerules` | オブジェクト。キーは 26.4.1 の gamerule ID（例: `advance_time`, `advance_weather`, `spawn_mobs`, `keep_inventory`, `mob_griefing`）。`minecraft:` は省略でき、Mod の名前空間も指定できる。同じ ID の二重指定は不可。値は文字列・数値・真偽値 |
| `commands` | 文字列配列。サーバーコンソールのコマンド。`spawnPoint` の後、プレイヤー teleport の前に実行する。足場作りなどに使う |
| `time` | 0〜2147483647 tick。1 日を超える値も指定可 |
| `weather` | `clear` / `rain` / `thunder` |
| `tickFreeze` | true で tick を固定 |
| `spawnPoint` | `{ "x": int, "y": int, "z": int, "yaw": number?, "pitch": number? }` |
| `difficulty` / `allowCommands` / `defaultGameMode` | 任意の上書き。主に `template` / `existing` 向け |
| `player` | 下記 |

`player` のフィールド:

| フィールド | 内容 |
| --- | --- |
| `position` | `{ "x": number, "y": number, "z": number }` |
| `rotation` | `{ "yaw": number, "pitch": number }` |
| `gameMode` | `survival` / `creative` / `adventure` / `spectator` |
| `health` | 0 より大きく 1024 以下。最大体力を超える値は最大体力に丸める |
| `food` | 0〜20 |
| `saturation` | 0 以上 |
| `inventory` | オブジェクト。スロット名 → `namespace:path [count]` |
| `selectedSlot` | 0〜8 |
| `clearInventory` | 省略時は `inventory` があれば true。true でインベントリを全消去してから設定する |

インベントリのスロット名: `hotbar.0`〜`hotbar.8`、`inventory.0`〜`inventory.26`、`armor.head` / `armor.chest` / `armor.legs` / `armor.feet`、`offhand`。アイテム文字列は `minecraft:stone 64` のように個数を空白区切りで書く。個数省略時は 1。

`server /state` の `inventory` は同じ形式で返すが、個数 1 は省略する。`fixture.json` には実際に送った `applyRequest` と適用後の `clientState` / `serverState` を保存する。

### 定義例

```json
{
  "name": "new-normal",
  "source": "new",
  "worldName": "mce2e-new-normal",
  "generation": {
    "seed": 1234567890,
    "worldType": "normal",
    "structures": true,
    "bonusChest": false,
    "gameMode": "survival",
    "difficulty": "normal",
    "allowCheats": true
  },
  "runtime": {
    "gamerules": {
      "advance_time": false,
      "advance_weather": false,
      "spawn_mobs": false,
      "keep_inventory": true
    },
    "commands": ["fill 3 99 -10 11 99 -1 minecraft:stone"],
    "time": 6000,
    "weather": "clear",
    "tickFreeze": true,
    "spawnPoint": { "x": 7, "y": 69, "z": -6 },
    "player": {
      "position": { "x": 7.5, "y": 100.0, "z": -5.5 },
      "rotation": { "yaw": 0.0, "pitch": 90.0 },
      "gameMode": "survival",
      "health": 20.0,
      "food": 20,
      "inventory": {
        "hotbar.0": "minecraft:stone 64",
        "hotbar.1": "minecraft:diamond_pickaxe"
      },
      "selectedSlot": 0
    }
  }
}
```

### Void テンプレートの作成・更新

`packages/scenario/fixtures/templates/void/` はコミット済みの Void ワールド。5×5 の石プラットフォームを y=99 に置き、スポーン地点を (2,100,2) にしている。メタ情報は `packages/scenario/fixtures/templates/void.json`。

再生成する手順:

```powershell
# 1. new-void フィクスチャで Void ワールドを作り、commands で足場を作る
# 2. 成功時に生成ワールドをテンプレートへ保存する
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\regenerate-void-template.json `
  --template-output void

# 3. テンプレートを使うサンプルで確認する
java -jar packages/runner-cli\build\libs\runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario\examples\fixture-template-void.json
```

保存時に `players`、`logs`、`crash-reports`、`session.lock` などはテンプレートから除外する。ワールド本体（`level.dat`、`dimensions/`、`data/`）と `commands` で作った足場が残る。

### データパック／リソースパック

フィクスチャの `runtime.dataPacks` と `runtime.resourcePacks` に、リポジトリ内のディレクトリまたは ZIP の相対パスを配列で指定する。ルートに `pack.mcmeta` が必要。新規の統合ワールドでは生成時に、専用サーバーでは `initial-enabled-packs` でデータパックを選択する。リソースパックは起動前に `options.txt` で選択する。

両側の `GET /packs` で実際の読み込みを確認し、要求した ID がなければステップ開始前に失敗する。`fixture.json` の `loadedPacks` が確認結果。既存ワールドに追加したデータパックも書き戻しの対象になる。[指定例・制約・検証方法](docs/stage9/pack.md)

## 再現性プロファイル

ランナーは区間ごとに対象の profile ディレクトリ を削除して再生成し、`profile.json` と `options.txt` を書く。`client/` をゲームディレクトリとして クライアント に渡すため、クライアントの `options.txt` も毎回リセットされる。専用サーバーでは `server/` をゲームディレクトリとして サーバー に渡し、`eula.txt` と `server.properties` を生成する。既定の run id は時刻とランダムサフィックスから自動生成する。

生成される主な値:

| 項目 | 値 | 理由 |
| --- | --- | --- |
| windowWidth / windowHeight | 1280 / 720 | クライアント の `--width` / `--height` で固定 |
| guiScale | 2 | 1280x720 で GUI 640x360 |
| language | `en_us` | 表示文字列を固定 |
| hideSplashTexts | true | スプラッシュテキストの伸縮アニメーションを消す |
| fullscreen | false | ウィンドウサイズを固定 |
| pauseOnLostFocus | false | フォーカス喪失で一時停止しない |
| tutorialStep | `none` | チュートリアル表示を抑える |
| onboardAccessibility | false | 初期ダイアログを出さない |
| panoramaScrollSpeed | 0.0 | タイトル画面のパノラマ回転を実行間で固定 |
| graphicsPreset | `custom` | FANCY プリセットによる renderDistance 等の上書きを防ぐ |
| renderDistance | 2 | ワールド撮影のチャンク端の揺れを抑える |
| simulationDistance | 5 | サーバー側の最小値に合わせる |
| chunkSectionFadeInTime | 0.0 | チャンクのフェードインを無効化 |
| maxFps | 30 | フレームタイミングを固定し、snapshot 比較を安定させる。タイトルは `titleFadeComplete`、ワールドはチャンク readiness を条件待ちするため、`settleFrames` に依存しない |

`options.txt` には `version:5141`（Minecraft 26.4.1 の options version）も書く。`profile/` は `.gitignore` 対象（実行ごとの profile は `profile/runs/<run-id>/`）。

ウィンドウサイズは クライアントの起動引数で固定する。Gradle 経由では `-Pmce2eWindowWidth` / `-Pmce2eWindowHeight` を渡す。`options.txt` の `overrideWidth` / `overrideHeight` は dev 起動では効かなかったため、引数を使う。

スクリーンショットのレスポンスヘッダー（protocol version、window width/height、gui scale、language）が profile と一致しない場合は、ランナーはそのステップを失敗にする。

### 撮影と再現性のための状態変更

| 場面 | 変更内容 |
| --- | --- |
| 起動時 | 上表のプロファイルとオプションを再生成し、指定したパックを有効化。フォーカス喪失時の一時停止を無効化 |
| フィクスチャ | 指定に応じてシード・難易度・ゲームモード・ゲームルール・時刻・天候・tick 凍結・スポーン地点・ブロック・プレイヤー位置、向き、体力、食料、所持品を設定。任意のセットアップコマンドも実行 |
| HUD 補正 ON | トーストを消し、周辺減光を即時収束。OFF でも通知や選択アイテム名が消えるまで状態を確認する |
| マウス | 通常時はグラブを毎 tick 解除。画面の撮影時は OS カーソルを左上に移す。headless 時は OS を動かさず `MouseHandler` 内の座標を (1, 1) に変更 |
| 操作中 | 移動キーや長押ししたキーを完了時に解放する。連続採掘中だけ照準に対する通常の攻撃処理を止め、指定位置への採掘を続ける |
| タイトル撮影 | `freezePanorama` が true の場合は回転を止める。撮影後に回転やマウス位置を元に戻さない |
| headless | 非表示・フォーカス不可・非フルスクリーンに設定し、マウスグラブと相対モード、音声、クリップボード、URL とダイアログを抑止。配布版では初期ウィンドウも無効化 |

フレーム待ちと状態照合、画像のマスク自体はゲーム状態を書き換えない。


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
  - Client: `<ゲームディレクトリ>/mce2e-client.json`
  - Server: `<ゲームディレクトリ>/mce2e-server.json`（シングルプレイの統合サーバーではクライアントのゲームディレクトリ）
- 発見用ファイルはトークンを含むため Git 管理対象外。通常停止時は、自分が書いたトークンと一致する場合だけ削除する。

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

主な HTTP ステータス: `400` 不正なリクエスト、`401` 認証失敗、`404` パス／要素なし、`405` メソッド不一致、`409` 画面なしなどの状態競合、`413` ボディ過大、`422` 要素指定・操作の意味エラー、`503` ゲームスレッドが受け付けない、`504` ゲームスレッドのタイムアウト、`500` 内部エラー。

例外として、`POST /screenshot` の成功レスポンスは JSON エンベロープではなく `image/png` のバイナリを直接返す。`/screenshot` のエラーは常に上記の JSON 形式。

### スレッド設計

- HTTP サーバーはブリッジごとにデーモン固定スレッド 2 本で動く。ゲームスレッドとは分離している。
- `/health` はゲーム状態を読まず HTTP スレッド上で応答する。
- ゲーム状態を読む／操作する処理は `MainThreadExecutor` でゲームスレッドに投入し、`CompletableFuture` で結果を待つ。
  - Client: `Minecraft.execute(Runnable)` でクライアントスレッドへ
  - Server: `MinecraftServer.execute(Runnable)` でサーバースレッドへ
- タイムアウトは Client 5 秒、Server 10 秒。超過時は `504 GAME_THREAD_TIMEOUT`。
- ゲームスレッドがタスクを拒否した場合は `503 GAME_THREAD_UNAVAILABLE`。操作内の例外はエラーとして返し、想定外の例外は `500 INTERNAL_ERROR` にする（詳細はゲームログのみ）。

## エンドポイント

### Client（`agent-client`）

| メソッド | パス | 内容 |
| --- | --- | --- |
| GET | `/health` | プロトコルバージョン、side、Mod 情報 |
| GET | `/state` | ワールドに入っているか、画面、プレイヤー、ディメンション、統合サーバー、オーバーレイ、プレイヤー位置・回転、チャンク／描画 readiness、タイトルフェード完了、一人称の構え完了、通知クリア |
| GET | `/screen` | 現在の画面の UI ツリー。画面がなければ `409 NO_SCREEN` |
| POST | `/semantic` | `id` で意味情報を取得。`op` があれば操作 |
| POST | `/infer` | 画面の要素一覧、または指定した要素の取得・ホバー・クリック |
| POST | `/record` | `mode` で録画開始・フレーム取得・終了を指示 |
| POST | `/click` | 要素を指定してクリック |
| POST | `/text` | テキスト入力欄の値を設定 |
| POST | `/key` / `/mouse` | GUI / HUD への入力 |
| POST | `/gameplay` / `/observe` | ワールド操作／対象の状態取得 |
| POST | `/events` | クライアントイベントの連番差分 |
| POST | `/goto` | 経路探索、歩行、サーバー側の到着確認 |
| POST | `/waitFrames` / `/bench` / `/logs` | 描画待ち、フレーム時間計測、ログ取得 |
| GET | `/packs` | 読み込んだリソースパックの ID |
| POST | `/screenshot` | 現在の画面／HUD を実描画で撮影し、PNG バイナリを返す |
| POST | `/world/create` | 未参加のタイトル画面で統合ワールドを新規生成。ゲームスレッドの上限は 120 秒 |
| POST | `/toasts/clear` / `/hud/vignette/settle` | 通知のクリア／周辺減光の即時収束 |

#### UI ツリーと要素の特定

`GET /screen` は `Screen.children()` を再帰的にたどったツリーを返す。ルートは画面自身で `path` は `screen`。子は `screen/0`、孫は `screen/0/1` のように、親からの 0 始まりのインデックスを `/` でつなぐ。

各ノードの主なフィールド: `path`, `type`, `kind`（`screen` / `button` / `text_input` / `slider` / `widget` / `container` / `element`）, `label`, `labelKey`, `labelType`（`translatable` / `literal` / `other`）, `x`, `y`, `width`, `height`, `enabled`, `visible`, `focused`, `value`（EditBox のみ）, `semantic`（Mod が登録した場合）, `children`。

`type` はネストクラスなら `Button$Plain` のように外側のクラス名を `$` でつないだ名前、匿名クラスなら `...$Anonymous` を付けた名前にする。

`path` は同じ画面スナップショット内で安定しているが、画面遷移やウィジェット追加・削除でインデックスは変わる。操作前に `/screen` を取り直して使うこと。`label` は表示中の言語での文字列（`Component.getString()`）と完全一致で照合する。

安定した識別子として、`Component` が翻訳コンテンツを持つ場合は翻訳キーを `labelKey` に入れる（例: `menu.singleplayer`）。`labelKey` は表示言語に依存しないが、同じキーを複数要素が使う場合があるため一意ではない。

`/click` と `/text` の要素指定は `path` / `label` / `labelKey` のうちどれか一方（両方またはなしは `400 INVALID_REQUEST`）。空文字・空白のみも `400 INVALID_REQUEST`。

- `path` が見つからない → `404 ELEMENT_NOT_FOUND`
- `label` / `labelKey` が 0 件 → `404 ELEMENT_NOT_FOUND`
- `label` / `labelKey` が複数件 → `422 AMBIGUOUS_TARGET`（`details.matches` に該当 `path` の一覧）
- 対象が無効／非表示 → `422 ELEMENT_DISABLED`
- クリック対象でない、またはクリックに反応しない → `422 NOT_CLICKABLE`
- テキスト入力欄でない → `422 NOT_TEXT_INPUT`

#### リクエスト例

```json
// POST /click
{ "labelKey": "menu.singleplayer" }
{ "path": "screen/0" }

// POST /text（値を置き換える）
{ "path": "screen/6", "text": "1234567890" }

// POST /key
{ "key": "escape" }
{ "key": "tab", "modifiers": ["shift"], "repeat": false }
```

`/key` の `key` は `escape`, `tab`, `enter`/`return`, `space`, `backspace`, `delete`, `up`, `down`, `left`, `right`, `home`, `end`, `page_up`/`pageup`, `page_down`/`pagedown`, `insert`, `a`-`z`, `0`-`9`, `shift`, `ctrl`, `alt`, `f1`, `f5` のほか、SDL がスキャンコードとキーコードを解決できる名前（例: `F8`）。`modifiers` は `shift`, `ctrl`/`control`, `alt`, `super`/`meta`。

`/click` は対象の中心座標で左クリックを合成する（`InputType.MOUSE` に切り替え、`mouseClicked` を呼ぶ）。画面が変わらなかった場合だけ、対象の祖先コンテナへフォーカスを伝播し、`mouseReleased` を行う。

#### `/state` の例

```json
{
  "ok": true,
  "data": {
    "inWorld": true,
    "screen": null,
    "screenTitle": null,
    "player": "Dev",
    "dimension": "minecraft:overworld",
    "integratedServer": true,
    "overlay": null,
    "playerX": 7.5,
    "playerY": 100.0,
    "playerZ": -5.5,
    "yaw": 0.0,
    "pitch": 90.0,
    "loadedChunks": 49,
    "maxChunks": 121,
    "renderDistance": 2,
    "expectedChunks": 25,
    "chunksLoaded": true,
    "sectionQueueEmpty": true,
    "playerSectionCompiled": true,
    "titleFadeComplete": true,
    "firstPersonSettled": true,
    "notificationsClear": true
  }
}
```

`screen` / `overlay` / `player` / `dimension` などは無い場合に省略される（`overlay` はローディング画面などがあるとクラス名）。`chunksLoaded` は読み込み済みチャンク数が `(2 * renderDistance + 1)^2` 以上かどうか。`sectionQueueEmpty` / `playerSectionCompiled` は描画待ちの補助条件。`titleFadeComplete` は `TitleScreen` のフェードが完了したかどうか（タイトル画面以外では true）。`firstPersonSettled` は一人称の持ち物／腕の構えアニメーションと攻撃クールダウンが落ち着いたかどうか。`notificationsClear` はレシピなどのトースト通知が表示待ち・キューを含めて空かどうか。

### Server（`agent-server`）

| メソッド | パス | 内容 |
| --- | --- | --- |
| GET | `/health` | プロトコルバージョン、side、Mod 情報 |
| GET | `/state` | tick、ディメンション、プレイヤー一覧、時刻、天候、seed、難易度、ゲームモード、gamerule、スポーン地点 |
| POST | `/gameplay` | プレイヤー 1 人に対する `give` / `teleport` / `position` |
| POST | `/inspect` | 指定座標の BlockEntity の公開値または保存 NBT を取得 |
| POST | `/read` | ワールド、プレイヤー、エンティティ、BlockEntity の状態を読み取り専用で取得 |
| POST | `/events` | サーバーイベントの連番差分 |
| GET | `/packs` | 読み込んだデータパックの ID |
| POST | `/command` | サーバーコンソールとしてコマンドを実行し、出力を返す |
| POST | `/fixture/apply` | フィクスチャの実行時オプションを適用する |
| POST | `/save` | `saveEverything` でワールドを保存する（統合サーバーには `save-all` が登録されないため） |

#### `/state` のフィールド

- `tick`: `MinecraftServer.getTickCount()`
- `dimension`: overworld のディメンション ID
- `dimensions`: サーバーが持つ全ディメンション ID
- `players`: `name`, `uuid`, `dimension`, `x`, `y`, `z`, `yaw`, `pitch`, `gameMode`, `health`, `food`, `saturation`, `selectedSlot`, `inventory` の配列
- `time`: `gameTime`（overworld のゲーム時間）, `dayTime`（overworld の時計時間）
- `weather`: `raining`, `thundering`, `rainLevel`, `thunderLevel`
- `seed`: overworld のワールド seed
- `generateStructures`, `bonusChest`: ワールド生成設定
- `difficulty`, `allowCommands`, `hardcore`, `defaultGameMode`, `tickFrozen`
- `gameRules`: gamerule ID → 現在値（文字列）
- `spawnPoint`: `x`, `y`, `z`, `yaw`, `pitch`

`inventory` の値は `namespace:path` または `namespace:path count`。個数 1 は省略する。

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

#### `/fixture/apply`

フィクスチャの `runtime` と同じ形の JSON を受け取る。`gamerules`、`commands`、`time`、`weather`、`spawnPoint`、`difficulty`、`allowCommands`、`defaultGameMode`、`player`、`tickFreeze` を適用する。`commands` は `spawnPoint` の後、プレイヤー teleport の前に実行する。`tickFreeze` は最後に適用する。

```json
{
  "gamerules": { "advance_time": false },
  "commands": ["fill 3 99 -10 11 99 -1 minecraft:stone"],
  "time": 6000,
  "weather": "clear",
  "tickFreeze": true,
  "spawnPoint": { "x": 7, "y": 69, "z": -6 },
  "player": { "position": { "x": 7.5, "y": 100.0, "z": -5.5 }, "rotation": { "yaw": 0.0, "pitch": 90.0 } }
}
```

`gamerule` / `time` / `weather` のコマンドが「すでにその値」と返した場合は成功として扱う。プレイヤーがオンラインでない場合は `409 NO_PLAYER`。

#### `/save`

統合サーバーでは `/save-all` が dedicated 専用のため登録されていない。ランナーはテンプレート保存・既存ワールド書き戻しの前にこのエンドポイントを呼ぶ。

## スクリーンショット撮影

### エンドポイントとレスポンス形式

`POST /screenshot`（Client のみ）。認証・loopback・エラー形式は既存ブリッジと共通。

リクエストボディ（省略可、`{}` 可）:

| フィールド | 既定 | 内容 |
| --- | --- | --- |
| `settleFrames` | 1 | 撮影前に待つフレーム数（0〜120） |
| `freezePanorama` | false | true のとき、タイトル画面のパノラマ回転を `Panorama.holdSpin()` で止めてから撮影する |

成功時は HTTP 200、`Content-Type: image/png` の PNG バイナリを直接返す。レスポンスヘッダーに撮影メタデータを付ける:

- `X-Mce2e-Protocol-Version`
- `X-Mce2e-Width`, `X-Mce2e-Height`
- `X-Mce2e-Window-Width`, `X-Mce2e-Window-Height`
- `X-Mce2e-Gui-Scale`, `X-Mce2e-Gui-Scaled-Width`, `X-Mce2e-Gui-Scaled-Height`
- `X-Mce2e-Language`
- `X-Mce2e-Screen`（画面クラス名、画面なしのときは `none`）
- `X-Mce2e-Sha256`（PNG バイト列の SHA-256、小文字 hex）
- `X-Mce2e-Captured-At`（UTC ISO-8601）
- `X-Mce2e-Settle-Frames`, `X-Mce2e-Freeze-Panorama`

バイナリを選んだ理由: base64 の 33% 増と JSON 全体のメモリコピーを避けられ、`curl -o` でそのままファイルにできるため。PNG が 16 MiB（`Protocol.MAX_SCREENSHOT_BYTES`）を超える場合は HTTP 422 `SCREENSHOT_TOO_LARGE`、15 秒（`Protocol.SCREENSHOT_TIMEOUT_MS`）以内に完了しない場合は `504 GAME_THREAD_TIMEOUT`、同時撮影は `409 SCREENSHOT_IN_PROGRESS`、その他の失敗は `500 SCREENSHOT_FAILED`。

### 撮影方式とタイミング

- 実描画の `gameRenderer.mainRenderTarget()` を Minecraft 標準の `Screenshot.takeScreenshot` で読み出す。LWJGL のスタブやダミー画像は使わない。
- 撮影はクライアント／レンダースレッドの `RenderFrameEvent.Post`（`GameRenderer.render()` の後、スワップチェーンへの blit の前）で行う。
- PNG エンコードは一時ファイル（リポジトリ外の OS 一時ディレクトリ）へ行い、読み出したら削除する。画像はレスポンスとともにメモリ上にだけ存在する。
- フレームの揺れ対策:
  - 撮影タイミングを `RenderFrameEvent.Post` に固定。
  - `settleFrames` で画面遷移直後のフレームを待てる。
  - タイトル画面は `freezePanorama: true` と profile の `panoramaScrollSpeed:0.0` でパノラマ回転を固定し、`hideSplashTexts:true` でスプラッシュテキストを消す。
  - ワールド内 HUD は `/command` で `/tick freeze`、`/time set 6000`、`/weather clear` などを実行し、プレイヤー位置・回転も固定する。
  - それでも GPU の丸め差などで 1 チャンネル差が出ることがあるため、snapshot diff はチャンネル閾値と許容ピクセル割合で判定する。

## snapshot diff

### 実装の場所

`protocol` モジュールの `dev.mce2e.protocol.snapshot.SnapshotDiff`（JDK の `ImageIO` / `BufferedImage` のみ、Minecraft 非依存）に比較ロジックを置き、単体テスト `SnapshotDiffTest`、CLI `SnapshotDiffMain`、Gradle タスク `:packages:protocol:snapshotDiff` を用意した。ランナーも同じユーティリティを使う。

### 比較方式と既定値

- 画像サイズが違う場合は即不一致（`match:false`, `sameDimensions:false`, `diffPixels = snapshot の全画素`, `diffPixelRatio = 1.0`, `maxChannelDelta = 255`）。
- 同じサイズなら指定領域からマスクを除いた画素を比較し、ARGB 各チャンネルの絶対差の最大値 `delta` を求める。
- `delta > channelThreshold` の画素を差分画素として数える。
- `diffPixelRatio = diffPixels / totalPixels`、`match = diffPixelRatio <= maxDiffPixelRatio`。
- `maxChannelDelta` は閾値以下でも含めた比較対象画素の最大チャンネル差。
- 既定値: `channelThreshold = 8`、`maxDiffPixelRatio = 0.001`（0.1%）。シナリオの `expectScreenshot` で上書きできる。
- 結果は JSON で `match`, `sameDimensions`, 各画像サイズ, `totalPixels`, `diffPixels`, `diffPixelRatio`, `maxChannelDelta`, 使用した閾値を返す。
- `--diff-out <path>` を指定すると差分画像（一致画素はグレースケール、差分画素は赤）を書き出す。出力先はリポジトリ外にする。
- CLI exit code: 0 一致、1 不一致、2 引数・読み込みエラー。

### 使い方

```powershell
.\gradlew.bat :packages:protocol:snapshotDiff --args="--snapshot [absolute-path]"
.\gradlew.bat :packages:protocol:snapshotDiff --args="--snapshot [absolute-path]"
```

`SnapshotDiffMain` は `--snapshot`、`--actual`、`--channel-threshold`、`--max-diff-ratio`、`--diff-out` を受け付ける。

## 命名対応表

| 旧 | 新 |
| --- | --- |
| golden | snapshot |
| `GoldenDiff` | `SnapshotDiff` |
| `GoldenDiffMain` | `SnapshotDiffMain` |
| `GoldenDiffTest` | `SnapshotDiffTest` |
| `:packages:protocol:goldenDiff` | `:packages:protocol:snapshotDiff` |
| `--golden` | `--snapshot` |
| `goldenSha256` / `goldenWidth` / `goldenHeight` | `snapshotSha256` / `snapshotWidth` / `snapshotHeight` |

- `agent-client` / `agent-server` / `protocol` は名称維持。
- 新規モジュールは `scenario` と `runner-cli`。
- シナリオの snapshot 保存先は `*-snapshots/`（Stage 5 からコミット対象）、更新フラグは `--update-snapshots`、失敗時成果物は `artifacts/runs/<run-id>/`、再現性プロファイルは `profile/runs/<run-id>/`。
- `docs/stage3/diff-*.json` のフィールドも snapshot 命名に更新した。

## curl / PowerShell の例（手動 runClient 用）

```powershell
$d = Get-Content packages/agent-client/run/mce2e-client.json -Raw | ConvertFrom-Json
$h = @{ Authorization = "Bearer $($d.token)" }
$base = "http://127.0.0.1:$($d.port)"

Invoke-RestMethod "$base/health" -Headers $h
Invoke-RestMethod "$base/state" -Headers $h
Invoke-RestMethod "$base/screen" -Headers $h
Invoke-RestMethod "$base/click" -Method Post -Headers $h -ContentType 'application/json' -Body '{"labelKey":"menu.singleplayer"}'
Invoke-RestMethod "$base/text" -Method Post -Headers $h -ContentType 'application/json' -Body '{"path":"screen/6","text":"1234567890"}'
Invoke-RestMethod "$base/key" -Method Post -Headers $h -ContentType 'application/json' -Body '{"key":"escape"}'

# PNG をリポジトリ外へ保存（メタ情報はレスポンスヘッダー）
Invoke-WebRequest "$base/screenshot" -Method Post -Headers $h -ContentType 'application/json' -Body '{"settleFrames":2,"freezePanorama":true}' -OutFile "$env:TEMP\shot.png"
```

```bash
D=packages/agent-client/run/mce2e-client.json
TOKEN=$(jq -r .token "$D")
PORT=$(jq -r .port "$D")
curl -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$PORT/state"
curl -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"labelKey":"menu.singleplayer"}' "http://127.0.0.1:$PORT/click"
curl -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"settleFrames":2,"freezePanorama":true}' -o /tmp/shot.png "http://127.0.0.1:$PORT/screenshot"
```

サーバーは `packages/agent-server/run/mce2e-server.json`（統合サーバーならクライアントのゲームディレクトリ）を読み、`/state` と `/command` を呼ぶ。

## セキュリティ境界と注意点

- 両ブリッジとも `127.0.0.1` にのみ bind する。ポートを外部公開したり、リバースプロキシで中継したりしない。
- トークンは発見用ファイルに平文で入る。リポジトリにコミットしない。ゲームの実行ディレクトリは信頼できる場所に置く。
- `/command` はサーバーコンソール（owner 権限）で任意のコマンドを実行できる。トークンを取得できるローカルプロセスはサーバーを完全に操作できると考える。
- 認証は `Authorization: Bearer` のみ。CORS ヘッダーは返さない。ブラウザからの利用は想定しない。
- リクエストボディは 1 MiB 上限。スクリーンショットのレスポンスは PNG で 16 MiB 上限。
- 失敗時のスクリーンショット PNG、差分画像、`artifacts/`、`profile/` は Git 管理外に置き、コミットしない。サンプルの snapshot は `packages/scenario/examples/*-snapshots/` にコミットし、`docs/` には画像を置かない。

## Stage 2 レビュー改善

- **空ラベル**: `/click`・`/text` で selector が空文字・空白のみの場合は `400 INVALID_REQUEST` にする。
- **安定識別子**: UI ツリーの各ノードに `labelKey`（`TranslatableContents` の翻訳キー）と `labelType`（`translatable` / `literal` / `other`）を追加した。
- **type 名**: ネストクラスなら `Button$Plain`、匿名クラスなら `...$Anonymous` を付ける。
- **protocol 単体テスト**: 認証・エラー形式・バイナリレスポンス・発見用ファイル・トークン生成・環境変数設定・メインスレッド実行・snapshot diff を Minecraft なしで検証する。

## 検証結果（2026-12-26）

### Stage 9 の検証

[実機・単体テストの結果と再現手順](docs/stage9/README.md) を参照。

### Stage 8 の検証（履歴）

[実測と結果一覧](docs/stage8/README.md) を参照。以下は各 Stage 当時の記録。

### Stage 7 の検証（履歴）

- `./gradlew build` と `./gradlew test` 成功。単体テスト 70 件成功（protocol 25、scenario 18、runner-cli 27）。
- 通常 `title-smoke`: exit 0、31,555 ms、snapshot 一致。headless `title-smoke`: exit 0、31,039 ms、snapshot 一致。fixture 準備は 16,205 ms → 12,448 ms。
- headless の既存サンプル: `fixture-template-void` と `title-screen` が exit 0、snapshot 一致。専用サーバーは `dedicated-title-smoke-suite`（2 シナリオ）が exit 0、snapshot 一致。
- suite（単独実行）: 統合 `title-smoke-suite` 2 シナリオ 32,400 ms、専用 `dedicated-title-smoke-suite` 2 シナリオ 45,479 ms。
- 並列 headless: 統合 suite と専用 suite を同時実行し、両方 exit 0（42,480 ms / 56,944 ms）。
- suite 失敗時: 既定は pass → fail → skip、`--continue-on-failure` は fail → pass。どちらも終了コード 1。
- headless fail-closed: `MCE2E_HEADLESS_FORCE_FAIL=1` でクライアントが例外終了し、ランナーは終了コード 1。`ClientState` は `headless=true`、`windowHidden=true`、`windowFocused=false`、`windowMouseGrabbed=false`、`windowMouseRelativeMode=false`、OpenAL は `OpenAL Soft on No Output`。
- `Window.show` 抑止、Mixin 適用マーカー、クリップボードの往復プローブ、ウィンドウの hidden／focus／mouse／fullscreen フラグを起動時に検証する。
- HUD 補正に合わせて `title-smoke`、`fixture-template-void`、`dedicated-title-smoke` の snapshot を再生成した。SHA-256 は `docs/stage7/snapshot-metadata.json`。
- 実レポートは `docs/stage7/` に保存している（画像・トークン・絶対パスなし）。詳細は `docs/stage7/README.md`。

### Stage 6 の検証

- `./gradlew build` と `./gradlew test` 成功。単体テスト 68 件成功（protocol 25、scenario 18、runner-cli 25）。
- 統合サーバーの既存サンプル: `title-smoke` 33,840 ms、`fixture-template-void` 29,451 ms、`title-screen` 22,374 ms。すべて exit 0、snapshot 一致（`diffPixels=0`）。
- 専用サーバーのサンプル `dedicated-title-smoke`: 48,401 ms、exit 0、snapshot 一致（`diffPixels=0`, `maxChannelDelta=0`）。`serverStartupMs=15,858`、`clientStartupMs=14,902`、`fixtureSetupMs=15,399`。
- 並列実行: 統合 `title-smoke` と専用 `dedicated-title-smoke` を同時実行し、両方 exit 0。wall time 63,311 ms、実行時間は重複。ポートは client 54913 / server 54914 と client 54915 / server 54916 / Minecraft 54917 で重複なし。
- 専用サーバーの追加確認: `template-void` 54,423 ms、`new-void` 53,870 ms、`existing` 42,680 ms、`new-normal`（`bonusChest=true`）45,457 ms で成功。
- 起動時間の内訳を `timings.json` に保存するようにした。統合サーバーは client 起動 15,949〜17,368 ms、fixture 適用 10,953〜16,205 ms、steps 319〜4,332 ms。専用サーバーは server 起動 15,858 ms、client 起動 14,902 ms、fixture 適用 15,399 ms、steps 327 ms。
- クライアント使い回し（1 クライアントで複数シナリオ）は Stage 7 で suite として実装した。同一 fixture・同一 server mode のシナリオを 1 回の起動で順次実行し、ワールド状態は共有する。fixture が異なる場合の自動再起動は行わない。
- `docs/` と README の絶対パスを除去した。ランナーも `result.json` / `junit.xml` / `fixture.json` / `diagnostics.json` / ログコピーを `ReportSanitizer` で相対パス化する。意図的な snapshot 不在で失敗させ、レポートに絶対パスが残らず JUnit XML が parse できることを確認した。
- 既存ワールドはバックアップとジャーナルで復旧可能にした。`prepared` / `persisting` / `complete` の状態を持ち、次回の準備時に自動復旧する。
- 新規生成は専用サーバーで `server.properties` を使うようにした。統合サーバーの `source=new` は CreateWorldScreen 自動操作を残している（`docs/stage6/README.md` に調査結果）。
- 実レポートは `docs/stage6/` に保存している（画像・トークンなし）。詳細は `docs/stage6/README.md`。

### Stage 5 の検証（履歴）

- `./gradlew build` と `./gradlew test` 成功。単体テスト 60 件成功（protocol 25、scenario 16、runner-cli 19）。
- 新規生成フィクスチャ `new-normal`（`title-smoke.json`）: exit 0。`seed=1234567890`, `generateStructures=true`, `bonusChest=false`, `difficulty=normal`, `defaultGameMode=survival`, `allowCommands=true`, `hardcore=false`, `tickFrozen=true`、gamerule、スポーン地点、プレイヤーの位置・回転・体力・空腹・インベントリを state で確認。snapshot は `match=true`, `diffPixels=0`, `maxChannelDelta=1`（99,614 bytes）。
- Void テンプレート（`fixture-template-void.json`）: exit 0。`seed=0`, `generateStructures=false`, `bonusChest=false`, `difficulty=normal`, `defaultGameMode=survival`, `allowCommands=true`, `tickFrozen=true` を確認。snapshot は `match=true`, `diffPixels=0`, `maxChannelDelta=3`（103,747 bytes）。
- タイトル画面（`title-screen.json`）: exit 0。snapshot は `match=true`, `diffPixels=0`, `maxChannelDelta=0`（1,033,835 bytes）。
- テンプレート再生成（`regenerate-void-template.json --template-output void`）: exit 0。`packages/scenario/fixtures/templates/void/` を更新し、`seed=0`, `generateStructures=false`, `bonusChest=false` を確認。
- 5 回反復: `title-smoke` 5/5（平均 37,977 ms）、`fixture-template-void` 5/5（平均 29,197 ms）、`title-screen` 5/5（平均 22,586 ms）。全 15 回で snapshot が一致した。
- 並列 2 本: `title-smoke` と `fixture-template-void` を同時実行し、両方 exit 0。wall time 42,863 ms、実行時間は重複し、client/server ポートと profile／artifacts は別だった（seed も 1234567890 と 0 で分離）。
- フレーク対策: 一人称の構え・攻撃クールダウン・レシピトーストの完了を `firstPersonSettled` / `notificationsClear` で待つ。メニュー画面の撮影前にカーソルを非 UI 位置へ移動する。並列実行では `--no-configuration-cache`、`pauseOnLostFocus` の実行時 false、マウスグラブ解放を使う。
- 実レポート／サンプルは `docs/stage5/` に保存している（画像・トークンなし）。詳細は `docs/stage5/README.md`。

### Stage 4 の検証（履歴）

- `./gradlew build :packages:runner-cli:runnerJar` 成功。単体テスト 49 件成功（protocol 25、scenario 8、runner-cli 16）。
- サンプルシナリオ `packages/scenario/examples/title-smoke.json` がランナー経由で完走（exit 0）。16 ステップ。
  - タイトル snapshot: `match:true`, `diffPixels:0`, `maxChannelDelta:0`, 1,033,835 bytes
  - ワールド snapshot: `match:true`, `diffPixels:0`, `maxChannelDelta:2`, 116,573 bytes
- サンプルの `bridge.json` で、生成ポート（例: client 54371 / server 54372）と発見用ファイルの照合結果が両方 `true` になることを確認した（実プロセス起動）。
- 意図的失敗（存在しない `labelKey` をクリック）: exit 1、`Timed out after 1500 ms waiting for element labelKey=mce2e.no.such.element`、`artifacts/failure-missing-element/` に screenshot / state / screen / diagnostics / ログ / JUnit XML。
- 意図的失敗（snapshot 不一致）: exit 1、`diffPixels=910421/921600`, `diffPixelRatio=0.9878700086805555`, `maxChannelDelta=237`、`artifacts/failure-snapshot-mismatch/` に screenshot / diff.png / state / screen / diagnostics / ログ / JUnit XML。
- 失敗時の JUnit XML は `tests=1 failures=1`。
- Stage 4 時点では検証画像・snapshot はリポジトリにコミットしていない（Stage 5 でサンプル snapshot をコミット対象に変更した）。

Stage 4 の実レポート／サンプルは `docs/stage4/` に保存している:

- `title-smoke-result.json`, `title-smoke-junit.xml`, `title-smoke-bridge.json`
- `snapshot-metadata.json`
- `failure-missing-element-result.json`, `failure-missing-element-junit.xml`
- `failure-snapshot-mismatch-result.json`, `failure-snapshot-mismatch-junit.xml`
- `failure-artifacts.json`
- `README.md`（サンプルの説明）

### Stage 3 の検証（履歴）

- `./gradlew test` 成功（`BridgeSettingsTest`, `MainThreadExecutorTest`, `BridgeHttpServerTest`, `SnapshotDiffTest`）。
- `./gradlew build` 成功。
- 固定プロファイル（1280x720, GUI scale 2, `en_us`, `hideSplashTexts:true`）で `runClient` を起動し、タイトル画面とワールド内 HUD の両方で `POST /screenshot` が PNG を返すことを確認した。
- タイトル画面を `freezePanorama:true` で 2 回撮影: どちらも 1,152,948 bytes、SHA-256 `22a12bd1172d8a0cfa5b07568a8f10e91aa5721b41f26b11bedebe0182e893c7`。diff は `match:true`, `diffPixels:0/921600`, `diffPixelRatio:0`, `maxChannelDelta:0`。
- ワールド内 HUD を `/tick freeze`・`/time set 6000`・`/weather clear` 後に 2 回撮影: 409,163 bytes / 407,888 bytes、SHA-256 `d163b600da8dac9fdbadd3e0b707d1891771a889298d3e3823baa14fa9d87c5a` / `f94fcf15fee55d09aa6c24d7862b2831e64293354849129b23d9b4735fe1221b`。diff は `match:true`, `diffPixels:0/921600`, `diffPixelRatio:0`, `maxChannelDelta:1`。
- タイトル画面から `Singleplayer` をクリックして `SelectWorldScreen` へ遷移させ、その画面を撮影（523,251 bytes、SHA-256 `3d9981f5fd9c4bbb0956eb2266a41f2eafa918446cb5e6213bb433f988a7e38b`）。タイトル画面との diff は `match:false`, `diffPixels:802515/921600`, `diffPixelRatio:0.8707845052083333`（87.08%）, `maxChannelDelta:255`。
- 空ラベルの `/click` と `/text` は `400 INVALID_REQUEST` を返すことを確認した。
- UI ツリーの `type` が `Button$Plain` のようになり、`labelKey` に `menu.singleplayer` などの翻訳キーが入ることを確認した。
- 検証画像はリポジトリ外（OS 一時ディレクトリ）に置き、リポジトリには画像を残していない。

Stage 3 のメタ情報は `docs/stage3/` に保存している（画像・トークンは含まない。diff JSON は snapshot 命名へ更新済み）:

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

- ランナーは統合サーバーと専用サーバーの両方を起動できる。専用サーバーは開発環境向けに `online-mode=false` と `eula=true` を自動設定する。
- 既定では実行ごとに profile・artifacts・ポートを分離するため並列実行できる。専用サーバーはブリッジ 2 つに加えて Minecraft サーバー用のポートを 1 つ使う。`--profile-dir` / `--artifacts-dir` を明示する場合は衝突しないパスを指定する。`--update-snapshots` の並列実行は不可。
- suite は連続する同一 fixture・同一 server mode の区間内だけ状態を共有する。実行ごとに別の run ID を使う。
- 統合の新規生成はゲーム内 API に依存する。専用の新規生成には `server.properties` を使う。
- `titleFadeComplete` / `firstPersonSettled` / `notificationsClear` は Minecraft 26.4.1 クライアント内部のフィールド（TitleScreen.fading、FirstPersonHandsAndItems の高さ、ToastManager のキュー）を reflection で読む。バージョン変更時は追従が必要。
- `source=existing` はコピーイン／コピーバック方式。準備時にバックアップとジャーナルを作り、コピーバック中のクラッシュは次回の準備時に復元する。実行中のクラッシュでは元ワールドを変更せず、プロファイル側の変更をリカバリディレクトリへ退避する。同じ既存ワールドを並列実行しない。
- パックの互換性はゲーム側で判定する。サンプルはパック ID とゲームルールを検査する。
- `--template-output` は `source=new` のフィクスチャ専用。テンプレートは `packages/scenario/fixtures/templates/<name>/` に保存される。
- ランナーは Java 25 を要求する。Windows 11 で検証済み。Linux / macOS は未検証。
- headless は SDL ウィンドウを生成して非表示・非フォーカス化する方式で、完全なオフスクリーン描画ではない。GPU / Vulkan が必要。`Window.show` の抑止と OS 連携の抑止は Minecraft 26.4.1 / NeoForge 26.4.1.5-beta のクラス・メソッドに依存する。javaagent や専用の仮想ディスプレイ分離は使っていないため、OS 全体のフォーカスや他プロセスへの影響を完全に遮断するものではない。
- 配布用 jar の起動は隔離したクライアントで検証する。公式アカウントでのログインは行わない。
- サンプルのワールド撮影は、チャンク端の描画タイミング差を避けるため、低ビューディスタンス・低 FPS・固定プラットフォームを見下ろす構図にしている。一般的なワールドの見た目を評価する用途ではない。
- snapshot 比較は矩形領域と除外マスクに対応する。テキストや画像の意味比較はない。
- `settleFrames` は 0〜120。サンプルは条件待ちの後に 2 フレームだけ待つ。
- HUD へのキー・マウス操作はゲーム内入力を使い、OS の物理デバイスは操作しない。`goto` の歩行経路探索や GUI の `mouse --mode drag` は使える。スクロールは登録された意味操作に限る。
- UI ツリーは `Screen.children()` のインタラクティブ要素が対象で、装飾用の描画要素は含まない。`labelKey` は翻訳コンテンツを持つ要素にのみ付き、リテラル文字列には付かない。`labelKey` は一意とは限らないため、必要なら `path` を使う。
- スクリーンショットはウィンドウ全体のフレームバッファ（ワールド＋HUD＋Screen）を対象とし、クロップや GUI 非表示のオプションはない。
- `freezePanorama:true` はタイトル画面のパノラマ回転を止めたままにする。実行間の固定には profile の `panoramaScrollSpeed:0.0` も使う。
- 画面（Screen）を撮影する際は、ホバー状態を固定する。通常時はカーソルを左上に移動し、headless 時は OS のカーソルを動かさずに `MouseHandler` のゲーム内座標だけを (1, 1) に設定する。
- ウィンドウサイズはクライアントの起動引数で固定する。`options.txt` の `overrideWidth` / `overrideHeight` は開発用の起動では効かなかった。
- サーバーの `dimension` / `time` / `weather` / `seed` は overworld 基準。プレイヤーごとのディメンションは `players` に含む。
- 発見用ファイルのパーミッション制限はベストエフォート。Windows の ACL を厳密に保証するものではない。
- 環境変数によるポート／トークン上書きは、ランナー経由の実プロセス（クライアント＋統合サーバー、クライアント＋専用サーバー）で確認した。
- `docs/` の実レポートは相対パス化し、ランナーも今後のレポート生成で Windows 絶対パスを `[absolute-path]` に置換する。
- CI 組み込みは行っていない（Public Repo 化する段階で行う方針）。
- 検証環境は Windows 11 + NVIDIA GeForce RTX 3060（Vulkan）のみ。Linux / macOS や他 GPU バックエンドは未検証。
- NeoForge 26.4.1.5-beta は beta 版。Gradle は公式 MDK 固定の 9.2.1 のまま（公式の現行版は 9.9.4）。
- JUnit XML はランナーが `artifacts/runs/<run-id>/<scenario>/junit.xml` に出す外部レポートで、Gradle の `test` タスクには統合していない。

## ライセンス

MIT License（[LICENSE](LICENSE)）。Gradle Wrapper とビルド設定の雛形は公式 [NeoForge MDK](https://github.com/NeoForgeMDKs/MDK-26.4.1-ModDevGradle) を基にしており、その MIT ライセンスは `TEMPLATE_LICENSE.txt` に含む。
