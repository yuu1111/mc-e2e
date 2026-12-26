# シナリオからキーとマウスを操作する

1. キーは `action: "key"`、マウスは `action: "mouse"` で指定します。
2. メニューやインベントリなどの画面（GUI）を開いているときは、その画面に入力します。ワールドで画面を閉じているとき（HUD）は、ゲームのキー割り当てに従います。
3. 入力後の画面やブロックの状態も確認してください。`success: true` は入力処理の完了を表し、操作の結果までは保証しません。

## 押し方と解放のタイミング

| `mode` | GUI | HUD |
| --- | --- | --- |
| `press`（キーの既定値） | 押下イベントを1回送る | 1 tick 後に解放する |
| `release` | 解放イベントを送る | 押下状態を解除する |
| `hold` | 押してから `ticks` 後に解放する | `ticks` の間押し続けてから解放する |
| `click`（マウス専用、既定値） | 押してすぐ離す | 1 tick 後に解放する |

`ticks` は `hold` のときだけ指定します。範囲は1〜120の整数です。時間はクライアントの更新回数（tick）で数え、自動解放を待ってから応答します。待機中に別のキーやマウスの操作を送ると `INPUT_BUSY` になります。画面が切り替わった場合、切り替え先の GUI に自動解放のイベントは送りません。

## キーとボタンの指定

- `POST /key` の `key` には英数字1文字、`escape`、`enter`、`tab`、`space`、矢印キー名などを指定できます。`shift`、`ctrl`、`alt`、`f1`、`f5` にも対応します。
- `modifiers` は `shift`、`ctrl`、`alt`、`super` などの文字列の配列です。`repeat: true` はキーイベント1回に繰り返しの印を付けます。修飾キーの物理的な押下や自動連打は再現しません。
- `POST /mouse` の `button` は `left`（既定値）、`middle`、`right` のいずれかです。GUI では左上を原点とする画面内の GUI 座標 `x`、`y` を指定します。HUD では座標を省略します。
- HUD のマウス操作は OS のカーソルを動かさず、照準を合わせた位置でゲームのキー割り当てを使います。マウスのキャプチャを解除しているため、左ボタンの長押しで採掘を続けられるとは限りません。

## 動作の確認

通常のキー割り当てで、前方に空きがあるワールドに入ります。次の例はシナリオのステップ配列です。

```json
[
  {"action":"key","key":"w","mode":"hold","ticks":5},
  {"action":"key","key":"w","mode":"release"},
  {"action":"key","key":"e","expect":{"handled":true}},
  {"action":"key","key":"escape"}
]
```

1. 前進して止まることを確認します。`hold` は自動で解放するため、2番目のステップは明示的な解放の確認用です。
2. `e` でインベントリが開き、従来の `key` 形式の `escape` で閉じることを確認します。
3. 空の手で手の届く位置のレバーに照準を合わせ、`{"action":"mouse","button":"right"}` を実行します。レバーの状態が切り替わることを確認します。
4. `hold` に `ticks: 0` を指定した場合は `INVALID_REQUEST` になり、移動しないことを確認します。

応答の `handled` は GUI では画面のイベント処理の戻り値、HUD では入力を送ったかどうかを表します。`screenAfter` は応答時の画面名です。実装は [GameInput.java](../../packages/agent-client/src/main/java/dev/mce2e/client/GameInput.java)、従来のキー名は [ClientKeys.java](../../packages/agent-client/src/main/java/dev/mce2e/client/ClientKeys.java) で確認できます。
