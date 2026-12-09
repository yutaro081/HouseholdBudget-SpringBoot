# issue 044：起動の手間を減らす

全体の位置づけは [実行計画書](execution-plan.md) を見てください。この文書は、[issue 044](../issues/044-起動の手間を減らす.md)（毎日用の起動のアイコン、開発用の起動でブラウザが開く、DevTools）の手順書です。

> **状態（2026年12月10日）**：☑ **完了**。段階 0〔文書〕、段階 1〔B：開発用〕、段階 2〔A：毎日用〕、段階 3〔仕上げ〕を行い、本人がパソコンで確かめた〔確かめ 1・2〕。タグ v1.30.0 のあと、本人が `install-daily.ps1` を実行して、毎日用が v1.30.0 に入れ替わった〔確かめ 3。7 章〕。テストは **3,191 件**〔段階 1 のあと 3,176 件、段階 2 のあと 3,191 件〕。始める前のテストは **3,171 件**〔issue 042 の完了時。段階 0 では流していない〕。

- ブランチ：`feature/issue-044-easy-start`〔`main` から作った〕。秘密情報：パスワード・接続先の値は、どこにも書かない・画面に出さない。
- 進め方：1 つの段階が終わったら止まって、確認を待つ。変更は、文書が先〔要件定義書 → 設計書 → この手順書〕、コードは後。**テスト〔文字を調べるもの〕が先**〔失敗を確かめてから、書く〕。コミットは、本人がパソコンで確かめて「ok」と言ったあとに Claude Code が行う〔ファイルは 1 つずつ指定〕。マージとタグも、「ok」のあとに Claude Code が行う〔全体のテストがすべて成功したときだけ。番号は本人に確かめる〕。push は本人。
- 文書：要件定義書は変えない〔5 章〕。設計書は、段階 0 で 1.6「動かす環境」を直した。CLAUDE.md には、段階 0 で、「全体のテストの前に、開発用のアプリを止める」を足した。README・ipad-demo・known-limitations・security・testing は段階 3。
- 今の決まりのまま：`th:utext` は使わない。検索は必ず `user_id` で絞る。CSRF 対策は無効にしない。アプリのコード〔Java・HTML・JavaScript〕は変えない〔044 は、起動のしかたと、開発の道具だけ〕。
- 「わざと壊して確かめる」は、守りに関わる所だけ。044 では、DevTools が jar に入らないこと〔段階 1〕、`127.0.0.1` だけで待ち受けること〔段階 2〕。
- この文書の行番号・値は、2026年12月6日の調査の時点のもの。

## 1. 決まったこと

| 番号 | 決まったこと | 決めた日 |
|---|---|---|
| 1 | 毎日用の置き場所：`%LOCALAPPDATA%\HouseholdBudget\`〔`household-budget.jar`、起動のスクリプト、`version.txt`、`logs\`〕。デスクトップのアイコンも、そこを指す | 12月6日 |
| 2 | 毎日用の窓は、最小化した黒い窓。窓を閉じれば止まる。止める用のアイコンは作らない | 12月6日 |
| 3 | `install-daily.ps1`〔jar を作って写す〕は、**本人が実行する**。Claude Code は、実行しない〔作るだけ〕 | 12月6日 |
| 4 | `launch.json` だけを `.gitignore` の除外から外してコミットする。ない `.env` を指す `envFile` の行は消す | 12月6日 |
| 5 | 8080 番が使われているとき：新しく起動せず、ブラウザだけ開く。使っているのが開発用のときだけ、「開発用が動いています」と知らせる | 12月6日 |
| 6 | `install-daily.ps1`：`main` で、変更がないことを確かめる。今の `main` がタグそのもの〔`git describe --exact-match`〕のときだけ、テストを飛ばして jar を作る〔`-DskipTests`〕。ないときは `.\mvnw clean package`〔テストも流れる〕。どちらにしたかを画面に出す。jar の中に DevTools があれば止める。8080 番が使われていたら、止まって知らせる〔`clean` が、動いているアプリの `target` を消すため〕 | 12月6日 |
| 7 | 段階の順：0 文書 → 1 B〔開発用〕→ 2 A〔毎日用〕→ 3 仕上げ | 12月6日 |
| 8 | CLAUDE.md の決まり：全体のテスト〔`.\mvnw clean test`〕の前に、8080 番を確かめる。使われていたら、止めてもらうよう頼んで待つ | 12月6日 |
| 9 | データベースを分けることは、issue 045 にする。044 では扱わない | 12月6日 |
| 10 | 毎日用は、`--server.address=127.0.0.1` で、自分のパソコンからだけ開けるようにする〔`application.properties` は変えない。開発用と、ipad-demo の手順は、今までどおり〕 | 12月6日 |

## 2. 調べた結果〔2026年12月6日〕

### 2.1 今の作り

- `pom.xml`：Spring Boot 4.2.0、Java 25。DevTools は入っていない。`spring-boot-maven-plugin` が、そのまま入っている。
- `.vscode/launch.json`：設定は 1 つ〔名前は `Spring Boot-HouseholdBudgetApplication<household-budget>`。Dashboard が作る形〕。`envFile` が `.env` を指すが、`.env` のファイルはない。`.vscode/` は `.gitignore` で除外されている。
- 環境変数〔`HB_DB_URL`・`HB_DB_USER`・`HB_DB_PASSWORD`〕：3 つとも「ユーザー」の範囲に設定されている〔値は見ていない〕。VS Code を使わずに起動しても読める。
- MySQL：サービス `MySQL97` は、パソコンの起動のときに自動で動く設定。
- Java：ユーザーの `PATH` と `JAVA_HOME` にある Pleiades の JDK 25。
- 8080 番：`server.address` の設定がなく、すべての宛先で待ち受ける。Java を許可するファイアウォールの規則は、どれも無効。
- PowerShell：実行ポリシーは、どの範囲も未設定。Windows PowerShell 5.1 は、BOM のない UTF-8 の日本語を読み違える。
- `application.properties`：エラーの詳細を出さない設定が入っている〔`spring.web.error.*`〕。DevTools が足す設定よりも、こちらが強い見込み。

### 2.2 調べて分かったことと、まだ動かして確かめていないこと

- `.\mvnw clean package` で `target\household-budget-0.0.1-SNAPSHOT.jar` ができる。`clean` で `target` は消える。
- `spring-boot-maven-plugin` は、DevTools を jar から外す〔もとからの仕組み〕。`java -jar` で起動したときも、DevTools は自分で止まる。テストの中でも自分で止まる。
- **まだ動かしていない**：`serverReadyAction` が効くか、DevTools が起動し直すたびにブラウザがまた開かないか〔Q044-1・Q044-2〕。

## 3. 段階〔1 段階 ＝ 1 コミット。コミットは確かめたあと〕

### 段階 0：文書

issue 044・045、手順書、設計書 1.6、CLAUDE.md。コードは変えない。

### 段階 1：B〔開発用〕〔テストが先〕

1. 失敗するテストを書く〔ファイルの文字を調べる形。件数を報告する〕：
   - `pom.xml` の DevTools が、`runtime` で `optional` であること。
   - `spring-boot-maven-plugin` に、DevTools を入れる指定〔`excludeDevtools` を `false` にする〕がないこと。
   - `launch.json` に、`serverReadyAction` があること。`envFile` がないこと。
   - `.gitignore` が、`launch.json` を除外しないこと。
2. 書く：`pom.xml` に DevTools、`launch.json` に `serverReadyAction`〔`envFile` の行を消す〕、`.gitignore`〔`.vscode/*` と `!.vscode/launch.json` の形〕。
3. わざと壊して確かめる：`optional` を外す、`excludeDevtools` を `false` にして、テストが失敗することを確かめて、戻す。
4. 本人がパソコンで確かめる〔Claude Code は、アプリを起動しない〕：
   - 開発用が動いていないことを確かめてから、VS Code の Dashboard と F5 の両方で起動して、**ブラウザが 1 回だけ開く**こと。
   - HTML・CSS を直して保存し、ブラウザで読み直す〔F5〕と、起動し直さずに変わること。
   - **Java を直して保存し、DevTools が起動し直したとき、ブラウザが何度も開かないか。**〔必ず確かめる。開く場合の案は、6 章の Q044-2〕
   - 開発用が動いているあいだ、`.\mvnw clean test` を流さない〔CLAUDE.md の決まり〕。
   - 〔段階 1 で足した〕開発用を止めてから `.\mvnw clean package -DskipTests` を流し、`jar tf target\household-budget-0.0.1-SNAPSHOT.jar | findstr devtools` で、何も出ないこと〔DevTools が jar に入っていない〕。
5. 関係するテストだけを流す。止まって、確認を待つ。

### 段階 2：A〔毎日用〕〔テストが先〕

1. 失敗するテストを書く〔文字を調べる形〕：
   - 2 つのスクリプト〔`install-daily.ps1`・`start-daily.ps1`。止めるスクリプトは作らない〕が、BOM 付きの UTF-8 であること。
   - `start-daily.ps1`：`--server.address=127.0.0.1`、待つ時間の上限、ログの場所、8080 番の確かめが入っていること。
   - `install-daily.ps1`：`main` の確かめ、`git describe --exact-match`、`-DskipTests` を付けるのはタグのときだけ、どちらにしたかの表示、jar の中の DevTools の確かめ、8080 番の確かめ、が入っていること。
   - どのスクリプトにも、環境変数の値・パスワードを表示する書き方がないこと〔`HB_DB_PASSWORD` の値を読んで出さない〕。
2. 書く：`scripts\install-daily.ps1`、`scripts\start-daily.ps1`。デスクトップのアイコンを作る所は、`install-daily.ps1` の中。`.gitattributes` に `*.ps1 text eol=crlf` を足す〔Q044-4。決まった〕。
3. わざと壊して確かめる：`--server.address=127.0.0.1` を外して、テストが失敗することを確かめて、戻す。
4. 本人がパソコンで確かめる〔`install-daily.ps1` は `main` でしか動かないので、3 回に分ける。12月7日に決めた〕：
   - **確かめ 1〔このブランチで〕**：`powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\install-daily.ps1` を実行し、「main ではありません」で止まること。
   - **確かめ 2〔段階 3 のあと、`main` にマージして全体のテストが通ったら、タグの前に〕**：
     - `install-daily.ps1` を実行。タグがないので「テストを流してから」と出て、jar が入る。
     - デスクトップの「家計簿」から起動し、ブラウザが開く。もう一度押すと、ブラウザだけ開く。
     - 開発用が動いているときに押すと、知らせが出る。開発用が動いているときに `install-daily.ps1` を実行すると、8080 番で止まる。
     - 窓を閉じると止まる。ログが `%LOCALAPPDATA%\HouseholdBudget\logs\` にある。
     - **MySQL を止める**〔管理者の PowerShell で `net stop MySQL97`〕。「家計簿」を押すと、知らせが出る。**確かめたら、必ず `net start MySQL97` で動かし直す。**
     - `localhost` がすぐ開くか〔Q044-5〕。
     - **問題が見つかったら、タグは付けずに止まる。**
   - **確かめ 3〔タグを付けたあと〕**：もう一度 `install-daily.ps1` を実行し、「テストを飛ばして」と出ること。
5. 止まって、確認を待つ。

### 段階 3：仕上げ

README〔起動方法に、毎日用と開発用〕、`docs/ipad-demo.md`〔毎日用ではなく、開発用の起動を使う、を 1 行〕、known-limitations〔開発用と毎日用は、同じデータベースで、同時には動かせない〕、security〔毎日用は自分のパソコンからだけ。DevTools は jar に入らない〕、`docs/testing.md`・README の件数、issue・手順書の状態。全体のテストは、`.\mvnw clean test` を 1 回だけ〔開発用を止めてから〕。

## 4. 困ること・気をつけること

- 開発用と毎日用は、**同じデータベース**を使う。どちらで入力しても、同じデータに入る〔issue 045〕。
- 開発用と毎日用は、同時には動かせない〔8080 番〕。毎日用が動いているあいだに VS Code で起動すると、開発用は失敗する。
- 開発用が動いているあいだに `.\mvnw clean test`、または `install-daily.ps1`〔`clean` を含む〕を流すと、`target` が消えて、開発用が止まる・おかしくなる。
- スクリプトは、BOM 付きの UTF-8 で保存する〔BOM がないと、Windows PowerShell 5.1 で日本語が読み違える。042 の作業で実際に起きた〕。Edit・Write で作ったあと、BOM を付ける。
- スクリプトは、環境変数の値を、画面にもログにも出さない。
- Java の場所は `JAVA_HOME` から探す〔Pleiades を新しくするとフォルダが変わる〕。見つからなければ知らせる。

## 5. 要件定義書の直し

なし。起動のしかたの決まりは、見当たらなかった〔設計書 1.6 にだけある〕。

## 6. 決まっていない点

| 番号 | 決まっていない点 | おすすめ |
|---|---|---|
| Q044-1 | `serverReadyAction` が、Dashboard と F5 の両方で効くか | **決まった（12月7日。段階 1）**：どちらから起動しても、ブラウザが 1 回だけ開いた。起動のしかたは、そろえない |
| Q044-2 | Java を直して DevTools が起動し直したとき、ブラウザが何度も開くか | **決まった（12月7日。段階 1）**：起動し直しても、ブラウザはもう一度開かなかった。対策は要らない |
| Q044-3 | 毎日用の、起動を待つ時間の上限 | **決まった（12月10日）**：90 秒〔ふだんの起動の時間は測っていない〕 |
| Q044-4 | `.gitattributes` に、`*.ps1` の改行の指定を足すか | **決まった（12月7日）**：足す〔`*.ps1 text eol=crlf`。`*.cmd` と同じ〕。スクリプトを作る段階 2 で、一緒に足す。BOM はテストで確かめる |
| Q044-5 | `127.0.0.1` で待ち受けたとき、`localhost` がすぐにつながるか | **決まった（12月10日。段階 2 の確かめ 2）**：`localhost` で問題なく開いた〔時間は測っていない〕。ブラウザで開く宛先は `localhost` のままにする |
| Q044-6 | ブラウザが自動で読み直す機能〔LiveReload〕 | **決まった（12月10日）**：使わない〔拡張機能が要るため。F5 で読み直す〕 |

## 7. 記録

- 2026年12月6日：調査〔コードも文書も変えず、報告〕。決めてほしいこと 1〜5 を、おすすめのとおりに決めた。足したこと 3 つ：タグのときはテストを飛ばす、DevTools の起動し直しでブラウザが何度も開かないかを必ず確かめる、全体のテストの前に開発用を止める〔CLAUDE.md〕。045 を別の issue にした。段階の順は B → A。段階 0 の文書を書いた。

- 2026年12月7日：段階 1〔B：開発用〕。テストを先に書き〔`DevToolsSetupTest` 5 件〕、コードを書く前に 4 件が失敗した〔「jar に入れる指定がない」は、今も満たしているので通る〕。`pom.xml` に DevTools〔`runtime`・`optional`〕、`launch.json` に `serverReadyAction`〔`envFile` の行を消した〕、`.gitignore` を `.vscode/*` と `!.vscode/launch.json` にした〔`settings.json` は今も除外され、`launch.json` だけが除外から外れたことを `git check-ignore` で確かめた〕。わざと壊して確かめた：`optional` を外す・`excludeDevtools` を `false` にすると、それぞれ 1 件が失敗し、戻すと通った。jar の中に DevTools がないことは、`.\mvnw package` が要るので、Claude Code は確かめていない〔段階 1 の確かめ 4 に足した〕。
- 2026年12月7日：段階 1 を本人がパソコンで確かめ、すべて問題なし〔ok〕。①Dashboard から起動：ブラウザが 1 回だけ開いた。②F5 から起動：1 回だけ開いた。③CSS を直して保存し F5：起動し直さずに変わった。④Java を直して保存：DevTools が起動し直したが、ブラウザはもう一度開かなかった。⑤`.\mvnw clean package -DskipTests` のあと、jar の中を見た：devtools は出なかった〔`jar tf` の代わりに `tar -tf` を使った〕。確かめで直したファイルは、本人が元に戻した。Q044-1・Q044-2 が決まった。
- 2026年12月7日：段階 2〔A：毎日用〕。テストを先に書き〔`DailyScriptsTest` 15 件〕、スクリプトを書く前に 15 件が失敗した〔ファイルがないためのエラー 14、`.gitattributes` 1〕。`scripts\install-daily.ps1`・`scripts\start-daily.ps1` を、BOM 付きの UTF-8・CRLF で作り、`.gitattributes` に `*.ps1 text eol=crlf` を足した。スクリプトは動かさず、PowerShell の文法の確かめ〔`Parser.ParseFile`〕だけ行い、誤りは 0。わざと壊して確かめた：`--server.address=127.0.0.1` を外す・タグでないときにも `-DskipTests` を付けると、それぞれ 1 件が失敗し、戻すと通った。Java が止まったかの確かめ〔`HasExited`〕で、MySQL が止まっているときに知らせる。デスクトップのアイコンの名前は「家計簿」にした。
- 2026年12月7日：段階 2 の確かめ 1 を本人が行った：このブランチで `install-daily.ps1` を実行すると、「今のブランチは main ではありません（feature/issue-044-easy-start）。main に切り替えてから実行してください。毎日用は入れ替えていません。」と出て止まった。日本語は文字化けしなかった〔BOM 付きの UTF-8 で読めている〕。段階 1 の確かめで入った `HouseholdBudgetApplication.java` の変更は、本人が `git restore` で戻した。確かめの順番〔3 回に分ける〕とアイコンの名前「家計簿」が決まった〔ok〕。
- 2026年12月7日：段階 3〔仕上げ〕。README の起動方法〔4 に開発用、5 に毎日用〕、`docs/ipad-demo.md`〔毎日用のアイコンは使わない〕、`docs/known-limitations.md`〔同時に動かせない、同じデータベース、止め方〕、`docs/security.md`〔毎日用の起動の行〕、`docs/testing.md`・README の件数を直した。全体のテストの前に 8080 番が使われていたので止まり、本人が止めたあとに `.\mvnw clean test` を流した：3,191 件、すべて成功。
- 2026年12月10日：段階 2 の確かめ 2 を本人が行い、すべて問題なし。①`install-daily.ps1`：テストを流してから jar を入れ、デスクトップに「家計簿」ができた。②「家計簿」から起動して、ブラウザが開いた〔`localhost` で問題なく開いた。時間は測っていない。Q044-5〕。③もう一度押すと、ブラウザだけ開いた。④開発用が動いているときに押すと、知らせが出た。そのときの `install-daily.ps1` は、8080 番で止まった。⑤窓を閉じると止まった。ログは `%LOCALAPPDATA%\HouseholdBudget\logs\` にあった。⑥MySQL を止めて押すと、知らせが出た〔そのあと MySQL は動かし直した〕。issue 044 を完了にした。
- 2026年12月10日：本人が push した。確かめ 3：タグ v1.30.0 のあとに `install-daily.ps1` を実行し、毎日用の `version.txt` が「v1.30.0（2026-12-10 08:34 に入れ替え）」になった〔Claude Code がファイルを読んで確かめた。画面に「テストを飛ばして jar を作ります」と出たかは、本人の報告に書かれていないので、記録していない。スクリプトは、タグそのもののときだけ、版の欄にタグの名前をそのまま書く〕。Q044-3・Q044-6 を決まりにした。

## 8. 後回し

- 本番と開発のデータベースを分けること：[issue 045](../issues/045-本番と開発のデータベースを分ける.md)。
- 毎日用を、8080 番以外で、開発用と同時に動かすこと：しない〔ログインの Cookie が、番号が違っても同じ `localhost` に付く〕。
