package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * メーターの CSS（style.css）のテスト（設計書 2.3「メーターの見た目」、issue 020）。
 * 予算（100％）の位置の短い灰色の縦線、「予算」の小さな文字、予算を超えた部分の赤、「+○%」の文字。
 * 縮尺（70％）は MeterScale だけで決める：CSS に 70％ を書かない。
 * 見た目そのもの（線の見分けやすさ）は、ここでは確かめられない。ブラウザで確かめる。
 */
class MeterStyleSheetTest {

	private static String css() throws Exception {
		String css = Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css"));
		return css.replaceAll("(?s)/\\*.*?\\*/", "");
	}

	private static String rule(String css, String selector) {
		Matcher m = Pattern.compile("(?m)^" + Pattern.quote(selector) + "\\s*\\{([^}]*)\\}").matcher(css);
		assertThat(m.find()).as("規則 " + selector + " がある").isTrue();
		return m.group(1);
	}

	/** 予算の線：濃い灰色の短い縦線（幅 2px。「今日」の線より短い）。位置は style 属性で渡される（CSS に 70％ を書かない） */
	@Test
	void theBudgetLineIsAShortDarkGrayLine() throws Exception {
		String css = css();
		String line = rule(css, ".top-meter-budget");

		assertThat(line).contains("position: absolute", "width: 2px", "background: var(--hb-text-sub)");
		assertThat(line).as("予算の線は、上下に 0.125rem ずつはみ出す").contains("top: -0.125rem", "bottom: -0.125rem");
		assertThat(css).as("右端の線（::after）は、なくした").doesNotContain(".top-meter::after");
	}

	@Test
	void theTodayLineIsLongerAndInTheTextColorSoTheTwoLinesCanBeToldApart() throws Exception {
		String css = css();
		String today = rule(css, ".top-meter-today");

		assertThat(today).contains("top: -0.25rem", "bottom: -0.25rem");
		assertThat(today).as("「今日」の線は点線（本文の色）。形で見分ける").contains("border-left: 2px dotted var(--hb-text)").doesNotContain("background");
		assertThat(rule(css, ".top-meter-budget")).as("予算の線は、灰色の実線").contains("background: var(--hb-text-sub)").doesNotContain("dotted");
	}

	/** 「予算」の文字は、線の位置を中心にそろえる（位置は style 属性の margin-left で渡される） */
	@Test
	void theBudgetLabelIsSmallGrayAndCenteredOnTheLine() throws Exception {
		String label = rule(css(), ".top-meter-budget-label");

		assertThat(label).contains("width: max-content", "transform: translateX(-50%)", "font-size: var(--hb-font-size-small)", "color: var(--hb-text-sub)");
	}

	/** 「今日」の名前は、棒の上の専用の行（1 行目）。「予算」は棒の下（3 行目）。上下に分かれるので、今日と予算の線が同じ位置でも、文字が重ならない */
	@Test
	void theTodayNameHasItsOwnRowAboveTheBarAndTheBudgetNameIsBelow() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-meter-today-label")).contains("grid-column: 1", "grid-row: 1", "position: relative");
		assertThat(rule(css, ".top-meter-box .top-meter")).as("棒は 2 行目").contains("grid-column: 1", "grid-row: 2");
		assertThat(rule(css, ".top-meter-excess")).as("「+○%」は棒と同じ行").contains("grid-column: 2", "grid-row: 2");
		assertThat(rule(css, ".top-meter-budget-label")).as("「予算」は棒の下（3 行目）").contains("grid-row: 3");
	}

	/** 「今日」の名前：線の位置（--today）を中心にそろえる。端に寄りすぎるときは、文字だけを内側にずらす（clamp）。「▼」は線の真上に残す */
	@Test
	void theTodayNameIsCenteredOnTheLineButKeptInsideTheMeter() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-meter-today-text")).contains("left: clamp(", "var(--today)", "transform: translateX(-50%)", "white-space: nowrap");
		assertThat(rule(css, ".top-meter-today-arrow")).contains("left: var(--today)", "transform: translateX(-50%)");
	}

	/** 予算を超えた部分だけが、予算超過の色（赤。変数 --hb-over。issue 021） */
	/** 予算を超えたら、棒の全体が赤（issue 036）。棒は 1 本で左端から始まるので、「右だけ丸める」指定はない（角は .top-meter-bar のまま） */
	@Test
	void theWholeBarIsRedWhenOverWithTheSameRoundCorners() throws Exception {
		String over = rule(css(), ".top-meter-bar.top-meter-over");

		assertThat(over).contains("background: var(--hb-over)");
		assertThat(over).as("右だけ丸める指定は、なくした").doesNotContain("border-radius");
	}

	/**
	 * 「今日」の線と予算の線に、1px の白い縁（issue 036）。赤や緑の棒の上でも、線が見えるように
	 * （明るさの差：今日の点線と赤 2.43、予算の線と赤 1.13、予算の線と緑 1.61。白と赤 5.62、白と緑 3.93）。色は :root の変数
	 */
	@Test
	void bothLinesHaveAThinWhiteHalo() throws Exception {
		String css = css();

		assertThat(rule(css, ".top-meter-today")).contains("box-shadow: 0 0 0 1px var(--hb-meter-halo)");
		assertThat(rule(css, ".top-meter-budget")).contains("box-shadow: 0 0 0 1px var(--hb-meter-halo)");
		assertThat(rule(css, ":root")).contains("--hb-meter-halo: #FFFFFF");
	}

	@Test
	void theBarKeepsItsNormalColorUpToTheBudget() throws Exception {
		assertThat(rule(css(), ".top-meter-bar")).contains("background: var(--hb-chart-2)");
	}

	/** 143％ を超えたら、棒の右に小さく「+○%」（赤い小さな文字） */
	@Test
	void theOverflowPercentIsASmallRedTextToTheRightOfTheBar() throws Exception {
		String overflow = rule(css(), ".top-meter-excess");

		assertThat(overflow).contains("color: var(--hb-over)", "font-size: var(--hb-font-size-small)", "white-space: nowrap");
	}

	/** 棒の右に「+○%」の幅（3.25rem）をいつもあける（縮尺がメーターによってずれないため）。グリッドで、棒・「+○%」・「予算」を並べる */
	@Test
	void everyMeterReservesTheRoomForTheOverflowPercent() throws Exception {
		assertThat(rule(css(), ".top-meter-box")).contains("display: grid", "grid-template-columns: minmax(0, 1fr) 3.25rem");
	}

	/** 縮尺（70％）は MeterScale の 1 か所だけ。CSS には書かない */
	@Test
	void theScaleIsNotWrittenInTheStyleSheet() throws Exception {
		assertThat(css()).doesNotContainPattern("(?<![0-9.])70(\\.0)?%");
	}
}
