package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * ヘッダーとトップの並びの CSS（style.css）のテスト（設計書 2.3、4.3、issue 017 の 1 回目）。
 * 見た目そのもの（折り返し、色の見え方、にじみ）は、ここでは確かめられない。ブラウザで確かめる。
 * ここでは、決めた数字（1280px、992px、440px、44px、34px、16px・10px・14px の棒）と、色の決まりを確かめる。
 */
class LayoutStyleSheetTest {

	private static String css() throws Exception {
		String css = Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css"));
		return css.replaceAll("(?s)/\\*.*?\\*/", "");
	}

	private static String rule(String css, String selector) {
		Matcher m = Pattern.compile("(?m)^" + Pattern.quote(selector) + "\\s*\\{([^}]*)\\}").matcher(css);
		assertThat(m.find()).as("規則 " + selector + " がある").isTrue();
		return m.group(1);
	}

	/** 「@media (min-width: 992px) { … }」の中身（最上位の閉じ括弧まで）を全部集める */
	private static List<String> mediaBlocks(String css, String condition) {
		List<String> blocks = new ArrayList<>();
		Matcher m = Pattern.compile("(?m)^@media " + Pattern.quote(condition) + "\\s*\\{").matcher(css);
		while (m.find()) {
			int depth = 1;
			int i = m.end();
			while (depth > 0 && i < css.length()) {
				char c = css.charAt(i++);
				if (c == '{') {
					depth++;
				} else if (c == '}') {
					depth--;
				}
			}
			blocks.add(css.substring(m.end(), i - 1));
		}
		return blocks;
	}

	// ---- 幅と 2 列 ----

	@Test
	void theTopMainIsAtMost1280pxAndOtherScreensStayAt960px() throws Exception {
		String css = css();

		assertThat(rule(css, "main.top-wide")).contains("max-width: 1280px");
		assertThat(rule(css, "main.container")).contains("max-width: 960px");
	}

	@Test
	void twoColumnsStartAt992pxWithAWideLeftColumnAndAFixed500pxRightColumn() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-columns")).as("せまいときは 1 列").contains("grid-template-columns: 1fr");
		List<String> blocks = mediaBlocks(css, "(min-width: 992px)");
		String twoColumns = blocks.stream().filter(b -> b.contains(".top-columns")).findFirst().orElse("");
		// issue 036 の段階 3：左が今週の進み具合（広い列）、右が円グラフときょうのひとこと。段階 7-4 で、右を 470px から広げて 500px に（本人の直し：左のカードが横に間延びするため。いったん 520px にしたが、広げすぎたので戻した）
		assertThat(twoColumns).as("992px 以上で 2 列").contains("grid-template-columns: minmax(0, 1fr) 500px");
	}

	/** 季節のカード（見出しの行のカード）と、下の 2 列の部分の間は、カードの間（--hb-space-4）より 1 段広い --hb-space-5（issue 036 の段階 7-4、本人の直し） */
	@Test
	void theSeasonCardHasOneStepMoreRoomBelowItThanOtherCards() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-section.top-head")).contains("margin-bottom: var(--hb-space-5)");
		assertThat(rule(css, ".top-section")).as("ほかのカードの下の余白は、そのまま").contains("margin-bottom: var(--hb-space-4)");
		assertThat(css).doesNotContainPattern("(?m)^\\s*\\.top-columns\\s*\\{[^}]*margin-top");
	}

	/**
	 * 992px 以上では、右の列の 2 枚のカードを、左のカードの上下の真ん中を境に置く（issue 036 の段階 7-4）：右の列を左と同じ高さに伸ばし、同じ高さの上下 2 つの枠に分ける。
	 * 円グラフは上の枠の下寄せ、ひとことは下の枠の上寄せ。2 枚の間のすき間は --hb-space-4。右の列の下の余白は、左のカードの下の余白と同じ --hb-space-4 にして、右の列の高さを左のカードの高さにそろえる
	 * （カードの下の余白は、右の列では 0。すき間と二重にしない）。左の列には何も足さない。カードは引き伸ばさない
	 */
	@Test
	void rightColumnCardsMeetAtTheMiddleOfTheLeftCardFrom992px() throws Exception {
		String css = css();
		String wide = mediaBlocks(css, "(min-width: 992px)").stream().filter(b -> b.contains(".top-columns")).findFirst().orElse("");

		assertThat(ruleIn(wide, ".top-col-right")).contains("align-self: stretch", "display: flex", "flex-direction: column",
				"gap: var(--hb-space-4)", "margin-bottom: var(--hb-space-4)");
		assertThat(ruleIn(wide, ".top-col-half")).contains("display: flex", "flex-direction: column", "flex: 1 1 0");
		assertThat(ruleIn(wide, ".top-col-half-upper")).contains("justify-content: flex-end");
		assertThat(ruleIn(wide, ".top-col-half-lower")).contains("justify-content: flex-start");
		assertThat(wide).containsPattern("\\.top-col-right \\.top-section,\\s*\\.top-col-right \\.hitokoto-frame\\s*\\{[^}]*margin-bottom: 0;");
		assertThat(wide).as("左の列には何も足さない").doesNotContain(".top-col-left");
	}

	/** 992px 未満は今のまま（上から順に並ぶ）：2 つの枠や右の列の伸ばしの指定は、992px 以上の中だけにある */
	@Test
	void theHalvesHaveNoRulesBelow992px() throws Exception {
		String css = css();
		String outside = css;
		for (String block : mediaBlocks(css, "(min-width: 992px)")) {
			outside = outside.replace(block, "");
		}

		assertThat(outside).doesNotContain(".top-col-half", ".top-col-right .");
		Matcher m = Pattern.compile("(?m)^\\s*([^{}@]*\\.top-col-right[^{}]*)\\{([^{}]*)\\}").matcher(outside);
		while (m.find()) {
			assertThat(m.group(2)).as("992px 未満の右の列の規則 %s", m.group(1).strip()).doesNotContain("display: flex", "align-self", "margin-bottom", "gap");
		}
	}

	private static String ruleIn(String block, String selector) {
		Matcher m = Pattern.compile("(?m)^\\s*" + Pattern.quote(selector) + "\\s*\\{([^{}]*)\\}").matcher(block);
		assertThat(m.find()).as("992px 以上の中に、規則 " + selector + " がある").isTrue();
		return m.group(1);
	}

	/** トップの規則では、CSS の order で見た目の順を入れかえない（せまい画面でも、HTML の順に並ぶ。issue 036 の段階 3） */
	@Test
	void topRulesDoNotReorderWithOrder() throws Exception {
		Matcher m = Pattern.compile("([^{}]*)\\{([^{}]*)\\}").matcher(css());
		while (m.find()) {
			if (m.group(1).contains(".top-")) {
				assertThat(m.group(2)).as("規則 %s", m.group(1).strip()).doesNotContainPattern("(^|[;\\s])order\\s*:");
			}
		}
	}

	/**
	 * 見出しの行のカード（issue 036 の段階 5-1）：ふだんは縦（見出しの下にメーター）、992px 以上で左右。
	 * 左（h1）は中身の幅だけ、右（季節のメーター）が残りの幅を全部使う。間は 40px（前の季節のカードと同じ）。右は上でそろえ、左の h1 は、カードの上下の真ん中に置く（本人の直し。右の高さとのつり合い）。
	 * 「今日は…」は、本人の直しでなくしたので、その規則（.top-today）もない。
	 */
	@Test
	void theHeadingCardStacksBelow992pxAndPutsTheMeterRightOfTheHeadingFrom992px() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-head")).contains("display: flex", "flex-direction: column");
		assertThat(rule(css, ".top-head-title")).as("左は中身の幅だけ").contains("flex: 0 0 auto");
		assertThat(rule(css, ".top-head-meter")).as("右のメーターが残りの幅を全部使う").contains("flex: 1 1 auto", "min-width: 0");
		assertThat(css).as("「今日は…」の規則はない").doesNotContainPattern("(?m)^\\s*\\.top-today[\\s,{]");
		String wide = mediaBlocks(css, "(min-width: 992px)").stream().filter(b -> b.contains(".top-head")).findFirst().orElse("");
		assertThat(wide).as("992px 以上で左右に並べる。右は上をそろえる").contains("flex-direction: row", "gap: 40px", "align-items: flex-start");
		assertThat(wide).doesNotContain("align-items: center");
		assertThat(wide).as("992px 以上で、左の h1 はカードの上下の真ん中").containsPattern("\\.top-head-title\\s*\\{[^}]*align-self: center");
		assertThat(mediaBlocks(css, "(min-width: 768px)")).as("768px では、まだ左右にしない").noneMatch(b -> b.contains(".top-head"));
	}

	/**
	 * 見込みの一文の上の余白は 0（issue 036 の段階 5-1、本人の直し。棒と文の間が空きすぎて見えたため。それまでは --hb-space-2）。
	 * 棒の下の余白（.top-meter の --hb-space-3）と「予算 ○円」の行（.top-meter-budget-label）は変えない（詰めると、予算の文字が棒にくっつくため）
	 */
	@Test
	void theLandingSentenceHasNoTopMarginButTheBarKeepsItsSpaceForTheBudgetName() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-season-pace")).contains("margin: 0;").doesNotContain("--hb-space-2");
		assertThat(rule(css, ".top-meter")).as("棒の上下の余白は、そのまま").contains("margin: var(--hb-space-3) 0");
		assertThat(rule(css, ".top-meter-budget-label")).as("「予算 ○円」の行は、そのまま").contains("margin: calc(-1 * var(--hb-space-2)) 0 0");
	}

	/** 見込みの一文（issue 018。issue 017 のペースの一言を置きかえた）：本文の色・太字にしない（issue 036 の段階 6。それまでは濃いターコイズの太字）。赤・青の意味の色は、文全体には使わない */
	@Test
	void theLandingSentenceIsBodyTextWithNoBoldAndNoMeaningColor() throws Exception {
		String css = css();
		String pace = rule(css, ".top-season-pace");

		assertThat(pace).contains("color: var(--hb-text)", "font-weight: 400").doesNotContain("--hb-teal-text", "font-weight: 700");
		// 意味の色は、値で書いても変数で書いても見つける（issue 021：#c62828 を var(--hb-over) に書きかえたため）
		assertThat(pace).doesNotContainIgnoringCase("#c62828").doesNotContainIgnoringCase("#1565c0").doesNotContain("--hb-over").doesNotContain("--hb-low")
				.doesNotContain("--hb-apricot").doesNotContain("--hb-danger");
		assertThat(css).as("見込みの大きさ（予算を上回るかどうか）で色を変える規則を作らない。issue 017 の判定ごとのクラスも残さない").doesNotContain("top-season-pace.").doesNotContain("pace-slow")
				.doesNotContain("pace-fast").doesNotContain("pace-same");
		assertThat(css).as("リンクの文字と同じ色（--hb-teal-text は #0B6E6B）").contains("--hb-teal-text: #0B6E6B");
	}

	/** 今週の合計のメーターの上下の余白は --hb-space-3（issue 036 の段階 7、案 A。季節のメーターと同じ。「週の予算」の文字が棒に重ならないように） */
	@Test
	void theWeeklyTotalMeterHasTheSameRoomAsTheSeasonMeterForItsNames() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-weeks .top-week-total .top-meter")).contains("height: 14px", "margin: var(--hb-space-3) 0");
		assertThat(rule(css, ".top-meter")).as("季節のメーター（元の規則）と同じ余白").contains("margin: var(--hb-space-3) 0");
	}

	/**
	 * 今週の合計のメーターの上の余白（issue 036 の段階 7-3、本人の直し）：「今日（○）」の文字が、上の行（科目名・チップ・金額）に重ならないように。
	 * 文字の行はメーターの箱の上に 0.225rem（約 3.6px）はみ出すので、--hb-space-2（0.5rem）をあける。曜日（線の位置）やチップの長さには関係なく効く。科目の行・季節のメーターには付けない
	 */
	@Test
	void theWeeklyTotalMeterHasRoomAboveItForTheTodayName() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-weeks .top-week-total .top-meter-box")).contains("margin-top: var(--hb-space-2)");
		assertThat(rule(css, ".top-meter-box")).as("ほかのメーターの箱には、余白を足さない").doesNotContain("margin-top");
		assertThat(css).doesNotContainPattern("(?m)^\\s*\\.top-weeks\\s+\\.top-meter-box\\s*\\{");
		assertThat(css).doesNotContainPattern("(?m)^\\s*\\.top-head\\s+\\.top-meter-box\\s*\\{");
	}

	/** トップには、濃いターコイズの太字の文の規則を残さない（issue 036 の段階 6：強調をしぼる。目立たせるのは季節のメーターだけ）。リンクの色など、ほかの所の濃いターコイズはそのまま */
	@Test
	void noTopRuleIsDarkTealBold() throws Exception {
		Matcher m = Pattern.compile("([^{}]*)\\{([^{}]*)\\}").matcher(css());
		while (m.find()) {
			if (m.group(1).contains(".top-")) {
				String body = m.group(2);
				assertThat(body.contains("--hb-teal-text") && body.contains("font-weight: 700")).as("規則 %s は、濃いターコイズの太字ではない", m.group(1).strip()).isFalse();
			}
		}
	}

	/** 季節のカードの左のまとまりと「予実比較を見る」の規則は、なくした（issue 036 の段階 5-1） */
	@Test
	void theRulesOfTheOldLeftGroupAndTheComparisonButtonAreGone() throws Exception {
		String css = css();

		for (String selector : new String[] { ".top-season-grid", ".top-season-main", ".top-season-bar", ".top-season h2", ".top-numbers",
				".top-season-amount", ".top-season-budget", ".top-season-remaining", ".top-actions" }) {
			assertThat(css).as(selector).doesNotContainPattern("(?m)^\\s*" + Pattern.quote(selector) + "[\\s,{]");
		}
	}

	// ---- ヘッダー ----

	/**
	 * ヘッダーの重なりの順（issue 036 の段階 5-1 で見つけた、issue 031 からの不具合の直し）：ヘッダーには view-transition-name があり、重なりの順の区切りになる。
	 * そのため、「設定」を開いた中身（.menu-group-items の z-index: 10）は、ヘッダーの中でしか効かず、あとに出てくる位置指定の要素（季節のメーターの棒など）の下に隠れた。
	 * ヘッダーそのものに position と z-index を付け、その値は、style.css のほかの z-index（電卓 30、下の帯 20 など）より大きくする
	 */
	@Test
	void theHeaderIsAboveEveryOtherLayerSoTheSettingsMenuIsNotHidden() throws Exception {
		String css = css();
		String header = rule(css, ".app-header");

		assertThat(header).contains("position: relative");
		Matcher own = Pattern.compile("z-index:\\s*(\\d+)").matcher(header);
		assertThat(own.find()).as("ヘッダーに z-index がある").isTrue();
		int headerZ = Integer.parseInt(own.group(1));

		Matcher all = Pattern.compile("([^{}]*)\\{([^{}]*)\\}").matcher(css);
		int others = 0;
		while (all.find()) {
			if (all.group(1).strip().equals(".app-header")) {
				continue;
			}
			Matcher z = Pattern.compile("z-index:\\s*(\\d+)").matcher(all.group(2));
			while (z.find()) {
				others++;
				assertThat(headerZ).as("ヘッダー（%d）は、%s の z-index（%s）より大きい", headerZ, all.group(1).strip(), z.group(1))
						.isGreaterThan(Integer.parseInt(z.group(1)));
			}
		}
		assertThat(others).as("比べる相手（電卓・下の帯・設定の中身）がある").isGreaterThanOrEqualTo(3);
	}

	@Test
	void theHeaderContentIsAtMost1280pxAndCentered() throws Exception {
		String inner = rule(css(), ".app-header-inner");

		assertThat(inner).contains("max-width: 1280px", "margin: 0 auto", "flex-wrap: wrap");
	}

	/** issue 020：ヘッダーの中身に左右 12px の余白（本文の .container の余白と端を合わせる）。帯そのものの左右の余白は 0 */
	@Test
	void theHeaderContentHas12pxOnTheSidesToLineUpWithTheMainAndTheBandHasNone() throws Exception {
		assertThat(rule(css(), ".app-header-inner")).contains("padding: 0 12px");
		assertThat(rule(css(), ".app-header")).contains("padding: 8px 0");
	}

	/** issue 020：予算設定・予実比較の本体の幅は 1280px。ほかの画面は 960px のまま */
	@Test
	void theTableWideMainIs1280pxAndTheDefaultStaysAt960px() throws Exception {
		assertThat(rule(css(), "main.table-wide")).contains("max-width: 1280px");
		assertThat(rule(css(), "main.container")).contains("max-width: 960px");
	}

	@Test
	void theLogoSquareIs34pxWithTheButtonGroundNotTheBaseTeal() throws Exception {
		String logo = rule(css(), ".brand-logo");

		assertThat(logo).contains("width: 34px", "height: 34px", "border-radius: 10px");
		assertThat(logo).contains("background: var(--hb-teal-button)", "color: #fff");
		assertThat(logo).doesNotContain("var(--hb-teal)");
		assertThat(rule(css(), ".brand-name")).contains("font-weight: 700");
	}

	@Test
	void menuItemsAre44pxHighWithRoundedCornersAndTheOtherItemsUseTheSubText() throws Exception {
		String item = rule(css(), ".menu a");

		assertThat(item).contains("min-height: 44px", "border-radius: 10px", "color: var(--hb-text-sub)");
		assertThat(rule(css(), ".menu a svg")).contains("flex: none");
	}

	/** 設計書 2.3「文字の決まり」の例外：今開いている項目は 700。にじむようなら 400 に戻す（ブラウザで確かめる） */
	@Test
	void theCurrentMenuItemIsPaleTealDarkTealAndBold() throws Exception {
		String current = rule(css(), ".menu a[aria-current=\"page\"]");

		assertThat(current).contains("background-color: var(--hb-teal-pale)", "color: var(--hb-teal-text)", "font-weight: 700");
	}

	/**
	 * ヘッダーの「取引を登録」（issue 029）：メニューの「設定」との間は、ヘッダーの中の 12px に、左の 24px（--hb-space-5）を足して 36px（2026年11月16日に、24px から広げた）。
	 * メニューの項目の間（2px）よりはっきり広くして、メニューの 6 つ目に見えないようにする。右の余白（前の --hb-space-4）は付けない
	 */
	@Test
	void theRegisterButtonIs36pxAwayFromTheMenu() throws Exception {
		String button = rule(css(), ".header-register");

		assertThat(button).contains("margin-left: var(--hb-space-5)").doesNotContain("margin-right");
		assertThat(rule(css(), ".app-header-inner")).contains("gap: 8px 12px");
		assertThat(rule(css(), ".menu")).contains("gap: 2px");
	}

	@Test
	void theUserNameAreaStaysOnTheRightAndTheButtonsKeepTheirWeight() throws Exception {
		assertThat(rule(css(), ".user-area")).contains("margin-left: auto");
		// ボタンの文字は 400 のまま（小さいボタンの 700 は線がつぶれる。issue 015）
		assertThat(css()).containsPattern("\\.btn\\s*\\{[^}]*--bs-btn-font-weight:\\s*400");
	}

	// ---- 棒の太さ ----

	@Test
	void barThicknessIsTheBase12pxForTheSeason14pxForTheTotalRowAnd10pxForTheCategories() throws Exception {
		String css = css();

		// 季節の棒は、メーターの元の太さ（.top-meter の 0.75rem ＝ 12px）。季節のメーターだけに太さを指定する規則はない（issue 036 の段階 5-1、本人の直し。16px → 14px → 元の太さ）
		assertThat(rule(css, ".top-meter")).contains("height: 0.75rem");
		assertThat(css).as("季節のメーターだけの太さの指定はない").doesNotContainPattern("(?m)^\\s*\\.top-head\\s+\\.top-meter\\s*\\{");
		assertThat(rule(css, ".top-weeks .top-week-total .top-meter")).contains("height: 14px");
		assertThat(rule(css, ".top-weeks .top-meter")).contains("height: 10px");
	}

	// ---- 色・文字の決まりを破っていない ----

	@Test
	void newRulesDoNotUseTheBaseTealOutsideBordersNorPixelFontSizes() throws Exception {
		String css = css();
		Matcher m = Pattern.compile("([a-z-]+)\\s*:[^;{}]*var\\(--hb-teal\\)").matcher(css.replaceAll("--hb-teal:\\s*#0E9594;", ""));
		while (m.find()) {
			assertThat(m.group(1)).startsWith("border");
		}
		assertThat(css).doesNotContainPattern("font-size:\\s*[0-9.]+px");
		assertThat(css).doesNotContain("url(\"data:").doesNotContain("mask");
	}


	/** トップでは、34px（--hb-font-size-intro-title）を使わない（issue 036 の段階 5-1。左のまとまりの「使った額」をなくした）。変数はログインの画面で使うので残る */
	@Test
	void theTopNoLongerUsesThe34pxSize() throws Exception {
		String css = css();

		Matcher m = Pattern.compile("([^{}]*)\\{([^{}]*)\\}").matcher(css);
		while (m.find()) {
			if (m.group(1).contains(".top-")) {
				assertThat(m.group(2)).as("規則 %s", m.group(1).strip()).doesNotContain("--hb-font-size-intro-title");
			}
		}
		assertThat(rule(css, ":root")).contains("--hb-font-size-intro-title: 2.125rem");
	}

	// ---- スクロールバーの場所（issue 031。設計書 2.3「スクロールバーの場所」）----

	/** あるべきもの：html に scrollbar-gutter: stable がある（縦のスクロールバーの有無で、本文とヘッダーが左右にずれないように） */
	@Test
	void htmlReservesTheScrollbarSpace() throws Exception {
		assertThat(rule(css(), "html")).contains("scrollbar-gutter: stable");
	}

	/** あってはいけないもの：html と body に overflow-y: scroll（同じ目的の別の書き方）がない */
	@Test
	void htmlAndBodyDoNotForceTheScrollbarWithOverflow() throws Exception {
		Matcher m = Pattern.compile("(?m)^(?:html|body)\\b[^{]*\\{([^}]*)\\}").matcher(css());
		while (m.find()) {
			assertThat(m.group(1)).doesNotContainPattern("overflow(-y)?:\\s*scroll");
		}
	}
}
