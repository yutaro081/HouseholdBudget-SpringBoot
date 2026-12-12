# issue 052：ふり返りのメモ

全体の位置づけは [実行計画書](execution-plan.md) を見てください。この文書は、[issue 052](../issues/052-ふり返りのメモ.md) の手順書です。

> **状態（2026年12月12日）**：手順 1（要件定義書・設計書の直し）が終わり、相談役に見せる前。コードは、まだ。

- ブランチ：`feature/issue-052-review-memo`。
- 進めるモデル：Opus（守りに関わるため）。
- **IP アドレス、サーバーやパソコンの名前、tailnet の名前、パスワードは、どこにも書かない**（`（…）` は、かっこも含めて、自分の値に置きかえる）。

## 1. 決まったことと、決まっていない点

| 番号 | 点 | 決まり（または、おすすめ） |
|---|---|---|
| Q052-1 | 文字数の上限 | **決まった：1,000 文字**（本人。Duet のコメントの決まりを外したので、長いメモに備える）。改行は 1 文字と数える |
| Q052-2 | 改行 | 使える。画面でも改行のまま出す（`white-space: pre-wrap`。`th:utext` は使わない） |
| Q052-3 | 欄に `maxlength` を付けるか | **決まった：付けない**（貼った長い文を、ブラウザが黙って切るため）。欄の横に「1,000 文字まで」と書く |
| Q052-4 | 消すときの確認 | **決まった：出す**。文は「2026/12/12 14:30 のメモを削除します。よろしいですか？」 |
| Q052-5 | 保存のときの確認 | **決まった：出さない** |
| Q052-6 | 件数の上限 | **決まった：1 人・1 季節につき 256 件** |
| Q052-7 | メモを書ける季節 | 表示できる季節の全部（2000 年 春〜2100 年 冬） |
| Q052-8 | 日時の表示 | 「2026/12/12 14:30」（日本時間。秒は出さない）。同じ日時なら、あとから保存したほうを上 |
| Q052-9 | 欄と一覧の順 | 書く欄が上、一覧が下。科目が 0 件でも出す |
| Q052-10 | 保存・削除のあと | **決まった：同じ季節の、メモの欄の位置**（`#review-notes`）。結果の文もメモの欄に出す |
| Q052-11 | メモの直し | 作らない（消して、書き直す） |
| Q052-12 | `demo` のメモ | **決まった：コードでは入れない。** クラウドと家のパソコンの `demo` に、画面から 2〜3 件ずつ入れる（今の冬と、秋） |
| Q052-13 | Duet で使うアカウント | **決まった：試すのは `demo`、ふだんは `yutaro`**（本人。画面の中身が Anthropic に送られることは、分かったうえで決めた） |
| Q052-14 | Duet が開いて保存できるか | 本人が `demo` で試す。**コードを書く前に**、今の画面（予算の画面など）で、欄に書いて「保存」を押せるかを見る |
| Q052-15 | タグの番号 | `v1.31.0`（機能が増えるため）。マージを頼むときに決める |
| Q052-16 | 保存の URL に年と季節がないとき | **決まった：404**（設計書 2.4）。ないと「今の季節」になり、季節の変わり目に開いたままの画面から保存すると、表示していない季節に入るため。画面のフォームは、いつも両方を送る |

## 2. 作るもの

| 種類 | 中身 |
|---|---|
| 表 | `review_notes`（`id`、`user_id`、`season_year`、`season`、`body`、`created_at`。`body` は VARCHAR(1000)、`created_at` は DATETIME）。`schema.sql` に `CREATE TABLE IF NOT EXISTS` で足す。起動のときに作られ、手で `ALTER` は流さない |
| URL | `POST /comparison/notes?year=…&season=…`（保存）、`POST /comparison/notes/{id}/delete`（削除） |
| クラス | `ReviewNote`、`ReviewNoteRepository`、`ReviewNoteService`、`ReviewNoteForm`。画面は `ComparisonController` に足す |
| 画面 | `comparison/index.html` の下に、書く欄と一覧 |

`review_notes` は、開発中に列の形を変えたくなったら、手で `DROP` が要る（`IF NOT EXISTS` は、今ある表を変えないため）。

## 3. 手順と日程

| 手順 | すること | だれ | 目安の日 |
|---|---|---|---|
| 0 | 1 章を決める。Q052-14 を `demo` で試す | 本人 | 12/12 |
| 1 | 要件定義書 → 設計書を直す（4・5 章） | Claude | 12/13 |
| 2 | 先に失敗するテストを書き、表・コード・画面を作る。全体のテスト | Claude | 12/14 |
| 3 | ブラウザで確かめる。守りの差分を相談役に見せる。「ok」でコミット。`security.md`・`known-limitations.md`・`features.md` も直す | 本人と Claude | 12/15 |
| 4 | 6.1 の権限の確かめ（家とクラウド）。`main` にマージ、全体のテスト、タグ。毎日用に入れて確かめる。push は本人 | Claude と本人 | 12/16 |
| 5 | クラウドの jar を入れ直す（6 章）。クラウドと家の `demo` にメモを入れる。Duet で通して練習し、`ipad-demo.md` を直す | 本人と Claude | 12/17 |
| 6 | 予備の日 | — | 12/18 |

**打ち切り**：12 月 16 日の夜に手順 3 の「ok」が出ていなければ、面接のあとに回す。そのとき、クラウドは触らない。

### テストで確かめること

- 他人のメモが、一覧に出ない。他人・存在しない ID の削除は 404 で、消えない。
- CSRF のトークンがない保存・削除は 403 で、何も変わらない。ログインしていないと開けない。
- 空・空白だけ・改行だけはエラー。1,000 文字は保存でき、1,001 文字はエラー。改行（CRLF）は 1 文字と数える。
- `<script>` を入れても、文字として表示される。
- 季節が範囲外・不正・片方だけ・両方なしなら 404 で、保存されない。
- 表示している季節のメモだけが、新しい順に並ぶ。冬（年をまたぐ）も同じ。
- 上限の 256 件をこえる保存は、断る。
- 画面から送った `userId` や `createdAt` は、使わない。
- 守りの所（他人のデータ、入力チェック、CSRF）は、わざと壊して、テストが失敗することを確かめる。

## 4. 要件定義書の直し（2026年12月12日に直した）

3 章（機能一覧）、4.1、4.4 の最後（ふり返りのメモ）、5 章（1,000 文字）、8 章（直しと、AI で文を作ること）。6 章と 7 章は変えない。

## 5. 設計書の直し（2026年12月12日に直した）

章と節の番号は変えない。足したのは、2.2・2.3・2.4・2.6・2.7、3.7・3.8・3.9・3.10、**3.13（新しい節：表）**、4.4.1・4.4.2・4.5・4.6・4.7・4.8、**5.19（新しい節：処理の流れ）**、6.2・6.4、7.5・7.6・7.8。

## 6. クラウドへの入れ直し（手順 5）

### 6.1 入れ直しの前に、権限を確かめる（本人）

設計書 3.13 は、アプリの利用者（`hb_app`）に `CREATE` の権限があることを前提にしている（起動のときに `review_notes` を作るため）。クラウドの `hb_app` は 12 月 11 日に手で作ったので、まだ確かめていない。**手順 4（マージ）より前に、家とクラウドの両方で**確かめる。

1. 家（PowerShell）とクラウド（`ssh opc@（サーバーの名前）` で入る）で、それぞれ root で入り、利用者の名前と、ホストの部分を見る。

   ```sql
   SELECT user, host FROM mysql.user WHERE user = 'hb_app';
   ```

2. 1 で出たホスト（ふつうは `localhost`）で、権限を見る。

   ```sql
   SHOW GRANTS FOR 'hb_app'@'localhost';
   ```

3. `householdbudget.*` の行に、**`CREATE`・`INDEX`・`REFERENCES`** の 3 つがあるかを見る（表を作る・索引を付ける・外部キーを付けるのに要る）。結果は、権限の名前だけを Claude に伝える。

| 結果 | すること |
|---|---|
| 3 つともある | そのまま入れ直してよい |
| 足りない | 入れ直しの前に、どちらかを行う。①権限を足す（下の SQL。おすすめ。README の起動方法と同じ権限になる）。②`schema.sql` の `review_notes` の `CREATE TABLE` を、root で手で流す |

```sql
GRANT CREATE, INDEX, REFERENCES ON householdbudget.* TO 'hb_app'@'localhost';
```

- 権限が足りないまま入れ直すと、起動のときに `schema.sql` が失敗して、アプリが起動しない（6.2 の「起動しないとき」で前の版に戻せる）。
- 家の毎日用で先に確かめる（手順 4）ので、家の権限は、そこで分かる。クラウドの権限は、家とは別に確かめる。

### 6.2 入れ直す

タグを付けて、毎日用で確かめたあとに行う。サーバーの今の版は `v1.30.2`。表は、アプリの起動のときに自動で作られる（`hb_app` には `CREATE` の権限がある）。

| 順 | だれ | すること |
|---|---|---|
| 0 | 本人 | 6.1 の権限の確かめ（家とクラウド） |
| 1 | 本人 | `scripts\install-daily.ps1` でタグの jar を作り、家で確かめる |
| 2 | 本人 | 家の PowerShell で、版と控えの値を見て、サーバーに送る（下の A） |
| 3 | Claude | 今の jar を控えてから、入れ替えて起動し直す（下の B） |
| 4 | 本人 | iPad から `demo` でログインし、予実比較でメモの保存と削除を試す。取引と予算が前のままかを見る |
| 5 | 本人 | 面接で見せるメモを入れる（Q052-12。家のパソコンの `demo` にも） |

Tailscale SSH は、ブラウザでの承認を求めることがある（承認は 12 時間）。

A（家のパソコン）：

```powershell
Get-Content "$env:LOCALAPPDATA\HouseholdBudget\version.txt"
Get-FileHash "$env:LOCALAPPDATA\HouseholdBudget\household-budget.jar"
scp "$env:LOCALAPPDATA\HouseholdBudget\household-budget.jar" opc@（サーバーの名前）:/tmp/
```

B（サーバー）：

```bash
sha256sum /tmp/household-budget.jar          # 家の値と同じこと
sudo cp -p /opt/household-budget/household-budget.jar /opt/household-budget/household-budget.jar.prev
sudo install -m 644 /tmp/household-budget.jar /opt/household-budget/household-budget.jar
rm /tmp/household-budget.jar
sudo systemctl restart household-budget
sleep 30
systemctl is-active household-budget
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/login   # 200
sudo ss -tlnp | grep java                    # 127.0.0.1:8080 だけ
```

**起動しないとき（前の版に戻す）**：原因は `sudo journalctl -u household-budget -n 50` で見る。

```bash
sudo install -m 644 /opt/household-budget/household-budget.jar.prev /opt/household-budget/household-budget.jar
sudo systemctl restart household-budget
```

前の版は `review_notes` を使わないので、表が残っていても動く。データベースは戻さなくてよい。

## 7. 記録

- 2026年12月12日：案と手順書を作った。
- 2026年12月12日：本人が 7 点を決めた（文字数は 1,000、試すのは `demo`・ふだんは `yutaro` など）。要件定義書、設計書の順に直した。設計書を直すときに Q052-16 を足した。
- 2026年12月12日：相談役に見せた。Q052-16 は 404 に決めた。秒までの日時・同時の保存・絵文字・Duet の扱いは、そのまま（本人）。6.1（`hb_app` の権限の確かめ）を足した。
