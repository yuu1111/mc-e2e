# スクリーンショットの比較領域と除外マスク

`expectScreenshot` では、検証したい範囲を `region` で指定し、その中で差を無視する範囲を `masks` に列挙します。両方を省略すると従来どおり画像全体を比較します。

## 矩形の指定方法

1. 基準画像の左上を `(0, 0)` として、右向きに `x`、下向きに `y` を数えます。単位は PNG のピクセルです。
2. `region` に左上の座標と幅 `width`、高さ `height` を整数で指定します。座標は 0 以上、幅と高さは 1 以上です。
3. `masks` の各矩形も画像の左上から指定します。`region` を省略して `masks` だけを使うこともできます。

[タイトル画面の例](../../packages/scenario/examples/title-mask.json)では、横 160〜1119、縦 32〜319 の範囲から右側の一部を除外します。

```json
{
  "region": { "x": 160, "y": 32, "width": 960, "height": 288 },
  "masks": [
    { "x": 736, "y": 100, "width": 384, "height": 184 }
  ]
}
```

## 比較結果の読み方

- マスクが重なった部分は一度だけ除外します。残った画素数が `totalPixels` です。
- 各画素の ARGB のうち、いずれかの値の差が `channelThreshold` を超えると、その画素を `diffPixels` に数えます。`diffPixels / totalPixels` が `maxDiffPixelRatio` 以下なら一致です。
- `maxChannelDelta` は比較した画素だけを対象にします。差分画像では、差がしきい値を超えた画素を赤、ほかの比較画素をグレー、比較対象外を透明で示します。
- マスクは画像を隠す機能ではありません。基準画像や撮影した画像には除外部分も残ります。

画像からはみ出す矩形や、比較する画素が残らない指定はエラーになります。基準画像と撮影画像の寸法が違う場合は、比較領域が両方の画像に収まっていても不一致です。

## 確認手順

リポジトリのルートで Java 25 を使います。マスク内外の差、重なり、従来の全画面比較は、ゲームを起動せずに確認できます。

```powershell
.\gradlew.bat :packages:protocol:test --tests "*SnapshotDiffTest"
```

実際のタイトル画面で確認するには、ランナーをビルドしてサンプルを実行します。

```powershell
.\gradlew.bat :packages:runner-cli:runnerJar
java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run --scenario packages/scenario/examples/title-mask.json --headless
```

1280 × 720 の基準画像を使います。`result.json` の `expectScreenshot` の結果で `match` が `true`、`totalPixels` が `205824`（960 × 288 − 384 × 184）になることを確認します。
