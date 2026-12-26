# mc-e2e

Minecraft Java Edition の Mod 開発向けに、実際のゲームを起動して操作と結果を確かめるローカル E2E テストツールです。画面の意味情報・サーバーの状態・イベントを主に使い、画像は見た目の比較に使います。

## 始め方

Java 25 と Vulkan 対応 GPU を用意し、Windows の PowerShell でリポジトリ直下から実行します。

```powershell
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = (Get-Item packages/runner-cli/build/libs/runner-cli-*-all.jar).FullName
java -jar $jar run --scenario packages/scenario/examples/title-screen.json --headless
```

[仕様書](docs/spec.md) に、[対話操作](docs/spec.md#drive)、[シナリオとフィクスチャ](docs/spec.md#scenario)、[失敗の調べ方](docs/spec.md#diagnostics) をまとめています。`java -jar $jar drive skill` でも同じ仕様書を読めます。
