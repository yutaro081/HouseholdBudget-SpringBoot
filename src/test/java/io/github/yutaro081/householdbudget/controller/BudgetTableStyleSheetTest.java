package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 予算設定の表の CSS（style.css）のテスト（設計書 2.3「予算設定」、issue 020 の見直し）。
 * 列の幅は割合の変数で決める（issue 040 の段階 4）。予算額の列を目立たせる（入力欄の文字を大きく、見出しを濃いターコイズに）。
 * 見た目そのもの（間が空いて見えないか）は、ここでは確かめられない。ブラウザで確かめる。
 */
class BudgetTableStyleSheetTest {

	private static String css() throws Exception {
		String css = Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css"));
		css = css.replace("\r\n", "\n");
		return css.replaceAll("(?s)/\\*.*?\\*/", "");
	}

	private static String rule(String css, String selector) {
		Matcher m = Pattern.compile("(?m)^" + Pattern.quote(selector) + "\\s*\\{([^}]*)\\}").matcher(css);
		assertThat(m.find()).as("規則 " + selector + " がある").isTrue();
		return m.group(1);
	}

	// ---- issue 040 の段階 4：列の幅。予算額の欄の左の端が、「自動予算」を押す前と後で同じ。効いているかは、ブラウザで確かめる ----

	/** 変数（:root で 1 回だけ決める）の数を読む。単位は unit（%・rem） */
	private static double number(String css, String name, String unit) {
		Matcher m = Pattern.compile(Pattern.quote(name) + ":\\s*([0-9.]+)" + Pattern.quote(unit) + "\\s*;").matcher(css);
		assertThat(m.find()).as("変数 " + name + "（" + unit + "）がある").isTrue();
		double value = Double.parseDouble(m.group(1));
		assertThat(m.find()).as(name + " は 1 回だけ決める").isFalse();
		return value;
	}

	/** 5 列の割合の変数があり、合計が 100% */
	@Test
	void theFiveColumnWidthsAreVariablesThatAddUpTo100Percent() throws Exception {
		String css = css();
		double sum = 0;
		for (String name : new String[] { "category", "basis", "amount", "actual", "previous" }) {
			sum += number(css, "--hb-budget-col-" + name, "%");
		}

		assertThat(sum).isCloseTo(100.0, within(0.0001));
	}

	/** 手で計算した 3 つの数が、元の割合と合っている（割合を直して、こちらを直し忘れたら落ちる） */
	@Test
	void theThreeCalculatedNumbersMatchTheColumnWidths() throws Exception {
		String css = css();
		double category = number(css, "--hb-budget-col-category", "%");
		double basis = number(css, "--hb-budget-col-basis", "%");
		double amount = number(css, "--hb-budget-col-amount", "%");
		double before = category + basis + amount;
		// 入力欄の幅（em。文字は 1rem）＋ セルの左右の余白（Bootstrap の 0.5rem ずつ）
		Matcher input = Pattern.compile("(?s)\\.budget-table input\\[type=\"text\"\\]\\s*\\{[^}]*?width:\\s*([0-9.]+)em").matcher(css);
		assertThat(input.find()).as("入力欄の幅").isTrue();
		double cell = Double.parseDouble(input.group(1)) + 0.5 * 2;

		assertThat(number(css, "--hb-budget-col-amount-before", "%")).as("押す前の予算額の列 ＝ 予算額 ÷（科目＋案のもと＋予算額）")
				.isCloseTo(amount / before * 100, within(0.001));
		double min = number(css, "--hb-budget-min-width", "rem");
		assertThat(min).as("押した後の最小の幅 ＝ 欄のある列の幅 ÷ 予算額の割合").isCloseTo(cell / (amount / 100), within(0.001));
		assertThat(number(css, "--hb-budget-min-width-before", "rem")).as("押す前の最小の幅 ＝ 押した後の最小の幅 × 押す前の表の割合")
				.isCloseTo(min * before / 100, within(0.001));
	}

	/** 表は table-layout: fixed。押した後の列の幅は、変数（%）だけで指定し、列には calc() を使わない */
	@Test
	void theTableIsFixedAndTheColumnsUseOnlyTheVariables() throws Exception {
		String css = css();

		assertThat(rule(css, ".budget-table")).contains("table-layout: fixed", "min-width: var(--hb-budget-min-width)");
		for (String name : new String[] { "category", "basis", "amount", "actual", "previous" }) {
			assertThat(rule(css, ".budget-table.has-basis th.budget-" + name)).as(name).contains("width: var(--hb-budget-col-" + name + ")")
					.doesNotContain("calc(");
		}
		assertThat(css).as("列（th・td）の幅に calc() を使わない").doesNotContainPattern("(?m)^\\.budget-table[^{]*\\b(th|td)\\.[^{]*\\{[^}]*(?<!-)width:\\s*calc\\(");
	}

	/** 押す前は、表の幅を 3 つの列の割合の合計に縮め、予算額の列は計算した値。Bootstrap の .table より強い指定 */
	@Test
	void beforeTheButtonTheTableShrinksAndTheAmountColumnUsesTheCalculatedValue() throws Exception {
		String css = css();

		assertThat(rule(css, ".budget-table:not(.has-basis)")).contains(
				"width: calc(var(--hb-budget-col-category) + var(--hb-budget-col-basis) + var(--hb-budget-col-amount))",
				"min-width: var(--hb-budget-min-width-before)");
		assertThat(rule(css, ".budget-table:not(.has-basis) th.budget-amount")).contains("width: var(--hb-budget-col-amount-before)");
	}

	/** 実績の列との間は、1rem の左の余白だけ（それまでの 2.5rem から狭めた） */
	@Test
	void theGapBeforeTheBasisColumnIsOnly1rem() throws Exception {
		String basis = rule(css(), ".budget-table .budget-basis");

		assertThat(basis).contains("padding-left: 1rem");
		assertThat(basis).doesNotContain("2.5rem");
	}

	/** 表のセルの文字は、本文と同じ濃さ（#24302F）。灰色にしない。大きさは、予実比較の表と同じ（4 段の本文 1rem。issue 024 の段階 11） */
	@Test
	void theCellsHaveTheBodyColorAndTheSameSizeAsTheComparisonTable() throws Exception {
		String css = css();
		String cells = rule(css, ".budget-table tbody td");

		assertThat(css).contains("--hb-text: #24302F");
		assertThat(cells).contains("color: var(--hb-text)", "font-size: var(--hb-font-size-body)");
		assertThat(cells).as("1.0625rem は 4 段の外").doesNotContain("1.0625rem");
		assertThat(rule(css, ".comparison-table tbody td")).as("予実比較の表と同じ大きさ").contains("font-size: var(--hb-font-size-body)");
	}

	/** 小さな補足（.auto-budget-note。ボタンの横の一言、傾向の注記）は、小さな灰色のまま（issue 040 の段階 3 で、実績の右の「ペース 約 …」はなくした） */
	@Test
	void theSmallNoteStaysSmallAndGray() throws Exception {
		String note = rule(css(), ".auto-budget-note");

		assertThat(note).contains("color: var(--hb-text-sub)", "font-size: var(--hb-font-size-small)");
	}

	/** 自動予算のカード：白い地、左に 4px のターコイズの線（複写のお知らせ alert-info と同じ形）、角丸 16px、影なし。基本のターコイズは線にだけ使う */
	@Test
	void theAutoBudgetCardIsWhiteWithA4pxTealLineOnTheLeft() throws Exception {
		String card = rule(css(), ".auto-budget-card");

		assertThat(card).contains("background-color: var(--hb-input-bg)", "border-left: 4px solid var(--hb-teal)",
				"border-radius: var(--hb-radius-card)");
		assertThat(card).contains("border: 1px solid var(--hb-line)");
		assertThat(card).doesNotContain("box-shadow");
		assertThat(card.replace("border-left: 4px solid var(--hb-teal);", "")).as("基本のターコイズは線だけ").doesNotContain("var(--hb-teal)");
	}

	/** 入力欄の数字の右の余白は、変数 1 つで決める（issue 024 では、この余白で、合計の行の数字と一の位をそろえていた。合計の行は、issue 040 の段階 5 でなくした） */
	@Test
	void theRightPaddingOfTheInputsIsOneVariable() throws Exception {
		String css = css();
		Matcher definition = Pattern.compile("--hb-budget-digit-inset:\s*([^;]+);").matcher(css);

		assertThat(definition.find()).as("余白の変数がある").isTrue();
		assertThat(definition.find()).as("変数は 1 つだけ決める").isFalse();
		assertThat(rule(css, ".budget-table input[type=\"text\"]")).contains("padding-right: var(--hb-budget-digit-inset)");
		assertThat(css).as("合計のセルの規則は、なくした").doesNotContain("budget-total-cell");
	}

	/** 文字の大きさは 4 段（入力欄・セル・「自動予算」ボタンは 1rem）。帯の合計の数字と「円」は 20px の太字（issue 040 の段階 5。表の合計の行の 1.25rem・太字を引きつぐ。取引の画面の明細の合計と同じ） */
	@Test
	void sizesAreOnTheFourStepsAndTheBarTotalIs20pxBold() throws Exception {
		String css = css();

		assertThat(rule(css, ".budget-table input[type=\"text\"]")).contains("font-size: var(--hb-font-size-body)").doesNotContain("1.125rem");
		assertThat(rule(css, ".btn.auto-budget-button")).contains("--bs-btn-font-size: var(--hb-font-size-body)").doesNotContain("1.0625rem");
		assertThat(rule(css, ".budget-bar-sum strong")).contains("font-size: var(--hb-font-size-h2)", "font-weight: 700");
		assertThat(rule(css, ".budget-bar-sum")).as("言葉は本文の大きさ。p の下の余白は 0").contains("margin: 0").doesNotContain("font-size");
		assertThat(css).as("表の合計の行の規則は、なくした").doesNotContain(".budget-sum", ".budget-table tfoot");
	}

	// ---- issue 040 の段階 5：画面の下に固定する帯（予算額の合計と保存）。貼り付くか、そろうかは、ブラウザで確かめる ----

	/** @media の中の規則（字下げした「selector { … }」）。同じ @media が何回あっても、その中から 1 つだけ見つかる */
	private static String mediaRule(String css, String query, String selector) {
		Matcher media = Pattern.compile("(?s)@media " + Pattern.quote(query) + " \\{(.*?)\\n\\}").matcher(css);
		String found = null;
		while (media.find()) {
			Matcher m = Pattern.compile("(?m)^\\s+" + Pattern.quote(selector) + "\\s*\\{([^}]*)\\}").matcher(media.group(1));
			if (m.find()) {
				assertThat(found).as(query + " の " + selector + " は 1 つだけ").isNull();
				found = m.group(1);
			}
		}
		assertThat(found).as(query + " の中の規則 " + selector + " がある").isNotNull();
		return found;
	}

	/** 規則の中の宣言の値（「name: 値;」の値） */
	private static String value(String rule, String name) {
		Matcher m = Pattern.compile("(?m)^\\s*" + Pattern.quote(name) + ":\\s*([^;]+);").matcher(rule);
		assertThat(m.find()).as(name + " がある").isTrue();
		return m.group(1).strip();
	}

	/**
	 * 帯の見た目は、取引の登録画面の帯（.form-bar）と同じ（CSS は写した。決まったこと 3）：画面の下に貼り付く（sticky・bottom 0）、重なりの順、地の色、文字の色、上の線、影。
	 * 保存の「保」と「存」の間（letter-spacing と、同じ分の左の内側の余白）も同じ。値は .form-bar から読むので、どちらかだけを直すと落ちる。帯の角は丸めない（Q040-3）
	 */
	@Test
	void theBarLooksLikeTheBarOfTheTransactionForm() throws Exception {
		String css = css();
		String formBar = rule(css, ".form-bar");
		String bar = rule(css, ".budget-bar");

		for (String name : new String[] { "position", "bottom", "z-index", "background-color", "color", "border-top", "box-shadow" }) {
			assertThat(value(bar, name)).as(name).isEqualTo(value(formBar, name));
		}
		assertThat(value(bar, "position")).isEqualTo("sticky");
		assertThat(value(bar, "bottom")).isEqualTo("0");
		String formSave = rule(css, ".form-bar-buttons > .btn-primary");
		String save = rule(css, ".budget-bar > .btn-primary");
		for (String name : new String[] { "letter-spacing", "padding-left" }) {
			assertThat(value(save, name)).as("保存の " + name).isEqualTo(value(formSave, name));
		}
		assertThat(bar).as("帯の角は丸めない（本人がブラウザで見て決めた）").doesNotContain("border-radius");
	}

	/**
	 * issue 040 の段階 6-2：2 つの帯の保存は、アイコンと文字の並べ方が同じ（横に並べて中央、折り返さない）。アイコンと文字の間は、ヘッダーの「取引を登録」と同じ変数。
	 * 文字の太さは、どれも指定しない（全部のボタンの決まりの 400 のまま）。高さと文字の大きさも指定しない
	 */
	@Test
	void theSaveButtonsOfTheTwoBarsLayOutTheIconAlike() throws Exception {
		String css = css();
		String header = rule(css, ".header-register");
		for (String selector : new String[] { ".form-bar-buttons > .btn-primary", ".budget-bar > .btn-primary" }) {
			String save = rule(css, selector);
			assertThat(save).as(selector).contains("display: inline-flex", "align-items: center", "justify-content: center",
					"gap: var(--hb-space-2)", "white-space: nowrap");
			assertThat(value(save, "gap")).as(selector + "：間は「取引を登録」と同じ").isEqualTo(value(header, "gap"));
			assertThat(save).as(selector).doesNotContain("font-weight", "font-size", "font-w", "height: ");
		}
		assertThat(header).doesNotContain("font-weight");
		assertThat(rule(css, ".btn")).contains("--bs-btn-font-weight: 400");
	}

	/** 帯の「保存」の幅：取引の画面の「キャンセル」（5 文字）と同じ幅を、最小の幅にする（決まったこと 4。px は書かない） */
	@Test
	void theSaveButtonOfTheBarIsAtLeastAsWideAsTheCancelButton() throws Exception {
		String save = rule(css(), ".budget-bar > .btn-primary");

		assertThat(save).contains("min-width: calc(5em + 2 * var(--bs-btn-padding-x) + 2 * var(--bs-btn-border-width))");
		assertThat(save).as("px は書かない").doesNotContainPattern("[0-9]px");
	}

	/** 「保」と「存」の間の変数は :root に 1 つだけ（予算画面でも使うので、html:has(.form-bar) から移した。値は em） */
	@Test
	void theSaveSpacingVariableIsOnTheRootOnly() throws Exception {
		String css = css();

		number(css, "--hb-form-bar-save-spacing", "em");
		assertThat(rule(css, ":root")).contains("--hb-form-bar-save-spacing:");
		assertThat(rule(css, "html:has(.form-bar)")).doesNotContain("--hb-form-bar-save-spacing");
	}

	/**
	 * 帯の高さと、ページの下の余白：帯の最小の高さは変数。この画面だけ、ページに scroll-padding-bottom（Tab で移った欄が、帯の下に隠れない）。
	 * 992px 未満は、はじめから 2 行（合計が 1 行目いっぱいで右寄せ、保存は 2 行目の右）で 6.5rem、992px 以上は 1 行で 4rem
	 */
	@Test
	void thePageKeepsRoomForTheBarAndBelow992pxTheBarHasTwoRows() throws Exception {
		String css = css();

		assertThat(rule(css, "html:has(.budget-bar)")).contains("--hb-budget-bar-height: 6.5rem", "scroll-padding-bottom: var(--hb-budget-bar-height)");
		assertThat(mediaRule(css, "(min-width: 992px)", "html:has(.budget-bar)")).contains("--hb-budget-bar-height: 4rem");
		assertThat(rule(css, ".budget-bar")).contains("min-height: var(--hb-budget-bar-height)", "display: flex", "flex-wrap: wrap", "justify-content: flex-end");
		assertThat(rule(css, ".budget-bar-total")).contains("flex: 1 1 100%", "justify-content: flex-end");
	}

	/**
	 * 992px 以上：合計の箱の幅は、表の列の変数の「科目＋案のもと＋予算額」。中は右寄せで、右の内側の余白は表のセルの右の余白（0.5rem）と同じなので、
	 * 合計の右の端が、予算額の欄の右の端にそろう。帯の左右の内側の余白は 0（割合を、表と同じ幅から計算するため）。保存は合計のすぐ右（間は余白の変数）
	 */
	@Test
	void from992pxTheTotalEndsAtTheRightEdgeOfTheAmountInputAndTheSaveIsNextToIt() throws Exception {
		String css = css();

		assertThat(mediaRule(css, "(min-width: 992px)", ".budget-bar")).contains("flex-wrap: nowrap", "justify-content: flex-start", "padding: var(--hb-space-3) 0");
		assertThat(mediaRule(css, "(min-width: 992px)", ".budget-bar-total")).contains(
				"flex: 0 0 calc(var(--hb-budget-col-category) + var(--hb-budget-col-basis) + var(--hb-budget-col-amount))", "padding-right: 0.5rem");
		assertThat(rule(css, ".budget-bar")).as("合計と保存の間・2 行の間は、余白の変数").contains("gap: var(--hb-space-2) var(--hb-space-4)");
	}

	/**
	 * 帯の外側に当たる要素（html、body、main〔container・table-wide〕、フォーム）と、帯・ページの規則に、はみ出しの指定（overflow）がない。
	 * 外側に overflow があると、sticky の帯が画面の下に貼り付かなくなる。表の横スクロール（table-responsive）は、帯の外にあるのでよい（HTML のテストが見る）
	 */
	@Test
	void theElementsAroundTheBarHaveNoOverflowRule() throws Exception {
		List<String> around = List.of("html", "body", "main", "main.container", "main.table-wide", "form", "html:has(.budget-bar)", ".budget-bar");
		Matcher block = Pattern.compile("([^{}]+)\\{([^{}]*)\\}").matcher(css());
		List<String> found = new ArrayList<>();
		int checked = 0;
		while (block.find()) {
			for (String selector : block.group(1).split(",")) {
				if (around.contains(selector.strip())) {
					checked++;
					if (block.group(2).contains("overflow")) {
						found.add(selector.strip());
					}
				}
			}
		}
		assertThat(checked).as("外側の要素の規則が見つかる（検索の形が合っている）").isGreaterThanOrEqualTo(5);
		assertThat(found).as("帯の外側の要素に overflow の指定がある").isEmpty();
	}

	/** 右の 2 列（前の季節の実績・前の季節の予算）の数字は折り返さない。幅は列の割合の変数（issue 040 の段階 4。以前は 18%） */
	@Test
	void theNumbersOfTheTwoRightColumnsDoNotWrap() throws Exception {
		String css = css();

		assertThat(rule(css, ".budget-table td.budget-prev")).contains("white-space: nowrap");
		assertThat(css).as("「ペース」を 2 行目に置いていた時の規則（行いっぱいの block の下線の幅）は、なくした").doesNotContain("small.auto-source");
	}

	/** 予算額の列は、今の 2px の枠と太字のまま */
	@Test
	void theAmountColumnKeepsItsBorderAndTheBoldText() throws Exception {
		String css = css();

		assertThat(rule(css, ".budget-table td.budget-amount")).contains("font-weight: 700");
		assertThat(rule(css, ".budget-table input[type=\"text\"]")).contains("border: 2px solid var(--hb-teal)");
	}

	/** 見出し「予算額（円）」は、濃いターコイズ（#0B6E6B。リンクと同じ色）。大きさ・太さは変えない */
	@Test
	void theAmountHeadingIsDarkTealAndKeepsTheSizeOfTheOtherHeadings() throws Exception {
		String css = css();

		assertThat(css).contains("--hb-teal-text: #0B6E6B");
		String heading = rule(css, ".budget-table th.budget-amount");
		assertThat(heading).contains("color: var(--hb-teal-text)");
		assertThat(heading).as("見出しの大きさは、ほかの列と同じ（規則で変えない）").doesNotContain("font-size");
	}

	/** 予算額の入力欄の文字は、表のセルと同じ 1rem（4 段の本文。issue 024 の段階 11） */
	@Test
	void theAmountInputsHaveTheBodySize() throws Exception {
		assertThat(rule(css(), ".budget-table input[type=\"text\"]")).contains("font-size: var(--hb-font-size-body)");
	}

	/** 予算額の入力欄は、取引の登録画面の金額の欄（.amount-input）と同じ枠：2px のターコイズ（#0E9594）の枠、右寄せ */
	@Test
	void theAmountInputsLookLikeTheAmountFieldOfTheTransactionForm() throws Exception {
		String css = css();
		String input = rule(css, ".budget-table input[type=\"text\"]");

		assertThat(css).contains("--hb-teal: #0E9594");
		assertThat(input).contains("border: 2px solid var(--hb-teal)", "text-align: right", "font-size: var(--hb-font-size-body)");
		assertThat(rule(css, ".amount-input")).as("取引の登録画面の金額の欄と、枠が同じ").contains("border: 2px solid var(--hb-teal)");
	}

	/** 基本のターコイズは枠にだけ使う決まり：入力欄の規則の中で、--hb-teal は border だけ。選んだとき（フォーカス）の枠は、フォームの入力欄と同じ */
	@Test
	void theBaseTealIsOnlyUsedForTheBorderAndTheFocusBorderIsLikeTheOtherInputs() throws Exception {
		String css = css();
		String input = rule(css, ".budget-table input[type=\"text\"]");

		assertThat(input.replace("border: 2px solid var(--hb-teal);", "")).as("枠のほかに、基本のターコイズを使わない").doesNotContain("var(--hb-teal)");
		assertThat(rule(css, ".budget-table input[type=\"text\"]:focus")).contains("border-color: var(--hb-teal-button)");
	}
}
