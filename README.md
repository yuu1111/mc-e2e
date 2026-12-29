# mc-e2e

Minecraft Java Edition の Mod 開発向けに、実際のゲームを起動して操作と結果を確かめるローカル E2E テストツールです。ボタンなどの UI 要素・サーバーの状態・イベントを主に使い、画像は見た目の比較に使います。

## 始め方

全ノードのビルドには JDK 17・21・25 を用意し、Gradle とランナーは Java 25 で実行します。既定の Minecraft 26.4.1 は Vulkan、[1.21.1](docs/spec.md#bridge121)（Java 21）と [1.20.1](docs/spec.md#bridge120)（Java 17）は OpenGL を使います。`--headless` はウィンドウを隠しますが、描画は行います。[Linux CI](docs/spec.md#ci) では Mesa と Xvfb を使います。

1.20.1 を試す場合は `MCE2E_MINECRAFT=1.20.1` を設定し、`JDK17` に JDK 17 のルートを指定します。NeoForge と Fabric のどちらでも、[配布版のクライアントと専用サーバー](docs/spec.md#production) で砂の落下を検証できます。

[mc-multiver](https://github.com/yuu1111/mc-multiver/tree/7a6fa0645bd25b7e2eb9dcd7ef5f22208431f43d) を `../mc-multiver` にチェックアウトしてください。別の場所を使う場合は環境変数 `ORG_GRADLE_PROJECT_multiverRoot` に絶対パスを指定します。

リポジトリ直下でランナーをビルドし、タイトル画面の設定ボタンを確認します。既定は NeoForge です。[Fabric](docs/spec.md#loader) を使う場合は `run` に `--loader fabric` を追加してください。Windows（PowerShell 7）では次のように実行します。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = (Get-Item packages/runner-cli/build/libs/runner-cli-*-all.jar).FullName
java -jar $jar run --scenario packages/scenario/examples/smoke/title-screen.json --headless
```

Linux（Bash）では次のとおりです。

```bash
./gradlew build :packages:runner-cli:runnerJar
java -jar packages/runner-cli/build/libs/runner-cli-*-all.jar run --scenario packages/scenario/examples/smoke/title-screen.json --headless
```

[仕様書](docs/spec.md) に、[対話操作](docs/spec.md#drive)、[シナリオとフィクスチャ](docs/spec.md#scenario)、[失敗の調べ方](docs/spec.md#diagnostics) をまとめています。`java -jar $jar drive skill` でもビルド時の仕様書を読めます。

## 利用上の制約

**信頼できるローカル環境のテストワールド専用です。** 専用サーバーはオフラインモードで起動し、ランナーが `eula=true` を書き込みます。Minecraft EULA に同意した場合にのみ実行してください。

- 操作用の HTTP ブリッジはループバック（`127.0.0.1`）でのみ待ち受け、Bearer トークンで認証します。トークンは接続先の発見用ファイルに平文で保存されるため、実行ディレクトリへのアクセスを制限してください。
- サーバーのトークンがあれば、サーバーコンソールの権限でコマンドを実行でき、ブロックエンティティの保存 NBT も全項目が読み取り対象になります。応答はサイズなどの上限で省略されることがあります。
- ログやワールドの保存データには機密情報が含まれる場合があります。発見用ファイルや `artifacts/`、`profile/` の内容は公開しないでください。

[MIT ライセンス](LICENSE)
