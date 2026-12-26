# フィクスチャでデータパックとリソースパックを使う

ランナーはシナリオの実行前にフィクスチャで指定したパックをプロファイルにコピーします。ゲームの起動後、読み込んだパックの ID を確認します。

1. リポジトリ内にパックを置き、直下に `pack.mcmeta` があることを確認します。
2. フィクスチャの `runtime` にリポジトリルートからの相対パスを指定します。
3. シナリオを実行し、`fixture.json` の `loadedPacks` でパックの ID を確認します。

## フィクスチャの設定

[サンプルのフィクスチャ](../../packages/scenario/fixtures/packs.json)では新規ワールドに次の設定を使います。

```json
{
  "runtime": {
    "dataPacks": ["packages/scenario/fixtures/packs/mce2e-data"],
    "resourcePacks": ["packages/scenario/fixtures/packs/mce2e-resources"]
  }
}
```

- `dataPacks` と `resourcePacks` はそれぞれ省略できます。空配列でもその種類のパックは追加しません。
- ディレクトリまたは拡張子が `.zip` のファイルを指定します。ZIP は展開せずにコピーします。`pack.mcmeta` の有無は確認しますが、内容やバージョンの互換性はゲーム側で判定します。
- パスは `/` で区切ります。各要素には半角英数字、`_`、`-`、`.` が使えます。空の要素や末尾が `.` の要素は指定できません。リポジトリ外を指すパスやパック内のシンボリックリンクも使えません。
- 同じ配列内で末尾の名前が重複すると、大文字・小文字の違いにかかわらずエラーになります。コピー先に同名のパックがある場合も上書きせずに停止します。

## 配置先と有効化

パックの ID は `file/` にディレクトリ名またはファイル名を付けたものです。たとえば `packs/theme.zip` の ID は `file/theme.zip` です。

リソースパックはプロファイルの `client/resourcepacks/` にコピーします。ランナーは指定順に ID を並べ、`client/options.txt` と控えの `options.txt` に `resourcePacks` を追記します。

データパックの配置先はワールドの作成方法で変わります。

| ワールド | 配置と有効化 |
| --- | --- |
| 新規・統合サーバー | セーブ先を先に作らないように `client/datapacks/` に一時配置します。クライアントがワールド作成時に `datapacks/` をワールド内に移し、既定の有効パックに ID を追加します。 |
| 新規・専用サーバー | `server/<worldName>/datapacks/` にコピーし、`server.properties` の `initial-enabled-packs` に `vanilla` と各 ID を指定します。 |
| テンプレート・既存ワールド | コピーしたワールドの `datapacks/` に追加します。新規生成時の有効化設定は使いません。既存ワールドでは変更が元のワールドに書き戻されるため、検証用のコピーを使ってください。 |

## サンプルの確認手順

Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Java 25 を使い、リポジトリルートで次のコマンドを実行します。

```powershell
.\gradlew.bat :packages:runner-cli:test --tests dev.mce2e.runner.FixturePacksTest
.\gradlew.bat :packages:runner-cli:runnerJar
$runner = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
java -jar $runner run --scenario packages/scenario/examples/packs.json --headless
java -jar $runner run --scenario packages/scenario/examples/packs-dedicated.json --headless
```

1. 統合・専用の両方で `waitForState` が成功することを確認します。データパックの読み込み時に実行する関数が `keep_inventory` を `true` に設定します。
2. 各実行の `fixture.json` で、`loadedPacks.dataPacks` に `file/mce2e-data`、`loadedPacks.resourcePacks` に `file/mce2e-resources` が含まれることを確認します。リソースパック内の翻訳が画面に表示されるかどうかはこのサンプルでは検証しません。

`Fixture … not loaded` で停止した場合は、エラーにある ID と `loaded` の一覧を比較してください。ランナーは `/fixture/apply` の前にサーバーとクライアントの `GET /packs` で読み込みを確認します。指定した ID が一つでもなければ、シナリオのステップを実行する前に失敗します。
