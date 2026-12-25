# Stage 4 verification samples

Stage 4 のランナー検証で実際に出力したレポートとメタ情報。画像・トークン・発見用ファイルは含めない。

## Source scenario

- `packages/scenario/examples/title-smoke.json`
- 実行: `java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar run --scenario packages/scenario/examples/title-smoke.json`（Java 25）
- 初回のみ `--update-snapshots` を付けて `packages/scenario/examples/title-smoke-snapshots/` に snapshot を生成した。snapshot 画像は `.gitignore` 対象。

## Files

| File | 内容 |
| --- | --- |
| `title-smoke-result.json` | 成功時の `artifacts/title-smoke/result.json` 実物 |
| `title-smoke-junit.xml` | 成功時の JUnit XML 実物 |
| `title-smoke-bridge.json` | 環境変数で渡したポート／トークンの照合結果（トークンは redacted） |
| `snapshot-metadata.json` | 成功時の snapshot メタデータ（サイズ・SHA-256・比較結果） |
| `failure-missing-element-result.json` | 存在しない `labelKey` をクリックした失敗時の result.json 実物 |
| `failure-missing-element-junit.xml` | 同失敗時の JUnit XML 実物 |
| `failure-snapshot-mismatch-result.json` | snapshot 不一致を起こした失敗時の result.json 実物 |
| `failure-snapshot-mismatch-junit.xml` | 同失敗時の JUnit XML 実物 |
| `failure-artifacts.json` | 両失敗時の成果物一覧とサイズ |

## Successful run

- exit code: 0
- title snapshot: match=true, diffPixels=0, maxChannelDelta=0
- world snapshot: match=true, diffPixels=0, maxChannelDelta=2
- `title-smoke-bridge.json`: `clientDiscoveryMatchedExpected=true`, `serverDiscoveryMatchedExpected=true`
- ランナーは空きポートとランダムトークンを生成し、子プロセスの環境変数でクライアントへ渡した。クライアントはそのポート／トークンで起動し、発見用ファイルと `/health` の照合を通過した。

## Intentional failures

### Missing element

- シナリオ: タイトル画面で存在しない `labelKey` `mce2e.no.such.element` をクリック
- exit code: 1
- error: `Timed out after 1500 ms waiting for element labelKey=mce2e.no.such.element`
- `artifacts/failure-missing-element/` に screenshot、state、screen、diagnostics、client log、client-gradle log、bridge metadata、JUnit XML、result.json を保存
- JUnit XML は `tests=1 failures=1`

### Snapshot mismatch

- シナリオ: タイトル画面を、意図的にワールド画面の snapshot と比較
- exit code: 1
- error: `Snapshot mismatch for 'title': diffPixels=910421/921600, diffPixelRatio=0.9878700086805555, maxChannelDelta=237`
- `artifacts/failure-snapshot-mismatch/` に screenshot、diff.png、state、screen、diagnostics、client log、client-gradle log、bridge metadata、JUnit XML、result.json を保存
- JUnit XML は `tests=1 failures=1`

## Notes

- 失敗時の result.json / JUnit XML には実ログが含まれるが、トークンは含まれない。
- 画像（screenshot.png / diff.png / snapshot PNG）はリポジトリ外または `.gitignore` 対象のディレクトリにあり、このディレクトリには保存していない。
- サンプルシナリオのワールド撮影は、チャンク端の描画タイミング差を避けるため、固定位置から固定プラットフォームを見下ろす構図にしている。詳細はルートの README を参照。
