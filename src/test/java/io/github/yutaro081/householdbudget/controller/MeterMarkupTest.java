package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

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
 * メーターの HTML のテスト（設計書 2.3「メーターの見た目」、issue 020）。
 * ・「予算」の小さな文字は、トップの季節のメーターと予実比較のカードだけ。今週の科目ごとのメーターには付けない。
 * ・予算を超えたとき（実績 ＞ 予算）だけ、棒に top-meter-over（赤）が付く。トップの季節、今週（科目と合計）、予実比較のカード。
 * ・棒は 1 本（issue 036）。超えたら、棒の全体が赤（その棒に top-meter-over を足すだけ）。長さは MeterScale の barPermille。
 * 「今日」は 2026-11-11（水曜。秋の 72 日目。今週は 11/8〜11/14）に固定する（FixedClock20261111Config。ほかのテストと共有する）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClock20261111Config.class)
@Transactional
class MeterMarkupTest {

	private static final LocalDate SUNDAY = LocalDate.of(2026, 11, 8);
	/** 今週の合計のメーターの、予算の線の下の文字（issue 036 の段階 7、案 A。「週の予算」は要件 4.5 の言葉） */
	private static final String WEEK_LABEL = "<p class=\"top-meter-budget-label\" style=\"margin-left: 70.0%\">週の予算</p>";
	/** 予実比較のカードの、予算の線の下の文字（金額なし。金額はカードの左上に出ているため。issue 036 の段階 4） */
	private static final String LABEL = "<p class=\"top-meter-budget-label\" style=\"margin-left: 70.0%\">予算</p>";
	/** トップの季節のメーターの、予算の線の下の文字（季節の予算の合計。3 桁ごとにカンマ。issue 036 の段階 4）。予算 130,000 円のとき */
	private static final String SEASON_LABEL = "<p class=\"top-meter-budget-label\" style=\"margin-left: 70.0%\">予算 130,000円</p>";
	private static final String OVER_BAR = "class=\"top-meter-bar top-meter-over\"";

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
		userId = userRepository.save(new User("meter1", "dummy-hash-for-test")).getId();
		vendor = vendorRepository.save(new Vendor(userId, "取引先"));
		payment = paymentMethodRepository.save(new PaymentMethod(userId, "支払方法"));
		login = user(new LoginUser(userId, "meter1", "x"));
	}

	private Category category(String name, int budget) {
		Category c = categoryRepository.save(new Category(userId, name));
		budgetRepository.save(new Budget(userId, c, 2026, Season.AUTUMN, budget));
		return c;
	}

	private void spend(Category c, int amount) {
		transactionRepository.save(new Transaction(userId, SUNDAY, amount, c, null, vendor, payment));
	}

	private String page(String path) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mockMvc.perform(get(path).with(login)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private static int count(String text, String part) {
		int n = 0;
		for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
			n++;
		}
		return n;
	}

	/** 今週の科目ごとのメーターの部分（&lt;section class="top-weeks …"&gt; の中。その &lt;/section&gt; まで。issue 036 の段階 3 で、あとに円グラフとひとことが来るようになったので、区切る） */
	private static String weeks(String body) {
		int start = body.indexOf("top-weeks");
		assertThat(start).as("今週の科目ごとのメーターがある").isGreaterThanOrEqualTo(0);
		return body.substring(start, body.indexOf("</section>", start));
	}

	/** 季節のメーター（見出しの行のカードの右〔&lt;div class="top-head-meter"&gt;〕から、カードの終わりまで。issue 036 の段階 5-1） */
	private static String seasonCard(String body) {
		int start = body.indexOf("top-head-meter");
		assertThat(start).as("季節のメーターの場所がある").isGreaterThanOrEqualTo(0);
		return body.substring(start, body.indexOf("</section>", start));
	}

	/** 科目名を含む今週の行（&lt;li&gt; から &lt;/li&gt; まで） */
	private static String weekRow(String body, String name) {
		String w = weeks(body);
		int at = w.indexOf(">" + name + "<");
		assertThat(at).as("「%s」の行がある", name).isGreaterThanOrEqualTo(0);
		return w.substring(w.lastIndexOf("<li", at), w.indexOf("</li>", at));
	}

	// ---- 「予算」の小さな文字：季節のメーターとカードだけ ----

	@Test
	void theSeasonMeterAndOnlyTheWeeklyTotalHaveABudgetName() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);

		String body = page("/");

		assertThat(seasonCard(body)).contains(SEASON_LABEL);
		// issue 036 の段階 7（案 A）：今週は、合計のメーターにだけ「週の予算」。科目の行は縦線だけ（文字は書かない）
		assertThat(count(body, "top-meter-budget-label")).as("文字は季節のメーターと、今週の合計の 2 つだけ").isEqualTo(2);
		assertThat(weekRow(body, "合計")).contains(WEEK_LABEL);
		assertThat(weekRow(body, "食費")).as("今週の科目のメーターは、縦線だけ").doesNotContain("top-meter-budget-label");
		assertThat(seasonCard(body).indexOf(SEASON_LABEL)).as("メーターの下").isGreaterThan(seasonCard(body).indexOf("class=\"top-meter\""));
	}

	@Test
	void theComparisonCardHasTheBudgetLabelUnderTheMeter() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);

		String body = page("/comparison");
		String card = body.substring(body.indexOf("class=\"comparison-card\""), body.indexOf("<table"));

		assertThat(card).contains(LABEL);
		assertThat(card.indexOf(LABEL)).isGreaterThan(card.indexOf("class=\"top-meter\""));
		assertThat(count(body, "top-meter-budget-label")).isEqualTo(1);
	}

	// ---- 「今日」の名前は棒の上、「予算」は棒の下（issue 020 の見直し） ----

	/** 季節の 79％（72 ÷ 91）。「今日」の名前は、棒の上の専用の行に「▼」と「今日（79%）」。「予算」は棒の下 */
	@Test
	void theTodayNameIsAboveTheSeasonBarAndTheBudgetNameIsBelow() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);

		String card = seasonCard(page("/"));
		int today = card.indexOf("class=\"top-meter-today-label\" style=\"--today: 55.3%\"");
		int meter = card.indexOf("class=\"top-meter\"");
		int budget = card.indexOf("class=\"top-meter-budget-label\"");

		assertThat(today).isGreaterThanOrEqualTo(0);
		assertThat(card).contains("<span class=\"top-meter-today-text\">今日（79%）</span>", "<span class=\"top-meter-today-arrow\">▼</span>");
		assertThat(today).as("名前は、棒の上").isLessThan(meter);
		assertThat(budget).as("「予算」は、棒の下").isGreaterThan(meter);
	}

	@Test
	void theComparisonCardHasTheSameTodayNameAboveTheBar() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);

		String body = page("/comparison");
		String card = body.substring(body.indexOf("class=\"comparison-card\""), body.indexOf("<table"));

		assertThat(card).contains("class=\"top-meter-today-label\" style=\"--today: 55.3%\"", "今日（79%）", "▼");
		assertThat(card.indexOf("top-meter-today-label")).isLessThan(card.indexOf("class=\"top-meter\""));
		assertThat(card.indexOf("class=\"top-meter-budget-label\"")).isGreaterThan(card.indexOf("class=\"top-meter\""));
	}

	/**
	 * 今週の「今日」の名前は、合計のメーターにだけ、曜日で出す（issue 036 の段階 7、案 A。「今日（水）」。週に「％」は合わない）。
	 * 科目の行は、線の形だけで区別する（点線 ＝ 今日、実線 ＝ 予算）。表の下の凡例「点線：今日／実線：予算」は、なくした
	 */
	@Test
	void onlyTheWeeklyTotalHasTheTodayNameAndThereIsNoLegend() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);

		String body = page("/");

		assertThat(weekRow(body, "合計")).contains("<span class=\"top-meter-today-text\">今日（水）</span>", "<span class=\"top-meter-today-arrow\">▼</span>");
		assertThat(weekRow(body, "食費")).doesNotContain("top-meter-today-label", "今日（");
		assertThat(count(body, "top-meter-today-label")).as("「今日」の名前は、季節のメーターと今週の合計の 2 つだけ").isEqualTo(2);
		assertThat(weeks(body)).doesNotContain("点線：今日／実線：予算", "class=\"legend\"", "点線は『今日』");
	}

	// ---- 縮尺：予算（100％）は棒全体の 70％ の位置。「今日」の線も同じ縮尺（issue 020） ----

	/** 季節 72 日目（791 → 今日の線 553 ＝ 55.3％）。実績 3,000 ÷ 予算 130,000 → 棒 16（1.6％）。予算の線・「予算」は 70.0％ */
	@Test
	void theSeasonMeterPutsTheBudgetAt70PercentAndTheTodayLineOnTheSameScale() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);

		String card = seasonCard(page("/"));

		assertThat(card).contains("class=\"top-meter-bar\" style=\"width: 1.6%\"");
		assertThat(card).contains("class=\"top-meter-budget\" style=\"left: 70.0%\"");
		assertThat(card).contains("class=\"top-meter-today\" style=\"left: 55.3%\"");
		assertThat(card).contains(SEASON_LABEL);
		assertThat(card).as("超えていないので、赤い部分はない").doesNotContain("top-meter-over");
	}

	/** 予算 10,000・実績 12,000（120％ → 840）：棒は 1 本で、全体が赤（issue 036）。「+○%」は出ない（棒が右端に届いていない） */
	@Test
	void theWholeBarIsRedWhenOverAndTheOverflowPercentIsNotShownYet() throws Exception {
		Category food = category("食費", 10_000);
		spend(food, 12_000);

		String card = seasonCard(page("/"));

		assertThat(card).contains("class=\"top-meter-bar top-meter-over\" style=\"width: 84.0%\"");
		assertThat(count(card, "top-meter-bar")).as("棒は 1 本").isEqualTo(1);
		assertThat(card).doesNotContain("left: 70.0%; width");
		assertThat(card).contains("<span class=\"top-meter-excess\"></span>");
	}

	/** 季節の予算が 0 円：使っていても、季節のメーターの部品（棒・線・「+○%」・名前の文字）を出さない（issue 036 の段階 2。文とリンクは段階 5-2） */
	@Test
	void aZeroSeasonBudgetShowsNoMeterEvenWithSpending() throws Exception {
		Category food = category("食費", 0);
		spend(food, 500);

		String card = seasonCard(page("/"));

		assertThat(card).doesNotContain("class=\"top-meter\"", "top-meter-bar", "top-meter-budget", "top-meter-today", "top-meter-excess");
	}

	// ---- 予算が 0 円のとき（issue 036 の段階 2）：棒も線も出さない。チップと金額は今までどおり ----

	/** 週の予算が 0 円の科目の行：使っていれば、メーターを出さず「予算超え ＋○円」と金額。使っていなければ、行ごと出さない（issue 036 の段階 7-3） */
	@Test
	void zeroBudgetRowsHaveNoMeterButKeepTheChipAndTheAmounts() throws Exception {
		category("食費", 130_000);
		Category used = category("交際費", 0);
		category("娯楽", 0);
		spend(used, 500);

		String body = page("/");
		String usedRow = weekRow(body, "交際費");

		assertThat(usedRow).doesNotContain("class=\"top-meter\"").contains("<span class=\"chip chip-over\">予算超え ＋500円</span>");
		assertThat(usedRow).containsPattern("500円</span>\\s*/\\s*<span>0円</span>");
		assertThat(weeks(body)).as("使っていない 0 円の科目は、行ごと出さない").doesNotContain(">娯楽<");
		assertThat(weekRow(body, "食費")).as("予算のある科目には棒がある").contains("class=\"top-meter\"");
	}

	/** 週の予算の合計が 0 円（予算のある科目が全部 0 円）：合計の行にもメーターを出さない */
	@Test
	void theTotalRowHasNoMeterWhenTheWeeklyBudgetTotalIsZero() throws Exception {
		Category food = category("食費", 0);
		category("娯楽", 0);
		spend(food, 500);

		String total = weekRow(page("/"), "合計");

		assertThat(total).doesNotContain("class=\"top-meter\"").contains("予算超え ＋500円");
	}

	/** 合計と行の約束：予算が全部 0 円か未設定なら、今週の部分に棒が 1 本もない。1 行でも 0 円より大きい予算があれば、合計に棒がある */
	@Test
	void theTotalAndTheRowsFollowTheSameRuleForShowingTheMeter() throws Exception {
		Category zero = category("食費", 0);
		Category unset = categoryRepository.save(new Category(userId, "未設定の科目"));
		spend(zero, 500);
		spend(unset, 300);

		assertThat(weeks(page("/"))).as("全部 0 円か未設定：棒も、合計の名前（今日・週の予算）もない").doesNotContain("class=\"top-meter\"", "top-meter-today-label", "top-meter-budget-label");

		category("交通費", 130_000);

		String body = page("/");
		assertThat(weekRow(body, "合計")).as("0 円より大きい予算が 1 つある").contains("class=\"top-meter\"");
		assertThat(weekRow(body, "交通費")).contains("class=\"top-meter\"");
		assertThat(weekRow(body, "食費")).doesNotContain("class=\"top-meter\"");
		assertThat(weekRow(body, "未設定の科目")).doesNotContain("class=\"top-meter\"");
	}

	/** 予算 10,000・実績 20,000（200％ → 1400 で右端に止まる）：赤い棒が右端まで（100.0％）。棒の右に「+100%」 */
	@Test
	void theBarStopsAtTheRightEndAndShowsThePercentOverTheBudget() throws Exception {
		Category food = category("食費", 10_000);
		spend(food, 20_000);

		String card = seasonCard(page("/"));

		assertThat(card).contains("class=\"top-meter-bar top-meter-over\" style=\"width: 100.0%\"");
		assertThat(card).contains("<span class=\"top-meter-excess\">+100%</span>");
	}

	/**
	 * 今週のメーターは、合計の行も科目の行も同じ縮尺（棒の長さと「+○%」）。「今日」の線と予算の線、名前は、合計の行にだけ（issue 036 の段階 7-3。科目の行は棒だけ）。
	 * 予算の線は 70.0％、「今日」は週の 4 日目（571 → 39.9％）
	 */
	@Test
	void theWeeklyMetersUseTheSameScaleAndOnlyTheTotalHasTheLinesAndNames() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 20_000);                      // 週の予算 10,000 円の 200％ → 右端で止まる

		String body = page("/");
		String row = weekRow(body, "食費");
		String total = weekRow(body, "合計");

		assertThat(total).contains("class=\"top-meter-budget\" style=\"left: 70.0%\"", "class=\"top-meter-today\" style=\"left: 39.9%\"");
		assertThat(row).as("科目の行は、線を引かない").doesNotContain("class=\"top-meter-budget\"", "class=\"top-meter-today\"");
		for (String r : new String[] { row, total }) {
			assertThat(r).contains("class=\"top-meter-bar top-meter-over\" style=\"width: 100.0%\"");
			assertThat(count(r, "top-meter-bar")).as("棒は 1 本").isEqualTo(1);
			assertThat(r).contains("<span class=\"top-meter-excess\">+100%</span>");
		}
		assertThat(total).contains(WEEK_LABEL, "style=\"--today: 39.9%\"");
		assertThat(row).doesNotContain("top-meter-budget-label", "top-meter-today-label");
	}

	/**
	 * 今週の部分で、「今日」の線と予算の線があるのは、合計の行だけ。科目の行（右端で止まる行・超える行・予算内の行・0 円の行・未設定の行）は、線も名前も出さない（issue 036 の段階 7-3）。
	 * 合計の名前は、線と同じ位置
	 */
	@Test
	void onlyTheWeeklyTotalHasTheLinesAndTheirNamesAtTheSamePlace() throws Exception {
		spend(category("食費", 130_000), 20_000);          // 週の予算 10,000 → 200％。右端で止まり「+100%」
		spend(category("交通費", 130_000), 12_000);        // 120％。超えるが止まらない
		spend(category("日用品", 130_000), 5_000);         // 予算内
		spend(category("娯楽", 0), 500);                   // 0 円（棒なし）
		spend(categoryRepository.save(new Category(userId, "未設定の科目")), 300);   // 未設定（棒なし）

		String body = page("/");
		String w = weeks(body);

		assertThat(count(w, "class=\"top-meter\"")).as("合計と、予算のある 3 行").isEqualTo(4);
		assertThat(count(w, "class=\"top-meter-today\"")).as("「今日」の線は、合計に 1 本だけ").isEqualTo(1);
		assertThat(count(w, "class=\"top-meter-budget\"")).as("予算の線は、合計に 1 本だけ").isEqualTo(1);
		assertThat(weekRow(body, "合計")).contains("class=\"top-meter-today\" style=\"left: 39.9%\"", "class=\"top-meter-budget\" style=\"left: 70.0%\"");
		for (String name : new String[] { "食費", "交通費", "日用品", "娯楽", "未設定の科目" }) {
			assertThat(weekRow(body, name)).as(name).doesNotContain("class=\"top-meter-today\"", "class=\"top-meter-budget\"", "top-meter-today-label", "top-meter-budget-label");
		}
		assertThat(w).as("合計の「今日」の名前は、線と同じ位置").containsOnlyOnce("class=\"top-meter-today-label\" style=\"--today: 39.9%\"");
		assertThat(w).as("合計の「週の予算」は、予算の線と同じ位置").containsOnlyOnce(WEEK_LABEL);
	}

	/** 予実比較のカードも、同じ縮尺 */
	@Test
	void theComparisonCardUsesTheSameScale() throws Exception {
		Category food = category("食費", 10_000);
		spend(food, 12_000);

		String body = page("/comparison");
		String card = body.substring(body.indexOf("class=\"comparison-card\""), body.indexOf("<table"));

		assertThat(card).contains("class=\"top-meter-bar top-meter-over\" style=\"width: 84.0%\"");
		assertThat(count(card, "top-meter-bar")).as("棒は 1 本").isEqualTo(1);
		assertThat(card).contains("class=\"top-meter-budget\" style=\"left: 70.0%\"");
		assertThat(card).contains("class=\"top-meter-today\" style=\"left: 55.3%\"");
		assertThat(card).contains(LABEL);
	}

	// ---- 予算の線の下の文字（issue 036 の段階 4） ----

	/** トップの季節のメーター：「予算 ○円」（季節の予算の合計〔予実比較の合計行の予算と同じ〕。3 桁ごとにカンマ） */
	@Test
	void theSeasonMeterNamesTheBudgetLineWithTheSeasonBudgetTotal() throws Exception {
		Category food = category("食費", 50_000);
		Category transport = category("交通費", 12_600);
		spend(food, 3_000);
		spend(transport, 70_000);                 // 実績 73,000 円（予算の額とは違う）

		String card = seasonCard(page("/"));

		assertThat(card).contains("<p class=\"top-meter-budget-label\" style=\"margin-left: 70.0%\">予算 62,600円</p>");
		assertThat(card).doesNotContain("予算 73,000円");
	}

	/** 予実比較のカード：「予算」だけ（金額なし。金額はカードの左上に出ている） */
	@Test
	void theComparisonCardNamesTheBudgetLineWithoutTheAmount() throws Exception {
		Category food = category("食費", 62_600);
		spend(food, 3_000);

		String body = page("/comparison");
		String card = body.substring(body.indexOf("class=\"comparison-card\""), body.indexOf("<table"));

		assertThat(card).contains(LABEL);
		assertThat(card).doesNotContain(">予算 62,600円<", ">予算 62,600円</p>");
	}

	/** 今週の科目の行のメーターには、予算の線の下の文字がない。合計の行だけ「週の予算」（issue 036 の段階 7。段階 4 では、合計にもなかった） */
	@Test
	void onlyTheWeeklyTotalNamesTheBudgetLine() throws Exception {
		Category food = category("食費", 130_000);
		category("交通費", 130_000);
		spend(food, 3_000);

		String body = page("/");

		assertThat(weekRow(body, "合計")).contains(WEEK_LABEL).contains("class=\"top-meter\"");
		assertThat(weekRow(body, "食費")).doesNotContain("top-meter-budget-label").contains("class=\"top-meter\"");
		assertThat(weekRow(body, "交通費")).doesNotContain("top-meter-budget-label").contains("class=\"top-meter\"");
	}

	/** すべてのメーターが、「+○%」の場所（空でも）を持つ：縮尺がメーターによってずれない */
	@Test
	void everyMeterHasThePlaceForTheOverflowPercent() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);

		String body = page("/");

		assertThat(count(body, "class=\"top-meter-excess\"")).isEqualTo(count(body, "class=\"top-meter\""));
		assertThat(count(body, "class=\"top-meter\"")).as("季節 1 つ、今週の合計 1 つ、科目 1 つ").isEqualTo(3);
	}

	// ---- 予算を超えたときだけ、棒が赤 ----

	/** どのメーターも、棒の要素は 1 本（issue 036。超えたときも、赤い部分を別の要素にしない）。超えないときは top-meter-over がない */
	@Test
	void everyMeterHasExactlyOneBar() throws Exception {
		Category food = category("食費", 130_000);
		Category transport = category("交通費", 130_000);
		spend(food, 20_000);                      // 週の予算 10,000 円を超える
		spend(transport, 1_000);                  // 超えない

		String top = page("/");
		String comparison = page("/comparison");

		assertThat(count(top, "top-meter-bar")).as("季節・今週の合計・科目 2 つ").isEqualTo(count(top, "class=\"top-meter\"")).isEqualTo(4);
		assertThat(count(comparison, "top-meter-bar")).as("予実比較のカード").isEqualTo(count(comparison, "class=\"top-meter\"")).isEqualTo(1);
		assertThat(weekRow(top, "交通費")).contains("class=\"top-meter-bar\" style=").doesNotContain("top-meter-over");
	}

	@Test
	void noBarIsRedWhenNothingIsOverTheBudget() throws Exception {
		Category food = category("食費", 130_000);
		spend(food, 3_000);                       // 週の予算 10,000 円以下、季節の予算 130,000 円以下

		assertThat(page("/")).doesNotContain("top-meter-over");
		assertThat(page("/comparison")).doesNotContain("top-meter-over");
	}

	@Test
	void theSeasonBarOnTheTopAndTheCardBarAreRedWhenTheSeasonBudgetIsExceeded() throws Exception {
		Category food = category("食費", 10_000);
		spend(food, 12_000);                      // 季節の予算 10,000 円を超える

		String top = page("/");
		String comparison = page("/comparison");

		assertThat(seasonCard(top)).contains(OVER_BAR);
		assertThat(comparison.substring(comparison.indexOf("class=\"comparison-card\""), comparison.indexOf("<table"))).contains(OVER_BAR);
	}

	@Test
	void theWeeklyBarsAreRedOnlyForTheRowsAndTheTotalOverTheWeeklyBudget() throws Exception {
		Category food = category("食費", 130_000);
		Category transport = category("交通費", 130_000);
		spend(food, 20_000);                      // 週の予算 10,000 円を超える（季節の予算 130,000 円は超えない）
		spend(transport, 1_000);                  // 超えない

		String body = page("/");

		assertThat(weekRow(body, "食費")).contains(OVER_BAR);
		assertThat(weekRow(body, "交通費")).doesNotContain("top-meter-over");
		assertThat(weekRow(body, "合計")).as("合計の週の予算 20,000 円に対して、実績 21,000 円").contains(OVER_BAR);
		assertThat(seasonCard(body)).as("季節の予算は超えていない").doesNotContain("top-meter-over");
	}
}
