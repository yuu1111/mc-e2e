package dev.mce2e.runner;

import java.util.Map;

final class DriveSkill {
    private DriveSkill() {}

    static String text(Map<String, String> verbs) {
        StringBuilder text = new StringBuilder("""
                # mc-e2e drive — agent 用操作手順

                Java 25 と Windows の GPU 環境を使う。リポジトリのルートで次を実行する。
                `drive` は下記の PowerShell 関数。1 回の呼び出しで 1 操作し、ゲームは stop まで残る。

                ```powershell
                .\\gradlew.bat build :packages:runner-cli:runnerJar
                function drive { java -jar packages/runner-cli/build/libs/runner-cli-0.2.0-all.jar drive @args }
                drive start --headless --json
                drive list
                drive wait --client '{"screen":"TitleScreen","overlay":null,"titleFadeComplete":true}' --timeout-ms 60000
                drive screen
                drive click --label-key menu.options
                drive key --key escape
                drive stop
                ```

                画面確認は意味・状態・イベントを優先する。screen に semantic があれば role、name、state、value、actionable を読み、
                ID で操作する。明示情報がなければ `drive infer` で一覧を読み、候補を一つに絞る。
                source:explicit は明示登録、inferred は自動取得。クリックや hover の element は操作前の値。
                `drive infer --slot 0 --op hover` 後は描画を待ち、再度 infer でツールチップを確認する。
                `drive infer --label-key menu.options --op click` などで操作し、効果は画面やサーバーで照合する。
                例: `drive read --target blockEntity --x 0 --y 100 --z 2`。画像比較は見た目の検証だけに使う。
                read の --player は名前または UUID。--dimension は player 以外で有効。単独接続なら現在地、基準なしは overworld。
                inspect は登録済みなら source:explicit、未登録 BlockEntity は source:nbt。
                同名の描画文字と Widget がある場合、infer の操作では使える候補に絞る。複数なら ambiguous。
                仮想要素は click --path virtual/power のように指定できる。
                read は信頼できるローカルのテスト環境専用。保存 NBT の任意のキーや文字列も取得する。
                認証情報や個人情報をテストデータに含めない。出力や実行レポートは確認せずに共有しない。
                既定の上限は --max-bytes 4194304（256～67108864）、--max-depth 64（1～256）、
                --max-nodes 100000（1～1000000）。truncated が true なら truncationReasons を確認する。
                省略された値を「存在しない」と判断しない。独自 GPU 描画や画像内の文字は infer で読めない。
                fps は再生速度。frames は描画枚数だけを指定する。動的収録は tick freeze 後に録画開始し、
                `drive record --mode ticks --frames 5 --x 0 --y 100 --z 2 --id gauge --field phase` を使う。
                inspect と意味情報の整数値が毎 tick 1 増える場面に限る。終了後は録画を止め tick unfreeze する。
                粒子と描画時計は同期しないので、通知が消えてから同じ進行度の不透明な領域を比較する。
                仮想要素の operate は受付結果。効果は inspect、semantic、events で照合し、拒否は reason を読む。

                ## 接続と出力

                - 例は接続先が 1 つのとき。複数なら各動詞の後に --run-id ID または --profile DIR を付ける。
                  start が返す runId は再利用せず、毎回新しい ID を使う。--repo-root DIR で基準を変更できる。
                - profile/drive/<ID> と packages/agent-{client,server}/run の発見ファイルを探す。
                  --profile は client/ と server/ の親または単独のゲームディレクトリ。run と suite は自動選択しない。
                  PID と認証付き /health を確認する。発見ファイルには秘密があるので表示・共有しない。
                - 通常は整形表示。動詞の後に --json を付けると標準出力は JSON 1 個だけ。
                  成功は {"ok":true,"data":{...}}、失敗は {"ok":false,"error":{"code":"...","message":"..."}}。
                  終了コードは 0 成功、1 接続・操作・ファイルの失敗、2 引数エラー。警告は標準エラー。
                - 引数は --名前 値。JSON オブジェクトや配列は 1 引数で渡す。PowerShell 7.4 以上を推奨。

                ## 動詞

                """);
        verbs.forEach((verb, usage) -> text.append("- `").append(verb).append("` ").append(usage).append('\n'));
        return text.append("""

                ## ワールド操作例

                ```powershell
                drive start --server integrated --headless --fixture packages/scenario/fixtures/gameplay.json
                drive state --side server
                drive look --yaw 0 --pitch 35
                drive interact --target block --x 2 --y 100 --z 4
                drive observe --target block --x 2 --y 100 --z 4
                drive move --direction back --distance 1
                drive wait --frames 3
                drive shot --out "artifacts/drive/view-$(Get-Date -Format yyyyMMddHHmmss).png"
                drive logs --level INFO --mod mce2e_client --limit 3
                drive stop
                ```

                - events は client と server で別の連番を持つ。操作前の latest を控え、操作後は --after に渡す。
                  例: `drive events --side client --type screen --after 0`。4096 件または総量 32 Mi 文字で古い順に破棄。
                  種類は 4096 文字まで、データは 65536 文字を超えると truncated。after は非負の 64 bit 整数。
                  goto は足元の整数座標を指定する。歩行と 1 段のジャンプのみ。成功時は serverConfirmed が true。
                  --timeout-ms は 1～120000。unreachable、timeout、screen_open などは原因を取り除いて再試行する。
                - shot は新規 .png にのみ保存する。相対パスは --repo-root 基準。画像は artifacts/ 配下に置く。
                - wait は状態の部分一致を待つ。--timeout-ms は 1～120000。frames は 1～10000。
                  logs は --level TRACE|DEBUG|INFO|WARN|ERROR|FATAL、--mod ID、--limit 1～4096。末尾 1 MiB が対象。
                  --raw はマスクと行の短縮を解除する。秘密やパスを含み得るため共有しない。
                - key / mouse は --mode press|release|hold。hold は --ticks 1～400。mouse の既定は click。
                  key は従来の別名のほか SDL が解決できるキー名（例: F8）を指定できる。
                  --modifiers は JSON 配列。例: --modifiers '["shift"]'。key の繰り返しフラグは --repeat。
                - GUI 上で押したまま移動する例: `drive mouse --mode drag --x 223 --y 199 --points '[{"x":262,"y":199},{"x":301,"y":199}]' --ticks 2`。
                  points は始点を除く 1～400 点。点の間隔は正の tick 数（既定 1）。点数との積は 400 以下。
                  `operate --op drag` は意味上の移動で、マウスの軌跡を再現しない。
                - move は forward/back/left/right、--distance は正の有限値、--ticks は 1～400。
                  入力・移動・採掘は停止漏れを避けるため最長 400 tick。応答待ちは既定 30 秒。
                  interact / observe は --target block --x X --y Y --z Z または --target entity と
                  --entity 種類 / --entity-id 整数。give / teleport は接続プレイヤーが 1 人のときだけ使う。
                - 統合の既定はタイトル画面。ワールド操作には起動時に --fixture を渡す。専用は --server dedicated
                  で既定の gameplay ワールドに接続する。専用は開発用のオフライン設定で EULA 同意を前提とする。
                  --headless は非表示にするだけで GPU は必要。省略すれば通常表示。マウス位置フラグだけでは起動失敗にしない。
                  非表示・フォーカス不可を要求し、入力フォーカスやマウス捕捉を許可しない。
                  fixture の time は 0～2147483647。gamerules は名前空間付き ID も可。
                - 生成設定やパックは起動時のみ。既存ワールドは起動対象外。fixture は接続中のワールドを変更する。
                  command はサーバー権限。信頼できるコマンドとファイルだけを使う。
                - screen に表示された path またはラベルを使う。GUI がない間は state を使う。移動や攻撃は
                  メニューを閉じ、tick 凍結を解除して実行する。受付と効果を区別し wait / observe で確かめる。
                  タイムアウトした操作は重複実行せず状態を調べる。終了時は必ず自分のセッションを stop する。
                """).toString();
    }
}
