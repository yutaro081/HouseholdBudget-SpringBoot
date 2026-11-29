# issue 036：トップの見出しの行とメーターを見直す

全体の位置づけは [実行計画書](execution-plan.md) を見てください。この文書は、[issue 036](../issues/036-トップとメーター.md)（メーターを全部赤に、季節のメーターを見出しの右に、列の入れかえ、強調と凡例を減らす）を進めるための手順書です。

> **状態（2026年11月29日）**：● **完了**。段階 0〜7-4 はコミット済み。段階 8〔仕上げ〕で、テストの件数と文書をそろえ、古い注釈を直した〔23 章。コミットは本人〕。`.\mvnw clean test` は 3,093 件成功。残りは 22 章の「後回し」〔README の画像の撮り直しを含む〕。

- ブランチ：`feature/issue-036-top-meter`。秘密情報：パスワード・接続先の値は、どこにも書かない。
- 進め方：1 つの段階が終わったら止まって、確認を待つ。変更は、文書が先〔要件定義書 → 設計書 → この手順書〕、コードは後。**テストが先**〔失敗を確かめてから直す〕。コミットと push は本人。
- 文書は、**段階ごとに、その段階の分だけ直す**〔035 と同じ。どこで止めても、文書とアプリが食い違わないように〕。設計書・`docs/features.md`・`docs/testing.md`・README は、段階 0 では触らない。
- 今の決まりのまま：計算は Service がして渡し、テンプレートでは計算・判定をしない。`style` 属性には数字と固定の文字だけ。見た目は `style.css` に書き、色は CSS の変数にする。文字の大きさは 4 段〔34px の例外はログインの画面だけになる〕。`th:utext` は使わない。CSRF 対策は無効にしない。JavaScript は使わない。
- 実行計画書の進捗表には、036 の行を足さない〔表は 015 で止まっているため〕。
- 始める前のテストの件数：**3,057 件**〔`.\mvnw clean test`、失敗 0。2026年11月25日〕。

## 1. 決まったこと〔2026年11月25日・本人〕

理由は [issue 036](../issues/036-トップとメーター.md) に書いた。

| 番号 | 決まったこと |
|---|---|
| 1 | **メーター〔4 か所〕は、予算を超えたら棒を全部赤にする**〔issue 020 の「超えた部分だけ赤」を変える〕。「+○%」は今のまま |
| 2 | **`MeterScale.Meter` を (budgetPermille, barPermille, over, todayPermille, overflowPercent) にする**。`overStartPermille`・`overPermille` は消し、`normalPermille` は `barPermille` に名前を変える。棒は 1 本、超えたら `top-meter-over` を足す。CSS の「右だけ丸める」はなくす |
| 3 | **「今日」の線と予算の線に、1px の白い縁**〔`box-shadow`、変数 `--hb-meter-halo`〕。点線と実線が見分けられるかは、本人がブラウザで確かめる |
| 4 | **予算が 0 円のとき**〔今週の科目の行・合計・季節〕は、棒も予算の線も出さない。合計と行で、棒を出す条件〔予算が 0 より大きい〕を同じにする。チップの決まりは変えない |
| 5 | **予算の線の下の文字**：季節のメーターは「予算 94,000円」〔金額つき、カンマ〕、予実比較のカードは「予算」のまま。部品の `withLabel` を、出す文字を渡す形に変える |
| 6 | **見出しの行ごと、白いカード 1 枚**。左に「今日は…」〔小さく〕と h1 の 2 段、右に季節のメーターと見込みの文。992px 以上で左右、未満は上下。上でそろえる〔「今日は…」の下の余白を `--hb-space-2`〕。→ 段階 5-1 の本人の直しで、「今日は…」はなくし、992px 以上の h1 はカードの上下の真ん中にした |
| 7 | **「予実比較を見る」のボタンを外す** |
| 8 | **左のまとまり**〔「この季節に使った合計」「○円 / 予算 ○円」「残り ○円」〕を**なくす**。`TopView` の `seasonActual`・`seasonRemaining` を消す。守りのテストは、棒の長さと使った割合で確かめ直す |
| 9 | **季節の予算が 0 円・未設定**のときは、メーターの場所に文とリンク〔未設定：今の文。0 円：「今の季節の予算が 0 円です。予算の画面で設定してください」〕 |
| 10 | **見込みの文**：メーターの下に 2 行のまま。1 行目は 13px の灰色、2 行目は 16px・本文の色・太字なし〔1.25rem の部分はやめる〕。超えるときの「予算の ○%」の赤は残す。→ 1 行目はなくした〔19〕 |
| 11 | **今週の科目のひとこと**：16px・本文の色・太字なし。超えるときの赤は残す |
| 12 | 「1 日あたり あと約 ○円 使えます」は出さない |
| 13 | **左右の列を入れかえる**：左に今週の進み具合〔`minmax(0, 1fr)`〕、右に円グラフ → きょうのひとこと〔470px〕。HTML の順も入れかえる〔`order` は使わない〕。→ 右の列は 500px にした〔段階 7-4〕 |
| 14 | **案 A**：今週の合計のメーターにだけ「今日（水）」と「週の予算」の文字。科目の行は線だけ。合計のメーターの上下の余白は `--hb-space-3`〔段階 7-3 で、科目の行の線もなくした。決まったこと 20〕 |
| 15 | トップの凡例と「点線は『今日』（週の ○ 日目）」をなくす。注記は「週の予算＝季節の予算 ÷ 13（100円単位で切り上げ）。使い残し＝週の予算の 1/3 以下」の 1 行。title は使わない |
| 16 | 今週の科目の並びは登録順のまま。予実比較の凡例 2 つは 036 では変えない〔並びは段階 7-3 で、使った額の多い順に変えた。決まったこと 20〕 |
| 17 | **段階**：4 章のとおり。5-1〔画面〕と 5-2〔値と守り〕を分ける〔守りの段階は、相談役が差分を読んでからコミットするため〕。わざと壊す確かめは、守りと、いちばん大事な正しさのテストに行う |
| 18 | **円グラフの一覧の金額の赤**〔2026年11月26日・本人。段階 7-2〕：「今週 何に使ったか」の一覧で、今週の予算を超えた科目の金額だけを赤〔`--hb-over`〕にする〔issue 024 の「一覧には判定を出さない」を変える〕。青・予算内の印・状態の文・チップは付けない。判定は Service で済ませて渡す〔`BudgetColorJudge` と、今週の科目の行と同じ値。テンプレートで比べない〕。「その他」の行は赤にしない。理由は issue 036 |
| 19 | **見込みの文の 1 行目をなくす**〔2026年11月27日・本人。段階 6-2〕：「季節は ○% 過ぎて、予算は ○% 使いました。」をなくし、2 行目「このペースだと、季節の終わりには 約 ○円（予算の ○%）の見込みです。」だけを残す。理由〔本人〕：要らない。「季節は ○% 過ぎて」は棒の上の「今日（○%）」と同じ数字で、「予算は ○% 使いました」は棒の長さで分かる。段階 6 で小さい灰色にして見たうえで、なくすと決めた。1 行目だけが使う `TopView.seasonUsedPercent` と `top.landing.line1`、1 行ずつ分ける span と CSS〔`.top-season-pace-line`・`.top-season-pace-fact`〕もなくす。`PeriodProgress.usedPercent` は、予実比較のカードが使うので残す。段階は 7 のあと、7-2 の前に行う |
| 20 | **今週の進み具合の行と線**〔2026年11月29日・本人。段階 7-3〕：週の予算が 0 円か未設定で今週の実績が 0 円の科目の行は出さない〔予算があって実績 0 円の行は出す。合計の行はいちばん上〕。科目の行は、今週の実績〔100 円単位に切り上げた額。円グラフの一覧と同じ〕の多い順、同じなら登録順。科目の行のメーターには「今日」の線も予算の線も出さない〔棒だけ。縮尺は合計と同じ〕。合計の行は今のまま。予実比較の並び、予算設定の並び、今週の科目のひとことの選び方は変えない。理由は issue 036。決まったこと 14〔科目の行は線だけ〕と 16〔登録順のまま〕を、この点で変えた |
| 21 | **右の列のカードの置き方**〔2026年11月29日・本人。段階 7-4〕：992px 以上で、右の列の円グラフとひとことのすき間を、左の「今週の進み具合」のカードの上下の真ん中に置く〔円グラフは下寄せ、ひとことは上寄せ。カードは引き伸ばさない〕。要件定義書は変えない。理由は issue 036。ブラウザで見て残すか決める。→ 本人が残した。本人の直しで、季節のカードの下を `--hb-space-5`、右の列を 500px〔いったん 520px にした〕 |

## 2. 調べた結果〔2026年11月25日〕

### 2.1 今の作り〔コードで確かめた〕

- 季節の値は、`TopService.top` が `ComparisonService.compare(...).total()` をそのまま使う〔予算は設定した科目の合計で、1 つもなければ null。実績は全科目の合計〕。棒は `MeterScale.of(予算, 実績, 季節の進み)`。
- 今週の行：週の予算 ＝ 季節の予算 ÷ 13 を 100 円単位で切り上げ〔未設定は null、0 円は 0〕。色は `BudgetColorJudge`。棒は `MeterScale.of(週の予算, 実績, 週の進み)`。合計の行の予算は、設定した科目の週の予算の和。
- 今の画面の 3 つの場合：
  - 予算を超えたとき：「残り -500円」〔黒い文字〕。棒は 70% まで通常色、そこから赤。
  - 季節の予算がすべて 0 円：`seasonBudget` は 0〔予算の行がなければ null〕。使っていれば棒の全体が赤。見込みの文は出ない。
  - 週の予算が 0 円の科目：「0円 / 0円」、チップなし。それでも空の棒と、70% の位置の予算の線が出る〔テンプレートは null だけを外している〕。

### 2.2 明るさの差〔コントラスト比。WCAG の式で計算した〕

| 組み合わせ | 比 |
|---|---|
| 今日の点線 `#24302F` と 棒の地 `#E2E8E8` | 11.01 |
| 今日の点線と 緑の棒 `#0F8F8E` | 3.47 |
| 今日の点線と 赤の棒 `#C62828` | **2.43** |
| 予算の線 `#56625F` と 赤の棒 | **1.13** |
| 予算の線と 緑の棒 | **1.61** |
| 白と 赤の棒／緑の棒／棒の地 | 5.62／3.93／1.24 |
| 今日の点線と 白／予算の線と 白 | 13.65／6.35 |
| 棒の地 `#E2E8E8` と ページの地 `#F6F8F8` | **1.16** |

- 予算を超えたときは、棒の長さが 700 以上で、「今日」の線は 700 以下なので、**2 本の線は、いつも赤の上に乗る**〔`MeterScale` から確かめた〕。

### 2.3 線の横の位置〔`MeterScale`・テンプレート・CSS から確かめた〕

- 「今日」の線は、`TopService` が週の進みを 1 回だけ計算し、合計にも全部の行にも同じ値を渡す。`MeterScale.of` は、予算を見る前に「今日」の位置を決める。予算の線は、どの行も `BUDGET_PERMILLE`〔700〕。
- 合計の行も科目の行も `.top-week-row` で、左右の余白は同じ。メーターの部品の右の列〔「+○%」〕は `3.25rem` の固定の幅なので、文字が長くても左の棒の幅は変わらない。
- このため、合計に付ける「今日」「週の予算」の文字と、科目の行の線は、どの行でも同じ横の位置になる。ずれるのは、棒の列が `min-width: 8rem` より細いときだけ〔推測：幅 320px の画面でも約 190px あり、起きない〕。
- 合計の週の予算が null・0 円になるのは、どの行も null・0 円のときだけ。段階 2 のあとは、そのとき 9 行にも棒が出ないので、線の説明がなくなっても困らない。

### 2.4 合計の行に文字を付けたときの高さ〔CSS から計算。推測〕

- 今の合計の棒は、上 8px・下 0。「予算」の文字は `margin-top: -0.5rem` で上に引き上げているので、そのままだと文字が棒に約 5px 重なる。→ 合計のメーターの上下を `--hb-space-3` にする〔決まったこと 14〕。
- 合計の行は、約 62px から約 114px になる〔「今日」の行 24px、余白 +16px、「週の予算」の行 約 11.5px〕。「今日（水）」の文字は、上の文字の行に約 3.6px はみ出す。重なって見えたら、合計の `.top-meter-box` に `margin-top: var(--hb-space-1)` を足す。

### 2.5 ヘッダーの「予実比較」〔テンプレートと CSS から確かめた〕

- ヘッダーには、幅で変える CSS がない〔ハンバーガーもない〕。`.app-header-inner` と `.menu` が折り返すだけ。「予実比較」は、メニューの直接のリンク〔「設定」の中ではない〕で、高さ 44px。どの幅でも見えていて、1 回で押せる。
- 推測：375px くらいでは、ヘッダーが 4〜5 段になる。

### 2.6 見出しの行の幅〔推測〕

`main.top-wide` の最大の幅は 1280px〔確かめた〕。見出しの左のまとまりは約 330px。

| 画面の幅 | 並び | 右のメーターの幅 |
|---|---|---|
| 1280px 以上 | 左右 | 約 836px |
| 992〜1280px | 左右 | 約 548〜836px |
| 992px 未満 | 上下 | カードの幅いっぱい |
| 576px 未満 | 上下〔カードの余白 12px〕 | 約 325px。「予算 94,000円」は収まる |

- 上そろえで、「今日は…」の下を 8px にすると、h1 の真ん中と棒の真ん中が、上から約 44px でそろう〔行の高さ 1.5、h1 は 1.2 で計算〕。右のほうが高い〔左 約 61px、右 約 127px〕。

### 2.7 直す所の一覧〔コードとテストで確かめた〕

- **メーターの値**：`MeterScale.java`、`fragments/meter.html`、CSS の `.top-meter-bar.top-meter-over`。テスト：`MeterScaleTest`、`TopServiceTest`〔`unsetBudgetShows…`、`seasonMeterMatches…`、`overBudgetSeasonFills…`、`seasonUsedPercentIsRounded…`〕、`MeterMarkupTest`、`MeterStyleSheetTest.theExceededPartIsRed`。
- **部品を使う所**：`top/index.html` の 53 行〔季節〕・133 行〔今週の合計〕・146 行〔今週の科目〕、`comparison/index.html` の 34 行〔要約カード〕。
- **「予実比較を見る」**：`top/index.html` 15〜24 行、CSS の `.top-head`・`.top-head h1`・`.top-today`・`.top-actions`。テスト：`TopControllerTest.hasOnlyTheComparisonButtonAtTheTop`、`TopControllerTest.noCategoriesShowsGuidanceAndNoMetersButKeepsTheButtons`、`TopLayoutTest.theHeadingRowHasOnlyTheComparisonButtonWithoutAnIcon`、`HeaderRegisterButtonTest.theTopAndTheListHaveNoRegisterButtonInTheMain`。
- **左のまとまり**：`TopView` の `seasonActual`〔テンプレートの 46 行だけ〕、`seasonRemaining`〔49 行だけ〕。CSS：`.top-season-grid`〔768px の分も〕、`.top-season-main`、`.top-season-bar`、`.top-season h2`、`.top-numbers`、`.top-numbers strong`、`.top-numbers .top-season-amount`、`.top-season-budget`、`.top-season-remaining`、`.top-season-remaining strong`。messages.properties のキーはない〔文はテンプレートに直接書いてある〕。テスト：
  - `TopServiceTest` の 7 つ：`aWeekAcrossSeasons…`、`whenEveryBudgetIsUnset…`、`seasonMeterMatches…`、`overBudgetSeason…`、**`otherUsersDataIsNeverMixedIn`〔守り〕**、`landingUsesTheSameTotals…`、`manyLargeTransactions…`
  - `LayoutStyleSheetTest` の 3 つ：`theSeasonMeterGivesTheLeftItsOwnWidth…`、`theRemainingAmountIsBodyColorBold…`、`theLeftGroupOfTheSeasonCardIsBigger…`
  - `TopLayoutTest`：`seasonMeterShowsTheTotalRemaining…`、`theTwoColumnsKeep…`、`withNoCategoryThereAreNoColumns…`、`thePaceSentenceIsInTheRightColumn…`、手伝いの `seasonCard`
  - `TopControllerTest.showsTheThreePartsWithTheWords…`、`MeterMarkupTest` の手伝いの `seasonCard()`〔`top-season-grid` を目印にしている〕
- **列の入れかえ**：`top/index.html` 62〜153 行、CSS の `.top-columns`〔992px 以上〕と注釈〔202・1276・1413 行〕。テスト：`LayoutStyleSheetTest.twoColumnsStartAt992pxWithAFixed470pxLeftColumn`、`TopLayoutTest` の `theTwoColumnsKeep…` と、手伝いの `leftColumn`／`rightColumn` を使う約 10 個、`TopHitokotoControllerTest.theFrameIsBetweenThePieAndTheWeeklyMeters`、`MeterMarkupTest` の手伝いの `weeks()`〔今は HTML の最後まで切り出す。`</section>` までに区切る〕。トップの CSS に `order` はない〔ログインの画面の `.auth-card-col` だけ〕。
- **強調**：`LayoutStyleSheetTest.theLandingSentenceIsDarkTealBold…`、`TopWeekPickStyleSheetTest`、`TopStyleSheetTest` の `.top-week-pick`、`TopSeasonSentenceTest`〔1.25rem の部分の 3 つ〕。
- **凡例**：`TopLayoutTest.theTotalRowHasTheChipAndTheLegendNamesTheChips`、`TopLayoutTest.progressCardHasTheTotalRowFirst…`〔328・329 行〕、`MeterMarkupTest.theWeeklyMetersHaveNoTextAndTheLegendExplainsTheLines`、`TopWeekPickTest.theSentenceIsRightBelow…`〔注記の文と凡例の位置を目印にしている〕。予実比較の凡例のテスト〔`ComparisonControllerTest` 2 つ、`ComparisonForecastGapTest` 1 つ、`ComparisonRedesignTest` 1 つ〕は変えない。

## 3. 見出しの行の形〔案。段階 5-1〕

これは始める前の案。今の形〔「今日は…」と 1 行目の文はない〕は、設計書 2.3。

```
[白いカード]
  左                                右（予算が 0 円より大きいとき）
  今日は 11月25日（…あと 6 日）       今日（93%）▼
  2026年 秋（9月〜11月）            [==========|=====    ] +○%
                                           予算 94,000円
                                    季節は 93% 過ぎて、予算は 87% 使いました。      ← 13px・灰色
                                    このペースだと、…約 101,000円（予算の 107%）の見込みです。 ← 16px
```

- 992px 以上：`flex-direction: row; align-items: flex-start; gap: 40px`。左は `flex: 0 0 auto`、右は `flex: 1 1 auto; min-width: 0`。992px 未満は上下。
- 予算が未設定・0 円のときは、右に文とリンク〔決まったこと 9〕。

## 4. 段階とコミット〔コミットは本人〕

| 段階 | すること | ここで止めたとき |
|---|---|---|
| 0 | 文書：issue・この手順書。issue 017・020・024 に 1 行。要件定義書は、承認を受けてから直す | 今のまま |
| 1 | 全部赤＋白い縁〔4 か所〕。`MeterScale.Meter` を変え、部品の棒を 1 本に、CSS の角と白い縁 | 超えた棒が全部赤 |
| 2 | 予算 0 円の行・合計・季節は、棒を出さない〔合計と行で同じ条件〕 | 0 円の行は数字とチップだけ |
| 3 | 左右の列の入れかえ〔HTML の順、`.top-columns`〕 | 左に今週の進み具合 |
| 4 | 予算の線の文字に金額〔部品の `withLabel` を文字に。季節は「予算 94,000円」、カードは「予算」〕 | 予算の額が、左のまとまりと線の下の 2 か所に出る |
| 5-1 | 見出しの行：ボタンを外す、メーターを見出しの右に上げる、左のまとまりをなくす、白いカード | 新しい見出しの行〔値はまだ残る〕 |
| 5-2 | 値と守り：`seasonActual`・`seasonRemaining` を消す、守りのテストを置きかえる、0 円・未設定の文 | 値が整う |
| 6 | 強調をしぼる〔見込みの 2 行、今週の科目のひとこと〕 | 太字の文がなくなる |
| 7 | 凡例をやめる＋案 A〔合計のメーターに「今日（水）」「週の予算」、余白、注記 1 行〕 | 凡例がなくなり、合計のメーターに線の名前 |
| 6-2 | 見込みの文の 1 行目をなくす〔本人の直し〕：1 行目の span と文、`.top-season-pace-line`・`.top-season-pace-fact`、`top.landing.line1`、`TopView.seasonUsedPercent` をなくす〔段階 7 のあと、7-2 の前に行う〕 | 見込みの文が 1 つの文 |
| 7-2 | 円グラフの一覧の金額に赤：今週の予算を超えた科目の金額だけを赤にする。判定は Service が、今週の科目の行と同じ値〔`BudgetColorJudge` の赤〕から決めて、一覧の 1 切れに持たせる〔`PieSlices.Slice` などに「超えた」を足す〕。「その他」は持たない | 完成 |
| 7-3 | 今週の科目の行：出す行をしぼり、使った額の多い順に並べる〔`TopService.shownRows`〕。科目の行のメーターの線をなくす〔部品の `showLines`〕 | 今週の行が整う |
| 7-4 | 右の列のカードを、左のカードの上下の真ん中を境に置く〔992px 以上だけ。右の列を伸ばし、同じ高さの上下 2 つの枠に分ける〕。本人の直し：季節のカードの下を `--hb-space-5`、右の列を 500px〔いったん 520px にした〕 | 右の列の置き方が変わる〔気に入らなければ取り消す〕 |
| 8 | 仕上げ：`.\mvnw clean test` を 1 回、`docs/features.md`・`docs/testing.md`、ブラウザでの確かめ〔画像は本人〕 | —。→ 行った〔23 章〕 |

- 各段階の流れ：その段階の分の文書〔設計書など〕→ テスト〔先に失敗を確かめる〕→ コード → 関係するテストだけを流す → わざと壊す確かめ → 止まって確認。全体のテストは、段階の最後に 1 回だけ。
- 段階 4 を 5-1 より先にするのは、5-1 で左のまとまり〔「/ 予算 ○円」〕が消えたときに、予算の額が画面から消えないようにするため。

## 5. 先に書くテストと、わざと壊す確かめ

| 段階 | 先に書くテスト | わざと壊す確かめ |
|---|---|---|
| 1 | `MeterScaleTest`〔棒の長さ、ちょうど予算は赤でない、1 円超えたら赤、右端の 1000 で止まる〕、`MeterMarkupTest`〔棒は 1 本。超えたら `class="top-meter-bar top-meter-over" style="width: 84.0%"`〕、`MeterStyleSheetTest`〔`.top-meter-bar.top-meter-over` に右だけの角がない、2 本の線に `--hb-meter-halo` の縁〕 | **正しさ**：`actual > budget` を `>=` にすると「ちょうど予算」のテストが落ちる。1000 で止める所を外すと「右端」のテストが落ちる |
| 2 | 0 円の行と合計に `top-meter` がない。使えば「予算超え ＋○円」のチップが出る。季節の 0 円も棒なし | 棒を出す条件を `!= null` に戻すと落ちる |
| 3 | 順〔進み具合 → 円グラフ → ひとこと〕、`grid-template-columns: minmax(0, 1fr) 470px`、トップの規則に `order` がない | HTML を元の順に戻すと順のテストが落ちる。トップの列に `order` を足すと落ちる |
| 4 | 季節に「予算 94,000円」〔カンマつき。予実比較の合計の予算と同じ額〕、カードは「予算」、科目の行は文字なし | **正しさ**：予算の代わりに実績を渡すと、金額のテストが落ちる |
| 5-1 | HTML の順〔今日は → h1 → メーター〕、本文に `/comparison` がない、左のまとまりの文字とクラスがない、見出しの行が白いカード、992px での切りかえ、「今日は…」の下が `--hb-space-2` | HTML の順を入れかえると、順のテストが落ちる |
| 5-2 | `TopView` に 2 つの値がない〔`TopServiceTest` の置きかえ〕。**守り**：`otherUsersDataIsNeverMixedIn` を棒の長さと使った割合で確かめる〔自分 100 円・予算 30,000 円なら棒 2・0%。他人の 50,000 円が混ざると 1000・167%〕。0 円・未設定の文とリンク | **守り**：Service で季節の実績に 50,000 円を足すと、他人のデータのテストが落ちる。0 円と未設定の分かれ道を入れかえると、文のテストが落ちる |
| 6 | 見込みの 1 行目は 13px・灰色、2 行目と今週の科目のひとことは 16px・本文の色・400。濃いターコイズの太字の規則がない。1.25rem がない。超えるときの赤のクラスは残る | **守り**：今週の科目のひとことを `th:utext` にすると、無害化のテストが落ちる。**正しさ**：赤にする条件を外すと、超えるときの赤のテストが落ちる |
| 7 | 合計だけに `top-meter-today-label`〔「今日（水）」〕と `top-meter-budget-label`〔「週の予算」〕。今日の線・予算の線・合計の文字が、全部の行で同じ位置〔右端で止まる行、超える行、予算内、0 円、未設定を作って確かめる〕。合計と行の約束〔予算が全部 0・未設定なら棒も文字もない〕。合計のメーターの余白 `--hb-space-3`。トップに `class="legend"` と「点線は『今日』」がない。注記の 1 行 | **正しさ**：合計の棒の条件を行と違う形にすると、約束のテストが落ちる |
| 6-2 | 季節の文に「季節は」「使いました」がなく、2 行目の文だけがある。`top-season-pace-fact`・`top-season-pace-line` の規則と span がない。`messages.properties` に `top.landing.line1` がない。`TopView` に `seasonUsedPercent` がない〔コンパイルで分かる〕。`seasonUsedPercent` を見ていたテストは、棒の長さ・over・「+○%」・見込みの額で確かめる | **守り**：季節の実績に他人の 50,000 円を足すと、`otherUsersDataIsNeverMixedIn` が落ちる〔使った割合の確かめがなくても、棒と見込みで落ちる〕。**正しさ**：1 行目の span と文を戻すと、文のテストが落ちる。見込みの「予算の ○%」の赤の条件を外すと、赤のテストが落ちる |
| 7-2 | 超えた科目の金額だけが赤のクラスを持つ。**予算 0 円で使った科目の金額も赤**〔今週の科目の行のチップが「予算超え ＋○円」なので、一覧と行の判定を同じにする決まりのとおり。予算 0 円で使っていない科目は、一覧に出ない〕。予算内・使い残し・未設定の科目は持たない。「その他」の行は持たない〔まとめた科目に超えた科目があっても〕。一覧と今週の科目の行の判定が同じ〔同じ科目で、一覧の赤 ⇔ 今週の行の「予算超え」のチップ〕。青・予算内の印・チップ・状態の文は一覧に出ない。赤のクラスの CSS が `var(--hb-over)` | **正しさ**：赤にする条件を「使い残し」にもかかるようにする〔赤・青の両方で赤〕と、使い残しの科目のテストが落ちる。判定を一覧だけ別の式にする〔例：週の予算以上で赤〕と、一覧と今週の行が同じことのテストが落ちる |
| 7-3 | 予算 0 円・未設定で実績 0 円の科目の行がない。予算があって実績 0 円の行はある。未設定で実績がある行はある。予算 0 円で使った科目の行はある。行は切り上げた実績の多い順、同じなら登録順〔切り上げ前は違うが同じ金額になる 2 科目で確かめる〕。円グラフの一覧と同じ並び。今週の科目のひとことは登録順のまま。科目の行に「今日」の線と予算の線がなく、合計の行にある | **正しさ**：並びを登録順に戻す、同じ金額の並びを逆にする、切り上げ前の金額で比べる、しぼる条件を外す、科目の行にも線を出す、の 5 つが、それぞれのテストで落ちる |
| 7-4 | 992px 以上で、右の列が左と同じ高さに伸び、同じ高さの上下 2 つの枠になる。円グラフは上の枠の下寄せ、ひとことは下の枠の上寄せ。カードの下の余白は二重にしない。992px 未満には規則がない。HTML は上の枠に円グラフ、下の枠にひとこと。トップの規則に `order` がない〔もとからのテスト〕 | **正しさ**：円グラフの下寄せを外すと落ちる。規則を 992px 未満にも効くようにすると落ちる |
| 8 | — | — |

- 段階 7 で直す既存のテスト：`MeterMarkupTest` の `theSeasonMeterOnTheTopHasTheBudgetLabel…`〔文字の数 1 → 2〕・`theWeeklyMetersHaveNoTextAndTheLegend…`・`theWeeklyMetersUseTheSameScaleAndHaveNoBudgetLabel`、`TopLayoutTest` の `progressCardHasTheTotalRowFirst…`・`theTotalRowHasTheChipAndTheLegend…`、`TopWeekPickTest.theSentenceIsRightBelow…`。

## 6. 要件定義書の直し〔2026年11月25日、本人が 1 か所直して承認し、直した〕

直した所：4.4 の着地見込み〔79 行。カードのメーターの「予算」、全体の赤、白い縁〕、4.5 の 82 行〔見出しの行、全体を 1 つの枠、ボタンを外す〕・83 行〔列の入れかえ〕・84 行〔季節のメーター：金額を出さない、全体の赤、白い縁、「予算 ○円」、0 円・未設定の文とリンク、見込みの文の見せ方〕・87 行〔今週のメーター：合計だけに文字、0 円は棒なし、注記 1 行〕。

- 本人の直し：84 行の「赤は『予算の ○%』のほかには使わず」を、「**文の中では、**赤は…」にした〔超えたときは棒の全体が赤になるので、範囲をはっきりさせる〕。
- **2026年11月29日、87 行〔4.5 の 4. 今週の科目ごとのメーター〕を直した**〔段階 7-3 の分。本人が承認した文〕：前の文の始めから「…週の予算の合計が0円の合計の行は、棒も線も出さない。」までを、承認された文〔科目の行は線も文字も置かない、出さない行、多い順と同じ金額の登録順〕に置きかえた。そのあと〔注記以降〕はそのまま。直したあと、87 行のかっこ「（」「）」の数〔11 と 11〕が合うことを確かめた。
- **2026年11月26日、85 行〔4.5 の 2. 今週の円グラフ〕を直した**〔本人の承認。段階 7-2 の分〕：「一覧には、判定（…）を出さず、金額と割合だけにする（…）」を、「一覧には、金額と割合を出す。今週の予算を超えた科目（今週の科目ごとのメーターで「予算超え」のチップが付く科目）だけ、金額の文字を赤（予算超過の色）にする。青の色、予算内の印、状態の文、チップは出さない（判定の言葉は、隣の今週の科目ごとのメーターのチップで見せる）。「その他」にまとめた行は、赤にしない。」にした。前後の文〔円と色の四角はターコイズの濃淡と灰色だけ、など〕はそのまま。
- **2026年11月27日、84 行〔4.5 の 1. 季節のメーター〕を直した**〔段階 6-2 の分。本人が 1 か所直して承認〕：見込みの文を 1 つの文にした〔1 行目「季節は ○% 過ぎて、予算は ○% 使いました。」をなくした〕。「最初の 2 つの ○%」の文を消した。「予算の ○%」の端数の決まり〔四捨五入。半分は切り上げ〕を、1 行目がなくても分かるように書き直した。見た目の文を「文は本文の色・本文の大きさとし、太字にしない」にした。直したあと、84 行のかっこ「（」「）」の数〔17 と 17〕が合い、「（日数の数え方も…」が「…100% と出ることがある）」で閉じることを確かめた。
- 本人の直し〔2 回目〕：87 行の「表の下の注記は…」を、「見出し『今週の進み具合』のすぐ下の注記は…の1行とし、表の下には注記を置かない（チップの色の説明は出さない）」にした〔「週の予算＝…」の注記は、もとから見出しのすぐ下〔メーターより上〕にある。その注記に「使い残し」を足して 1 行にし、表の下の凡例をなくす〕。
- 84 行の「+○%」の文の終わりの「（予算が0円のときは出さない）」は外した〔0 円のときは棒を出さないため〕。
- 4.4 の「予算が 0 円のときはカードが出ない」の根拠：`comparison/index.html` 20 行の `th:if="${card != null}"`。`ComparisonService.card` は、合計の見込みがないとき null を返し、`LandingForecast.of` は予算が 0 以下のとき見込みを出さない。テストは `ComparisonRedesignTest.noCardWhenTheBudgetIsUnsetOrZero`。

## 7. 段階ごとに直す文書〔予定〕

| 段階 | 文書 |
|---|---|
| 1 | 設計書 2.3「メーターの見た目」・「状態」〔「棒の色は、いつもターコイズ」は issue 020 から古い〕、5.11「棒の長さ」 |
| 2 | 設計書 2.3「メーターの見た目」〔0 円〕、トップの「今週の進み具合」 |
| 3 | 設計書 2.3〔「今週 何に使ったか」「きょうのひとこと」「今週の進み具合」「レイアウト」〕 |
| 4 | 設計書 2.3「メーターの見た目」〔「予算」の文字〕 |
| 5-1・5-2 | 設計書 2.3〔見出しの行、季節のメーター、空のとき、文字の例外の 34px〕、5.11、4.7〔`TopView`〕 |
| 6 | 設計書 2.3〔色の表の「文字（ターコイズ）」、季節のメーター〕、5.11、5.15〔見せ方。置き場所の文は issue 024 から古い〕 |
| 7 | 設計書 2.3「今週の進み具合」、5.15 |
| 6-2 | 要件定義書 4.5 の 1.〔承認を受けて直した〕、設計書 2.3〔季節のメーター〕・5.11〔見込みの一文、季節の見出しの行と %〕・4.7〔`TopView`〕、`docs/features.md` |
| 7-2 | 設計書 2.3「今週 何に使ったか」・色の表〔赤の使い所〕、5.11「円グラフ」の判定の行 |
| 7-3 | 要件定義書 4.5 の 4.〔本人が承認した文にした〕、設計書 2.3〔メーターの見た目、今週の進み具合〕・5.11・4.7、issue 036 の文書 |
| 7-4 | 設計書 2.3〔トップの 2 列〕、issue 036 の文書〔要件定義書は変えない〕 |
| 8 | `docs/features.md`〔22・23・25 行〕、`docs/testing.md`、README の文 |

## 8. 決まっていない点

| 番号 | 内容 | 決める時 |
|---|---|---|
| Q036-1 | **きょうのひとことが目の流れに入らない件**〔本人〕。案 1：ひとことを円グラフの上に入れかえる。案 2：今週の科目のひとことを、ひとことのカードに移す | 036 を使ってみてから〔→ 後回し 036-後-7 に移した〕 |

## 9. 記録

- 2026年11月25日：調べもの〔2 章〕。本人が決まったこと 1〜17 を決めた。
- 2026年11月25日：**段階 0 の途中**：issue とこの手順書を作った。issue 017・020・024 の文書と手順書の、今回変わる決まりの所に「issue 036 で変えた」の 1 行を足した。要件定義書は、まだ変えていない〔直す前と後の案を報告した〕。
- 2026年11月25日：本人が、要件定義書の案を 1 か所直して承認した〔「全体を 1 つの枠に入れる」も要件定義書に書く〕。**要件定義書を直した**〔6 章〕。README の動画の台本を調べ、22 章の 036-後-2 を直した。

- 2026年11月25日：**段階 1 を行った**〔10 章〕。
- 2026年11月26日：**段階 2 を行った**〔11 章〕。
- 2026年11月26日：**段階 3 を行った**〔12 章〕。
- 2026年11月26日：**段階 4 を行った**〔13 章〕。
- 2026年11月26日：**段階 5-1 を行った**〔14 章〕。
- 2026年11月27日：**段階 5-2 を行った**〔15 章〕。
- 2026年11月27日：**段階 6 を行った**〔16 章〕。
- 2026年11月27日：**段階 7 を行った**〔17 章〕。
- 2026年11月27日：本人が、段階 6-2〔見込みの文の 1 行目をなくす〕を足すことを決めた〔決まったこと 19〕。要件定義書 4.5 の 1. の直す前と後の案を報告し、本人が 1 か所〔「1 行で」を「1 つの文で」。幅のせまい画面では折り返すため〕直して承認したので、**要件定義書を直した**〔6 章〕。
- 2026年11月27日：**段階 6-2 を行った**〔18 章〕。
- 2026年11月29日：**段階 7-2 を行った**〔19 章〕。
- 2026年11月29日：本人が段階 7-3 を足すことを決め〔決まったこと 20〕、要件定義書 4.5 の 4. の直す文を承認した。**要件定義書を直し、段階 7-3 を行った**〔20 章〕。
- 2026年11月29日：本人が段階 7-4 を足すことを決め〔決まったこと 21〕、行った〔21 章〕。コミットは、本人がブラウザで見てから決める。
- 2026年11月26日：本人が、段階 7-2〔円グラフの一覧の金額に赤〕を足すことを決めた〔決まったこと 18〕。要件定義書 4.5 の 2. の直す前と後の案を報告した。同じ日に本人が承認し、**要件定義書を直した**〔6 章〕。段階 7-2 の先に書くテストの「0 円の科目は赤にしない」を、「予算 0 円で使った科目の金額は赤」に直した〔依頼文の誤り。一覧と行の判定を同じにする決まりに合わせた〕。issue 024 の文書と手順書に「issue 036 で変えた」を足した。後回しに 036-後-3 を足した。
- 2026年11月29日：**段階 8〔仕上げ〕を行った**〔23 章〕。036 を完了にした。

## 10. 段階 1 の記録〔2026年11月25日〕

- **作った・直した**：`MeterScale.Meter` を (budgetPermille, barPermille, over, todayPermille, overflowPercent) にした〔`overStartPermille`・`overPermille` を消し、`normalPermille` を `barPermille` に〕。`barPermille` は、前の通常色 ＋ 赤の長さと同じ値〔右端の 1000 で止まる〕。予算 0 円で使ったときは、今と同じく 1000・over〔棒を出さなくするのは段階 2〕。`fragments/meter.html` の棒を 1 本にし、超えたら `top-meter-over` を足すだけにした。CSS：`.top-meter-bar.top-meter-over` の「右だけ丸める」をなくした。「今日」の線と予算の線に `box-shadow: 0 0 0 1px var(--hb-meter-halo)`、`:root` に `--hb-meter-halo: #FFFFFF`。
- **文書**：設計書 2.3「メーターの見た目」〔棒は 1 本、全体の赤、白い縁と明るさの差〕、色の表に「メーターの線の白い縁」の行、2.3 のトップの「状態」〔「棒の色は、いつもターコイズ」を直した〕、5.11「棒の長さ」。
- **テストが先**：テストを先に直して `.\mvnw clean test` を流すと、テストのコンパイルで失敗した〔`barPermille` がまだない。`MeterScaleTest` 6 か所、`TopServiceTest` 4 か所〕。コンパイルの失敗では、画面と CSS のテストが動かないので、次の 2 つで補った：① Java とテンプレートを直し、CSS を直す前に流すと、`MeterStyleSheetTest` の 2 件が落ちた。② テンプレートから `top-meter-over` を足す所を一時的に外すと、`MeterMarkupTest` の 7 件が落ちた〔すぐ戻した〕。
- **見落とし**：`TopLayoutTest.whenOverTheBudgetThePercentageGoesPastOneHundred…` も、前の 2 本の棒〔`left: 70.0%; width: 14.0%`〕を確かめていたのに、先に直すテストに入れていなかった。実装のあとに落ちたので、期待を全体の赤〔`width: 84.0%`〕に直し、名前を `…AndTheWholeBarIsRed` にした。
- **テストの件数**：3,057 → **3,059 件**〔+2〕。`MeterMarkupTest` 15 → 16〔+1：`everyMeterHasExactlyOneBar`〕、`MeterStyleSheetTest` 10 → 11〔+1：`bothLinesHaveAThinWhiteHalo`〕、`MeterScaleTest` 30 → 30〔−1：`theRedPartStartsAtTheBudgetPosition…`、+1：`justOverTheBudgetKeepsTheLengthAtTheBudgetButTurnsRed`〕。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 「超えたか」の判定を `>` から `>=` に | `MeterScaleTest` 2 件〔`overIsTrueOnlyWhenTheActualExceedsTheBudget`、棒の長さの表の 4 行目「ちょうど予算」〕 | ☑ |
| 1000 で止める所を外す | `MeterScaleTest` 3 件〔`hugeAmountsDoNotOverflow`、棒の長さの表の 6・7 行目「右端」〕 | ☑ |
| 予算の線の `box-shadow` を消す | `MeterStyleSheetTest.bothLinesHaveAThinWhiteHalo` | ☑ |

- **本人に確かめてほしいこと**〔ブラウザ〕：白い縁を付けたあと、点線〔今日〕と実線〔予算〕が見分けられるか。赤の棒の上で、2 本の線が見えるか。

## 11. 段階 2 の記録〔2026年11月26日〕

- **作りの選び方**：「棒を出すか」は、`MeterScale.Meter` に `shown`〔予算が 0 円より大きいときだけ true〕を足して、`MeterScale.of` の 1 か所で決めた。部品 `fragments/meter.html` は、`th:if="${m.shown}"` で丸ごと出す・出さないを決める〔式ではなく、決まった値を見るだけ〕。今週の行・合計の行の呼び出しにあった `th:if="${row.budget != null}"`・`th:if="${top.total.budget != null}"` は外した〔判定を 1 つにするため。未設定も `shown` が false〕。
  - 選んだ理由：① 縮尺と同じく、メーターの決まりは `MeterScale` だけで決める〔設計書 2.3〕。② 季節・今週の合計・今週の科目の 3 か所が、同じ 1 つの判定を使う。Service が棒を渡さない〔null にする〕作りだと、`TopService` の 2 か所〔季節と行〕で判定することになる。③ `Meter` の値〔予算 0 円で使えば長さ 1000・over〕はそのままで、出すかどうかだけを分けられる。
  - 予実比較のカードは、予算 0 円ではもともと出ないので変えていない〔カードでは、いつも `shown` が true〕。季節のメーターの外側の `th:if="${top.seasonBudget != null}"` は、見込みの文と未設定の文のために残した〔0 円の文とリンクは段階 5-2〕。
- **文書**：設計書 2.3「メーターの見た目」〔0 円は出さない、`shown`〕、トップの季節のメーター〔0 円は棒も文も出さない〕・今週の進み具合〔0 円の科目と合計の行〕、5.11「棒の長さ」。部品のコメント。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、テストのコンパイルで失敗した〔`shown` がまだない。`MeterScaleTest` の 5 か所〕。補うため、`MeterScale` に `shown` だけを足し、テンプレートを直す前に流すと、`MeterMarkupTest` の 4 件が落ちた〔0 円の行・合計の行・季節・約束〕。
- **テストの件数**：3,059 → **3,063 件**〔+4〕。`MeterScaleTest` 30 → 31〔+1：`theMeterIsShownOnlyWhenTheBudgetIsAboveZero`〕、`MeterMarkupTest` 16 → 19〔+3：`zeroBudgetRowsHaveNoMeterButKeepTheChipAndTheAmounts`、`theTotalRowHasNoMeterWhenTheWeeklyBudgetTotalIsZero`、`theTotalAndTheRowsFollowTheSameRuleForShowingTheMeter`。`aZeroBudgetWithSpendingMakesTheWholeBarRed` は、仕様が変わったので `aZeroSeasonBudgetShowsNoMeterEvenWithSpending` に書きかえた〔件数は同じ〕〕。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 判定を「null でない」だけに戻す〔予算 0 円でも `shown` を true に〕 | `MeterScaleTest.theMeterIsShownOnlyWhenTheBudgetIsAboveZero`、`MeterMarkupTest` 4 件〔0 円の行・合計の行・季節・約束〕 | ☑ |
| 合計の行だけ、「null でない」の判定にする〔`TopService.row` で、合計の行の `shown` を置きかえる〕 | `MeterMarkupTest` 2 件〔`theTotalRowHasNoMeterWhenTheWeeklyBudgetTotalIsZero`、`theTotalAndTheRowsFollowTheSameRuleForShowingTheMeter`〕 | ☑ |

- 戻したあと、`.\mvnw clean test` を全体でもう 1 回流した：3,063 件成功。

## 12. 段階 3 の記録〔2026年11月26日〕

- **作った・直した**：`top/index.html` の 2 列の中身を入れかえた〔左の列 `top-col-left` に今週の進み具合、右の列 `top-col-right` に今週 何に使ったか → きょうのひとこと。クラス名はそのまま〕。HTML の順も入れかえたので、せまい画面では、見出し → 今週の進み具合 → 円グラフ → きょうのひとこと〔CSS の `order` は使わない〕。`style.css` の `.top-columns`〔992px 以上〕を `grid-template-columns: minmax(0, 1fr) 470px` にした〔列の間の余白は今のまま〕。古い注釈〔本体の幅の「左 440px」、2 列の部分、円グラフの「左の列（470px）」〕を直した。ほかのもの〔見出しの行、季節のカード、凡例、注記、ひとことの中身〕は変えていない。
- **文書**：設計書 2.3〔「今週 何に使ったか」・「きょうのひとこと」・「今週の進み具合」の置き場所、レイアウト〕、`docs/features.md`〔トップの説明に、広い画面とせまい画面の並び〕。
- **テスト**：`TopLayoutTest` の手伝いのメソッドを、中身の名前にした〔`leftColumn` → `pieColumn`〔右の列〕、`rightColumn` → `progressColumn`〔左の列〕。`pieColumn` は `</main>` までに区切った。呼んでいる 12 か所〔順のテストの 2 か所を含む〕の、変数の名前 `left`／`right` も `pie`／`progress` に直した〕。名前と中身が合わなくなったテストは、名前も直した：`TopLayoutTest.theTwoColumnsKeepTheOrderPieThenHitokotoThenProgress` → `…ProgressThenPieThenHitokoto`、`LayoutStyleSheetTest.twoColumnsStartAt992pxWithAFixed470pxLeftColumn` → `…WithAWideLeftColumnAndAFixed470pxRightColumn`、`TopHitokotoControllerTest.theFrameIsBetweenThePieAndTheWeeklyMeters` → `theFrameComesAfterThePieAndTheWeeklyMetersComeFirst`。`MeterMarkupTest` の `weeks()` は、今週の進み具合の `</section>` までに区切った。`TopStyleSheetTest` の注釈〔円グラフは「左の列（470px）」〕も直した。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、13 件が落ちた〔失敗 11・エラー 2。`TopLayoutTest` 11、`TopHitokotoControllerTest` 1、`LayoutStyleSheetTest` 1〕。
- **テストの件数**：3,063 → **3,064 件**〔+1〕。`LayoutStyleSheetTest` 18 → 19〔+1：`topRulesDoNotReorderWithOrder`〕。ほかは、名前と中身を直しただけで件数は同じ。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| HTML を元の順〔円グラフ → ひとこと → 進み具合〕に戻す | `TopLayoutTest` 11 件〔順のテストと、列の中身を見るテスト〕、`TopHitokotoControllerTest.theFrameComesAfter…` | ☑〔戻したあと、ファイルの中身が元と同じことを確かめた〕 |
| CSS を `470px minmax(0, 1fr)` に戻す | `LayoutStyleSheetTest.twoColumnsStartAt992pxWithAWideLeftColumnAndAFixed470pxRightColumn` | ☑ |
| トップの規則〔`.top-col-left, .top-col-right`〕に `order: 2` を足す | `LayoutStyleSheetTest.topRulesDoNotReorderWithOrder` | ☑ |
| 円グラフのカードの中に、今週のメーターのテストが見る文字〔`今日（テスト）`〕を一時的に置く | 落ちない〔`MeterMarkupTest` 19 件成功。`weeks()` は円グラフを含まない〕。比べるため、`weeks()` を前の形〔ページの最後まで〕に一時的に戻すと、`theWeeklyMetersHaveNoTextAndTheLegendExplainsTheLines` が落ちた | ☑〔両方戻した〕 |

- 戻したあと、`.\mvnw clean test` を全体でもう 1 回流した：3,064 件成功。

## 13. 段階 4 の記録〔2026年11月26日〕

- **作った・直した**：部品 `fragments/meter.html` の引数 `withLabel`〔はい・いいえ〕を、予算の線の下に出す文字 `budgetText`〔null なら出さない。`th:text` で出す〕に変えた。部品の説明のコメントも直した。呼ぶ側：トップの季節のメーターは `#{meter.budget(…)}`〔「予算 94,000円」。季節の予算の合計を `#numbers.formatInteger(…, 1, 'COMMA')` で 3 桁ごとにカンマ〕、予実比較のカードは `#{meter.budget.plain}`〔「予算」〕、今週の合計・科目の行は null。`messages.properties` に `meter.budget=予算 {0}円` と `meter.budget.plain=予算` を足した。
- **変えていないもの**：季節のカードの左の「/ 予算 ○円」〔段階 5-1 でまとまりごとなくす。この段階で止めた場合は、予算の額が 2 か所に出る〕。今週の合計の「週の予算」〔段階 7〕。
- **文書**：設計書 2.3「メーターの見た目」〔予算の線の下の文字、`budgetText`〕、トップの季節のメーター〔棒の下に「予算 ○円」〕。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、`MeterMarkupTest` の 3 件が落ちた〔季節の「予算 130,000円」・「予算 62,600円」を見る 3 件〕。カードの「予算」だけのテストと、今週のメーターに文字がないテストは、もとの動きのままなので、コードの前から通った〔変わらないことの見張り〕。
- **テストの件数**：3,064 → **3,067 件**〔+3〕。`MeterMarkupTest` 19 → 22〔+3：`theSeasonMeterNamesTheBudgetLineWithTheSeasonBudgetTotal`〔予算 50,000 円＋12,600 円 → 「予算 62,600円」。実績 73,000 円は出ない〕、`theComparisonCardNamesTheBudgetLineWithoutTheAmount`、`theWeeklyMetersHaveNoBudgetLineName`〕。季節のメーターの文字を「予算」と見ていた 2 件〔`theSeasonMeterOnTheTopHasTheBudgetLabelAndTheWeeklyMetersDoNot`、`theSeasonMeterPutsTheBudgetAt70Percent…`〕は、「予算 130,000円」に直した。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 季節のメーターに、予算の代わりに実績〔`top.seasonActual`〕を渡す | `MeterMarkupTest` 3 件〔`theSeasonMeterNamesTheBudgetLine…` ほか、季節の文字を見る 2 件〕 | ☑ |
| 予実比較のカードにも金額〔`meter.budget`〕を渡す | `MeterMarkupTest` 3 件〔`theComparisonCardNamesTheBudgetLineWithoutTheAmount`、`theComparisonCardHasTheBudgetLabelUnderTheMeter`、`theComparisonCardUsesTheSameScale`〕 | ☑〔戻すとき、一時的な直しで空白が 1 つ抜けていたので、差分を見て、もとの形に直した〕 |

- 戻したあと、`.\mvnw clean test` を全体でもう 1 回流した：3,067 件成功。

## 14. 段階 5-1 の記録〔2026年11月26日〕

- **作った・直した**：`top/index.html` の見出しの行と季節のカードを、1 枚の白いカード `<section class="top-section top-head">` にまとめた。左 `top-head-title`：「今日は…」と、その下に h1〔今と同じ順・同じ文〕。右 `top-head-meter`〔科目があるときだけ〕：季節のメーター〔部品の呼び方は今のまま〕と、その下に見込みの文〔中身と見た目は今のまま〕。予算が未設定なら、右に未設定の文とリンク。予算が 0 円なら、右は空〔棒は部品が出さない〕。科目が 0 件なら、カードは左だけ。「予実比較を見る」〔`top-actions`〕を外した。左のまとまり〔「この季節に使った合計」、使った額、「/ 予算 ○円」、「残り ○円」〕をテンプレートから外した〔`TopView` の値は 5-2 で消す〕。
- **CSS**：`.top-head`〔ふだんは縦、992px 以上で左右。`align-items: flex-start`、`gap: 40px`〕、`.top-head-title`〔`flex: 0 0 auto`〕、`.top-head-meter`〔`flex: 1 1 auto; min-width: 0`〕、`.top-today` の下の余白を `--hb-space-2` に。消した規則：`.top-season-grid`〔768px の分も〕、`.top-season-main`、`.top-season-bar`、`.top-season h2`、`.top-numbers`、`.top-numbers strong`、`.top-numbers .top-season-amount`、`.top-season-budget`、`.top-season-remaining`、`.top-season-remaining strong`、`.top-actions`。移した規則：棒の太さ 16px を `.top-season .top-meter` から `.top-head .top-meter` に、`.top-season-unset` の余白を 0 に〔カードの右に出すため〕。`gap: 40px` は、前の季節のカードと同じ数字〔変数がないので、今までどおり直接書いた〕。
- **文書**：設計書 2.3〔見出しの行・季節のメーター・空のとき、文字の例外の 34px から「トップ」を外した〕、`docs/design/top-mockup-spec.md` の 1〔見出しの行と季節のメーターに「issue 036 で変えた」〕、`docs/features.md`〔トップの説明〕。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、28 件が落ちた〔`TopLayoutTest` 11、`MeterMarkupTest` 9、`TopControllerTest` 3、`LayoutStyleSheetTest` 4、`HeaderRegisterButtonTest` 1〕。
- **直したテスト**：`TopControllerTest.hasOnlyTheComparisonButtonAtTheTop` → `hasNoButtonsInTheMain`、`noCategoriesShowsGuidanceAndNoMetersButKeepsTheButtons` → `noCategoriesShowsGuidanceAndNoMeters`〔ヘッダーに「予実比較」があることも確かめる〕、`showsTheThreePartsWithTheWords…`〔左のまとまりの文がない、「予算 60,000円」〕。`TopLayoutTest.theHeadingRowHasOnlyTheComparisonButtonWithoutAnIcon` → `theHeadingRowIsOneCardWithTheTodayLineTheTitleAndTheMeterInThisOrder`〔カードの中の順：今日は… → h1 → メーター、本文に `/comparison` と `top-actions` がない〕、`seasonMeterShowsTheTotalRemainingAndThePercentages` → `seasonMeterShowsNoAmountsButTheBudgetNameAndThePercentages`、`withoutABudget…`〔未設定の文とリンクが、カードの右にある〕、`withNoCategory…`〔カードに h1 があり、メーターも未設定の文もない〕、`theTwoColumnsKeep…`、`thePaceSentenceIsInTheRightColumnRightBelowTheBar`、手伝いの `seasonCard`〔新しい手伝い `headCard` を使う〕。`HeaderRegisterButtonTest.theTopAndTheListHaveNoRegisterButtonInTheMain`。`LayoutStyleSheetTest` の 3 つ：`theSeasonMeterGivesTheLeftItsOwnWidth…` → `theHeadingCardStacksBelow992pxAndPutsTheMeterRightOfTheHeadingFrom992px`、`theRemainingAmountIsBodyColorBold…` → `theRulesOfTheOldLeftGroupAndTheComparisonButtonAreGone`、`theLeftGroupOfTheSeasonCardIsBigger…` → `theTopNoLongerUsesThe34pxSize`。`barThickness…` は `.top-head .top-meter` に。`MeterMarkupTest` の手伝いの `seasonCard()` は、`top-head-meter` から数える。
- **テストの件数**：3,067 → **3,067 件**〔書きかえと名前の直しだけで、足したり減らしたりしたテストはない〕。トップの規則に `order` がないことは、段階 3 の `topRulesDoNotReorderWithOrder` が、新しい規則にもそのまま効く。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 「予実比較を見る」のボタンをカードに戻す | 4 件〔`TopControllerTest` 2、`TopLayoutTest` 1、`HeaderRegisterButtonTest` 1〕 | ☑ |
| h1 を「今日は…」より前にする | `TopLayoutTest.theHeadingRowIsOneCardWithTheTodayLineTheTitleAndTheMeterInThisOrder` | ☑ |
| メーターをカードの外〔閉じタグのあと〕に出す | `TopLayoutTest` 11 件〔失敗 10・エラー 1〕 | ☑ |
| 992px の切りかえを外して、いつも左右にする | `LayoutStyleSheetTest.theHeadingCardStacksBelow992pxAndPutsTheMeterRightOfTheHeadingFrom992px` | ☑〔戻したとき、空の行が 1 つ多かったので直した。テンプレートと CSS は、壊す前と中身が同じことを確かめた〕 |

- 戻したあと、`.\mvnw clean test` を全体でもう 1 回流した：3,067 件成功。
- **本人に確かめてほしいこと**〔ブラウザ〕：992px 以上で、h1 と棒の高さがそろって見えるか。せまい画面〔992px 未満・576px 未満〕で、見出しの下にメーターが来るか。

**段階 5-1 の本人の直し〔2026年11月26日〕**
- **直したこと**：① 見出しのカードの左の「今日は ○月○日（季節の終わりまで、あと ○ 日）」をなくした〔理由〔本人〕：要らない。季節の進みは、棒の上の「今日（○%）」で分かる〕。`.top-today` の規則も消した。`TopView` のこの文のための値〔`seasonDaysLeft` など〕は、まだ残している〔5-2 で、ほかで使っていないかを確かめて消す〕。② 992px 以上の左右のとき、左の h1 をカードの上下の真ん中に置いた〔`.top-head-title { align-self: center; }`。右は上でそろえたまま〕。「今日は…の下の余白を `--hb-space-2`」は、要らなくなったので外した。③ 季節のメーターの棒の太さを 16px から、メーターの元の太さ〔`.top-meter` の 0.75rem ＝ 12px〕にした〔季節だけの太さの規則 `.top-head .top-meter` を消した。理由〔本人〕：ちょっと太い。はじめは 14px〔今週の合計と同じ〕にしたが、もう少し細くていい、として元の太さにした〕。今週の合計〔14px〕・科目の行〔10px〕は変えていない。
- **要件定義書**：4.5 の 82 行を、本人が承認した「後」の文にした〔「見出しの行は、左に見出し（今日が属する季節の年と名前）、右に季節のメーター（下の 1.）を置き、全体を 1 つの枠に入れる。今日の日付と、季節の終わりまであと何日かは出さない（季節の進みは、メーターの「今日（○%）」で分かる）。」〕。ほかに、トップに今日の日付・あと何日を出すと書いた所はなかった〔79 行は見込みの式の日数、103 行は今週のひとことの「今日を入れて あと ○ 日」で、どちらも別のもの〕。
- **文書**：設計書 2.3〔見出しの行・季節のメーター〕、`docs/features.md`、`docs/design/top-mockup-spec.md`、issue 036 の決まったこと。

**段階 5-1 で見つかった、ヘッダーの重なりの不具合〔2026年11月26日。本人がブラウザで見つけた〕**
- **起きたこと**：トップでヘッダーの「設定」を開くと、中の「取引先」が、季節のメーターの棒の下に隠れた。
- **原因**〔CSS で確かめた〕：`.app-header` には issue 031 の `view-transition-name: app-header` がある。`view-transition-name` が付いた要素は、それだけで重なりの順の区切り〔stacking context〕になる。`.app-header` には `position` も `z-index` もなかったので、区切りの中の `.menu-group-items` の `z-index: 10` は、ヘッダーの外の要素とは比べられない。ヘッダーより後ろの、位置指定の要素〔`.top-meter`〔`position: relative`〕、`.top-meter-bar`〔`position: absolute`〕など〕が、ヘッダーの上に描かれた。**issue 031 からある不具合**で、5-1 でメーターを見出しのカードに上げ、メニューの真下に来たので見えるようになった。相談役の見立てのとおりだった。
- **直したこと**：`.app-header` に `position: relative` と `z-index: 40` を付けた〔ページのほかの重なり：取引の登録画面の電卓 `.calc` 30、下に固定する帯 `.form-bar` 20、設定の中身 10 より上〕。メニューの 10 は、今のまま。
- **ほかの画面**〔CSS から確かめた。本人がブラウザでも見る〕：位置指定の要素があるのは、トップ〔メーター、円グラフ〕、予実比較の要約カードのメーター、取引の登録・編集画面〔金額の欄の入れ物、電卓 30、下の帯 20〕だけ。取引一覧と予算設定には、位置指定の要素がない。ヘッダーを 40 にしたので、どの画面でも、開いたメニューはこれらより上に出る。
- **文書**：設計書 2.3 のヘッダーの所に、重なりの順と理由を書いた。
- **テストが先**〔本人の直しとヘッダーを、まとめて〕：テストを先に書いて `.\mvnw clean test` を流すと、6 件が落ちた〔`TopLayoutTest` 3：「今日は…」がないこと・カードの中の順〔h1 → メーター〕、`LayoutStyleSheetTest` 3：上下の真ん中・棒の太さ・ヘッダーの重なり〕。
- **直したテスト**：`TopLayoutTest.headingRowShowsTheSeasonTodayAndTheDaysLeft` → `headingRowShowsTheSeasonButNotTodaysDateOrTheDaysLeft`、`headingRowForWinterAndTheLastDayOfTheSeason` → `headingRowForWinterOnTheLastDayOfTheSeason`、`theHeadingRowIsOneCardWithTheTodayLineTheTitleAndTheMeterInThisOrder` → `theHeadingRowIsOneCardWithTheTitleAndTheMeterInThisOrder`、`withNoCategory…`〔カードに `top-today` を求めない〕。`LayoutStyleSheetTest.theHeadingCardStacksBelow992px…`〔`.top-today` の規則がない、992px 以上で `.top-head-title` が `align-self: center`〕、`barThicknessIs16pxForTheSeason14pxForTheTotalRowAnd10pxForTheCategories` → `barThicknessIsTheBase12pxForTheSeason14pxForTheTotalRowAnd10pxForTheCategories`〔`.top-meter` が 0.75rem で、季節だけの規則 `.top-head .top-meter` がない〕。足したテスト：`LayoutStyleSheetTest.theHeaderIsAboveEveryOtherLayerSoTheSettingsMenuIsNotHidden`〔`.app-header` に `position: relative` と `z-index`。その値が、style.css のほかのどの `z-index` より大きい〕。
- **テストの件数**：3,067 → **3,068 件**〔+1：`LayoutStyleSheetTest` 19 → 20〕。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 「今日は…」の文を戻す | `TopLayoutTest` 4 件〔「今日は…」がないことの 3 件と、`withNoCategory…`〕。`withNoCategory…` が落ちたのは、壊すときの直しで h1 の `th:text` の前の空白が抜けたためで、「今日は…」とは別の理由 | ☑〔抜けた空白も戻し、テンプレートの中身が壊す前と同じことを確かめた〕 |
| 上下の真ん中のそろえ〔`align-self: center`〕を外す | `LayoutStyleSheetTest.theHeadingCardStacksBelow992px…` | ☑ |
| ヘッダーの `z-index` を外す | `LayoutStyleSheetTest.theHeaderIsAboveEveryOtherLayerSoTheSettingsMenuIsNotHidden` | ☑ |
| ヘッダーの `z-index` を電卓〔30〕より小さい 25 にする | 同じテスト〔「ヘッダー（25）は、.calc の z-index（30）より大きい」で落ちた〕 | ☑ |

- 戻したあと、`.\mvnw clean test` を全体でもう 1 回流した：3,068 件成功。
- **棒の太さの直し**〔2026年11月26日。本人。上の ③ を 14px から変えた〕：テストを先に直す〔`.top-meter` が 0.75rem で、`.top-head .top-meter` の規則がない〕と、1 件が落ちた。季節だけの規則を消して通した。**わざと壊す確かめ**：季節のメーターに太さの指定〔`.top-head .top-meter { height: 14px; }`〕を戻すと、`barThicknessIsTheBase12pxForTheSeason14pxForTheTotalRowAnd10pxForTheCategories` が落ちた〔戻して、CSS の中身が元と同じことを確かめた〕。件数は 3,068 件のまま。全体のテストを流して 3,068 件成功。
- **見込みの文の上の余白の直し**〔2026年11月26日。本人の直し〕：季節のメーターの下の見込みの文〔`.top-season-pace`〕の上の余白を、`--hb-space-2` から 0 にした。理由〔本人〕：棒と文の間が空きすぎて見える。棒の下の余白〔`.top-meter` の `--hb-space-3`〕と「予算 ○円」の行〔`.top-meter-budget-label`〕は変えていない〔詰めると、予算の文字が棒にくっつくため〕。**テストが先**：`LayoutStyleSheetTest.theLandingSentenceHasNoTopMarginButTheBarKeepsItsSpaceForTheBudgetName` を足す〔見込みの文の上の余白が 0、棒の余白と「予算 ○円」の行は今のまま〕と、1 件が落ちた。余白を 0 にして通した。**わざと壊す確かめ**：余白を `--hb-space-2` に戻すと、このテストが落ちた〔戻して、CSS の中身が元と同じことを確かめた〕。テストの件数は 3,068 → **3,069 件**〔+1：`LayoutStyleSheetTest` 20 → 21〕。全体のテストを流して 3,069 件成功。
- **本人に確かめてほしいこと**〔ブラウザ〕：トップ・取引一覧・予算設定・予実比較・取引の登録画面で、「設定」を開いたとき、中身が隠れないか。992px 以上で、h1 がカードの上下の真ん中に見えるか。

## 15. 段階 5-2 の記録〔2026年11月27日〕

**消した値と、使っていた所**〔テンプレート・ほかの Java・テストを調べてから消した〕

| `TopView` の値 | 使っていた所〔消す前〕 | どうしたか |
|---|---|---|
| `seasonActual` | テンプレートはなし〔5-1 で外した〕。`TopServiceTest` の 6 か所 | 消した。テストは、画面に出る値に置きかえた〔下の表〕 |
| `seasonRemaining` | テンプレートはなし〔5-1 で外した〕。`TopServiceTest` の 3 か所 | 消した |
| `today` | テンプレートはなし〔「今日は…」は 5-1 で外した〕。`TopServiceTest.headingRowValuesForAutumn` の 1 か所 | 消した〔`AutoBudgetServiceTest` の `view.today()` は、別の入れ物 `AutoBudgetView` のもので、関係ない〕 |
| `seasonDaysLeft` | テンプレートはなし。`TopServiceTest` の 2 か所 | 消した。計算の `PeriodProgress.seasonDaysLeft` は、自分のテスト〔`PeriodProgressTest`〕があり、見込みの説明にも出てくるので残した |
| 残したもの | `seasonFirstMonth`・`seasonLastMonth`〔h1〕、`seasonElapsedPercent`〔「今日（○%）」と見込みの文〕、`seasonUsedPercent`〔見込みの文の 1 行目〕、`seasonBudget`〔「予算 ○円」〕、`weekDayNumber`〔「点線は『今日』（週の ○ 日目）」。段階 7 でなくす〕 | 画面が読んでいるので残した |

- **足した値**：`seasonBudgetState`〔`TopView.SeasonBudgetState`：`UNSET` 未設定・`ZERO` 0 円・`SET` それ以外〕。決めるのは `SeasonBudgetState.of(予算の合計)` の 1 か所〔`TopService` が呼ぶ〕。テンプレートは `top.seasonBudgetState.name() == 'SET'` などの名前を見るだけで、数字を比べない〔チップの `color.name() == 'RED'` と同じ形〕。置き場所を `TopView` の中の enum にした理由：季節の予算の状態は、トップの画面だけが使う値で、`TopView` の値〔`seasonBudget`〕から決まるため。段階 2 の「棒を出すか」〔`MeterScale.Meter.shown`〕と同じく、値を持つ入れ物の近くに 1 か所で置いた。
- **0 円の文**：見出しのカードの右に「今の季節の予算が 0 円です。予算の画面で設定してください」〔後ろの半分が `/budgets` へのリンク〕。棒も見込みの文も出さない。未設定の文も、テンプレートに直接書いていたので `messages.properties` に移した〔`top.season.unset`・`top.season.zero`・`top.season.budgetLink`。画面の文は前と同じ〕。CSS は、`.top-season-unset` と `.top-season-zero` で同じ規則〔余白 0〕。
- **文書**：設計書 2.3〔見出しの行・季節のメーター・空のとき〕、4.7〔`TopView` の値の説明〕。

**守りのテストの、前と後**〔`TopServiceTest.otherUsersDataIsNeverMixedIn`。A の 100 円・予算 30,000 円。B の 50,000 円・予算 99,000 円〕

| 確かめること | 前 | 後 |
|---|---|---|
| 今週の行の科目 | A の科目だけ〔`rows` の名前〕 | 同じ |
| 今週の行の実績 | 〔確かめていなかった〕 | **足した**：A の行の実績が 100 円 |
| 今週の合計 | 実績 100 円、週の予算 2,400 円 | 同じ |
| 円グラフ | A の科目の名前だけ | 同じ。**足した**：円の真ん中の合計 `pieTotal` が 100 円 |
| 季節の予算 | `seasonBudget` が 30,000 円 | 同じ |
| 季節の実績 | `seasonActual` が 100 円〔画面に出ない値〕 | **画面に出る値で**：棒の長さ `barPermille` が 2、`over` が false、`overflowPercent` が null、使った割合 `seasonUsedPercent` が 0%。B の 50,000 円が混ざると、棒 1000・over・「+67%」・167% になるので、必ず違う値になる |
| 見込み | 〔このテストでは確かめていなかった。別のテスト `otherUsersDataIsNeverMixedIntoTheLanding` が確かめている〕 | **足した**：`landingAmount` が、A の 100 円と予算 30,000 円だけから求めた値と同じ |
| テストのデータ | B の取引は、B の科目だけ | **足した**：B の取引を、A の科目の ID で 1 件〔7,000 円〕。DB の外部キーは科目の ID だけなので入れられる。科目の ID で集めるだけでは混ざる形にして、検索の `user_id` の絞りが外れたら、必ず A の値が変わるようにした〔下の「わざと壊す確かめ」の 2 つ目〕 |

**ほかの、`seasonActual` などを見ていたテストの置きかえ**
- `aWeekAcrossSeasons…`：冬の 500 円 ÷ 冬の予算 13,000 円 → 使った割合 4%・棒 26〔秋の 1,000 円が混ざると 12%・80〕。
- `whenEveryBudgetIsUnset…`：`seasonBudgetState` が UNSET、使った割合が null、季節のメーターを出さない。
- `seasonMeterMatchesTheTotalRowOfTheComparison`：使った割合と季節のメーターが、予実比較の合計行の予算・実績から求めた値と同じ〔21%、`MeterScale.of(…)` と同じ〕。
- `overBudgetSeasonFillsTheBarWithTheRedPartAndTheRemainingIsNegative` → `overBudgetSeasonFillsTheWholeBarRedAndTheUsedPercentGoesPast100`：残り −500 円の代わりに、使った割合 150%。
- `landingUsesTheSameTotalsAsTheComparisonTotalRow`：使った割合 81%〔予算のない科目の 5,000 円が入らなければ 76%〕。
- `manyLargeTransactionsAreCalculatedExactly`：使った割合 16,667%、「+16,567%」。
- `headingRowValuesForAutumn`・`…Winter…`：`today`・`seasonDaysLeft` の確かめを外した。

- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、テストのコンパイルで失敗した〔`seasonBudgetState` がまだない〕。補うため、Java〔`TopView`・`TopService`〕だけを直し、テンプレートを直す前に流すと、`TopLayoutTest.aZeroSeasonBudgetShowsTheZeroMessageWithALinkInTheCard` が落ちた。置きかえた `TopServiceTest` のテストは、もとの動きを、画面に出る値で確かめ直したものなので、コードの前から通る。
- **テストの件数**：3,069 → **3,072 件**〔+3〕。`TopServiceTest` 42 → 43〔+1：`seasonBudgetStateIsUnsetZeroOrSet`〕、`TopLayoutTest` 29 → 31〔+2：`aZeroSeasonBudgetShowsTheZeroMessageWithALinkInTheCard`、`aBudgetedSeasonShowsNeitherTheZeroNorTheUnsetMessage`〕。未設定のテスト `withoutABudget…` は、文とリンクの形と、0 円の文がないことを足した。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| **守り**：`TopService` で、季節の実績に他人の 50,000 円を足す〔使った割合・見込み・季節のメーターの 3 か所〕 | `TopServiceTest` 15 件〔`otherUsersDataIsNeverMixedIn`、`otherUsersDataIsNeverMixedIntoTheLanding` ほか〕 | ☑〔`sed` で戻したとき、改行の形〔CRLF〕が LF に変わったので、CRLF に戻し、中身が壊す前と同じことを確かめた〕 |
| **守り**：今週の行の実績の検索〔`sumByCategoryAndDate`〕の `user_id` の絞りを外す〔`(t.userId = :userId or 1 = 1)`。名前つきの引数が使われないと動かないので、この形にした〕 | `TopServiceTest.otherUsersDataIsNeverMixedIn` | ☑ |
| 〔比べるため〕上の 2 つ目のまま、テストの「B の取引を A の科目で 1 件」を一時的に外す | 落ちない〔A の行は A の科目の ID で集めるので、B の科目の取引は、絞りがなくても A の行に入らない。このため、テストのデータに 1 件足した〕 | ☑ |
| 0 円と未設定の分かれ道を入れかえる〔`SeasonBudgetState.of`〕 | 5 件〔`TopServiceTest` 2、`TopLayoutTest` 2、`TopControllerTest.allBudgetsUnsetShowsAMessageWithALinkToBudgets`〕 | ☑ |

- 戻したあと、`TopView`・`TopService`・`TransactionRepository` の中身が壊す前と同じことを確かめ、`.\mvnw clean test` を全体でもう 1 回流した：3,072 件成功。

## 16. 段階 6 の記録〔2026年11月27日〕

- **作った・直した**：
  - 季節の見込みの文〔`.top-season-pace`〕：文全体を 16px〔`--hb-font-size-body`〕・本文の色〔`--hb-text`〕・太字なし〔400〕にした。1 行目「季節は ○% 過ぎて、予算は ○% 使いました。」に `top-season-pace-fact` を足し、13px〔`--hb-font-size-small`〕の灰色〔`--hb-text-sub`〕にした。2 行目の「約 ○円（予算の ○%）」だけを大きくしていた `.top-season-pace-big`〔1.25rem〕の規則と、そのための span を外した〔中の 3 つの span〔前・「予算の ○%」・あと〕は残る。メッセージのキー `top.landing.big.before`・`.after` は、名前に big が残るが、文はそのまま使う〕。超えるときの赤 `.top-season-pace-over` は残した。
  - 今週の科目のひとこと〔`.top-week-pick`〕：16px・本文の色・太字なし。超えるときの赤 `.top-week-pick-over` は残した。
  - トップに、濃いターコイズの太字の文の規則は残っていない〔テストで確かめる〕。リンクやメニューなど、ほかの所の濃いターコイズはそのまま。
- **文書**：設計書 2.3〔色の表の「文字（ターコイズ）」の行、季節のメーターの文、今週の科目のひとこと〕、5.11〔見込みの一文〕、5.15〔見せ方。issue 024 から古くなっていた置き場所の文も直した：見出しと週の予算の説明の行のすぐ下、メーターより上〕。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、6 件が落ちた〔`TopSeasonSentenceTest` 3、`LayoutStyleSheetTest` 2、`TopWeekPickStyleSheetTest` 1〕。
- **直したテスト**：`TopSeasonSentenceTest.theSentenceIsSplitIntoTwoLines`〔1 行目は `top-season-pace-line top-season-pace-fact`〕、`onlyTheForecastPartOfTheSecondLineIsBig` → `theSecondLineHasNoBigPartButKeepsThePercentPart`、`theForecastPartIs125remAndLargerThanTheWeeklySentence` → `theFirstLineIsSmallGrayAndTheSecondLineIsBodyTextWithoutBold`〔1.25rem は、見込みの文の規則だけを見る。CSS のほかの所〔予実比較の表など〕には 1.25rem が残っているため〕。`TopWeekPickStyleSheetTest.theSentenceIsDarkTealBoldAndSlightlyLargerLikeTheSeasonSentence` → `theSentenceIsBodyTextWithoutBoldLikeTheSecondLineOfTheSeasonSentence`。`LayoutStyleSheetTest.theLandingSentenceIsDarkTealBoldWithNoMeaningColor` → `theLandingSentenceIsBodyTextWithNoBoldAndNoMeaningColor`。足したテスト：`LayoutStyleSheetTest.noTopRuleIsDarkTealBold`〔`.top-` の規則に、`--hb-teal-text` と `font-weight: 700` の両方を持つものがない〕。超えるときの赤のクラスのテスト〔季節の文・今週の科目のひとことの両方。超える・超えない・ちょうど〕は、もとからあるものがそのまま効く。
- **テストの件数**：3,072 → **3,073 件**〔+1：`LayoutStyleSheetTest` 21 → 22〕。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| **守り**：今週の科目のひとことの科目名を出す所〔`top.weekPick.before`〕を `th:utext` にする | 3 件〔`TopWeekPickTest.theCategoryNameIsEscaped`、`TopControllerTest.categoryNamesAreEscapedAndNeverPutIntoTheStyleAttribute`、`TemplateSafetyTest.noTemplateUsesUnescapedOutput`〕 | ☑ |
| **正しさ**：「予算の ○%」をいつも赤にする〔季節の文・今週の科目のひとことの両方〕 | 5 件〔超えないとき・ちょうどのときのテスト〕 | ☑ |
| **正しさ**：「予算の ○%」をいつも赤でなくする〔同じ 2 か所〕 | 4 件〔超えるときのテスト 2 件ほか。残りの 2 件は、壊すときに足した目印の属性で span の形が変わったため〕 | ☑ |

- 戻したあと、テンプレートの中身が壊す前と同じことを確かめ、`.\mvnw clean test` を全体でもう 1 回流した：3,073 件成功。
- **本人に確かめてほしいこと**〔ブラウザ〕：見込みの文の 1 行目〔灰色の小さい字〕と 2 行目の見え方、今週の科目のひとことの見え方。

## 17. 段階 7 の記録〔2026年11月27日〕

- **作った・直した**：
  - トップの「今週の進み具合」の表の下の凡例〔`<p class="legend">チップ：予算超え（赤）…／点線：今日／実線：予算</p>`〕をなくした。予実比較の画面の凡例は変えていない。
  - 見出しの右の「点線は『今日』（週の ○ 日目）」をなくした。
  - 見出しのすぐ下の注記を、1 行「週の予算＝季節の予算 ÷ 13（100円単位で切り上げ）。使い残し＝週の予算の 1/3 以下」にした〔テンプレートに直接書いていたので、`messages.properties` の `top.weeks.note` に移した〕。
  - 案 A：今週の合計のメーターにだけ、棒の上に「今日（○）」と「▼」、予算の線の下に「週の予算」〔部品の `todayText`・`budgetText`。`meter.today.week=今日（{0}）`、`meter.budget.week=週の予算`〕。科目の行は今のまま〔文字なし〕。
  - **曜日**：今日の `DayOfWeek` を `TopService` の 1 か所〔`today.getDayOfWeek()`〕で決めて、`TopView.todayDayOfWeek` で渡す。画面は、円グラフの期間と同じく `#{weekday.__${top.todayDayOfWeek.value}__}`〔月曜＝1、日曜＝7〕で引く。部品の呼び出し〔`th:replace`〕より `th:with` が後に効くので、曜日の名前は、外側の `th:block` の `th:with` で作ってから渡した。
  - `weekDayNumber`〔日曜＝1〕を `TopView` から消した〔使っていたのは、なくした「点線は『今日』（週の ○ 日目）」の 1 か所だけで、テストは使っていなかった〕。`TopService` の中の「週の進み」の計算〔`week.dayNumber(today)` から `weekElapsedPermille`〕は、今週のメーターの「今日」の線に使うので、そのまま。
  - CSS：今週の合計のメーター〔`.top-weeks .top-week-total .top-meter`〕の上下の余白を `--hb-space-3` にした〔季節のメーターと同じ。「週の予算」の文字が棒に重ならないように〕。
- **文書**：設計書 2.3〔メーターの見た目、今週の進み具合の凡例・注記・合計のメーターの文字、状態〕、4.7〔`TopView` の値〕。メーターの部品のコメント〔`fragments/meter.html`〕。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、11 件が落ちた〔`MeterMarkupTest` 5、`TopLayoutTest` 5〔曜日の 3 件を含む〕、`LayoutStyleSheetTest` 1〕。
- **直したテスト**：`MeterMarkupTest.theSeasonMeterOnTheTopHasTheBudgetLabelAndTheWeeklyMetersDoNot` → `theSeasonMeterAndOnlyTheWeeklyTotalHaveABudgetName`〔文字の数 1 → 2〕、`theWeeklyMetersHaveNoTextAndTheLegendExplainsTheLines` → `onlyTheWeeklyTotalHasTheTodayNameAndThereIsNoLegend`〔「今日（水）」〕、`theWeeklyMetersUseTheSameScaleAndHaveNoBudgetLabel` → `theWeeklyMetersUseTheSameScaleAndOnlyTheTotalHasTheBudgetName`、`theWeeklyMetersHaveNoBudgetLineName`〔段階 4〕→ `onlyTheWeeklyTotalNamesTheBudgetLine`、`theTotalAndTheRowsFollowTheSameRuleForShowingTheMeter`〔全部 0 円か未設定なら、合計の名前もない〕。`TopLayoutTest.progressCardHasTheTotalRowFirst…`〔「点線は『今日』」がない、注記の 1 行が見出しのすぐ下〕、`theTotalRowHasTheChipAndTheLegendNamesTheChips` → `theTotalRowHasTheChipAndThereIsNoLegend`。`TopWeekPickTest.theSentenceIsRightBelow…`〔注記の文を新しい文に。凡例の位置を目印にしていた 1 行を外した〕。
- **足したテスト**：`MeterMarkupTest.theNamesOnTheWeeklyTotalAndTheLinesOfEveryRowAreAtTheSamePlace`〔右端で止まる行・超える行・予算内・0 円・未設定の行を作り、今週の「今日」の線と予算の線が全部同じ位置、合計の名前も同じ位置〕、`TopLayoutTest.theWeeklyTotalNamesTodayWithTheDayOfTheWeek`〔日曜・水曜・土曜の 3 件〕、`LayoutStyleSheetTest.theWeeklyTotalMeterHasTheSameRoomAsTheSeasonMeterForItsNames`。
- **テストの件数**：3,073 → **3,078 件**〔+5：`MeterMarkupTest` 22 → 23、`TopLayoutTest` 31 → 34、`LayoutStyleSheetTest` 22 → 23〕。
- **わざと壊す確かめ**〔確かめたい所だけを変えた〕：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| **正しさ**：合計の行にだけ、違う「今日」の位置を渡す〔`TopService` で、合計の行の週の進みに 100 を足す〕 | `MeterMarkupTest` 2 件〔`theNamesOnTheWeeklyTotalAndTheLinesOfEveryRowAreAtTheSamePlace`、`theWeeklyMetersUseTheSameScaleAndOnlyTheTotalHasTheBudgetName`〕 | ☑ |
| **正しさ**：曜日を、週の何日目〔日曜＝1〕で引く〔`DayOfWeek.of(week.dayNumber(today))`〕 | 4 件〔`TopLayoutTest` の曜日の 3 件、`MeterMarkupTest.onlyTheWeeklyTotalHasTheTodayNameAndThereIsNoLegend`〕 | ☑ |
| **正しさ**：合計の棒の出し方を、行と違う条件にする〔合計の行だけ「予算が null でない」〕 | `MeterMarkupTest` 2 件〔`theTotalRowHasNoMeterWhenTheWeeklyBudgetTotalIsZero`、`theTotalAndTheRowsFollowTheSameRuleForShowingTheMeter`〕 | ☑ |

- 戻したあと、`TopService` とテンプレートの中身が壊す前と同じことを確かめ、`.\mvnw clean test` を全体でもう 1 回流した：3,078 件成功。
- **本人に確かめてほしいこと**〔ブラウザ〕：今週の合計のメーターの「今日（○）」と「週の予算」の見え方〔上の行の文字や、区切りの線に近すぎないか。近ければ、合計の `.top-meter-box` に `margin-top: var(--hb-space-1)` を足す案がある〕。曜日が今日の曜日か。

## 18. 段階 6-2 の記録〔2026年11月27日〕

- **作った・直した**：
  - テンプレート：見込みの文の 1 行目〔`top.landing.line1`〕の span を外し、1 行ずつ分ける span〔`top-season-pace-line`〕も外して、2 行目の文を `<p class="top-season-pace">` の中にそのまま置いた〔決まったこと 19。本人が、決めてほしいことの 1 をおすすめどおりにした〕。注釈も直した。
  - CSS：`.top-season-pace-line`〔1 行ずつ分ける `display: block`〕と `.top-season-pace-fact`〔1 行目の 13px の灰色〕を消した。`.top-season-pace`〔16px・本文の色・400・上の余白 0〕と赤の `.top-season-pace-over` は残した。
  - `messages.properties`：`top.landing.line1` を消した。2 行目のキーは、そのまま。
  - `TopView`・`TopService`：`seasonUsedPercent` を消した〔画面で読んでいたのは 1 行目だけだった〕。`PeriodProgress.usedPercent` は、予実比較のカードの「実績（予算の ○%）」が使うので残した。`seasonElapsedPercent` も「今日（○%）」が使うので残した。
- **文書**：要件定義書 4.5 の 1.〔84 行。6 章〕、設計書 2.3〔季節のメーター〕・5.11〔見込みの一文、季節の見出しの行と %〕・4.7〔`TopView`〕、`docs/features.md`、issue 036 の文書。
- **テストが先**：テストを先に直して `.\mvnw clean test` を流すと、5 件が落ちた〔`TopLayoutTest` 2：1 行目の文がないこと、`TopSeasonSentenceTest` 2：文が 1 つで 1 行目の span と CSS がないこと、`LandingMessagesTest` 1：`top.landing.line1` がないこと〕。`seasonUsedPercent` を見ていたテストは、先にその確かめを外したので、コンパイルは通った。
- **直したテスト**〔`seasonUsedPercent` を見ていたもの。棒の長さ・over・「+○%」・見込みの額で確かめる形に〕：`TopServiceTest` の `otherUsersDataIsNeverMixedIn`〔0% の確かめを外した。棒 2・赤でない・「+○%」なし・見込みの額は残る〕、`aWeekAcrossSeasons…`・`seasonMeterMatchesTheTotalRowOfTheComparison`・`manyLargeTransactions…`・`whenEveryBudgetIsUnset…`〔割合の行だけを外した。棒・メーターの一致・「+○%」・状態の確かめは残る〕、`overBudgetSeasonFillsTheWholeBarRedAndTheUsedPercentGoesPast100` → `overBudgetSeasonFillsTheWholeBarRedAndShowsTheOverflowPercent`、`seasonUsedPercentIsRoundedAndKeepsGoingPastOneHundred` → `seasonBarFollowsTheUsedRatioAndGoesPastTheBudget`〔棒 233・840、over〕、`seasonUsedPercentIsNullWithoutABudgetOrWithAZeroBudget` → `noSeasonMeterWithoutABudgetOrWithAZeroBudget`〔季節のメーターを出さないことと、状態〕、`landingFollowsTheSeasonTotal`〔棒の長さ〕、`landingUsesTheSameTotalsAsTheComparisonTotalRow`〔棒 567。予算のない科目の分が入らなければ 532〕。`TopLayoutTest`：1 行目の文を見ていた 7 か所を 2 行目の文に、`thePercentagesInTheSentenceAreTheSameAsTheOnesShownOnTheMeter` → `thePercentInTheSentenceIsTheShownForecastOverTheBudgetRounded`。`TopSeasonSentenceTest`：`theSentenceIsSplitIntoTwoLines` → `theSentenceIsOnlyTheForecastWithoutTheFirstLine`、`theFirstLineIsSmallGrayAndTheSecondLineIsBodyTextWithoutBold` → `theSentenceIsBodyTextWithoutBoldAndThereAreNoLineRules`、`eachLineIsABlockAndTheOverPartIsRed` → `theOverPartIsRed`。`LandingMessagesTest`：キーの一覧から `top.landing.line1` を外し、ないことを確かめる。
- **テストの件数**：3,078 → **3,078 件**〔書きかえと名前の直しだけ〕。
- **わざと壊す確かめ**〔確かめたい所だけを変えた〕：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| **守り**：季節の実績に他人の 50,000 円を足す〔季節のメーターと見込みの 2 か所〕 | `TopServiceTest` 15 件。`otherUsersDataIsNeverMixedIn` は、棒の長さの確かめ〔531 行。2 のはずが変わる〕で落ちた〔使った割合の確かめがなくても落ちる〕。`otherUsersDataIsNeverMixedIntoTheLanding` も落ちた | ☑ |
| **正しさ**：1 行目の span と文を戻す〔`TopView` に使った割合がないので、文の数字は固定の 0% で戻した〕 | 3 件〔`TopSeasonSentenceTest.theSentenceIsOnlyTheForecastWithoutTheFirstLine`、`TopLayoutTest` の 1 行目がないことの 2 件〕 | ☑ |
| **正しさ**：見込みの「予算の ○%」の赤の条件を外す〔いつも赤〕 | `TopSeasonSentenceTest` 3 件〔超えないとき・ちょうどのとき、「予算の ○%」の span の形〕 | ☑ |

- 戻したあと、`TopService` とテンプレートの中身が壊す前と同じことを確かめ、`.\mvnw clean test` を全体でもう 1 回流した：3,078 件成功。

## 19. 段階 7-2 の記録〔2026年11月27日〜29日〕

- **作った・直した**：
  - `PieSlices.Entry` と `PieSlices.Slice` に、今週の予算を超えたか〔`over`〕を足した〔issue 024 の「判定を出さない」を変えた。青・予算内の印は持たせない〕。`Entry` には、判定を渡さない作り方〔名前と額だけ。超えていない〕も残した〔テストで多く使うため〕。「その他」は、いつも `over` が false〔まとめた科目に超えた科目があっても〕。
  - `TopService`：一覧の 1 切れに、今週の科目の行の判定済みの色〔`weekRow.color() == BudgetColor.RED`。「予算超え」のチップになる値〕を、そのまま渡す。同じ科目の判定を 2 回別に計算しないので、一覧と行の判定は食い違わない。予算 0 円で使った科目も、行と同じく赤。
  - テンプレート：金額のセルにだけ、`th:classappend="${slice.over} ? 'top-pie-over'"`〔Service が決めた値を見るだけで、比べない〕。割合と科目名には付けない。
  - CSS：`.top-pie-over { color: var(--hb-over); }`。
- **文書**：設計書 2.3〔「今週 何に使ったか」の一覧、色の表の「トップの円グラフ・棒」の行〕・5.11〔円グラフの判定〕・4.7〔`PieSlices.Slice`〕。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、テストのコンパイルで失敗した〔`over` がまだない〕。補うため、`PieSlices` と `TopService` だけを直し、テンプレートと CSS を直す前に流すと、4 件が落ちた〔`TopLayoutTest` 3：赤のクラス、「その他」、一覧と行の一致。`TopStyleSheetTest` 1：赤の規則〕。
- **直したテスト**：`PieSlicesTest.entryAndSliceCarryNoJudgement` → `entryAndSliceCarryOnlyTheOverFlag`〔持つ判定は over だけ〕。`TopLayoutTest.theListShowsOnlyTheAmountAndThePercentWithoutAnyJudgement` → `onlyTheAmountOfACategoryOverItsWeeklyBudgetIsRed`〔超えた科目と、予算 0 円で使った科目の金額のセルだけ赤。予算内・使い残し・未設定は赤でない。赤は 1 行に 1 か所。青・予算内の印・チップ・状態の文は出ない〕、`noRowOfTheListHasAJudgementOrABackgroundClassEvenForTheOtherRow` → `theOtherRowIsNeverRedAndNoRowHasABackgroundOrChip`〔「その他」は赤でない。上位 5 科目は判定のとおり赤〕。`TopStyleSheetTest.pieHeadingRowAndCompactListAndNoJudgementColors`〔`.top-pie-over` が `var(--hb-over)`。青・予算内の色の規則はない〕。
- **足したテスト**：`PieSlicesTest.theOverFlagFollowsEachCategory`〔並べ替えても、同じ科目に付く〕・`theOtherSliceIsNeverOverEvenIfAMergedCategoryIs`、`TopServiceTest.thePieListJudgementIsTheSameAsTheWeeklyRowChip`〔予算超え・予算内・使い残し・未設定・予算 0 円で使った科目で、一覧の over ⇔ 行の赤〕、`TopLayoutTest.theRedAmountsInTheListMatchTheOverChipsOfTheWeeklyRows`〔画面で、一覧の赤 ⇔ 行の「予算超え」のチップ。週の予算ちょうどの科目も入れた〕。
- **テストの件数**：3,078 → **3,082 件**〔+4：`PieSlicesTest` 13 → 15、`TopServiceTest` 43 → 44、`TopLayoutTest` 34 → 35〕。
- **わざと壊す確かめ**〔確かめたい所だけを変えた〕：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 赤にする条件を「使い残し」〔青〕にもかかるようにする〔`TopService`〕 | 3 件〔`TopServiceTest.thePieListJudgementIsTheSameAsTheWeeklyRowChip`、`TopLayoutTest` の赤のクラスと一致のテスト〕 | ☑ |
| 一覧の判定だけを、行と別の式にする〔予算 0 円の科目を赤にしない〕 | 4 件〔上の 3 件と、「その他」のテスト〔上位 5 科目が、どれも予算 0 円で使った科目のため〕〕 | ☑ |
| 「その他」の行も赤にする〔`PieSlices`〕 | 2 件〔`PieSlicesTest.theOtherSliceIsNeverOverEvenIfAMergedCategoryIs`、`TopLayoutTest.theOtherRowIsNeverRedAndNoRowHasABackgroundOrChip`〕 | ☑ |

- 戻したあと、`TopService` と `PieSlices` の中身が壊す前と同じことを確かめ、`.\mvnw clean test` を全体でもう 1 回流した：3,082 件成功。
- **本人に確かめてほしいこと**〔ブラウザ〕：一覧の赤い金額の見え方。

**段階 7-2 の不具合の直し〔2026年11月29日。段階 8 のあと〕**
- **起きたこと**〔本人がブラウザで見つけた〕：demo のトップで、今週の食費は「予算超え ＋500円」なのに、円グラフの一覧の「3,600円」が赤くならず、黒のままだった。
- **原因**：一覧の表には Bootstrap の `table` のクラスがあり、セルの文字の色は `.table>:not(caption)>*>*`〔指定の強さ (0,1,1)〕が決める。7-2 の `.top-pie-over`〔(0,1,0)〕は指定が弱いので、`style.css` を後に読み込んでいても負けた。7-2 から赤くなっていなかった。予実比較の `.comparison-table td.gap-over`〔(0,2,1)〕は勝っている。
- **直し方**：CSS の選ぶ部分を `.top-pie-list td.top-pie-over`〔(0,2,1)〕にした。テンプレートと判定は変えていない。
- **学び**：「CSS の規則があるか」を確かめるテストだけでは、その規則がほかの規則〔Bootstrap など〕に負けていることは分からない。テンプレートにクラスが付くテストと合わせても、見た目の色は確かめられない。表のセルのように、ほかの規則が色を決めている所では、指定の強さを比べて書き、テストはその強い形の選ぶ部分を確かめる。色は、ブラウザでも確かめる。
- **036 で足したほかの色の規則**〔CSS から確かめた。負けているものはなかった〕：季節の見込みの文の赤 `.top-season-pace-over` と、今週の科目のひとことの赤 `.top-week-pick-over` は、表の外の span に直接付き、その span の色を決める規則はほかにない〔親の文字の色は、受けつぐだけなので負けない〕。超えた棒の赤 `.top-meter-bar.top-meter-over`〔(0,2,0)〕は `.top-meter-bar`〔(0,1,0)〕より強い。メーターの線の白い縁も、打ち消す規則はない。
- **テストが先**：`TopStyleSheetTest.pieHeadingRowAndCompactListAndNoJudgementColors` を新しい選ぶ部分にすると、このテストが落ちた。**わざと壊す確かめ**：CSS を `.top-pie-over` だけに戻すと、同じテストが落ちた〔戻して、CSS の中身が元と同じことを確かめた〕。件数は **3,093 件**のまま。全体のテストを流して 3,093 件成功。**本人に確かめてほしいこと**〔ブラウザ〕：超えた科目の金額が赤いこと。

## 20. 段階 7-3 の記録〔2026年11月29日〕

- **作った・直した**：
  - `TopService.shownRows`〔1 か所〕：週の予算が 0 円か未設定で今週の実績が 0 円の科目を除き、実績〔100 円単位に切り上げた額〕の多い順に並べる〔同じ金額は登録順。安定な並べかえ〕。`TopView.rows` は、この「画面に出す行」になった。合計の行は変えない。
  - **今週の科目のひとことには、並べかえる前の登録順の行を渡した**〔割合が同じなら「先の科目」を選ぶので、画面の順を渡すと選び方が変わるため〕。グラフへのひとことも、もとの順のまま。
  - 部品 `fragments/meter.html` に引数 `showLines` を足した〔false のとき、予算の線と「今日」の線を出さない〕。季節・予実比較のカード・今週の合計は true、今週の科目の行は false。理由：線を出すかは呼ぶ側の画面の決まりで、名前の文字〔`budgetText`・`todayText`〕と同じく、呼ぶ側が渡す形が今の作りに合う。`MeterScale` の値〔予算による出す・出さない〕とは別の話なので、そこには入れなかった。CSS で隠す形にすると、HTML に線が残るので避けた。
  - 同じ金額のときの円グラフの並びは、もとから登録順だった〔`PieSlices` の並べかえは安定で、入力が登録順〕ので、そろえるための直しはいらなかった。
- **文書**：要件定義書 4.5 の 4.〔6 章〕、設計書 2.3〔メーターの見た目、今週の進み具合〕・5.11・4.7、issue 036 の文書。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、12 件が落ちた〔`TopServiceTest` 8、`MeterMarkupTest` 3、`TopLayoutTest` 1〕。
- **直したテスト**〔登録順・全科目の行・科目の行の線を前提にしていたもの〕：`TopServiceTest` の `eachWeekRowHasItsCategoryId…`〔予算を足した〕、`budgetZeroMakesNoColor…`〔使っていない 0 円の科目は行がない〕、`unsetBudgetShowsUnset…`〔順が変わったので先頭を見る〕、`statusOfEachRow`〔行の順と、使っていない未設定・0 円は出ないこと〕、`lastWeeksTransactions…`〔今週使っていない予算のない科目は行がない〕。`MeterMarkupTest.zeroBudgetRowsHaveNoMeter…`〔使っていない 0 円の科目は行がない〕、`theWeeklyMetersUseTheSameScaleAndOnlyTheTotalHasTheBudgetName` → `…TheLinesAndNames`、`theNamesOnTheWeeklyTotalAndTheLinesOfEveryRowAreAtTheSamePlace` → `onlyTheWeeklyTotalHasTheLinesAndTheirNamesAtTheSamePlace`。`TopLayoutTest.eachRowShowsAChip…`〔予算のない科目を使わせて行を出す〕。
- **足したテスト**：`TopServiceTest` 4 件〔`rowsWithNoBudgetAndNoSpendingThisWeekAreHidden`、`rowsAreSortedByTheRoundedActualAndThenByRegistrationOrder`、`theWeeklyRowsAndThePieListAreInTheSameOrder`、`theWeekPickStillPrefersTheEarlierRegisteredCategoryWhenTheRatiosAreEqual`〕、`TopLayoutTest.theWeeklyRowsAreSortedByAmountAndEmptyRowsAreHidden` 1 件。
- **テストの件数**：3,082 → **3,087 件**〔+5：`TopServiceTest` 44 → 48、`TopLayoutTest` 35 → 36〕。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 並びを登録順に戻す | 7 件〔`TopServiceTest` 6、`TopLayoutTest` 1〕 | ☑ |
| 同じ金額のときの並びを逆にする | 5 件〔`rowsAreSortedByTheRoundedActual…`・`theWeeklyRowsAreSortedByAmount…` ほか〕 | ☑ |
| 切り上げる前の金額で比べる | 2 件〔`rowsAreSortedByTheRoundedActual…`、`theWeeklyRowsAreSortedByAmount…`〕 | ☑ |
| 実績 0 円の行をしぼる条件を外す | 6 件〔`rowsWithNoBudgetAndNoSpending…` ほか〕 | ☑ |
| 科目の行にも線を出す | `MeterMarkupTest` 2 件 | ☑ |

- 戻したあと、`TopService` とテンプレートの中身が壊す前と同じことを確かめ、`.\mvnw clean test` を全体でもう 1 回流した：3,087 件成功。

**段階 7-3 の本人の直し〔2026年11月29日〕**
- 要件定義書の 88・105・108 行の「科目の並び順で先のもの」を「科目の登録順で先のもの」にした〔本人が承認。画面の行が金額順になって「画面の順」と読めるため。動きは変わらない〕。設計書 5.15 の「科目の並び順（登録順）」と、今週の科目のひとことのテストの説明文〔`TopWeekPickTest`・`WeekPickTest`〕も同じ言葉にした。要件定義書 44 行の「並び順」は取引一覧の話で、直していない。
- 科目の行が 1 本もないときは、合計の行の下の区切り線を出さない〔`th:if="${!#lists.isEmpty(top.rows)}"`。段階 7-3 で行をしぼったために残るようになった線〕。設計書 2.3 に書いた。
- **テストが先**：`TopLayoutTest.theSeparatorIsShownOnlyWhenThereIsAtLeastOneCategoryRow` を足すと、このテストだけが落ちた。**わざと壊す確かめ**：条件を外すと同じテストが落ちた〔戻して、テンプレートの中身が元と同じことを確かめた〕。件数は 3,087 → **3,088 件**〔`TopLayoutTest` 36 → 37〕。全体のテストを流して 3,088 件成功。
- **合計のメーターの上の余白**〔2026年11月29日。本人がブラウザで見つけた〕：日曜は、今週の合計の行の「今日（日）」の文字が棒の左端の近くに来て、すぐ上の行のチップ〔「予算内」。「予算超え ＋70,500円」のように長くもなる〕に重なる。`.top-weeks .top-week-total .top-meter-box { margin-top: var(--hb-space-2); }` を足した〔科目の行と季節のメーターは変えない〕。**計算**〔CSS から。ブラウザでは測っていない〕：「今日」の行〔`.top-meter-today-label`、高さ 1.5rem＝24px〕の下から 0.75rem〔12px〕の所に、高さ 13px × 1.2＝15.6px の文字を置くので、文字の行の上の端は、行の下端から 27.6px で、箱の上に 3.6px はみ出す。上の行〔`.top-week-line`〕は、名前・金額の行 24px と、チップ〔13px × 1.5＋枠 2px＝約 21.5px〕が収まる高さで、チップは行の下の端より下には出ない。したがって 3.6px より大きい余白が必要。`--hb-space-1`〔4px〕だと残る間は 0.4px で、ほぼ接するため、`--hb-space-2`〔8px。残る間 4.4px〕にした。どの値も rem なので、文字の大きさの設定を変えても比は同じ。余白は上下の位置だけを変えるので、曜日〔横の位置〕やチップの長さには関係ない。**テストが先**：`LayoutStyleSheetTest.theWeeklyTotalMeterHasRoomAboveItForTheTodayName` を足すと、このテストだけが落ちた。**わざと壊す確かめ**：余白を外すと同じテストが落ちた〔戻して、CSS の中身が元と同じことを確かめた〕。件数は 3,088 → **3,089 件**〔`LayoutStyleSheetTest` 23 → 24〕。全体のテストを流して 3,089 件成功。**本人に確かめてほしいこと**〔ブラウザ〕：日曜の表示と、長いチップで重ならないこと。

## 21. 段階 7-4 の記録〔2026年11月29日〕

- **作った・直した**：CSS〔992px 以上の中だけ〕：`.top-col-right { align-self: stretch; display: flex; flex-direction: column; gap: var(--hb-space-4); margin-bottom: var(--hb-space-4); }`、`.top-col-half { display: flex; flex-direction: column; flex: 1 1 0; }`、上の枠 `justify-content: flex-end`、下の枠 `justify-content: flex-start`、右の列の中のカードの下の余白は 0。テンプレート：右の列の中を、`top-col-half-upper`〔円グラフ〕と `top-col-half-lower`〔ひとこと〕の入れ物に分けた〔HTML の順は変えない〕。992px 未満は、何も指定していないので、今のまま。左の列の指定は変えていない。
- **作りの選び方**：右の列をグリッドの 2 行〔1fr 1fr〕にすると、どちらかのカードが左の半分より高いとき、行の高さが高いほうにそろってページが伸びる〔「ふつうに上から並ぶ」にならない〕。縦のフレックスで `flex: 1 1 0` にすると、高さが足りないときは中身の高さになり、もう片方が残りを使うので、決まった見え方になる。右の列の下の余白を左のカードの下の余白と同じにして、右の列の高さを左のカードの高さにそろえた〔グリッドの中では余白は列の外に出ないので、左の列の高さは、カード ＋ 下の余白〕。
- **文書**：設計書 2.3〔トップの 2 列〕、issue 036、この手順書。要件定義書は変えていない。
- **テストが先**：テストを先に書いて `.\mvnw clean test` を流すと、2 件が落ちた〔`LayoutStyleSheetTest.rightColumnCardsMeetAtTheMiddleOfTheLeftCardFrom992px`、`TopLayoutTest.theRightColumnHasAnUpperHalfWithThePieAndALowerHalfWithTheHitokoto`〕。992px 未満に規則がないことのテストは、もとの形なので最初から通った。
- **テストの件数**：3,089 → **3,092 件**〔+3：`LayoutStyleSheetTest` 24 → 26、`TopLayoutTest` 37 → 38〕。
- **わざと壊す確かめ**：

| 壊したこと | 落ちたテスト | 戻した |
|---|---|---|
| 円グラフの下寄せ〔`justify-content: flex-end`〕を外す | `LayoutStyleSheetTest.rightColumnCardsMeetAtTheMiddleOfTheLeftCardFrom992px` | ☑〔戻すとき空の行が残ったので直し、CSS の中身が元と同じことを確かめた〕 |
| 規則を 992px 未満にも効くようにする | `LayoutStyleSheetTest` 2 件〔上のテストと `theHalvesHaveNoRulesBelow992px`〕 | ☑ |

- 戻したあと、CSS の中身が壊す前と同じことを確かめ、`.\mvnw clean test` を全体でもう 1 回流した：3,092 件成功。
- **本人に確かめてほしいこと**〔ブラウザ。992px 以上・未満〕：すき間の真ん中が左のカードの真ん中に来ているか。左が高いとき・低いときの見え方。残すか決める。→ 本人がブラウザで見て、残した。

**段階 7-4 の本人の直し〔2026年11月29日〕**
- ① 季節のカードの下の余白を `--hb-space-5` にした〔`.top-section.top-head`。`.top-section` の下の余白より強くするため、クラスを 2 つ並べた。どの幅でも効く〕。② 右の列を 470px から 520px にした。理由は issue 036。
- **円グラフのカード**〔CSS から計算〕：中の幅は 520 − 48 − 2 ＝ 470px。円 180px ＋ すき間 16px で、一覧は 274px〔470px のときは 224px より広い〕。円と一覧の最小の幅〔180＋16＋208＝404px〕より広いので、横に並んだまま。一覧の科目名は、長いとき〔10 文字など〕だけ折り返す〔前と同じ決まり。金額と割合は折り返さない〕。
- **992px のときの左のカード**〔CSS から計算。ブラウザでは測っていない〕：本体の中の幅 992 − 24 ＝ 968px。左の列 968 − 520 − 16 ＝ 432px。カードの中 432 − 48 − 2 ＝ 382px。科目の行の中 382 − 24 ＝ **358px**〔右のスクロールバー約 17px があると 341px〕。科目の行は、名前〔16px の太字〕＋ 12px ＋ チップ ＋ 12px ＋ 金額。長いチップ「予算超え ＋70,500円」約 143px、金額「73,000円 / 2,600円」約 145px〔文字の幅は目安〕なので、名前が 2 文字〔32px〕で約 344px、4 文字で約 376px、5 文字で約 392px、10 文字で約 472px。→ **992px 付近では、名前が長いか長いチップの行は 1 行に収まらず、金額が次の行の右に回る**〔`.top-week-line` は `flex-wrap: wrap`、金額は `margin-left: auto`。重ならず、崩れない。「予算内」のチップ〔約 79px〕なら、2 文字の名前で約 280px で収まる〕。1 行に収まるのは、5 文字の名前で画面の幅が約 1,026px〔スクロールバーありで約 1,043px〕以上、10 文字で約 1,106px〔約 1,123px〕以上。直し方の案：992〜1199px は右の列を 470px のままにする〔本人が決める〕。
- **テストが先**：`LayoutStyleSheetTest.theSeasonCardHasOneStepMoreRoomBelowItThanOtherCards` を足し、列のテストと `TopStyleSheetTest` の円グラフの幅の計算を 520px にすると、3 件が落ちた。**わざと壊す確かめ**：余白を `--hb-space-4` に戻すと上の余白のテストが、列を 470px に戻すと列のテストと円グラフの幅のテストの 2 件が落ちた〔どちらも戻して、CSS の中身が元と同じことを確かめた〕。件数は 3,092 → **3,093 件**〔`LayoutStyleSheetTest` 26 → 27。`LayoutStyleSheetTest.twoColumnsStartAt992pxWithAWideLeftColumnAndAFixed470pxRightColumn` は `…520pxRightColumn` に名前を変えた〕。全体のテストを流して 3,093 件成功。

**段階 7-4 の本人の直し・2 回目〔2026年11月29日〕**
- 右の列を 520px から **500px** にした。理由〔本人〕：「今週の進み具合」のカードを、もう少し右に戻したい〔520px は広げすぎた〕。上の「本人の直し」の 520px の計算は、そのときの記録で、今の値は下のとおり。テンプレートの注釈に 470px が残っていたので、500px に直した。
- **円グラフのカード**〔CSS から計算〕：中の幅は 500 − 48 − 2 ＝ 450px。円 180px ＋ すき間 16px で、一覧は 254px。円と一覧の最小の幅〔404px〕より広いので、横に並んだまま。
- **992px のときの左のカード**〔CSS から計算。ブラウザでは測っていない〕：左の列 968 − 500 − 16 ＝ 452px。カードの中 402px。科目の行の中 **378px**〔右のスクロールバー約 17px があると 361px〕。長いチップの行の幅の目安は、名前が 4 文字で約 376px、5 文字で約 392px、10 文字で約 472px。1 行に収まるのは、5 文字の名前で画面の幅が約 1,006px〔スクロールバーありで約 1,023px〕以上、10 文字で約 1,086px〔約 1,103px〕以上。それより狭いと、金額が次の行の右に回る〔重ならず、崩れない〕。
- **テストが先**：列のテストと円グラフの幅のテストを 500px にすると、2 件が落ちた。**わざと壊す確かめ**：列を 520px に戻すと、同じ 2 件が落ちた〔戻して、CSS の中身が元と同じことを確かめた〕。件数は **3,093 件**のまま〔`LayoutStyleSheetTest` の列のテストは `…500pxRightColumn` に名前を変えた〕。全体のテストを流して 3,093 件成功。

## 22. 後回し

| 番号 | 内容 | いつ |
|---|---|---|
| 036-後-1 | **予実比較の画面の凡例 2 つ**を、トップと同じ考え方でそろえるか決める | 036 のあと |
| 036-後-3 | **円グラフの一覧の割合が、使った科目でも 0% と出ることがある**〔例：100円 ÷ 73,100円 ＝ 0.14% → 四捨五入で 0%〕。「1% 未満」と出すなどの直し方がある | 036 のあと |
| 036-後-2 | **README の画像 `docs/images/02-top.png` を撮り直す**〔036 では撮り直していない。食い違う所は 23 章〕。`07-comparison.png` は、メーターの線の白い縁のほかは今と同じ。**動画の台本は直さなくてよい**：今の動画〔2026年11月16日、自動予算の流れ〕の台本は [docs-screenshots-v1.15.md](docs-screenshots-v1.15.md) の 4.2 で、予実比較へはヘッダーのメニューの「予実比較」から行く〔「予実比較を見る」は押さない〕。「予実比較を見る」を押す台本〔[docs-screenshots-v1.6.md](docs-screenshots-v1.6.md) 108 行〕は、11/9 の古い動画のもの。ただし、今の動画の最初の場面〔トップを数秒〕には、036 の前のトップが写っている | issue 037 のあとに、まとめて本人が撮る〔035-後-1 と一緒。動画を撮り直すかは、そのときに決める〕 |
| 036-後-4 | **メッセージのキーの名前に「big」が残っている**〔`top.landing.big.before`・`top.landing.big.after`。もう大きくしていない。`line2` も、1 行目がなくなったので名前が合わない〕。名前を変えるときは、テンプレートとテストも直す | 036 のあと |
| 036-後-5 | **「予算が 0 円より大きいか」の判定が 2 か所にある**〔`MeterScale`（棒を出すか）と `TopView.SeasonBudgetState.of`〕。段階 7-3 の `TopService.shownRows`（科目の行を出すか）にも、同じ形の条件がある。1 つにまとめるか決める | 036 のあと |
| 036-後-6 | **見込みのパラメータつきのテスト**〔`TopServiceTest.landingFollowsTheSeasonTotal`〕で、期待する棒の長さを、実装と同じ式〔実績 × 700 ÷ 予算、1000 まで〕で計算している。期待する値を、表の数字として書くほうがよい | 036 のあと |
| 036-後-7 | **きょうのひとことの置き場所**〔保留。Q036-1〕。目の流れに入らない。案 1：ひとことを円グラフの上に入れかえる。案 2：今週の科目のひとことを、ひとことのカードに移す | 036 を使ってみてから |
| 036-後-8 | **幅が約 992〜1,100px で、長いチップの科目の行が 2 行に折り返す**〔21 章の計算。重ならず、崩れない〕。本人が見て、このままにした。気になれば、境目 1200px の切りかえを足し、1200px 未満では右の列を 470px に戻す | 気になったとき |

## 23. 段階 8 の記録〔仕上げ。2026年11月29日〕

- **テストの件数**：`.\mvnw clean test` で **3,093 件、失敗 0**。始める前〔3,057 件〕から +36。種類ごと：画面 1,304〔+27〕、入力チェックと値の変換 349、計算 712〔+3〕、業務処理 422〔+6〕、セキュリティ 101、データベース 85、そのほか 120。種類は、テストのパッケージで分けている。
- **文書**：README〔件数 2 か所と日付〕、`docs/testing.md`〔総数、種類ごとの表の件数と説明〕、`docs/features.md`〔トップとメーターの説明。直した食い違い：超えた部分だけ赤 → 全体が赤、予算 0 円のメーター、今週の科目のひとことの場所、今週の行の並びと線、「今日（○%）」、一覧の赤、右の列の置き方、予算が未設定・0 円の文〕。README の画面の説明の文には、なくしたものの名前はなかったので、件数のほかは直していない。issue 036 とこの手順書を完了にした。要件定義書・設計書は変えていない。
- **古い注釈の直し**〔動きは変えない〕：`top/index.html`〔科目の行の線、2 行目の棒、一覧の判定、今週のひとことの赤〕、`style.css`〔予算の線・名前の文字を出すメーター、今週の行、今週のひとことの色と見込みの文の呼び方〕、`WeekRow`〔0 円と科目の行の線〕、`messages.properties`〔なくした 1 行目の引数の説明〕。メーターの部品・`TopView`・`TopService` に、直す所はなかった。
- 注釈を直したあと、`.\mvnw clean test` をもう 1 回流した：3,093 件成功。
- **画像と今の画面の食い違い**〔`02-top.png`。撮り直しのときに確かめる〕：
  1. 見出しの上の「今日は ○月○日（季節の終わりまで、あと ○ 日）」と、右上の「予実比較を見る」がある〔今はない〕。
  2. 見出しがカードの外にあり、カードの左に「この季節に使った合計」「○円 / 予算 ○円」「残り ○円」がある〔今は、見出しとメーターが 1 枚のカード〕。
  3. 予算の線の下が「予算」〔今は「予算 ○円」〕。
  4. 見込みの文が 2 行で、濃いターコイズの大きな太字〔今は 1 つの文、本文の色〕。
  5. 左が円グラフとひとこと、右が今週の進み具合〔今は逆。右の列は 500px で、2 枚の間が左のカードの真ん中〕。
  6. 円グラフの一覧の金額が全部黒〔今は、超えた科目の金額が赤〕。
  7. 「点線は『今日』（週の ○ 日目）」と表の下の凡例がある。注記の文も古い。
  8. 今週の科目のひとことが太字。
  9. 合計のメーターに「今日（○）」「週の予算」の文字がない。
  10. 科目の行に「今日」の線と予算の線がある。登録順で、「娯楽 0円 / 0円」の行と空の棒がある〔今は、使った額の多い順で、その行は出ない〕。
  11. 超えた棒が、超えた部分だけ赤〔今は全体が赤〕。線の白い縁がない。
- README の画像の説明の文〔`alt`〕は、今の画面とも画像とも食い違わない。撮り直すときに、並びを書き足すか決める。
- ブラウザでの確かめは、本人が行う〔Claude Code は、画面を見ていない〕。
