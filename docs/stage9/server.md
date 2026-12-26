# Stage 9: サーバーでのアイテム付与とテレポート

シナリオの `give` と `teleport` は、統合サーバーでも専用サーバーでも、オンラインのプレイヤーが1人のときに使えます。初回は次の手順で両方のサンプルを確認してください。引数と失敗理由は後半の表で調べられます。

## サンプルの確認手順

1. Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Java 25 で開発用クライアント、専用サーバー、ランナーを準備します。
2. リポジトリのルートで次のコマンドを順に実行します。どちらも [gameplay フィクスチャ](../../packages/scenario/fixtures/gameplay.json) で新しいワールドを作り、プレイヤーの持ち物を空にしてホットバーの先頭を選択します。
3. 各実行のステップ結果を下表と照合します。

```powershell
$runner = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
java -jar $runner run --scenario packages/scenario/examples/gameplay-integrated.json --headless
java -jar $runner run --scenario packages/scenario/examples/gameplay-dedicated.json --headless
```

| ステップ | 確認する結果 |
| --- | --- |
| `teleport` と直後の `waitForState` | 開始時の `z` は 1.5。移動後はクライアントの `playerX`、`playerY`、`playerZ` とサーバーの `players[0]` の座標がともに `(2.5, 100, 2.5)` になります。 |
| 石を2個付与する `give` | `details.result` の `success` が `true`、`slot` が `0`、`count` が `2` になります。 |
| 同じスロットに土を付与する `give` | `success: false`、`reason: "slot_occupied"` が期待値なので、ステップは合格します。 |
| 続く `waitForState` | サーバーの `players[0].selectedSlot` は `0`、`inventory` のキー `hotbar.0` の値は `"minecraft:stone 2"` のままです。 |

サーバーの持ち物を照合しただけでは、クライアントの手持ちに反映されたかは分かりません。両サンプルでは `observe` の `target: hand` で同期を待ち、 [クライアントの `place`](play.md) で石を置き、`observe` とサーバーの `execute if block` で設置結果を確認します。

## リクエストと結果の照合

ランナーはクライアントの `POST /gameplay` に `action` と引数を送ります。クライアントはワールドに入っていてメニューなどの画面が閉じていることを確認し、サーバーの `POST /gameplay` に転送します。サーバーはメインスレッドで操作を1回実行します。

```json
{"action":"give","item":"minecraft:stone","count":2,"slot":0}
```

HTTP 200 の応答例です。`ok` はリクエストの処理結果、`data.success` はゲーム内の操作結果です。

```json
{"ok":true,"data":{"success":true,"reason":"ok","item":"minecraft:stone","count":2,"slot":0}}
```

シナリオでは `expect` に `data` 内の項目を指定します。`expect.success` の既定値は `true` です。操作を繰り返さずに同期を待つには、次のステップに `waitForState` を置きます。

## `give` のスロットと個数

| 引数 | 指定方法 |
| --- | --- |
| `item` | 必須。登録済みのアイテム ID を文字列で指定します。 |
| `count` | 1 からアイテムの最大スタック数までの整数。省略時は 1 です。成功時の `count` は追加した個数です。 |
| `slot` | 0〜8 はホットバー、9〜35 は通常の持ち物欄です。省略すると空きスロットを選び、既存のスタックには追加しません。 |

スロットを指定すると、同じアイテムでコンポーネントも一致し、合計が上限以内なら追加できます。複数のスロットには分割しません。付与しても選択中のスロットは変わりません。

## `teleport` の座標と向き

```json
{"action":"teleport","x":2.5,"y":100,"z":2.5,"yaw":0,"pitch":0}
```

- `x`、`y`、`z` は現在のディメンション内の絶対座標で、すべて必須です。移動先のブロック座標がワールドの範囲内かを判定します。足場や空間の有無は確認しません。
- `yaw` と `pitch` は度単位で、指定しなかった角度は移動前の値を保ちます。`pitch` は −90〜90 です。座標と角度には有限の数値を使います。
- 成功時はサーバーが移動直後に取得した `x`、`y`、`z`、`yaw`、`pitch` を返します。

## 失敗理由と対処

| `reason` | 確認すること |
| --- | --- |
| `not_in_world` / `screen_open` | 入場を待ち、画面を閉じます。 |
| `server_bridge_not_configured` / `server_bridge_unavailable: …` | ランナーから起動したか、サーバー用 Mod が応答しているかを確認します。通信が途切れた場合は再実行前に持ち物や座標を確認します。 |
| `no_player` / `multiple_players` | サーバーの `GET /state` で `players` が1人か確認します。名前での指定はできません。 |
| `unknown_item` / `empty_item` | ID の形式と登録の有無を確認し、空のスタックになるアイテムを避けます。 |
| `invalid_count` / `invalid_slot` | 個数またはスロット番号を範囲内に直します。 |
| `inventory_full` | 空きがないため、追加できるスタックのスロットを指定するか、空きを作ります。 |
| `slot_occupied` | 指定したスロットではアイテムやコンポーネントが一致しないか、追加すると上限を超えます。別のスロットを指定します。 |
| `invalid_destination` / `teleport_failed` | 前者は座標や角度が範囲外か非有限です。後者はゲーム側の移動処理が失敗した場合です。 |

必須引数の欠落や型の誤りは、サーバーでは HTTP 400（`INVALID_REQUEST`）になります。クライアント経由では、サーバーが返した `error.message` が `reason` に入ります。
