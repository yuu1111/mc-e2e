# Stage 16：非表示ウィンドウの誤判定と制限の見直し

[実測データ](results.json) は結果、クライアントログ、JUnit XML、CLI の応答、録画の復号結果から必要項目だけを抽出した。パス、識別子、ログ本文、画面、録画本体は収録しない。表の ID は今回の実行を区別する短いラベル。

## フォーカス失敗の再現と判定

Stage 15 の専用クライアントは `window still has focus (flags=0x90002428)` で停止した。使用中の LWJGL SDL の定数と照合すると、通常の非表示起動 `0x90002028` との差は `0x400`（`MOUSE_FOCUS`）だけ。`INPUT_FOCUS` は `0x200`。旧判定はどちらか一方で失敗したため、マウス位置を示すフラグを入力フォーカスと誤認した。

[起動時と実行中の検査](../../packages/agent-client/src/main/java/dev/mce2e/client/HeadlessMode.java)では `HIDDEN` と `NOT_FOCUSABLE` を必須とし、入力フォーカス、マウスの grab・capture・相対モード、全画面を拒否する。[単体テスト](../../packages/agent-client/src/test/java/dev/mce2e/client/HeadlessModeTest.java)で失敗時の値と各条件違反を再生した。

| 試行 | 通常側 | 非表示側 | ログ重複 (ms) | 非表示判定時も通常側が稼働 | フラグ | 結果 |
|---|---|---|---:|---|---|---|
| 修正前 | title-smoke | inferred-dedicated | 15091 | いいえ | 0x90002028 | 両方成功 |
| a | dedicated-title-smoke | inferred-integrated | 7521 | いいえ | 0x90002028 | 両方成功 |
| br | title-smoke | inferred-dedicated | 17014 | いいえ | 0x90002428 | 両方成功 |
| c | dedicated-title-smoke | inferred-integrated | 7979 | いいえ | 0x90002028 | 両方成功 |
| d | title-smoke | inferred-dedicated | 12789 | いいえ | 0x90002428 | 両方成功 |
| samei | title-smoke | inferred-integrated | 30935 | はい | 0x90002028 | 両方成功 |
| samed | dedicated-title-smoke | inferred-dedicated | 27368 | はい | 0x90002028 | 両方成功 |

重複は両クライアントのログ先頭から `Stopping!` までの共通区間。非表示判定時の欄は `headless mode active` の時刻が通常側の区間内かを示す。OS の前面ウィンドウは計測していない。修正前の再試行では再発せず、修正後の br・d で失敗時と同じ値を実測した。いずれも通常側の停止ログより後だった。同一構成では判定時点も重なったがこの値は出なかった。通常起動がフラグを立てたとは断定できない。SDL 内部での発生源を追うなら、生成・非表示化・イベント処理の前後で両方の focus フラグと SDL のキーボード・マウス対象を時系列記録する。

別に 1 組は実行中の再ビルドと重なり、runner が `NoClassDefFoundError: StartupMarkers` で中断した。非表示判定は通過し、停止を確認した。ビルド完了後に br として再試行。a はキー名拡張前、br 以降は最終ビルド。判定コードは共通。

## 検証結果

- Windows 11、RTX 3060、Vulkan、Java 25、Minecraft 26.4.1、NeoForge 26.4.1.5-beta、Gradle 9.2.1、ModDevGradle 2.0.151。依存バージョンは変更していない。
- 再実行した JUnit は 147 件、失敗・エラー・スキップなし。実装とテストが揃う前のビルドでは旧 fixture 上限 2 件と旧ドラッグ期待値 1 件が失敗。統合後に全件を再実行した。
- 新規シナリオは統合 55,353 ms、専用 64,197 ms。各 49/49。時刻 48001、ネザーの取得、不在プレイヤー拒否、同名候補の読み取り拒否と操作成功、未登録チェストと登録機械を確認した。
- 両構成でドラッグ 123 tick、仮想ボタンで energy 60、F8 長押し 121 tick、素手の石採掘（7,738 / 7,751 ms）、14.203 ブロックの歩行、70 tick の後退、61 秒設定での着地確認に成功。61 秒待ち続けた試験ではない。
- 重複試験とは別に headless 個別 26 件（既存 24、新規 2）がすべて成功。画像比較を行った title-smoke と title-mask は差分 0 画素。重複試験の inferred 2 種も成功。基準画像は更新していない。
- 並列の統合 suite 2/2、専用 suite 2/2、混在 suite 5/5（4 グループ）。各 43,147 / 59,944 / 131,929 ms。
- drive は両構成で起動から停止まで各 65 操作成功。名前・UUID で同一プレイヤー、別次元、仮想パス、ログ取得（上限 4096、実際は 113 / 89 件）、同期録画を確認。個別 7 本と drive 2 本は全て 10 フレーム復号。機械と drive では各 10 枚のハッシュがすべて異なった。終了後のセッションと該当 JVM は 0。
- 別の負例で 9000 文字の `say` を送った。初回は配信成功を期待して統合の試験を中断したが、ゲームの 256 文字制限による拒否だった。通常の試験には短文を使い、両構成で長文の拒否と配信前サーバーイベントの 9000 文字保持を別々に確認した。イベントは配信証明ではない。

## 制限の判断一覧

| 判定 | 対象 | 変更と理由 |
|---|---|---|
| 撤廃 | headless のマウス位置だけによる起動拒否 | SDL のポインター位置と入力フォーカスは別。代わりにフォーカス不可・非表示・捕捉なしを継続検査する。 |
| 撤廃 | move の距離 10、キー名の固定リスト | 距離は正の有限値。実際に歩けた距離で判定する。既存のキー別名は優先し、それ以外は SDL で解決する。不明なキーは拒否する。 |
| 撤廃 | inspect での登録必須、仮想要素での ID 専用クリック | 読み取りには保存 NBT、クリックには公開済みの仮想パスを使える。登録された意味値と操作可否は優先する。 |
| 緩和 | サーバーの読み取りと接続人数 | 名前・UUID・次元を指定できる。基準プレイヤーがいなくてもワールドや座標、ID から対象が決まる。基準なしの種類検索は複数なら拒否する。 |
| 緩和 | 同じ文字列の UI 候補 | 読み取りは曖昧なまま返す。クリックとホバーでは実際に操作できる候補を選ぶ。描画文字だけでボタンとは決めない。 |
| 緩和 | 長押し・ドラッグ・歩行・採掘 | 120・120・60・70 tick から各 400 tick。ドラッグは点数と間隔の積。20 TPS で約 20 秒、標準待ち時間は 30 秒。長時間キーを占有しないよう上限を残す。 |
| 緩和 | goto | タイムアウトの上限 60 秒を共通の 120 秒に合わせた。既定 15 秒。経路探索を無制限にせず、サーバーで着地を確認する。 |
| 緩和 | fixture | 日数を含む時刻と名前空間つきルールを受理。時刻はゲームの整数範囲 0～2147483647、同一ルールの別名指定は拒否。 |
| 緩和 | イベント | 種類 128→4096 文字、データ 8192→65536 文字。連番は 32 bit から非負の 64 bit に統一。長文でメモリを使い切らないよう各側の種類と JSON の合計を 33,554,432 文字に制限。4096 件より前に捨てる場合も `dropped` で判別する。 |
| 緩和 | ログ | 最新 200→4096 件。誤マスクや長い行の調査に限り `--raw` でマスクと短縮を解除できる。既定と自動診断は解除しない。 |
| 維持 | 認証・接続先・OS | ループバック、トークン、プロセス所有照合、強制終了の明示指定、URL・ダイアログ・クリップボード抑止を維持。他人の JVM や通常のデスクトップに作用させない。 |
| 維持 | 書き込みとファイル | 既存ワールドの明示許可・バックアップ、drive の既存ワールド禁止、パックの相対パスと重複検査、run ID と出力先の分離、snapshot 更新とテンプレート保存の明示指定を維持。誤上書きや復元不能を防ぐ。 |
| 維持 | suite・起動 | 状態共有は同じ構成と fixture の連続区間のみ。専用には fixture が必要。専用の開発用オフライン設定と EULA 同意の前提は変えない。 |
| 維持 | ゲーム操作 | give・teleport・位置確認は 1 人を前提とする。スタック・スロット・食料・回転・体力の検査、到達距離・視線・ゲームモード・既存押下・GUI 切替の検査はゲームの制約や誤操作防止のため。 |
| 維持 | 読み取りと探索 | チャンクは強制ロードしない。NBT は最大 64 MiB・深さ 256・100 万ノード、循環検査あり。goto は読み込み済み 4096 地点、段差 1 まで。ゲームスレッドを長く塞がない。 |
| 維持 | 応答と診断 | HTTP 要求 1 MiB、PNG 16 MiB、ログ末尾 1 MiB、イベント 1 ページ 512 件、各スレッドの時間制限を維持。大量転送・待ち続けを避ける。 |
| 維持 | 画面と動画 | 基準解像度・描画条件を固定。画像化文字を推測せず、描画のみの文字にはクリックしない。録画 1 回 120 枚・計 600 枚・60 fps・AVI 2 GiB 未満。描画負荷と形式上の制約を考慮し、長尺は分割する。同期収録は凍結中に毎 tick 1 増える値が必要。 |

## 再現手順

リポジトリ直下で実行する。Java 25 を使い、ビルドが終わってから起動する。各実行では新しい run ID を使う。

```powershell
.\gradlew.bat test --rerun-tasks
.\gradlew.bat build :packages:runner-cli:runnerJar
$jar = "packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar"
$ex = "packages/scenario/examples"
java -jar $jar run --scenario "$ex/limits-integrated.json" --headless --test-mod
java -jar $jar run --scenario "$ex/limits-dedicated.json" --headless --test-mod
java -jar $jar drive skill
java -jar $jar drive list --json
```

重複起動は **通常表示のウィンドウが開く**。表の通常側を `java -jar $jar run --scenario "$ex/title-smoke.json"` のように実行し、別の端末から同時に非表示側を `java -jar $jar run --scenario "$ex/inferred-dedicated.json" --headless` のように実行する。専用はサーバーの準備後にクライアントが始まる。実行中に jar を作り直さない。

個別回帰は JSON の `individual[].name` を同じ `run` に渡す。console・machine・nbt・full-read・limits 系だけ `--test-mod` を追加する。suite は `run-suite --suite "$ex/mixed-suite.json" --headless` の形式で 3 本を並列実行する。drive は [既存手順](../stage15/README.md) に `read --target player --player <名前またはUUID>`、`read --target world --dimension minecraft:the_nether`、`click --path virtual/power`、`logs --raw --limit 4096` を組み合わせた。生ログは共有しない。

複数プレイヤーの実接続、独自 Mod が登録した gamerule、最大連番到達、他 OS・GPU は今回の実機確認外。接続人数の分岐、名前空間の保持、連番上限とオーバーフローは単体テストで確認した。
