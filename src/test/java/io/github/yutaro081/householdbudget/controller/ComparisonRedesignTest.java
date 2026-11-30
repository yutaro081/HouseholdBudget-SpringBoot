package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.domain.Season;
import io.github.yutaro081.householdbudget.entity.Budget;
import io.github.yutaro081.householdbudget.entity.Category;
import io.github.yutaro081.householdbudget.entity.PaymentMethod;
import io.github.yutaro081.householdbudget.entity.Transaction;
import io.github.yutaro081.householdbudget.entity.User;
import io.github.yutaro081.householdbudget.entity.Vendor;
import io.github.yutaro081.householdbudget.repository.BudgetRepository;
import io.github.yutaro081.householdbudget.repository.CategoryRepository;
import io.github.yutaro081.householdbudget.repository.PaymentMethodRepository;
import io.github.yutaro081.householdbudget.repository.TransactionRepository;
import io.github.yutaro081.householdbudget.repository.UserRepository;
import io.github.yutaro081.householdbudget.repository.VendorRepository;
import io.github.yutaro081.householdbudget.security.LoginUser;
import jakarta.persistence.EntityManager;

/**
 * 予実比較の画面の作り直し（要件定義書 4.4、設計書 2.3「予実比較」、5.13、issue 020）の確かめ。
 * 「今日」は 2026-11-11（秋の 72 日目。D ＝ 91、L ＝ 19）に固定する。
 * 見込み ＝ 切り上げ 100（（実績 × 91 × 110 ＋ 予算 × 361）÷ 8,281）。
 * 食費（予算 40,000、実績 30,000）→ 38,100（予算以下）。交通費（予算 10,000、実績 9,900）→ 12,500（予算を上回る）。
 * 雑費（予算なし）と娯楽（予算 0 円）は「—」。合計（予算 50,000、実績 39,900）→ 50,500（上回る）。予算のうち 80%、今日は季節の 79%。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClock20261111Config.class)
@Transactional
class ComparisonRedesignTest {

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private CategoryRepository categoryRepository;
	@Autowired
	private VendorRepository vendorRepository;
	@Autowired
	private PaymentMethodRepository paymentMethodRepository;
	@Autowired
	private BudgetRepository budgetRepository;
	@Autowired
	private TransactionRepository transactionRepository;
	@Autowired
	private EntityManager entityManager;

	private Long userId;
	private Vendor vendor;
	private PaymentMethod payment;
	private RequestPostProcessor login;

	@BeforeEach
	void setUp() {
		userId = userRepository.save(new User("cmpredes1", "dummy-hash-for-test")).getId();
		vendor = vendorRepository.save(new Vendor(userId, "取引先"));
		payment = paymentMethodRepository.save(new PaymentMethod(userId, "支払方法"));
		login = user(new LoginUser(userId, "cmpredes1", "x"));
	}

	private Category category(String name, Integer budget, Season season, int year) {
		Category c = categoryRepository.save(new Category(userId, name));
		if (budget != null) {
			budgetRepository.save(new Budget(userId, c, year, season, budget));
		}
		return c;
	}

	private void spend(Category c, LocalDate date, int amount) {
		transactionRepository.save(new Transaction(userId, date, amount, c, null, vendor, payment));
	}

	/** 「記録は、ずっと昔に始めた」状態にする：昔の日付に 1 円の取引（最初の取引の日が季節の途中だと、数え始めの日が変わるため） */
	private void recordingStartedLongAgo(Category c) {
		spend(c, LocalDate.of(2001, 3, 1), 1);
	}

	/** 食費・交通費・雑費・娯楽を、上の説明の数字で作る */
	private void fourCategories() {
		Category food = category("食費", 40_000, Season.AUTUMN, 2026);
		Category transport = category("交通費", 10_000, Season.AUTUMN, 2026);
		category("雑費", null, Season.AUTUMN, 2026);
		category("娯楽", 0, Season.AUTUMN, 2026);
		recordingStartedLongAgo(food);
		spend(food, LocalDate.of(2026, 11, 3), 30_000);
		spend(transport, LocalDate.of(2026, 11, 3), 9_900);
	}

	private String page(String path) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mockMvc.perform(get(path).with(login)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	/** 科目名を含む行（&lt;tr ...&gt; から &lt;/tr&gt; まで）を取り出す */
	private static String rowOf(String body, String marker) {
		int at = body.indexOf(marker);
		assertThat(at).as("「%s」が画面にある", marker).isGreaterThanOrEqualTo(0);
		int start = body.lastIndexOf("<tr", at);
		return body.substring(start, body.indexOf("</tr>", at));
	}

	private static String thead(String body) {
		return body.substring(body.indexOf("<thead"), body.indexOf("</thead>"));
	}

	/** 見出しの行の列の数（<th> または <th class=…>。<thead> は数えない） */
	private static int columns(String thead) {
		Matcher m = Pattern.compile("<th[ >]").matcher(thead);
		int n = 0;
		while (m.find()) {
			n++;
		}
		return n;
	}

	private static int count(String text, String part) {
		int n = 0;
		for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
			n++;
		}
		return n;
	}

	// ---- 科目ごとの見込みの列 ----

	@Test
	void theForecastColumnShowsTheForecastOfEachCategoryAfterTheRemaining() throws Exception {
		fourCategories();

		String body = page("/comparison");

		assertThat(thead(body)).containsSubsequence("科目", "予算（円）", "実績（円）", "残り（円）", "見込み（円）", "見込みとの差（円）");
		assertThat(rowOf(body, "食費")).contains("38,100");
		assertThat(rowOf(body, "交通費")).contains("12,500");
	}

	@Test
	void categoriesWithoutAnyForecastShowADash() throws Exception {
		fourCategories();

		String body = page("/comparison");

		assertThat(rowOf(body, "雑費")).as("予算が未設定").contains("—");
		assertThat(rowOf(body, "娯楽")).as("予算が 0 円").contains("—");
		assertThat(rowOf(body, "食費")).as("見込みのある科目には出ない").doesNotContain("—");
	}

	@Test
	void onlyTheCategoryWhoseForecastIsOverTheBudgetGetsTheMarkInTheGapColumn() throws Exception {
		fourCategories();

		String body = page("/comparison");

		assertThat(body).as("見込みの列の印「予算超えの見込み」は、なくした（見込みとの差の「超える見込み」に移した）").doesNotContain("予算超えの見込み");
		assertThat(rowOf(body, "交通費")).contains("超える見込み");
		assertThat(rowOf(body, "食費")).doesNotContain("超える見込み");
		assertThat(rowOf(body, "雑費")).doesNotContain("超える見込み");
		assertThat(rowOf(body, "合計")).as("合計 50,500 は予算 50,000 を上回る").contains("50,500", "超える見込み");
	}

	@Test
	void noSentenceIsShownBelowTheTable() throws Exception {
		fourCategories();

		String body = page("/comparison");
		String afterTable = body.substring(body.indexOf("</table>"));

		assertThat(afterTable).doesNotContain("予算超えの見込み", "このペースだと", "見込みは、予算を上回ります");
	}

	@Test
	void thePastSeasonHasNeitherTheForecastColumnNorTheCard() throws Exception {
		fourCategories();
		category("夏の科目", 1_000, Season.SUMMER, 2026);

		String body = page("/comparison?year=2026&season=summer");

		assertThat(thead(body)).doesNotContain("見込み");
		assertThat(body).doesNotContain("comparison-card");
		assertThat(columns(thead(body))).as("科目・状況・予算・実績・差額の 5 列").isEqualTo(5);
	}

	@Test
	void theCurrentSeasonHasSevenColumnsWithTheStatusColumn() throws Exception {
		fourCategories();

		String body = page("/comparison");

		assertThat(columns(thead(body))).isEqualTo(7);
	}

	// ---- 要約カード ----

	@Test
	void theSummaryCardShowsTheTotalForecastTheBudgetAndTheMeterAboveTheTable() throws Exception {
		fourCategories();

		String body = page("/comparison");
		int card = body.indexOf("class=\"comparison-card\"");

		assertThat(card).isGreaterThanOrEqualTo(0);
		assertThat(card).as("表の上").isLessThan(body.indexOf("<table"));
		assertThat(card).as("年と季節を選ぶ欄の下").isGreaterThan(body.indexOf("season-select"));
		String cardText = body.substring(card, body.indexOf("<table"));
		assertThat(cardText).contains("約 50,500円", "<strong class=\"comparison-card-figure\">50,000円</strong>", "<strong class=\"comparison-card-figure\">39,900円</strong>",
				"実績（予算の 80%）", "季節の終わりの見込み", "class=\"top-meter\"", "今日（79%）");
		assertThat(cardText).contains("このペースだと、予算より 約 500円 多い見込みです。", "月ごとにまとめて払うものは、払う日で見込みが上下します。");
		assertThat(cardText).as("メーター上の文と、置きかえた 1 行は、なくした").doesNotContain("予算のうち", "見込みは、予算を上回ります。");
	}

	/**
	 * 3 つの数字は、それぞれ「ラベルを上、数字を下」の 2 段（予算 → 実績 → 見込みの順。見込みがいちばん大きな字）。
	 * 差の文は、3 つの数字の段のあとに、1 つの段落（数の行の中ではない。issue 041）。その下にメーター（「今日」の名前は、棒の上）。補足は一番下（issue 024）
	 */
	@Test
	void theCardHasThreeLabeledFiguresThenTheVerdictOnItsOwnLineThenTheMeterAndTheNotes() throws Exception {
		fourCategories();

		String body = page("/comparison");
		String card = body.substring(body.indexOf("class=\"comparison-card\""), body.indexOf("<table"));

		assertThat(count(card, "class=\"comparison-card-label\"")).as("ラベルは 3 つ").isEqualTo(3);
		assertThat(count(card, "class=\"comparison-card-figure\"")).as("予算と実績の数字は 2 つ").isEqualTo(2);
		assertThat(count(card, "class=\"comparison-card-forecast\"")).as("見込みの数字は、いちばん大きな字で 1 つ").isEqualTo(1);
		String budgetLabel = "<span class=\"comparison-card-label\">予算</span><strong class=\"comparison-card-figure\">50,000円</strong>";
		String actualLabel = "<span class=\"comparison-card-label\">実績（予算の 80%）</span><strong class=\"comparison-card-figure\">39,900円</strong>";
		String forecastLabel = "<span class=\"comparison-card-label\">季節の終わりの見込み</span>";
		assertThat(card).as("ラベルが上、数字が下").contains(budgetLabel, actualLabel, forecastLabel);
		int budget = card.indexOf(budgetLabel);
		int actual = card.indexOf(actualLabel);
		int forecastItem = card.indexOf(forecastLabel);
		int forecast = card.indexOf("<strong class=\"comparison-card-forecast\">約 50,500円</strong>");
		int verdict = card.indexOf("このペースだと、予算より 約 500円 多い見込みです。");
		int today = card.indexOf("今日（79%）");
		int meter = card.indexOf("class=\"top-meter\"");
		assertThat(budget).isGreaterThanOrEqualTo(0).isLessThan(actual);
		assertThat(actual).as("実績のあとに見込み").isLessThan(forecastItem);
		assertThat(forecastItem).as("見込みのラベルの下に、数字").isLessThan(forecast);
		assertThat(forecast).isLessThan(verdict);
		assertThat(card).as("見込みの数字と差の文を同じ行にする入れ物は、ない").doesNotContain("comparison-card-forecast-row");
		assertThat(card).as("数字の列と、数字の段を閉じたあとに、差の文の段落。そのすぐ後ろがメーター").containsPattern(
				"<strong class=\"comparison-card-forecast\">約 50,500円</strong>\\s*</div>\\s*</div>\\s*"
						+ "<p class=\"comparison-card-verdict comparison-card-verdict-over\">このペースだと、予算より 約 500円 多い見込みです。</p>\\s*<div class=\"comparison-card-meter\">");
		assertThat(verdict).as("差の文の下に、メーター（「今日」の名前は、棒の上）").isLessThan(today);
		assertThat(today).isLessThan(meter);
		assertThat(card.indexOf("月ごとにまとめて払うもの")).as("補足は、一番下").isGreaterThan(meter);
		assertThat(card).as("メーター上の「予算のうち ○% を使った」は、なくした").doesNotContain("予算のうち", "comparison-card-labels");
		assertThat(card).as("カード上の見出し「この季節の見込み」は、なくした（見込みのラベルと同じことのため）").doesNotContain("この季節の見込み", "<h2");
	}

	/** 「超える見込み」は、数字の左の、同じ行のチップ（数字の下の 2 行目ではない）。「予算超え」「使い残し」は、状況のセルのチップ */
	@Test
	void theChipsAreOnTheSameLineAsTheNumbers() throws Exception {
		fourCategories();
		Category extra = category("超過の科目", 1_000, Season.AUTUMN, 2026);
		spend(extra, LocalDate.of(2026, 11, 3), 2_000);
		Category low = category("余裕の科目", 90_000, Season.AUTUMN, 2026);
		spend(low, LocalDate.of(2026, 11, 3), 10_000);

		String body = page("/comparison");

		assertThat(rowOf(body, "交通費")).contains("<span class=\"chip chip-over\">超える見込み</span><span>-2,500</span>");
		assertThat(rowOf(body, "超過の科目")).contains("<span class=\"chip chip-over\" title=\"実績が予算より多い\">予算超え</span>", "<span>-1,000</span>");
		assertThat(rowOf(body, "余裕の科目")).contains("<span class=\"chip chip-low\" title=\"実績が予算の 1/3 以下\">使い残し</span>", "<span>80,000</span>");
	}

	/** 差額のセルにだけ diff-cell が付く（科目の行も合計行も）。予算・実績・見込みのセルには付かない。色のクラス（diff-over・diff-low）とは別 */
	@Test
	void theHeadingsHaveTheColumnClassesThatSetTheWidths() throws Exception {
		fourCategories();

		String current = thead(page("/comparison"));
		assertThat(current).containsSubsequence("<th>科目</th>", "<th class=\"col-status\">今の状況</th>", "<th class=\"num col-budget\">予算（円）</th>", "<th class=\"num col-actual\">実績（円）</th>",
				"<th class=\"num col-remain\">残り（円）</th>", "<th class=\"num col-forecast\">見込み（円）</th>", "<th class=\"num col-gap\">見込みとの差（円）</th>");

		String past = thead(page("/comparison?year=2026&season=summer"));
		assertThat(past).containsSubsequence("<th>科目</th>", "<th class=\"col-status\">状況</th>", "<th class=\"num col-budget\">予算（円）</th>", "<th class=\"num col-actual\">実績（円）</th>", "<th class=\"num col-diff\">差額（円）</th>");
		assertThat(past).as("過去の季節には、見込みの列がない").doesNotContain("col-forecast");
	}

	@Test
	void onlyTheGapCellsHaveTheGapCellClassInTheCurrentSeason() throws Exception {
		fourCategories();

		String body = page("/comparison");
		String tbody = body.substring(body.indexOf("<tbody>"), body.indexOf("</tbody>"));

		assertThat(count(tbody, "gap-cell")).as("科目 4 行と合計行の、5 つの見込みとの差のセル").isEqualTo(5);
		assertThat(tbody).as("今の季節では、差額のクラス（diff-cell）は使わない").doesNotContain("diff-cell");
		for (String name : new String[] { "食費", "交通費", "雑費", "娯楽", "合計" }) {
			String row = rowOf(body, name);
			assertThat(count(row, "gap-cell")).as(name).isEqualTo(1);
			assertThat(row.substring(row.lastIndexOf("<td"))).as(name + " の最後のセルが見込みとの差").contains("gap-cell");
			assertThat(row.substring(0, row.lastIndexOf("<td"))).as(name + " の、ほかのセルには付かない").doesNotContain("gap-cell");
		}
	}

	@Test
	void thePastSeasonDifferenceCellsHaveTheDiffCellClassToo() throws Exception {
		fourCategories();
		category("夏の科目", 1_000, Season.SUMMER, 2026);

		String body = page("/comparison?year=2026&season=summer");

		assertThat(count(body.substring(body.indexOf("<tbody>"), body.indexOf("</tbody>")), "diff-cell")).as("科目 5 行（科目は季節によらず全部出る）と合計行").isEqualTo(6);
	}

	@Test
	void theTotalRowChipIsAlsoToTheLeftOfTheForecast() throws Exception {
		fourCategories();

		assertThat(rowOf(page("/comparison"), "合計")).contains("<span>50,500</span>", "<span class=\"chip chip-over\">超える見込み</span><span>-500</span>");
	}

	@Test
	void theVerdictIsTheLessSentenceAndNotRedWhenTheTotalForecastIsWithinTheBudget() throws Exception {
		Category food = category("食費", 100_000, Season.AUTUMN, 2026);
		recordingStartedLongAgo(food);
		spend(food, LocalDate.of(2026, 11, 3), 10_000);        // 見込みは予算より小さい

		String body = page("/comparison");

		assertThat(body).contains("class=\"comparison-card\"").doesNotContain("見込みは、予算を上回ります。", "多い見込みです。", "comparison-card-verdict-over");
		assertThat(body).containsPattern("このペースだと、予算より 約 [0-9,]+円 少ない見込みです。");
	}

	@Test
	void noCardWhenTheBudgetIsUnsetOrZero() throws Exception {
		Category food = category("食費", null, Season.AUTUMN, 2026);
		spend(food, LocalDate.of(2026, 11, 3), 10_000);
		assertThat(page("/comparison")).doesNotContain("comparison-card");

		category("日用品", 0, Season.AUTUMN, 2026);
		assertThat(page("/comparison")).as("予算の合計が 0 円").doesNotContain("comparison-card");
	}

	@Test
	void theCardTellsWhenTheCountStartsFromTheFirstTransactionDay() throws Exception {
		Category food = category("食費", 175_000, Season.AUTUMN, 2026);
		spend(food, LocalDate.of(2026, 10, 31), 20_000);

		String body = page("/comparison");

		assertThat(body).contains("10/31 に記録を始めたので、その日から数えています。");
	}

	@Test
	void theCardDoesNotTellWhenTheFirstTransactionIsBeforeTheSeason() throws Exception {
		Category food = category("食費", 175_000, Season.AUTUMN, 2026);
		spend(food, LocalDate.of(2026, 8, 20), 1_000);
		spend(food, LocalDate.of(2026, 10, 31), 20_000);

		assertThat(page("/comparison")).doesNotContain("に記録を始めたので");
	}

	// ---- チップと赤い数字 ----

	@Test
	void theRedDifferenceCellIsRedAndTheOverChipIsInTheStatusCell() throws Exception {
		fourCategories();
		Category extra = category("超過の科目", 1_000, Season.AUTUMN, 2026);
		spend(extra, LocalDate.of(2026, 11, 3), 2_000);

		String row = rowOf(page("/comparison"), "超過の科目");

		assertThat(row).startsWith("<tr>");
		assertThat(count(row, "diff-over")).as("色のクラスは差額のセルだけ").isEqualTo(1);
		assertThat(row).contains("<span class=\"chip chip-over\" title=\"実績が予算より多い\">予算超え</span>");
		String diff = row.substring(row.indexOf("diff-over") - 20);
		assertThat(diff).contains("-1,000").doesNotContain("予算超え");
	}

	@Test
	void theBlueRowHasTheLeftoverChipAndNoBlueNumber() throws Exception {
		Category food = category("食費", 90_000, Season.AUTUMN, 2026);
		recordingStartedLongAgo(food);
		spend(food, LocalDate.of(2026, 11, 3), 10_000);          // 実績 × 3 ≦ 予算 → 青

		String row = rowOf(page("/comparison"), "食費");

		assertThat(row).startsWith("<tr>").contains("chip-low", "使い残し").doesNotContain("diff-low", "diff-over");
		assertThat(row).doesNotContain("予算超え");
	}

	@Test
	void aRowWithoutColorHasOnlyTheWithinChip() throws Exception {
		Category food = category("食費", 40_000, Season.AUTUMN, 2026);
		recordingStartedLongAgo(food);
		spend(food, LocalDate.of(2026, 11, 3), 30_000);          // 予算内（チップ）

		String row = rowOf(page("/comparison"), "食費");

		assertThat(row).contains("chip-within").doesNotContain("diff-over", "diff-low", "予算超え", "使い残し");
	}

	// ---- 円は見出しに、予算内のチップは状況の列に、合計の行 ----

	@Test
	void theCellsHaveNoYenSignBecauseTheHeadingsSayIt() throws Exception {
		fourCategories();

		String body = page("/comparison");

		assertThat(rowOf(body, "食費")).doesNotContain("円");
		assertThat(rowOf(body, "合計")).doesNotContain("円");
		assertThat(rowOf(body, "食費")).contains("40,000", "30,000", "10,000");
	}

	@Test
	void theWithinChipIsInTheStatusCellNotNextToTheCategoryName() throws Exception {
		Category food = category("食費", 40_000, Season.AUTUMN, 2026);
		recordingStartedLongAgo(food);
		spend(food, LocalDate.of(2026, 11, 3), 30_000);          // 予算内（チップ）

		String row = rowOf(page("/comparison"), "食費");
		int firstEnd = row.indexOf("</td>");
		String firstCell = row.substring(row.indexOf("<td"), firstEnd);
		String statusCell = row.substring(row.indexOf("<td", firstEnd), row.indexOf("</td>", firstEnd + 5));

		assertThat(row).startsWith("<tr>").doesNotContain("row-within", "💮");
		assertThat(firstCell).contains("食費").doesNotContain("chip", "予算内");
		assertThat(statusCell).contains("status-cell", "chip-within", "予算内");
		assertThat(count(row, "chip-within\"")).isEqualTo(1);
	}

	@Test
	void theTotalRowKeepsItsClassAndOneNoteReplacesTheLegend() throws Exception {
		fourCategories();

		String body = page("/comparison");

		assertThat(rowOf(body, "合計")).contains("total-row");
		assertThat(body).doesNotContain("class=\"legend\"", "チップ：", "💮");
		assertThat(body.substring(body.indexOf("</table>"))).contains("使い残し＝予算の 1/3 以下");
	}
}
