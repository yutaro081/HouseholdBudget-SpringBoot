package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.config.AppConfig;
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
 * トップの並び・見出し・季節のメーターの文・今週の進み具合の HTML のテスト（設計書 2.3、5.11、issue 017 の 1 回目）。
 * 2 列の見え方（幅 992px の切り替え）や色は MockMvc では見えないので、ブラウザで確かめる。ここでは HTML の順と中身を確かめる。
 * 「今日」は、日本時間の 2026-11-08（日曜。秋。今週は 11/8〜11/14）を基本に、テストごとに変えられる Clock で固定する。
 * 開発用の DB につなぐが、各テストはトランザクションで包まれ、終わると取り消される（行は残らない）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TopLayoutTest {

	static class SettableClock extends Clock {
		private volatile LocalDate date = LocalDate.of(2026, 11, 8);

		void set(LocalDate date) {
			this.date = date;
		}

		@Override
		public ZoneId getZone() {
			return AppConfig.JAPAN;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return date.atStartOfDay(AppConfig.JAPAN).toInstant();
		}
	}

	@TestConfiguration
	static class SettableClockConfig {
		@Bean
		@Primary
		SettableClock settableClock() {
			return new SettableClock();
		}
	}

	private static final LocalDate SUNDAY = LocalDate.of(2026, 11, 8);

	@Autowired
	private SettableClock clock;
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

	@BeforeEach
	void resetDate() {
		clock.set(SUNDAY);
	}

	private record Owner(Long id, RequestPostProcessor login, Vendor vendor, PaymentMethod paymentMethod) {
	}

	private Owner createOwner(String username) {
		Long id = userRepository.save(new User(username, "dummy-hash-for-test")).getId();
		return new Owner(id, user(new LoginUser(id, username, "x")),
				vendorRepository.save(new Vendor(id, "取引先")),
				paymentMethodRepository.save(new PaymentMethod(id, "支払方法")));
	}

	private Category category(Owner o, String name, Integer autumnBudget) {
		Category c = categoryRepository.save(new Category(o.id(), name));
		if (autumnBudget != null) {
			budgetRepository.save(new Budget(o.id(), c, 2026, Season.AUTUMN, autumnBudget));
		}
		return c;
	}

	/**
	 * 「記録は、ずっと昔に始めた」状態にする（issue 020）。どの計算の範囲（過去 3 年、12 季節、直前の季節）にも入らない昔の日付（2001 年 春。DB の下限は 2000-03-01）に、1 円の取引を足す。
	 * 最初の取引の日が季節の途中だと、数え始めの日がその日になる。このテストは、季節の初日から数える前提で書いてあるので、
	 * 最初の取引の日を、季節より前にそろえる。ほかの数字（季節の実績、記録のある年など）は変わらない。
	 */
	private void recordingStartedLongAgo(Owner o, Category c) {
		spend(o, c, LocalDate.of(2001, 3, 1), 1);
	}

	private void spend(Owner o, Category c, LocalDate date, int amount) {
		transactionRepository.save(new Transaction(o.id(), date, amount, c, null, o.vendor(), o.paymentMethod()));
	}

	private String topBody(Owner o) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mockMvc.perform(get("/").with(o.login()))
				.andExpect(status().isOk())
				.andExpect(view().name("top/index"))
				.andReturn().getResponse().getContentAsString();
	}

	/** 左の列（広い列）の中身：今週の進み具合（issue 036 の段階 3 で、右の列から移した） */
	private static String progressColumn(String body) {
		int left = body.indexOf("top-col-left");
		int right = body.indexOf("top-col-right");
		assertThat(left).as("左の列がある").isGreaterThanOrEqualTo(0);
		assertThat(right).as("右の列が左の列のあとにある").isGreaterThan(left);
		return body.substring(left, right);
	}

	/** 右の列（500px）の中身：今週 何に使ったか（円グラフ）ときょうのひとこと（issue 036 の段階 3 で、左の列から移した） */
	private static String pieColumn(String body) {
		int right = body.indexOf("top-col-right");
		assertThat(right).as("右の列がある").isGreaterThanOrEqualTo(0);
		return body.substring(right, body.indexOf("</main>", right));
	}

	// ---- 本体の幅・見出しの行 ----

	@Test
	void theMainIsTheWideTopLayoutAndTheTabNameStaysTop() throws Exception {
		Owner a = createOwner("toplay01");
		category(a, "食費", 30_000);

		String body = topBody(a);

		assertThat(body).contains("<main class=\"container top-wide").doesNotContain("container narrow");
		assertThat(body).contains("<title>トップ</title>");
	}

	/** 見出しの行は、季節の見出し（h1）だけ。「今日は ○月○日（季節の終わりまで、あと ○ 日）」は出さない（issue 036 の段階 5-1、本人の直し。季節の進みは、棒の上の「今日（○%）」で分かる） */
	@Test
	void headingRowShowsTheSeasonButNotTodaysDateOrTheDaysLeft() throws Exception {
		Owner a = createOwner("toplay02");
		category(a, "食費", 30_000);

		String body = topBody(a);

		assertThat(body).contains("<h1>2026年 秋（9月〜11月）</h1>");
		assertThat(body).doesNotContain("今日は 11月8日", "季節の終わりまで、あと", "top-today");
	}

	@Test
	void headingRowForWinterOnTheLastDayOfTheSeason() throws Exception {
		clock.set(LocalDate.of(2027, 2, 28));
		Owner a = createOwner("toplay03");
		category(a, "食費", null);

		String body = topBody(a);

		assertThat(body).contains("<h1>2026年 冬（12月〜2月）</h1>");
		assertThat(body).doesNotContain("今日は 2月28日", "季節の終わりまで、あと");
	}

	/**
	 * 見出しの行（issue 036 の段階 5-1）：1 枚の白いカードに、h1 → 季節のメーター（棒の下に見込みの文）の順（「今日は…」は、本人の直しでなくした）。
	 * ボタンは置かない（「予実比較を見る」は外した。ヘッダーの「予実比較」と行き先が同じ。「取引を登録」もヘッダー。issue 029）
	 */
	@Test
	void theHeadingRowIsOneCardWithTheTitleAndTheMeterInThisOrder() throws Exception {
		Owner a = createOwner("toplay04");
		Category food = category(a, "食費", 30_000);
		spend(a, food, SUNDAY, 1_000);

		String body = topBody(a);
		// 本文の終わりは、今週のメモのカードの前まで（メモの「保存」〔btn-primary〕は、取引を登録するボタンではない。issue 054）
		String main = body.substring(body.indexOf("<main"), body.indexOf("id=\"week-notes\""));
		String card = headCard(body);

		assertThat(main).doesNotContain("btn-primary", "取引を登録", "href=\"/transactions/new\"");
		assertThat(main).doesNotContain("href=\"/comparison\"", "予実比較を見る", "top-actions");
		int title = card.indexOf("<h1>");
		int meter = card.indexOf("class=\"top-head-meter\"");
		assertThat(title).as("h1 がカードの中にある").isGreaterThanOrEqualTo(0);
		assertThat(card).as("「今日は…」は出さない").doesNotContain("top-today", "今日は ");
		assertThat(meter).as("メーターは h1 のあと").isGreaterThan(title);
		assertThat(card.substring(meter)).as("季節のメーターと見込みの文がカードの中にある").contains("class=\"top-meter\"", "class=\"top-season-pace\"");
		assertThat(main.indexOf("class=\"top-section top-head\"")).as("見出しの行のカードは、本文のいちばん上").isLessThan(main.indexOf("top-columns"));
	}

	/** 見出しの行のカード（&lt;section class="top-section top-head"&gt;）の中身だけを取り出す（issue 036 の段階 5-1） */
	private static String headCard(String body) {
		int start = body.indexOf("class=\"top-section top-head\"");
		assertThat(start).as("見出しの行のカードがある").isGreaterThanOrEqualTo(0);
		return body.substring(start, body.indexOf("</section>", start));
	}

	// ---- 季節のメーター ----

	@Test
	void seasonMeterShowsNoAmountsButTheBudgetNameAndThePercentages() throws Exception {
		Owner a = createOwner("toplay05");
		Category food = category(a, "食費", 130_000);
		spend(a, food, SUNDAY, 84_326);

		String body = topBody(a);

		// issue 036 の段階 5-1：左のまとまり（「この季節に使った合計」「○円 / 予算 ○円」「残り ○円」）は、なくした。予算の額は、棒の下の「予算 ○円」だけ
		assertThat(body).doesNotContain("この季節に使った合計", "84,326円", "/ 予算 130,000円", "top-season-remaining", "45,674円");
		assertThat(headCard(body)).doesNotContain("残り").contains("予算 130,000円");
		assertThat(body).as("メーター上の「予算のうち ○% を使った」は、なくした（下の 2 行の文と同じことのため。issue 024）").doesNotContain("予算のうち", "top-season-labels");
		// issue 036 の段階 6-2：見込みの文の 1 行目（「季節は ○% 過ぎて、予算は ○% 使いました。」）は、なくした
		assertThat(seasonCard(body)).doesNotContain("使いました", "過ぎて、予算は");
		assertThat(body).as("「今日」の名前は、棒の上（issue 020 の見直し。メーターの上の説明「縦の線は…」は、なくした）").contains("今日（76%）");
	}

	@Test
	void whenOverTheBudgetThePercentageGoesPastOneHundredAndTheWholeBarIsRed() throws Exception {
		Owner a = createOwner("toplay06");
		Category food = category(a, "食費", 30_000);
		spend(a, food, LocalDate.of(2026, 9, 3), 36_000);

		String body = topBody(a);

		assertThat(seasonCard(body)).doesNotContain("使いました");   // issue 036 の段階 6-2：1 行目はなくした。超えたことは棒の全体の赤で分かる
		// issue 020：予算（100％）は棒の 70％ の位置。120％ → 棒の長さは 84.0％（右端の約 143％ まで伸びる）。issue 036：超えたら、棒の全体が赤（棒は 1 本）
		assertThat(seasonCard(body)).contains("class=\"top-meter-bar top-meter-over\" style=\"width: 84.0%\"").doesNotContain("left: 70.0%; width");
	}

	@Test
	void withoutABudgetThereIsNoPercentageAndNoBarButTheNotice() throws Exception {
		Owner a = createOwner("toplay07");
		Category food = category(a, "食費", null);
		spend(a, food, SUNDAY, 500);

		String body = topBody(a);

		// issue 036 の段階 5-1：未設定の文とリンクは、見出しの行のカードの右（メーターの場所）に出す
		String right = headCard(body).substring(headCard(body).indexOf("class=\"top-head-meter\""));
		assertThat(right).contains("今の季節の予算がまだありません", "href=\"/budgets\"").doesNotContain("class=\"top-meter\"");
		// issue 036 の段階 5-2：文は messages.properties から出す（前と同じ文）。0 円の文は出さない
		assertThat(right).containsPattern("今の季節の予算がまだありません。\\s*<a href=\"/budgets\">予算の画面で設定してください</a>").doesNotContain("0 円です");
		assertThat(body).doesNotContain("予算のうち").doesNotContain("縦の線は『今日』（季節の");
		assertThat(body).contains("500円");
	}

	/** 季節の予算が 0 円（issue 036 の段階 5-2）：見出しのカードの右に「今の季節の予算が 0 円です。予算の画面で設定してください」（後ろの半分が予算の画面へのリンク）。棒も見込みの文も出さない */
	@Test
	void aZeroSeasonBudgetShowsTheZeroMessageWithALinkInTheCard() throws Exception {
		Owner a = createOwner("toplay30");
		Category food = category(a, "食費", 0);
		spend(a, food, SUNDAY, 500);

		String card = headCard(topBody(a));
		String right = card.substring(card.indexOf("class=\"top-head-meter\""));

		assertThat(right).containsPattern("今の季節の予算が 0 円です。\\s*<a href=\"/budgets\">予算の画面で設定してください</a>");
		assertThat(right).doesNotContain("class=\"top-meter\"", "top-season-pace", "今の季節の予算がまだありません");
	}

	/** 季節の予算があるとき：0 円の文も未設定の文も出さない（issue 036 の段階 5-2） */
	@Test
	void aBudgetedSeasonShowsNeitherTheZeroNorTheUnsetMessage() throws Exception {
		Owner a = createOwner("toplay31");
		Category food = category(a, "食費", 30_000);
		spend(a, food, SUNDAY, 500);

		String card = headCard(topBody(a));

		assertThat(card).contains("class=\"top-meter\"").doesNotContain("今の季節の予算が 0 円です", "今の季節の予算がまだありません", "href=\"/budgets\"");
	}

	@Test
	void withAZeroBudgetThePercentageIsNotShown() throws Exception {
		Owner a = createOwner("toplay08");
		Category food = category(a, "食費", 0);
		spend(a, food, SUNDAY, 500);

		String body = topBody(a);

		assertThat(body).doesNotContain("予算のうち");
		assertThat(body).contains("500円");
	}

	// ---- 2 列 ----

	@Test
	void theTwoColumnsKeepTheOrderProgressThenPieThenHitokoto() throws Exception {
		Owner a = createOwner("toplay09");
		Category food = category(a, "食費", 30_000);
		spend(a, food, SUNDAY, 1_234);

		String body = topBody(a);

		// issue 036 の段階 3：左の列（広い列）に今週の進み具合、右の列（500px）に円グラフ → きょうのひとこと。HTML の順も同じ（せまい画面では、この順に縦に並ぶ）
		assertThat(body).contains("top-columns");
		String left = progressColumn(body);
		String right = pieColumn(body);
		assertThat(left).contains("今週の進み具合").doesNotContain("きょうのひとこと").doesNotContain("今週 何に使ったか");
		assertThat(right).contains("今週 何に使ったか", "きょうのひとこと").doesNotContain("今週の進み具合");
		assertThat(right.indexOf("今週 何に使ったか")).isLessThan(right.indexOf("きょうのひとこと"));
		assertThat(body.indexOf("今週の進み具合")).as("HTML の順：進み具合 → 円グラフ → ひとこと")
				.isLessThan(body.indexOf("今週 何に使ったか"));
		assertThat(body.indexOf("今週 何に使ったか")).isLessThan(body.indexOf("きょうのひとこと</h2>"));
		assertThat(body.indexOf("class=\"top-section top-head\"")).as("見出しの行のカードは、2 列の部分より上").isLessThan(body.indexOf("top-columns"));
	}

	/** 右の列は、上下 2 つの枠（円グラフ・きょうのひとこと）に分かれる。HTML の順は変わらない（issue 036 の段階 7-4） */
	@Test
	void theRightColumnHasAnUpperHalfWithThePieAndALowerHalfWithTheHitokoto() throws Exception {
		Owner a = createOwner("toplay53");
		spend(a, category(a, "食費", 30_000), SUNDAY, 1_234);

		String right = pieColumn(topBody(a));

		int upper = right.indexOf("<div class=\"top-col-half top-col-half-upper\">");
		int lower = right.indexOf("<div class=\"top-col-half top-col-half-lower\">");
		assertThat(upper).isGreaterThanOrEqualTo(0);
		assertThat(lower).isGreaterThan(upper);
		assertThat(right.substring(upper, lower)).contains("今週 何に使ったか").doesNotContain("きょうのひとこと</h2>");
		assertThat(right.substring(lower)).contains("きょうのひとこと</h2>").doesNotContain("今週 何に使ったか");
	}

	@Test
	void pieCardShowsThePeriodWithWeekdaysAndTheNote() throws Exception {
		Owner a = createOwner("toplay10");
		Category food = category(a, "食費", 30_000);
		spend(a, food, SUNDAY, 1_234);

		String pie = pieColumn(topBody(a));

		assertThat(pie).contains("11月8日（日）〜 11月14日（土）");
		assertThat(pie).contains("今週の合計", "1,300円", "食費");
		assertThat(pie).contains("金額は 100円単位で切り上げ。今週まだ使っていない科目は出ません。");
		assertThat(pie).contains("conic-gradient(");
	}

	@Test
	void theCardWithoutTransactionsThisWeekStillShowsTheMessage() throws Exception {
		Owner a = createOwner("toplay11");
		category(a, "食費", 30_000);

		String pie = pieColumn(topBody(a));

		assertThat(pie).contains("今週はまだ使っていません").doesNotContain("conic-gradient(");
	}

	// ---- 今週の進み具合 ----

	@Test
	void progressCardHasTheTotalRowFirstThenTheCategoriesAsTwoLineItems() throws Exception {
		Owner a = createOwner("toplay12");
		Category food = category(a, "食費", 30_000);
		category(a, "交通費", 30_000);
		spend(a, food, SUNDAY, 1_234);

		String progress = progressColumn(topBody(a));

		assertThat(progress).contains("<ul class=\"top-weeks");
		assertThat(progress).doesNotContain("<table");
		// issue 036 の段階 7：見出しの右の「点線は『今日』（週の ○ 日目）」はなくした。注記は 1 行（使い残しの決まりを足した）
		assertThat(progress).doesNotContain("点線は『今日』", "縦の線は『今日』");
		assertThat(progress).contains("<p class=\"top-note\">週の予算＝季節の予算 ÷ 13（100円単位で切り上げ）。使い残し＝週の予算の 1/3 以下</p>");
		assertThat(progress.indexOf("週の予算＝季節の予算")).as("注記は見出しのすぐ下（メーターより上）").isLessThan(progress.indexOf("<ul class=\"top-weeks"));
		int total = progress.indexOf("top-week-total");
		assertThat(total).isGreaterThanOrEqualTo(0);
		assertThat(total).isLessThan(progress.indexOf(">食費<"));          // 科目の行の名前（今週のひとことの文は、メーターの上に移ったので、名前の形で探す）
		assertThat(progress.indexOf(">食費<")).isLessThan(progress.indexOf(">交通費<"));
		assertThat(progress).contains("1,300円", "2,400円", "合計");
	}

	/**
	 * 各行の科目名の横に、状態のチップ（予算超え・使い残し・予算内）。予算超えは金額つき（「予算超え ＋100円」）。行の色・背景のクラスと、💮 はない（issue 024）。
	 * 予算が未設定の科目は、チップなし。金額の所の「/ 未設定」だけで、「予算なし」の文字は出さない（issue 021。同じことを 2 回言わない）
	 */
	@Test
	void eachRowShowsAChipNextToItsNameAndNoRowColorOrMark() throws Exception {
		Owner a = createOwner("toplay13");
		Category over = category(a, "超過", 30_000);
		category(a, "少なめ", 30_000);
		Category within = category(a, "予算内科目", 30_000);
		Category unsetUsed = category(a, "設定なし", null);
		spend(a, unsetUsed, SUNDAY, 100);    // 予算が未設定の科目は、使うと行が出る（issue 036 の段階 7-3）
		spend(a, over, SUNDAY, 2_401);       // 2,500 > 2,400 → 100 円超え
		spend(a, within, SUNDAY, 2_000);

		String progress = progressColumn(topBody(a));

		assertThat(progress).contains("<span class=\"chip chip-over\">予算超え ＋100円</span>", "<span class=\"chip chip-low\">使い残し</span>", "chip chip-within");
		assertThat(progress).doesNotContain("week-over", "week-low", "week-within", "💮", "visually-hidden", "赤：", "青：", "オーバー", "予算を超えています");
		assertThat(progress).as("予実比較のチップの説明（title。issue 041）は、トップのチップには付かない").doesNotContainPattern("<span class=\"chip [^>]*title=");
		int row = progress.indexOf(">超過<");
		assertThat(row).isGreaterThanOrEqualTo(0);
		assertThat(row).as("科目名の横（名前のあと）").isLessThan(progress.indexOf("chip-over", row));
		assertThat(progress.indexOf("chip-over", row)).as("金額（実績 / 週の予算）より前").isLessThan(progress.indexOf("2,500円", row));
		int unset = progress.indexOf(">設定なし<");
		assertThat(unset).isGreaterThanOrEqualTo(0);
		assertThat(progress.substring(unset, progress.indexOf("</li>", unset))).as("予算が未設定の科目は、チップなし。金額の所の「/ 未設定」だけ")
				.containsPattern("円</span>\\s*/\\s*<span>未設定</span>").doesNotContain("予算なし", "chip-");
		assertThat(progress).as("「予算なし」の文字は、どの行にも出ない").doesNotContain("予算なし");
	}

	/** 今週の科目の行は、今週の実績（100 円単位に切り上げた額）の多い順。出すことがない行（予算が 0 円か未設定で、使っていない）は出さない（issue 036 の段階 7-3） */
	@Test
	void theWeeklyRowsAreSortedByAmountAndEmptyRowsAreHidden() throws Exception {
		Owner a = createOwner("toplay50");
		spend(a, category(a, "食費", 30_000), SUNDAY, 1_901);       // → 2,000
		spend(a, category(a, "交通費", 30_000), SUNDAY, 2_001);     // → 2,100
		spend(a, category(a, "雑費", 30_000), SUNDAY, 1_999);       // → 2,000（食費と同じ。登録順で食費が先）
		category(a, "予算あり未使用", 30_000);
		category(a, "予算なし未使用", null);
		category(a, "ゼロ未使用", 0);
		spend(a, category(a, "予算なし使用", null), SUNDAY, 50);     // → 100
		spend(a, category(a, "ゼロ使用", 0), SUNDAY, 600);

		String progress = progressColumn(topBody(a));
		String rows = progress.substring(progress.indexOf("top-week-separator"));

		java.util.regex.Matcher m = java.util.regex.Pattern.compile("<span class=\"top-week-name\">([^<]+)</span>").matcher(rows);
		java.util.List<String> names = new java.util.ArrayList<>();
		while (m.find()) {
			names.add(m.group(1));
		}
		assertThat(names).containsExactly("交通費", "食費", "雑費", "ゼロ使用", "予算なし使用", "予算あり未使用");
		assertThat(progress.indexOf("top-week-total")).as("合計の行はいちばん上").isLessThan(progress.indexOf("top-week-separator"));
	}

	/** 合計の行の下の区切り線は、科目の行が 1 本もないときは出さない（行をしぼって、線だけが残らないように。issue 036 の段階 7-3） */
	@Test
	void theSeparatorIsShownOnlyWhenThereIsAtLeastOneCategoryRow() throws Exception {
		Owner none = createOwner("toplay51");
		category(none, "予算なし未使用", null);
		category(none, "ゼロ未使用", 0);

		String empty = progressColumn(topBody(none));

		assertThat(empty).contains("top-week-total").doesNotContain("top-week-separator", "class=\"top-week-row\"");

		Owner one = createOwner("toplay52");
		category(one, "食費", 30_000);

		String withRow = progressColumn(topBody(one));

		assertThat(withRow).contains("<li class=\"top-week-separator\"", "class=\"top-week-row\"");
		assertThat(withRow.indexOf("top-week-separator")).as("合計の行と、科目の行のあいだ").isBetween(withRow.indexOf("top-week-total"), withRow.indexOf(">食費<"));
	}

	/** 合計の行も、同じチップ（予算超えは金額つき）。表の下の凡例（チップの色の説明）は、なくした（issue 036 の段階 7） */
	@Test
	void theTotalRowHasTheChipAndThereIsNoLegend() throws Exception {
		Owner a = createOwner("toplay14");
		spend(a, category(a, "食費", 30_000), SUNDAY, 3_000);        // 3,000 > 2,400 → 600 円超え

		String progress = progressColumn(topBody(a));
		String total = progress.substring(progress.indexOf("top-week-total"), progress.indexOf("top-week-separator"));

		assertThat(total).contains("<span class=\"chip chip-over\">予算超え ＋600円</span>");
		assertThat(progress).doesNotContain("class=\"legend\"", "チップ：", "点線：今日／実線：予算");
		assertThat(progress).doesNotContain("赤：週の予算を超過", "💮");
	}

	/**
	 * 今週の合計のメーターの「今日」の名前は、今日の曜日（issue 036 の段階 7、案 A）。曜日は、円グラフの期間と同じ引き方（DayOfWeek の値〔月曜＝1、日曜＝7〕で weekday.N）。
	 * 週の何日目（日曜＝1）で引くと、ずれる。いちばんずれやすい日曜・土曜と、水曜で確かめる
	 */
	@ParameterizedTest(name = "{0} は「今日（{1}）」")
	@CsvSource({ "2026-11-08, 日", "2026-11-11, 水", "2026-11-14, 土" })
	void theWeeklyTotalNamesTodayWithTheDayOfTheWeek(LocalDate today, String day) throws Exception {
		clock.set(today);
		Owner a = createOwner("toplay4" + today.getDayOfMonth());
		category(a, "食費", 30_000);

		String progress = progressColumn(topBody(a));
		String total = progress.substring(progress.indexOf("top-week-total"), progress.indexOf("top-week-separator"));

		assertThat(total).contains("<span class=\"top-meter-today-text\">今日（" + day + "）</span>", "<span class=\"top-meter-today-arrow\">▼</span>");
		assertThat(total).contains(">週の予算</p>");
		assertThat(progress).as("曜日つきの名前は、合計の行だけ").containsOnlyOnce("top-meter-today-text");
	}

	/** issue 021：どの科目にも週の予算がないときは、合計の行も、チップなしで「/ 未設定」だけ。「予算なし」の文字は出さない */
	@Test
	void theTotalRowWithoutAnyWeeklyBudgetShowsOnlyUnset() throws Exception {
		Owner a = createOwner("toplay40");
		spend(a, category(a, "食費", null), SUNDAY, 1_000);

		String progress = progressColumn(topBody(a));
		String total = progress.substring(progress.indexOf("top-week-total"), progress.indexOf("top-week-separator"));

		assertThat(total).containsPattern("1,000円</span>\\s*/\\s*<span>未設定</span>").doesNotContain("予算なし", "chip-");
		assertThat(progress).doesNotContain("予算なし");
	}

	// ---- 科目が 0 件 ----

	@Test
	void withNoCategoryThereAreNoColumnsButTheNoticeAndTheHitokoto() throws Exception {
		Owner a = createOwner("toplay14");

		String body = topBody(a);

		assertThat(body).contains("<h1>2026年 秋（9月〜11月）</h1>");
		assertThat(body).contains("先に科目を追加してください", "きょうのひとこと");
		assertThat(body).doesNotContain("top-columns").doesNotContain("今週の進み具合").doesNotContain("この季節に使った合計");
		// issue 036 の段階 5-1：見出しの行のカードには、左（h1）だけ。右（メーターも未設定の文も）は出さない
		assertThat(headCard(body)).contains("<h1>2026年 秋（9月〜11月）</h1>")
				.doesNotContain("top-head-meter", "class=\"top-meter\"", "今の季節の予算がまだありません");
	}

	// ---- 安全 ----

	@Test
	void categoryNamesAreEscapedInTheProgressCard() throws Exception {
		Owner a = createOwner("toplay15");
		category(a, "<i>x</i>", 30_000);

		String body = topBody(a);

		assertThat(body).doesNotContain("<i>x</i>").contains("&lt;i&gt;x&lt;/i&gt;");
	}

	// ---- issue 017（見直し）：季節のメーターの下のペースの一言 ----

	/** 季節のメーターがあるカード（issue 036 の段階 5-1 で、見出しの行のカードに入れた）の中身だけを取り出す */
	private static String seasonCard(String body) {
		return headCard(body);
	}

	@Test
	void theLandingSentenceIsShownBelowTheMeterInsideTheSeasonCard() throws Exception {
		Owner a = createOwner("toplay20");
		Category food = category(a, "食費", 130_000);
		recordingStartedLongAgo(a, food);
		spend(a, food, SUNDAY, 84_326);       // 65％ ／ 日の進み方 76％。見込み：112,310.62… → 112,400（予算の 86％）

		String body = topBody(a);

		// issue 020 の見直し：文は 2 行に分かれ、「約 ○円（予算の ○%）」の書き方が変わった（タグを除いた文字で確かめる）
		assertThat(seasonCard(body).replaceAll("<[^>]+>", "")).contains("このペースだと、季節の終わりには 約 112,400円（予算の 86%）の見込みです。");
		assertThat(body.indexOf("このペースだと")).isGreaterThan(body.indexOf("top-meter-today-label"));
		assertThat(body.indexOf("このペースだと")).isLessThan(body.indexOf("top-columns"));
	}

	// ---- 今週 何に使ったか（issue 017 の見直し：期間の位置、頭の行なし、今週の判定） ----

	/** 円グラフの一覧の表（頭の行なし）を取り出す */
	private static String pieTable(String body) {
		String pie = pieColumn(body);
		int start = pie.indexOf("<table");
		assertThat(start).as("一覧の表がある").isGreaterThanOrEqualTo(0);
		return pie.substring(start, pie.indexOf("</table>", start));
	}

	/** 一覧の 1 行（科目名を含む <tr> から </tr> まで） */
	private static String pieRow(String body, String name) {
		String table = pieTable(body);
		int at = table.indexOf(">" + name + "<");
		assertThat(at).as(name + " の行がある").isGreaterThanOrEqualTo(0);
		int start = table.lastIndexOf("<tr", at);
		return table.substring(start, table.indexOf("</tr>", at));
	}

	@Test
	void thePeriodIsOnTheSameRowAsTheHeadingAndTheListHasNoHeaderRow() throws Exception {
		Owner a = createOwner("toplay30");
		spend(a, category(a, "食費", 30_000), SUNDAY, 1_234);

		String body = topBody(a);
		String pie = pieColumn(body);

		assertThat(pie).containsPattern("<div class=\"top-pie-head\">\\s*<h2>今週 何に使ったか</h2>\\s*<p class=\"top-note\">11月8日（日）〜 11月14日（土）</p>\\s*</div>");
		String table = pieTable(body);
		assertThat(table).doesNotContain("<thead", "<th", "visually-hidden\">色");
		assertThat(table).as("頭の行の代わりに、読み上げ用の名前").contains("aria-label=\"今週の科目ごとの金額と割合\"");
	}

	@Test
	void theHeadingRowIsAlsoShownWhenNothingWasSpentThisWeek() throws Exception {
		Owner a = createOwner("toplay31");
		category(a, "食費", 30_000);

		String pie = pieColumn(topBody(a));

		assertThat(pie).containsPattern("<div class=\"top-pie-head\">\\s*<h2>今週 何に使ったか</h2>");
		assertThat(pie).contains("今週はまだ使っていません").doesNotContain("<table");
	}

	/** 円グラフの一覧には、判定を出さない（issue 024）：赤・青の金額の色、予算内のチップ・💮、状態の文はない。金額と割合だけ。判定は、隣の「今週の進み具合」のチップだけ */
	/**
	 * 一覧の判定（issue 036 の段階 7-2。issue 024 の「判定を出さない」を変えた）：今週の予算を超えた科目の金額だけを赤（top-pie-over）。
	 * 予算 0 円で使った科目も、今週の行のチップが「予算超え ＋○円」なので赤。予算内・使い残し・未設定は赤にしない。割合と科目名には色を付けない。青・予算内の印・チップ・状態の文は出さない
	 */
	@Test
	void onlyTheAmountOfACategoryOverItsWeeklyBudgetIsRed() throws Exception {
		Owner a = createOwner("toplay32");
		spend(a, category(a, "食費", 40_000), SUNDAY, 4_200);        // 週の予算 3,100 → 超過
		spend(a, category(a, "雑費", 30_000), SUNDAY, 2_000);        // 2,400 → 予算内
		spend(a, category(a, "交通費", 25_000), SUNDAY, 600);        // 2,000 → 使い残し
		spend(a, category(a, "予算なし科目", null), SUNDAY, 500);     // 未設定
		spend(a, category(a, "ゼロ", 0), SUNDAY, 300);                // 予算 0 円で使った → 予算超え

		String body = topBody(a);

		assertThat(pieRow(body, "食費")).contains("<td class=\"num top-pie-over\">4,200円</td>");
		assertThat(pieRow(body, "ゼロ")).contains("<td class=\"num top-pie-over\">300円</td>");
		for (String name : new String[] { "食費", "ゼロ" }) {
			assertThat(count(pieRow(body, name), "top-pie-over")).as(name + "：赤は金額のセルだけ（割合・科目名には付けない）").isEqualTo(1);
		}
		for (String name : new String[] { "雑費", "交通費", "予算なし科目" }) {
			assertThat(pieRow(body, name)).as(name).doesNotContain("top-pie-over");
		}
		assertThat(pieRow(body, "雑費")).contains("<td class=\"num\">2,000円</td>");
		for (String name : new String[] { "食費", "雑費", "交通費", "予算なし科目", "ゼロ" }) {
			assertThat(pieRow(body, name)).as(name).startsWith("<tr>").doesNotContain("pie-low", "pie-within", "💮", "chip-over", "chip-low", "chip-within", "visually-hidden", "予算内");
		}
		assertThat(pieTable(body)).as("判定の言葉は、左の「今週の進み具合」のチップにある").doesNotContain("予算超え", "使い残し");
		assertThat(progressColumn(body)).contains("chip-over", "chip-low", "chip-within");
	}

	/** 「その他」の行は、まとめた科目に超えた科目があっても赤にしない（予算が 1 つに決まらないため。issue 036 の段階 7-2）。上位 5 科目は、それぞれの判定のとおり */
	@Test
	void theOtherRowIsNeverRedAndNoRowHasABackgroundOrChip() throws Exception {
		Owner a = createOwner("toplay33");
		for (int i = 1; i <= 8; i++) {
			spend(a, category(a, "科目" + i, 0), SUNDAY, i * 100);   // 予算 0 円で実績あり → 今週の進み具合は、どれも予算超え
		}

		String body = topBody(a);

		assertThat(pieRow(body, "その他")).startsWith("<tr>").doesNotContain("top-pie-over", "pie-low", "💮");
		for (int i = 4; i <= 8; i++) {
			assertThat(pieRow(body, "科目" + i)).as("上位 5 科目は、どれも予算超え").contains("top-pie-over");
		}
		assertThat(pieTable(body)).as("行の背景（薄いアプリコット）の目印や、チップは付けない").doesNotContain("week-within", "pie-within", "row-within", "chip-over", "chip-within");
		assertThat(body).as("トップに、💮 は、どこにもない").doesNotContain("💮");
	}

	/** 一覧の赤と、今週の科目の行の「予算超え」のチップは、同じ科目で一致する（issue 036 の段階 7-2。判定は 1 か所で決めて、両方に使う） */
	@Test
	void theRedAmountsInTheListMatchTheOverChipsOfTheWeeklyRows() throws Exception {
		Owner a = createOwner("toplay34");
		spend(a, category(a, "食費", 40_000), SUNDAY, 4_200);        // 超過
		spend(a, category(a, "雑費", 30_000), SUNDAY, 2_000);        // 予算内
		spend(a, category(a, "交通費", 25_000), SUNDAY, 600);        // 使い残し
		spend(a, category(a, "予算なし科目", null), SUNDAY, 500);     // 未設定
		spend(a, category(a, "ゼロ", 0), SUNDAY, 300);                // 予算 0 円で使った
		spend(a, category(a, "ちょうど", 30_000), SUNDAY, 2_400);     // 週の予算ちょうど（超えていない）

		String body = topBody(a);
		String progress = progressColumn(body);

		for (String name : new String[] { "食費", "雑費", "交通費", "予算なし科目", "ゼロ", "ちょうど" }) {
			int at = progress.indexOf(">" + name + "<");
			String weekRow = progress.substring(progress.lastIndexOf("<li", at), progress.indexOf("</li>", at));
			assertThat(pieRow(body, name).contains("top-pie-over")).as(name + "：一覧の赤 ⇔ 行の「予算超え」").isEqualTo(weekRow.contains("chip-over"));
		}
	}

	private static int count(String text, String part) {
		int n = 0;
		for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
			n++;
		}
		return n;
	}

	/** 位置：カードのいちばん下ではなく、右側（top-head-meter。issue 036 の段階 5-1 で top-season-bar から変えた）の中の、棒のすぐ下。左側（「今日は…」と h1）の中には入らない */
	@Test
	void thePaceSentenceIsInTheRightColumnRightBelowTheBar() throws Exception {
		Owner a = createOwner("toplay27");
		Category food = category(a, "食費", 130_000);
		spend(a, food, SUNDAY, 84_326);

		String card = seasonCard(topBody(a));

		int left = card.indexOf("top-head-title");
		int right = card.indexOf("top-head-meter");
		int meterEnd = card.indexOf("top-meter-today", right);
		int pace = card.indexOf("top-season-pace");
		assertThat(left).isGreaterThanOrEqualTo(0);
		assertThat(right).as("右側（棒）が左側のあとにある").isGreaterThan(left);
		assertThat(card.substring(left, right)).as("左側（「今日は…」と h1）の中には入らない").doesNotContain("top-season-pace");
		assertThat(pace).as("棒のすぐ下").isGreaterThan(meterEnd);
		// 右側（top-head-meter）の始まりから一言までの間に、棒と「今日」の線がある（= 棒のすぐ下）
		assertThat(card.substring(right, pace)).contains("top-meter-bar", "top-meter-today");
		// 一言が右側の <div> の中にある：右側の <div> を開いてから一言までの間で、開いた <div> が閉じた数より 1 つ多い（右側がまだ閉じていない）
		String fromRightDiv = card.substring(card.lastIndexOf("<div", right), pace);
		assertThat(count(fromRightDiv, "<div") - count(fromRightDiv, "</div>")).as("右側の <div> の中にある").isEqualTo(1);
	}

	/** 予算 100,000 円。2026-11-08（69 日目、D ＝ 91、L ＝ 22）。76,000 円で見込みは 100,218.33… → 100,300（予算を少し上回るが、％は 100）。90,000 円で 117,602.95… → 117,700（118％）。120,000 円で 154,855.69… → 154,900（155％） */
	@Test
	void theLandingSentenceShowsTheAmountAndThePercentOfTheBudgetEvenAbove100Percent() throws Exception {
		Owner a = createOwner("toplay21");
		Category food = category(a, "食費", 100_000);
		recordingStartedLongAgo(a, food);

		spend(a, food, SUNDAY, 76_000);
		assertThat(seasonCard(topBody(a)).replaceAll("<[^>]+>", "")).contains("このペースだと、季節の終わりには 約 100,300円（予算の 100%）の見込みです。");

		spend(a, food, SUNDAY, 14_000);       // 合計 90,000
		assertThat(seasonCard(topBody(a)).replaceAll("<[^>]+>", "")).contains("このペースだと、季節の終わりには 約 117,700円（予算の 118%）の見込みです。");

		spend(a, food, SUNDAY, 30_000);       // 合計 120,000
		assertThat(seasonCard(topBody(a)).replaceAll("<[^>]+>", "")).contains("このペースだと、季節の終わりには 約 154,900円（予算の 155%）の見込みです。");
	}

	/** 5 ポイントの判定（ゆっくりめ・ほぼ予定どおり・速め）は、なくした（issue 018）。戻っていないこと */
	@Test
	void theFivePointJudgementOfIssue017IsGone() throws Exception {
		Owner a = createOwner("toplay22");
		Category food = category(a, "食費", 100_000);
		spend(a, food, SUNDAY, 71_000);       // 差 −5 だった例

		String card = seasonCard(topBody(a));

		assertThat(card).contains("このペースだと").doesNotContain("使うペースは", "ゆっくりめ", "ほぼ予定どおり", "速めです");
	}

	@Test
	void noLandingSentenceWithoutABudgetOrWithAZeroBudget() throws Exception {
		Owner a = createOwner("toplay23");
		Category food = category(a, "食費", null);
		spend(a, food, SUNDAY, 500);
		assertThat(seasonCard(topBody(a))).doesNotContain("このペースだと", "過ぎて、予算は", "見込みです");

		Owner b = createOwner("toplay24");
		Category zero = category(b, "食費", 0);
		spend(b, zero, SUNDAY, 500);
		assertThat(seasonCard(topBody(b))).doesNotContain("このペースだと", "過ぎて、予算は", "見込みです");
	}

	/** 最初の 2 つの％は、メーターに出している「季節の ○%」と、使った割合（84,326 ÷ 130,000 ＝ 65%）と同じ値。見込みの額と％は、予算から計算した値と合う（メーター上の「予算のうち ○%」は、なくした） */
	@Test
	void thePercentInTheSentenceIsTheShownForecastOverTheBudgetRounded() throws Exception {
		Owner a = createOwner("toplay26");
		Category food = category(a, "食費", 130_000);
		spend(a, food, SUNDAY, 84_326);

		String card = seasonCard(topBody(a));
		// issue 036 の段階 6-2：文は見込みの 1 つだけ（1 行目の「季節は ○% 過ぎて、予算は ○% 使いました。」はなくした。季節の％は「今日（○%）」に出ている）
		java.util.regex.Matcher sentence = java.util.regex.Pattern
				.compile("このペースだと、季節の終わりには 約 ([0-9,]+)円（予算の ([0-9]+)%）の見込みです。")
				.matcher(card.replaceAll("<[^>]+>", ""));

		assertThat(card).contains("今日（76%）");
		assertThat(sentence.find()).isTrue();
		long amount = Long.parseLong(sentence.group(1).replace(",", ""));
		assertThat(amount % 100).as("見込みは 100 円単位").isZero();
		assertThat(Integer.parseInt(sentence.group(2))).as("予算に対する％は、表示する額 ÷ 予算の四捨五入（半分は切り上げ）")
				.isEqualTo((int) ((200 * amount + 130_000) / (2 * 130_000)));
	}

	@Test
	void theSentenceHasNoColorClassAndNoAlertWords() throws Exception {
		Owner a = createOwner("toplay25");
		Category food = category(a, "食費", 100_000);
		recordingStartedLongAgo(a, food);
		spend(a, food, SUNDAY, 90_000);

		String body = topBody(a);

		assertThat(body).contains("<p class=\"top-season-pace\">");
		assertThat(body.replaceAll("<[^>]+>", "")).contains("このペースだと、季節の終わりには 約 117,700円（予算の 118%）の見込みです。");
		assertThat(body).doesNotContain("このままだと", "超えそう", "着地", "上回ります");   // 上回ります〔予実比較の 1 行〕は、トップには出さない（Q018-2 の b）
	}

	@Test
	void theSentenceIsNotShownWhenThereIsNoCategory() throws Exception {
		Owner a = createOwner("toplay27");

		assertThat(topBody(a)).doesNotContain("このペースだと", "過ぎて、予算は");
	}

}
