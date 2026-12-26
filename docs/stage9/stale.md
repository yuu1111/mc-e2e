# Stage 9: 直接起動時に古いビルドを検出する

開発用の直接起動で `[WARN] stale` または `[WARN] possibly stale` が出たら、次の手順で再ビルドする。警告だけでは起動を中止しない。

1. 標準エラーで対象（`client`、`server`、`runner`）を確認する。
2. Java 25 を使い、リポジトリのルートで `./gradlew build :packages:runner-cli:runnerJar` を実行する。
3. 新しい runner JAR で同じシナリオを直接起動し、警告が消えたか確認する。

## 判定対象

[ProcessLauncher](../../packages/runner-cli/src/main/java/dev/mce2e/runner/ProcessLauncher.java) は、クライアントまたは専用サーバーを直接起動する直前に、その側のエージェントと runner を検査する。`--gradle-launch` と配布用クライアントの起動では、この検査を行わない。

[BuildFreshness](../../packages/runner-cli/src/main/java/dev/mce2e/runner/BuildFreshness.java) は、ビルド時と起動時の入力から計算した SHA-256 を比較する。

| 対象 | `packages/` 以下で調べるモジュール | ビルド時の記録 |
| --- | --- | --- |
| `client` | `protocol`、`agent-server`、`agent-client` | `packages/agent-client/build/direct/inputs.sha256` |
| `server` | `protocol`、`agent-server` | `packages/agent-server/build/direct/inputs.sha256` |
| `runner` | `protocol`、`scenario`、`runner-cli` | runner JAR 内の `META-INF/mce2e/runner.sha256` |

各モジュールでは `src/main/` 以下のファイルを調べる。ルートと各モジュールの `build.gradle`、`gradle.properties`、`gradle.lockfile` も対象になる。ルートではさらに `settings.gradle` と `gradle/` 以下を含める。ファイルの相対パスと内容を使うため、名前の変更や削除も検出できる。

## 検出できる変更と制約

- エージェントではリポジトリの実パスと `build/direct/launch.args` の内容も比較する。作業ディレクトリを別の場所に移したら再ビルドする。
- クラスパスの `.jar` はサイズと最終更新時刻だけを調べる。両方を保った差し替えや、クラスディレクトリ内の出力だけの変更は検出できない。
- 記録の不一致や runner JAR 内の記録欠落は `stale`、エージェントの記録が読めない場合やクラスパスを解析できない場合は `possibly stale` と表示する。
- `launch.args` が存在しない、通常ファイルでない、または空の場合は検査の前に起動が失敗する。`./gradlew prepareDirectLaunch` で再生成するか、`--gradle-launch` を使う。

## 判定の確認手順

ゲームを起動せずに検査するには、リポジトリのルートで次のコマンドを実行する。

```sh
./gradlew :packages:runner-cli:test --tests dev.mce2e.runner.BuildFreshnessTest
```

[テスト](../../packages/runner-cli/src/test/java/dev/mce2e/runner/BuildFreshnessTest.java) は一時ディレクトリで記録を生成する。モジュールごとの変更の影響、起動引数と依存 JAR の変更、記録の欠落、クラスパスの異常を確認する。

runner JAR 内の記録は、作業用コピーで次のように確認する。

1. 冒頭の手順でビルドし、直接起動で警告がないことを確認する。
2. `packages/scenario/src/main/` 以下の Java ファイルの末尾に空行を追加する。
3. 再ビルドせずに同じ JAR で直接起動する。`[WARN] stale runner` が出て、`client` には警告が出ないことを確認する。
4. 追加した空行だけを元に戻し、同じ JAR で警告が消えることを確認する。
