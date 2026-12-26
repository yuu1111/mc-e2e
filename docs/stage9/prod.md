# Stage 9: 配布版 NeoForge で両方の Mod を確認する

`--production-client` を指定すると、ランナーはクライアント用とサーバー用の Mod を JAR から読み込むようにクライアントを起動します。Minecraft 26.4.1 と NeoForge 26.4.1.5-beta が対象です。

1. ランナーと両方の Mod をビルドします。
2. 初回は配布版のクライアントを準備します。
3. 統合サーバーでシナリオを実行し、起動方式と成否を確認します。

## ビルドと初回の準備

Windows x64 で PowerShell 7.4 以上を開き、リポジトリのルートで作業します。`java` と Gradle が Java 25 を使うように設定してください。

```powershell
.\gradlew.bat :packages:agent-client:jar :packages:agent-server:jar :packages:runner-cli:runnerJar
```

ビルドが成功したら、次のコマンドで Java の引数ファイルを生成します。同じ場所に生成済みのファイルがあり、ライブラリとアセットの場所が変わっていなければ、この手順は省略できます。

```powershell
pwsh -File scripts/stage9/prepare-production.ps1
```

スクリプトは `artifacts/production9/client` に NeoForge をインストールし、足りないライブラリをダウンロードします。初回はネットワーク接続が必要です。ゲームのアセットは `packages/agent-client/build/moddev/minecraft_assets.properties` にある `assets_root` から参照し、NeoFormRuntime のキャッシュを再利用します。

`Prepared artifacts/production9/client.args` と表示されたら準備完了です。引数ファイルには端末固有のパスが含まれます。共有やコミットは避け、手元で生成した信頼できるファイルだけを指定してください。Java の起動引数としてそのまま使うためです。

## 統合サーバーでの確認

```powershell
java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run `
  --scenario packages/scenario/examples/title-smoke-state.json `
  --production-client artifacts/production9/client.args --headless
```

ランナーは実行用プロファイルのクライアント側の `mods` に `mce2e-client-0.2.0.jar` と `mce2e-server-0.2.0.jar` をコピーします。ゲームの作業ディレクトリはこのプロファイル内にあり、インストール先とは別です。`--headless` を指定すると、ランナーは `config/fml.toml` に `earlyWindowControl = false` を書き込みます。

終了コードが `0` で、今回の `artifacts/runs/<run-id>/title-smoke-state/` に次の結果があることを確認します。

- `timings.json` の `launchMode` が `production-client`。
- `result.json` の `success` が `true`。このシナリオではクライアントの位置やチャンクの読み込み状態と、統合サーバーのワールド設定を照合します。

## 起動方式の制約とトラブル対処

- `--gradle-launch` とは併用できません。専用サーバーを使うシナリオでは、サーバー側は従来の `direct` 方式で起動するため、配布版の専用サーバーは検証できません。
- `-Java` で準備用の Java を指定しても、ゲームの起動にはランナーと同じ Java を使います。
- Mod を変更したら、再実行の前に両方の JAR をビルドし直してください。引数ファイルの生成だけでは JAR は更新されません。

| 症状 | 確認する箇所 |
| --- | --- |
| NeoForge のインストールに失敗する | `artifacts/production9/install.log` と `install.err` を確認します。 |
| `Hash mismatch` が出る | 表示されたファイルと対象バージョンを確認します。ハッシュ検証を省略せず、不一致のファイルは使わないでください。 |
| `Missing installed` が出る | インストール先にパッチ済みクライアントと NeoForge の universal JAR があるか確認します。NeoForge のプロファイルが残っていると、スクリプトはインストールを省略します。 |
