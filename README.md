# mc-e2e

Minecraft Java Edition 向け E2E / agent テスト基盤（開発中）。

## Stage 1 の範囲

プロジェクトの雛形と起動確認のみ。テスト基盤・ゲーム内エージェントの機能はまだ実装していない。

- NeoForge Mod の最小構成（mod id: `mce2e`、表示名: `mc-e2e`）
- `./gradlew build` で Mod の jar を生成できる
- `./gradlew runClient` でクライアントがタイトル画面まで起動する
- 起動時にログへ `mc-e2e loaded` を 1 行出力する

![runClient でタイトル画面まで起動した状態](docs/stage1-title-screen.png)

## 確認済みバージョン（2026-12-25 時点）

| 項目 | バージョン | 出典 |
| --- | --- | --- |
| Minecraft | 26.4.1 | 公式 MDK `gradle.properties`（[MDK-26.4.1-ModDevGradle](https://github.com/NeoForgeMDKs/MDK-26.4.1-ModDevGradle)） |
| NeoForge | 26.4.1.5-beta | [NeoForge Maven metadata](https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml) の latest / release |
| Java | 25（検証環境: Temurin 25.0.4.1 LTS） | 公式 MDK の toolchain 設定 / 公式 MDK のコメント（26.4.1 は Java 25 を同梱） |
| Gradle | 9.2.1 | 公式 MDK 同梱の Gradle Wrapper（`gradle-wrapper.properties`）。参考: Gradle 公式の現行版は 9.9.4 |
| ModDevGradle | 2.0.151 | [NeoForge Maven metadata](https://maven.neoforged.net/releases/net/neoforged/moddev-gradle/maven-metadata.xml) / [Gradle Plugin Portal](https://plugins.gradle.org/m2/net/neoforged/moddev/net.neoforged.moddev.gradle.plugin/maven-metadata.xml) |
| foojay-resolver-convention | 1.0.0 | 公式 MDK `settings.gradle` |

## 必要環境

- JDK 25（Foojay resolver により Gradle toolchain が自動取得可能）
- `runClient` 用のデスクトップ環境（Windows 11 + NVIDIA GPU で確認）

## コマンド

```powershell
.\gradlew.bat build
.\gradlew.bat runClient
```

Unix 系では `./gradlew` を使う。ビルド成果物は `build/libs/mce2e-0.1.0.jar`。

## ファイル構成

```text
.
├─ build.gradle
├─ gradle.properties
├─ settings.gradle
├─ gradlew / gradlew.bat
├─ gradle/wrapper/
├─ src/main/java/dev/mce2e/McE2E.java
├─ src/main/templates/META-INF/neoforge.mods.toml
├─ docs/stage1-title-screen.png
├─ TEMPLATE_LICENSE.txt
└─ README.md
```

## 将来のモジュール構成案

Stage 1 はルート単一モジュール（`src/main` 1 つ）で、意図的に最小構成にしている。
ゲーム内エージェントと外部ランナーは責務も実行環境も異なるため、機能追加時に Gradle マルチプロジェクトへ分ける。

```text
mc-e2e/
├─ agent-mod/    # ゲーム内エージェント Mod（NeoForge）
├─ protocol/     # Mod と CLI 間の共有プロトコル定義
├─ runner-cli/   # 外部ランナー CLI
└─ scenarios/    # E2E シナリオとフィクスチャ
```

- **agent-mod**: ゲーム内に常駐する薄い Mod。ランナーからのコマンドを受けて、ゲーム API 経由で操作し、状態・ログ・スクリーンショットなどの観測結果を返す。クライアントの起動・停止やシナリオ管理は持たない。
- **runner-cli**: ゲーム外のプロセス。クライアントの起動・停止、シナリオ実行、待機・アサーション、レポートと成果物の出力を担当する。Mod のゲームクラスには依存せず、プロトコル越しに通信する。
- **protocol**: 両者が共有するメッセージとスキーマ。Mod と CLI のビルド依存を切り離すため、ゲームクラスを含めない。
- **scenarios**: 実行するシナリオの定義とテスト用データ。

現時点では上記フォルダの作成・実装は行わない。

## ライセンス

Mod 本体のライセンスは `All Rights Reserved`（`gradle.properties`）。Gradle Wrapper とビルド設定の雛形は公式 [NeoForge MDK](https://github.com/NeoForgeMDKs/MDK-26.4.1-ModDevGradle) を基にしており、その MIT ライセンスは `TEMPLATE_LICENSE.txt` に含む。
