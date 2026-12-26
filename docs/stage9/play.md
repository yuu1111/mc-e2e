# ワールド内の操作と結果の確認

シナリオで操作の効果を検証するときは、操作後の状態を `observe` で照合します。

1. ワールドに入り、メニューなどの画面を閉じて一時停止を解除します。死亡中やスペクテイターモードでは操作できません。
2. 操作を1ステップずつ実行します。別の操作の完了を待っている間に同じ種類のリクエストを送ると、`gameplay_busy` が返ります。
3. 操作の応答と、期待した状態を区別します。たとえば `interact` が成功しても、レバーがオンになったかどうかは `properties.powered` で確認します。

## レバーをオンにする確認手順

1. テスト用ワールドで、手の届く位置にオフのレバーを用意します。レバーの中心が見える場所に立ち、メインハンドを空にします。
2. 次の配列を入場後の `steps` に追加し、3か所の `x`、`y`、`z` をレバーの座標に置き換えます。
3. シナリオを実行し、各ステップの `details.result` を確認します。最初と最後の `observe` で `properties.powered` が文字列の `"false"` から `"true"` に変われば成功です。

```json
[
  {"action":"observe","target":"block","x":2,"y":64,"z":0,"expect":{"block":"minecraft:lever","properties":{"powered":"false"}}},
  {"action":"interact","target":"block","x":2,"y":64,"z":0},
  {"action":"observe","target":"block","x":2,"y":64,"z":0,"expect":{"block":"minecraft:lever","properties":{"powered":"true"}}}
]
```

ランナーは `expect` に指定した項目を照合します。`success` の既定値は `true` です。操作は1回だけ実行し、`observe` は期待値と一致するか `timeoutMs` に達するまで繰り返します。

失敗時の判定は、入場後に `{"action":"move","direction":"forward","ticks":0,"expect":{"success":false,"reason":"invalid_ticks"}}` を実行して確認できます。移動せずに指定した理由で失敗すれば、ステップは合格します。

## 操作別の引数と成功条件

クライアントの `POST /gameplay` には、`action` と引数を同じ JSON オブジェクトに入れて送ります。操作結果には `success` と `reason` が含まれ、成功時の `reason` は `ok` です。時間はクライアントの更新回数（tick）で数えます。

| `action` | 引数と動作 | 成功条件 |
| --- | --- | --- |
| `look` | `yaw` と `pitch` を度単位で指定します。`pitch` は −90〜90 です。 | 設定直後の向きが指定値と一致します。 |
| `move` | `direction` は `forward`、`back`、`left`、`right` のいずれかです。`ticks` と `distance` の少なくとも一方を指定します。 | 開始時の向きを基準に、指定方向への移動量を判定します。 |
| `interact` | `target` に `block` または `entity` を指定し、メインハンドで操作します。 | ゲームが操作を受け付けると、3 tick 後に対象の状態を返します。状態の変化は問いません。 |
| `place` | 設置先の座標と、支えにするブロックの `face` を指定します。`block` を指定すると手持ちのブロック ID と照合します。 | 3〜20 tick 後に設置先で手持ちと同じブロック ID を確認します。 |
| `dig` | 壊すブロックの座標を指定します。 | 3〜20 tick 後にその座標が空気になったことを確認します。 |
| `attack` | 攻撃可能な生物を `entity` または `entityId` で指定します。 | 30 tick 以内に体力の減少か死亡を確認します。攻撃前の体力は `healthBefore` です。 |

### 移動距離と待機時間

`ticks` は1〜60の整数、`distance` は0より大きく10以下のブロック数です。`distance` を指定すると、到達時に移動キーを離します。上限は `ticks`、省略時は60 tick です。`ticks` だけなら、指定時間の終了時に指定方向へ 0.00001 ブロックを超えて移動していれば成功です。

応答には終了時の座標、移動量 `distance`、経過した `ticks` が含まれます。壁などで移動量が足りない場合は `distance_not_reached`、移動中に画面を開くと `movement_interrupted` になります。上表の操作にはシナリオの `timeoutMs` とは別に、クライアント側で4.5秒の待機上限があります（`gameplay_timeout`）。

## 対象の指定と `POST /observe` の応答

`observe` はクライアントが読み込んだ状態を返します。サーバー側での確定までは保証しません。操作には対象が見え、手が届く必要がありますが、観測にはこの制限がありません。

### 手持ち（`target: "hand"`）

メインハンドの `item` と `count` を返します。[サバイバルの例](../../packages/scenario/examples/survival-dig.json) では、バケツを持って牛を右クリックし、牛乳入りバケツに変わったことをクライアントとサーバーの両方で確認します。

### ブロック（`target: "block"`）

整数座標 `x`、`y`、`z` を指定します。応答には座標、ブロック ID `block`、各状態を文字列で表した `properties` が含まれます。ワールドの範囲外や未読み込みの座標では `block_not_loaded` が返ります。

- `place` の設置先は空気に限ります。たとえば `face: "up"`（既定値）では、設置先の一つ下にあるブロックの上面をクリックします。支えには置換できないブロックを使い、メインハンドに設置用のブロックを持ちます。
- `face` は `up`、`down`、`north`、`south`、`east`、`west` から選びます。`dig` と `interact` で指定すると、対象の中心に向けて最初に当たる面と照合します。面が違う場合は `face_not_visible` が返ります。
- `dig` は一撃で壊せないときも最大 70 tick まで採掘を続けます。この間だけ通常の照準による攻撃処理を止め、同じブロックを対象にします。時間内に壊せない場合は `mining_timeout`、中断時は `mining_interrupted` です。

### エンティティ（`target: "entity"`）

`entity` に種類の ID（例：`minecraft:cow`）を指定すると、自分を除く生存中の同種のうち最も近い個体を選びます。手が届くかどうかは選択後に判定します。同じ個体を追うには、応答の整数 `entityId` を次のステップに指定します。両方を指定した場合は種類も一致する必要があります。

応答には座標、`entity`、`entityId`、生存状態 `alive` が含まれ、生物には体力 `health` も付きます。対象が見つからない場合は `entity_not_found`、攻撃後に体力の減少も死亡も確認できない場合は `no_damage_observed` が返ります。
