# mc-e2e

Minecraft Java Edition の Mod 開発向けに、実際のゲームを起動して操作と結果を確かめるローカル E2E テストツールです。ボタンなどの UI 要素・サーバーの状態・イベントを主に使い、画像は見た目の比較に使います。

## ビルドの準備

全バージョンをビルドするには JDK 17・21・25 が必要です。Gradle とランナーには Java 25 を使います。既定の Minecraft 26.4.1 には Vulkan、1.21.1 と 1.20.1 には OpenGL が必要です。`--headless` でウィンドウを隠しても描画は行います。

[mc-multiver](https://github.com/yuu1111/mc-multiver/tree/1684b24096145042a26e3cb19d1904198531c5a6) を `../mc-multiver` にチェックアウトしてください。別の場所を使う場合は環境変数 `ORG_GRADLE_PROJECT_multiverRoot` に絶対パスを指定します。

Mojang が同じバージョンの配布情報を改訂したかどうかは、`python3 scripts/check-mojang.py` で確認できます。固定値は自動更新しません。改訂があれば終了コード 1、取得や検証に失敗した場合は 2 を返します。

1. `assetIndex`、`libraries`、クライアントとサーバー本体の差分を確認します。
2. 改訂の採用が承認されたら、`scripts/prepare-production.py` で対象バージョンの `base_sha1` を表示された新しい SHA-1 に手動で変更します。
3. 下記の CI 手順で両ローダーの配布版を検証します。1.20.1 は `bridge120`、それ以外は `main` を使います。

## 利用上の制約

**信頼できるローカル環境のテストワールド専用です。** 専用サーバーはオフラインモードで起動し、ランナーが `eula=true` を書き込みます。Minecraft EULA に同意した場合にのみ実行してください。

- 操作用の HTTP ブリッジはループバック（`127.0.0.1`）でのみ待ち受け、Bearer トークンで認証します。トークンは接続情報ファイルに平文で保存されるため、実行ディレクトリへのアクセスを制限してください。
- サーバーのトークンがあれば、サーバーコンソールの権限でコマンドを実行でき、ブロックエンティティの保存 NBT も全項目が読み取り対象になります。応答はサイズなどの上限で省略されることがあります。
- ログやワールドの保存データには機密情報が含まれる場合があります。接続情報ファイルや `artifacts/`、`profile/` の内容は公開しないでください。

## タイトル画面で設定ボタンを確認する

リポジトリ直下でランナーをビルドし、[タイトル画面のシナリオ](packages/scenario/examples/smoke/title-screen.json) を実行します。既定は NeoForge です。Fabric を使う場合は `run` に `--loader fabric` を追加してください。

Windows（PowerShell 7）

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = (Get-Item packages/runner-cli/build/libs/runner-cli-*-all.jar).FullName
java -jar $jar run --scenario packages/scenario/examples/smoke/title-screen.json --headless
```

Linux（Bash）

```bash
./gradlew build :packages:runner-cli:runnerJar
jar=(packages/runner-cli/build/libs/runner-cli-*-all.jar)
java -jar "$jar" run --scenario packages/scenario/examples/smoke/title-screen.json --headless
```

実行結果の JUnit XML と失敗時の記録は、既定では `artifacts/runs/<run-id>/` に保存されます。

## シナリオの実行と対話操作

`java -jar "$jar" --help` で起動オプションを確認できます。[シナリオ例](packages/scenario/examples) から 1 件を選ぶには `run --scenario <ファイル>`、複数を続けて実行するには `run-suite --suite packages/scenario/examples/suites/mixed-suite.json` を使います。

起動したゲームを対話的に操作する場合は、各コマンドで同じ `--run-id` を指定します。次の例では、画面上の要素を読み取ってからゲームを終了します。

```sh
java -jar "$jar" drive start --headless --run-id demo
java -jar "$jar" drive screen --run-id demo
java -jar "$jar" drive stop --run-id demo
```

`java -jar "$jar" drive --help` で操作一覧を表示します。スクリプトから結果を読むには、操作に `--json` を付けてください。

旧版で実行する場合は、各コマンドで環境変数 `MCE2E_MINECRAFT` を同じ値に設定してください。`1.21.1` では `JDK21` に JDK 21 のルートを、`1.20.1` では `JDK17` に JDK 17 のルートを指定します。

## CI と同じ検証を実行する

Ubuntu 24.04 で `JAVA_HOME` と `PATH` の Java を 25 にし、`JAVA_HOME_17_X64` と `JAVA_HOME_21_X64` に各 JDK のルートを指定します。`MCE2E_MINECRAFT` は設定せず、リポジトリのルートで実行してください。どちらも `sudo apt-get` で Mesa と Xvfb を導入し、配布版を含むゲームを起動します。

```sh
python3 scripts/ci.py --track main
python3 scripts/ci.py --track bridge120
```

1.20.1 の [ワールドの一時停止・再開](packages/scenario/1.20.1/tick-freeze.json) と [レシピ検索](packages/scenario/1.20.1/recipe.json) は `bridge120` で両ローダーを検証します。

1.20.1 の `tick freeze` はワールド更新と、統合サーバーまたは同じマシンのループバック接続での非プレイヤーの予測更新を止めます。プレイヤー操作、通信、サーバー全体のイベント、Mod 独自のスレッドは止まりません。ブロックなどの直接の更新は届きますが、移動の補間はステップ実行か再開まで進みません。

レシピの入力には最大 3×3 のスタックを指定できます。標準のクラフト・鍛冶・製錬・石切りのほか、入力型が `Container`、`SimpleContainer`、`CraftingContainer`、`TransientCraftingContainer` と確認できるレシピは実際に判定・組み立てます。`assembled` は組立結果、`remaining` は残るアイテムとセル位置です。専用の入力型や型を特定できないレシピに入力を渡すと `unsupported_recipe` を返します。

[MIT ライセンス](LICENSE)
