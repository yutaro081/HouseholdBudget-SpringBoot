package io.github.yutaro081.householdbudget.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.domain.BudgetColor;
import io.github.yutaro081.householdbudget.domain.LandingForecast;
import io.github.yutaro081.householdbudget.domain.MeterScale;
import io.github.yutaro081.householdbudget.domain.PeriodProgress;
import io.github.yutaro081.householdbudget.domain.PieSlices;
import io.github.yutaro081.householdbudget.domain.Season;
import io.github.yutaro081.householdbudget.domain.SeasonPeriod;
import io.github.yutaro081.householdbudget.dto.ComparisonResult;
import io.github.yutaro081.householdbudget.dto.TopView;
import io.github.yutaro081.householdbudget.dto.WeekRow;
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
import jakarta.persistence.EntityManager;

/**
 * TopService のテスト（設計書 5.11、3.9、要件定義書 4.5）。開発用の DB につなぐが、
 * 各テストはトランザクションで包まれ、終わると取り消される（行は残らない）。
 * 「今日」は引数で渡す。基本は 2026-11-08（日曜。秋。今週は 11/8〜11/14）。
 * 計算そのもの（切り上げ・円の並びなど）は domain のテストで確かめてあるので、ここでは、
 * 取り出す範囲（週の境目、季節をまたぐ週、他の人のデータ）と、組み立てを確かめる。
 * テストのパスワードのハッシュは、ダミーの値。
 */
@SpringBootTest
@Transactional
class TopServiceTest {

	private static final LocalDate SUNDAY = LocalDate.of(2026, 11, 8);
	private static final SeasonPeriod AUTUMN_2026 = new SeasonPeriod(2026, Season.AUTUMN);
	private static final SeasonPeriod WINTER_2026 = new SeasonPeriod(2026, Season.WINTER);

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
	private TopService service;
	@Autowired
	private ComparisonService comparisonService;
	@Autowired
	private EntityManager entityManager;

	private record Owner(Long id, Vendor vendor, PaymentMethod paymentMethod) {
	}

	private Owner createOwner(String username) {
		Long id = userRepository.save(new User(username, "dummy-hash-for-test")).getId();
		return new Owner(id,
				vendorRepository.save(new Vendor(id, "取引先")),
				paymentMethodRepository.save(new PaymentMethod(id, "支払方法")));
	}

	private Category category(Owner o, String name) {
		return categoryRepository.save(new Category(o.id(), name));
	}

	private void budget(Owner o, Category c, SeasonPeriod period, int amount) {
		budgetRepository.save(new Budget(o.id(), c, period.year(), period.season(), amount));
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

	private TopView top(Owner o, LocalDate today) {
		entityManager.flush();
		entityManager.clear();
		return service.top(o.id(), today);
	}

	/** 食費・交通費・雑費を、秋の予算 30,000 円ずつで作る */
	private Category[] threeCategories(Owner o) {
		Category[] cs = { category(o, "食費"), category(o, "交通費"), category(o, "雑費") };
		for (Category c : cs) {
			budget(o, c, AUTUMN_2026, 30_000);
		}
		return cs;
	}

	// ---- 週の予算・切り上げ・合計 ----

	/** 今週の行は、その科目の ID を持つ（選んだ行と同じ科目を、名前や並びの番号ではなく ID で探せる。issue 027）。合計の行は null */
	@Test
	void eachWeekRowHasItsCategoryIdAndTheTotalRowHasNone() {
		Owner a = createOwner("topweekid1");
		Category food = category(a, "食費");
		Category daily = category(a, "日用品");
		budget(a, food, AUTUMN_2026, 30_000);      // 予算のある科目は、使っていなくても行が出る（issue 036 の段階 7-3）
		budget(a, daily, AUTUMN_2026, 30_000);

		TopView view = top(a, LocalDate.of(2026, 11, 11));

		assertThat(view.rows()).extracting(WeekRow::categoryId).containsExactly(food.getId(), daily.getId());
		assertThat(view.rows()).extracting(WeekRow::categoryName).containsExactly("食費", "日用品");
		assertThat(view.total().categoryId()).isNull();
	}

	@Test
	void weeklyBudgetsAreBudgetDividedBy13RoundedUpTo100AndTotalIsTheSum() {
		Owner a = createOwner("toptest01");
		threeCategories(a);

		TopView view = top(a, SUNDAY);

		assertThat(view.rows()).extracting(WeekRow::categoryName).containsExactly("食費", "交通費", "雑費");
		assertThat(view.rows()).extracting(WeekRow::budget).containsExactly(2400L, 2400L, 2400L);
		assertThat(view.total().categoryName()).isNull();
		assertThat(view.total().budget()).isEqualTo(7200L);   // 90,000 ÷ 13 を切り上げた 7,000 ではなく、科目ごとの合計
		assertThat(view.total().actual()).isZero();
		assertThat(view.hasCategories()).isTrue();
	}

	@Test
	void actualIsRoundedUpPerCategoryAfterAddingUpTheWeek() {
		Owner a = createOwner("toptest02");
		Category[] cs = threeCategories(a);
		spend(a, cs[0], LocalDate.of(2026, 11, 8), 50);
		spend(a, cs[0], LocalDate.of(2026, 11, 10), 50);   // 食費は 100 円（50 円ずつ切り上げた 200 円ではない）
		spend(a, cs[1], LocalDate.of(2026, 11, 9), 1);     // 交通費は 100 円

		TopView view = top(a, SUNDAY);

		assertThat(view.rows()).extracting(WeekRow::actual).containsExactly(100L, 100L, 0L);
		assertThat(view.total().actual()).isEqualTo(200L);   // 切り上げた額の和
		assertThat(view.slices()).extracting(s -> s.amount()).containsExactly(100L, 100L);
		assertThat(view.pieTotal()).isEqualTo(200L);
	}

	// ---- 週の境目 ----

	@Test
	void onlyTransactionsFromSundayToSaturdayAreCounted() {
		Owner a = createOwner("toptest03");
		Category food = category(a, "食費");
		budget(a, food, AUTUMN_2026, 30_000);
		spend(a, food, LocalDate.of(2026, 11, 7), 1_000);    // 前の週の土曜：入らない
		spend(a, food, LocalDate.of(2026, 11, 8), 100);      // 日曜：入る
		spend(a, food, LocalDate.of(2026, 11, 14), 200);     // 土曜：入る
		spend(a, food, LocalDate.of(2026, 11, 15), 10_000);  // 次の週の日曜：入らない

        TopView view = top(a, LocalDate.of(2026, 11, 11));   // 水曜

		assertThat(view.weekStart()).isEqualTo(LocalDate.of(2026, 11, 8));
		assertThat(view.weekEnd()).isEqualTo(LocalDate.of(2026, 11, 14));
		assertThat(view.rows().get(0).actual()).isEqualTo(300L);
	}

	/**
	 * issue 028：トップは、先週の日曜から今週の土曜までを 1 回で取る。先週の取引〔今日と同じ曜日・より前の曜日・先週の日曜〕は、
	 * 今週の実績・円グラフ・合計に入らない。
	 */
	@Test
	void lastWeeksTransactionsAreNotMixedIntoThisWeek() {
		Owner a = createOwner("toptest28");
		Category food = category(a, "食費");
		Category daily = category(a, "日用品");
		budget(a, food, AUTUMN_2026, 30_000);
		spend(a, food, LocalDate.of(2026, 11, 1), 5_000);     // 先週の日曜
		spend(a, food, LocalDate.of(2026, 11, 4), 3_000);     // 先週の水曜（今日と同じ曜日）
		spend(a, daily, LocalDate.of(2026, 11, 6), 2_000);    // 先週の金曜（今週は使っていない科目）
		spend(a, food, LocalDate.of(2026, 11, 11), 150);      // 今週の水曜

		TopView view = top(a, LocalDate.of(2026, 11, 11));   // 水曜

		assertThat(view.rows()).as("今週使っていない、予算のない日用品の行は出ない（issue 036 の段階 7-3）").extracting(WeekRow::actual).containsExactly(200L);
		assertThat(view.total().actual()).isEqualTo(200L);
		assertThat(view.pieTotal()).isEqualTo(200L);
		assertThat(view.slices()).extracting(PieSlices.Slice::name).containsExactly("食費");
	}

	/**
	 * issue 028：グラフへのひとことの「先週と比べる」には、先週の日曜から、今日と同じ曜日（今日 − 7 日）までだけを足す。
	 * 科目ごとに 100 円単位で切り上げてから足す（今週の合計と同じ作り方）。今週は使っていない・予算なし → 出せる型はこれだけ
	 */
	@Test
	void lastWeekIsAddedUpOnlyUntilTheSameDayOfTheWeekAndRoundedUpPerCategory() {
		Owner a = createOwner("toptest29");
		Category food = category(a, "食費");
		Category daily = category(a, "日用品");
		spend(a, food, LocalDate.of(2026, 10, 31), 7_000);   // 先週より前の土曜：入らない
		spend(a, food, LocalDate.of(2026, 11, 1), 1_000);    // 先週の日曜：入る
		spend(a, food, LocalDate.of(2026, 11, 4), 250);      // 先週の水曜（今日と同じ曜日）：入る → 食費 1,250 → 1,300
		spend(a, daily, LocalDate.of(2026, 11, 3), 1);       // 先週の火曜：入る → 日用品 1 → 100
		spend(a, food, LocalDate.of(2026, 11, 5), 5_000);    // 先週の木曜（今日より後の曜日）：入らない

		TopView view = top(a, LocalDate.of(2026, 11, 11));   // 水曜

		assertThat(view.hitokoto().graph().key()).isEqualTo("hitokoto.graph.lastweek.less");
		assertThat(view.hitokoto().graph().arg0()).isEqualTo(1_400L);   // 今週 0 円 − 先週 1,400 円
	}

	/** issue 028：グラフへのひとことの「記録の件数」は、今週（日曜〜土曜）の取引の件数。先週・次の週の取引は数えない */
	@Test
	void theCountIsTheNumberOfTransactionsThisWeek() {
		Owner a = createOwner("toptest30");
		Category food = category(a, "食費");
		Category daily = category(a, "日用品");
		spend(a, food, LocalDate.of(2026, 11, 9), 100);
		spend(a, food, LocalDate.of(2026, 11, 9), 200);      // 同じ日・同じ科目も 1 件ずつ
		spend(a, daily, LocalDate.of(2026, 11, 14), 300);    // 土曜：入る
		spend(a, food, LocalDate.of(2026, 11, 15), 400);     // 次の週の日曜：入らない
		spend(a, food, LocalDate.of(2026, 11, 7), 500);      // 先週の土曜：入らない（今日より後の曜日なので、先週の分にも入らない）

		TopView view = top(a, LocalDate.of(2026, 11, 11));   // 水曜。予算なし・先週の同じ曜日まで 0 円 → 出せる型は「記録の件数」だけ

		assertThat(view.hitokoto().graph().key()).isEqualTo("hitokoto.graph.count");
		assertThat(view.hitokoto().graph().arg0()).isEqualTo(3L);
	}

	@Test
	void aWeekAcrossSeasonsCountsBothSeasonsButUsesTheBudgetOfTodaysSeason() {
		Owner a = createOwner("toptest04");
		Category food = category(a, "食費");
		budget(a, food, AUTUMN_2026, 30_000);   // 週の予算 2,400
		budget(a, food, WINTER_2026, 13_000);   // 週の予算 1,000
		spend(a, food, LocalDate.of(2026, 11, 30), 1_000);   // 秋
		spend(a, food, LocalDate.of(2026, 12, 1), 500);      // 冬

		TopView onWednesday = top(a, LocalDate.of(2026, 12, 2));   // 週は 11/29〜12/5。今日は冬

		assertThat(onWednesday.season()).isEqualTo(WINTER_2026);
		WeekRow row = onWednesday.rows().get(0);
		assertThat(row.budget()).isEqualTo(1_000L);                // 冬の予算
		assertThat(row.actual()).isEqualTo(1_500L);                // 秋の取引も入る
		assertThat(row.color()).isEqualTo(BudgetColor.RED);
		// 季節のメーターは今の季節（冬）だけ：冬の 500 円 ÷ 冬の予算 13,000 円。秋の 1,000 円が入ると、使った割合は 12%、棒は 80 になる（issue 036 の段階 5-2 で、画面に出ない seasonActual の代わりに、画面に出る値で確かめる）
		assertThat(onWednesday.seasonBudget()).isEqualTo(13_000L);
		assertThat(onWednesday.seasonMeter().barPermille()).isEqualTo(26);      // 500 × 700 ÷ 13,000 ＝ 26.9 → 26

		TopView onMonday = top(a, LocalDate.of(2026, 11, 30));     // 同じ週の月曜。今日は秋
		assertThat(onMonday.rows().get(0).budget()).isEqualTo(2_400L);   // 日付が変わると、週の予算も変わる
		assertThat(onMonday.rows().get(0).actual()).isEqualTo(1_500L);
	}

	// ---- 色 ----

	@ParameterizedTest(name = "実績 {0} 円 → 切り上げ {1} 円・{2}・💮 {3}")
	@CsvSource({
			"0,    0,    BLUE, false",
			"800,  800,  BLUE, false",
			"801,  900,  NONE, true",
			"2400, 2400, NONE, true",
			"2401, 2500, RED,  false"
	})
	void colorIsJudgedWithTheRoundedUpAmounts(int spent, long rounded, BudgetColor color, boolean within) {
		Owner a = createOwner("toptest05");
		Category food = category(a, "食費");
		budget(a, food, AUTUMN_2026, 30_000);   // 週の予算 2,400
		if (spent > 0) {
			spend(a, food, SUNDAY, spent);
		}

		TopView view = top(a, SUNDAY);

		WeekRow row = view.rows().get(0);
		assertThat(row.actual()).isEqualTo(rounded);
		assertThat(row.color()).isEqualTo(color);
		assertThat(row.withinBudget()).isEqualTo(within);
		assertThat(view.total().color()).isEqualTo(color);     // 科目が1つなので、合計行も同じ
		assertThat(view.total().withinBudget()).isEqualTo(within);
	}

	/**
	 * 円グラフの一覧の「超えたか」（issue 036 の段階 7-2）は、今週の科目の行の判定（予算超えのチップになる赤）と、同じ値。
	 * 予算超え・予算内・使い残し・未設定・予算 0 円で使った科目で確かめる。予算 0 円で使った科目は、行のチップが「予算超え ＋○円」なので、一覧も超えた
	 */
	@Test
	void thePieListJudgementIsTheSameAsTheWeeklyRowChip() {
		Owner a = createOwner("toptest98");
		Category over = category(a, "超過");
		Category within = category(a, "予算内");
		Category low = category(a, "使い残し");
		Category unset = category(a, "未設定");
		Category zero = category(a, "ゼロ");
		for (Category c : new Category[] { over, within, low }) {
			budget(a, c, AUTUMN_2026, 30_000);                // 週の予算 2,400
		}
		budget(a, zero, AUTUMN_2026, 0);
		spend(a, over, SUNDAY, 3_000);
		spend(a, within, SUNDAY, 2_000);
		spend(a, low, SUNDAY, 500);
		spend(a, unset, SUNDAY, 700);
		spend(a, zero, SUNDAY, 300);

		TopView view = top(a, SUNDAY);

		for (PieSlices.Slice slice : view.slices()) {
			WeekRow row = view.rows().stream().filter(r -> r.categoryName().equals(slice.name())).findFirst().orElseThrow();
			assertThat(slice.over()).as(slice.name()).isEqualTo(row.color() == BudgetColor.RED);
		}
		assertThat(view.slices()).filteredOn(PieSlices.Slice::over).extracting(PieSlices.Slice::name).containsExactlyInAnyOrder("超過", "ゼロ");
	}

	// ---- 今週の科目の行：出す行と並び（issue 036 の段階 7-3） ----

	/** 出さないのは、週の予算が 0 円か未設定で、今週の実績が 0 円の科目だけ。予算のある科目は使っていなくても出る。合計の行は、そのまま */
	@Test
	void rowsWithNoBudgetAndNoSpendingThisWeekAreHidden() {
		Owner a = createOwner("toptest101");
		Category budgetedUnused = category(a, "予算あり未使用");
		category(a, "未設定未使用");
		Category zeroUnused = category(a, "ゼロ未使用");
		Category unsetUsed = category(a, "未設定使用");
		Category zeroUsed = category(a, "ゼロ使用");
		budget(a, budgetedUnused, AUTUMN_2026, 30_000);
		budget(a, zeroUnused, AUTUMN_2026, 0);
		budget(a, zeroUsed, AUTUMN_2026, 0);
		spend(a, unsetUsed, SUNDAY, 500);
		spend(a, zeroUsed, SUNDAY, 300);

		TopView view = top(a, SUNDAY);

		assertThat(view.rows()).extracting(WeekRow::categoryName).containsExactly("未設定使用", "ゼロ使用", "予算あり未使用");
		assertThat(view.total().actual()).isEqualTo(800L);
		assertThat(view.total().budget()).isEqualTo(2_400L);
	}

	/**
	 * 行は、今週の実績（100 円単位に切り上げた額）の多い順。同じ金額なら登録順。
	 * 食費 1,901 円と雑費 1,999 円は、切り上げると同じ 2,000 円なので、登録順で食費が先（切り上げ前の額で比べると、雑費が先になる）
	 */
	@Test
	void rowsAreSortedByTheRoundedActualAndThenByRegistrationOrder() {
		Owner a = createOwner("toptest102");
		Category food = category(a, "食費");
		Category transport = category(a, "交通費");
		Category misc = category(a, "雑費");
		Category idle = category(a, "未使用");
		for (Category c : new Category[] { food, transport, misc, idle }) {
			budget(a, c, AUTUMN_2026, 30_000);
		}
		spend(a, food, SUNDAY, 1_901);        // → 2,000
		spend(a, transport, SUNDAY, 2_001);   // → 2,100
		spend(a, misc, SUNDAY, 1_999);        // → 2,000

		TopView view = top(a, SUNDAY);

		assertThat(view.rows()).extracting(WeekRow::categoryName).containsExactly("交通費", "食費", "雑費", "未使用");
		assertThat(view.rows()).extracting(WeekRow::actual).containsExactly(2_100L, 2_000L, 2_000L, 0L);
	}

	/** 左の科目の行と、右の円グラフの一覧は、同じ並び（両方に出る科目どうし） */
	@Test
	void theWeeklyRowsAndThePieListAreInTheSameOrder() {
		Owner a = createOwner("toptest103");
		String[] names = { "a", "b", "c", "d", "e" };
		int[] amounts = { 300, 900, 300, 1_500, 100 };
		for (int i = 0; i < names.length; i++) {
			Category c = category(a, names[i]);
			budget(a, c, AUTUMN_2026, 30_000);
			spend(a, c, SUNDAY, amounts[i]);
		}

		TopView view = top(a, SUNDAY);

		assertThat(view.rows()).extracting(WeekRow::categoryName)
				.containsExactlyElementsOf(view.slices().stream().map(PieSlices.Slice::name).toList())
				.containsExactly("d", "b", "a", "c", "e");
	}

	/** 行を並べかえても、今週の科目のひとことの選び方は変えない：割合が同じなら、登録順で先の科目（画面の行の順ではない） */
	@Test
	void theWeekPickStillPrefersTheEarlierRegisteredCategoryWhenTheRatiosAreEqual() {
		Owner a = createOwner("toptest104");
		Category small = category(a, "小さい予算");     // 週の予算 1,000
		Category large = category(a, "大きい予算");     // 週の予算 3,000
		budget(a, small, AUTUMN_2026, 13_000);
		budget(a, large, AUTUMN_2026, 39_000);
		spend(a, small, SUNDAY, 500);                  // 50%
		spend(a, large, SUNDAY, 1_500);                // 50%

		TopView view = top(a, SUNDAY);

		assertThat(view.rows()).extracting(WeekRow::categoryName).containsExactly("大きい予算", "小さい予算");
		assertThat(view.weekPick().categoryName()).isEqualTo("小さい予算");
	}

	@Test
	void budgetZeroMakesNoColorWithoutSpendingAndRedWithSpending() {
		Owner a = createOwner("toptest06");
		Category zero = category(a, "ゼロ");
		budget(a, zero, AUTUMN_2026, 0);

		assertThat(top(a, SUNDAY).rows()).as("予算 0 円で使っていない科目は、行ごと出さない（issue 036 の段階 7-3）").isEmpty();

		spend(a, zero, SUNDAY, 1);
		TopView view = top(a, SUNDAY);
		assertThat(view.rows().get(0).budget()).isZero();
		assertThat(view.rows().get(0).color()).isEqualTo(BudgetColor.RED);
	}

	// ---- 予算が未設定 ----

	@Test
	void unsetBudgetShowsUnsetAndIsLeftOutOfTheBudgetTotal() {
		Owner a = createOwner("toptest07");
		Category food = category(a, "食費");
		Category unset = category(a, "未設定の科目");
		budget(a, food, AUTUMN_2026, 30_000);
		spend(a, unset, SUNDAY, 150);

		TopView view = top(a, SUNDAY);

		WeekRow unsetRow = view.rows().get(0);                       // 使った額の多い順なので、使った「未設定の科目」が先（issue 036 の段階 7-3）
		assertThat(unsetRow.categoryName()).isEqualTo("未設定の科目");
		assertThat(unsetRow.budget()).isNull();
		assertThat(unsetRow.difference()).isNull();
		assertThat(unsetRow.color()).isEqualTo(BudgetColor.NONE);
		assertThat(unsetRow.meter().barPermille()).isZero();
		assertThat(view.total().budget()).isEqualTo(2_400L);   // 設定済みの科目だけ
		assertThat(view.total().actual()).isEqualTo(200L);     // 実績は全科目
	}

	@Test
	void whenEveryBudgetIsUnsetTheTotalBudgetIsUnsetToo() {
		Owner a = createOwner("toptest08");
		Category food = category(a, "食費");
		spend(a, food, SUNDAY, 150);

		TopView view = top(a, SUNDAY);

		assertThat(view.total().budget()).isNull();
		assertThat(view.total().color()).isEqualTo(BudgetColor.NONE);
		assertThat(view.seasonBudget()).isNull();
		assertThat(view.seasonBudgetState()).isEqualTo(TopView.SeasonBudgetState.UNSET);
		assertThat(view.seasonMeter().shown()).as("季節のメーターは出さない").isFalse();
	}

	// ---- 季節のメーター ----

	@Test
	void seasonMeterMatchesTheTotalRowOfTheComparison() {
		Owner a = createOwner("toptest09");
		Category[] cs = threeCategories(a);
		spend(a, cs[0], LocalDate.of(2026, 9, 3), 12_345);
		spend(a, cs[1], LocalDate.of(2026, 11, 8), 6_789);

		TopView view = top(a, SUNDAY);
		ComparisonResult comparison = comparisonService.compare(a.id(), AUTUMN_2026);

		assertThat(view.season()).isEqualTo(AUTUMN_2026);
		assertThat(view.seasonBudget()).isEqualTo(comparison.total().budget()).isEqualTo(90_000L);
		// 画面に出る値（使った割合・棒）が、予実比較の合計行の予算・実績から求めた値と同じ（issue 036 の段階 5-2：seasonActual・seasonRemaining は画面に出ないので消した）
		assertThat(view.seasonMeter()).isEqualTo(MeterScale.of(comparison.total().budget(), comparison.total().actual(), PeriodProgress.seasonElapsedPermille(AUTUMN_2026, SUNDAY)));
		// issue 020：予算（100％）は棒の 70％（700）の位置。縮尺は MeterScale
		assertThat(view.seasonMeter().barPermille()).isEqualTo(148);   // 19,134 ÷ 90,000 × 0.7（212 × 0.7）
		assertThat(view.seasonMeter().todayPermille()).isEqualTo(530);    // 91 日のうち 69 日目（758）× 0.7
		assertThat(view.total().meter().todayPermille()).isEqualTo(99);   // 日曜は 1/7（142）× 0.7
	}

	@Test
	void overBudgetSeasonFillsTheWholeBarRedAndShowsTheOverflowPercent() {
		Owner a = createOwner("toptest10");
		Category food = category(a, "食費");
		budget(a, food, AUTUMN_2026, 1_000);
		spend(a, food, LocalDate.of(2026, 10, 1), 1_500);

		TopView view = top(a, SUNDAY);

		assertThat(view.seasonMeter().barPermille()).as("150％ → 1050 → 右端（1000）で止まる").isEqualTo(1000);
		assertThat(view.seasonMeter().over()).as("超えたので、棒の全体が赤（issue 036）").isTrue();
		assertThat(view.seasonMeter().overflowPercent()).isEqualTo(50);
	}

	@Test
	void todayLineOfTheWeekMovesFromSundayToSaturday() {
		Owner a = createOwner("toptest11");
		category(a, "食費");

		assertThat(top(a, LocalDate.of(2026, 11, 8)).total().meter().todayPermille()).isEqualTo(99);     // 1/7（142）× 0.7
		assertThat(top(a, LocalDate.of(2026, 11, 14)).total().meter().todayPermille()).isEqualTo(700);  // 7/7（1000）× 0.7
	}

	// ---- 0 件 ----

	@Test
	void noCategoriesGivesAnEmptyView() {
		Owner a = createOwner("toptest12");

		TopView view = top(a, SUNDAY);

		assertThat(view.hasCategories()).isFalse();
		assertThat(view.rows()).isEmpty();
		assertThat(view.slices()).isEmpty();
	}

	@Test
	void noTransactionsThisWeekGivesNoPieButAllRows() {
		Owner a = createOwner("toptest13");
		Category[] cs = threeCategories(a);
		spend(a, cs[0], LocalDate.of(2026, 11, 1), 5_000);   // 先週

		TopView view = top(a, SUNDAY);

		assertThat(view.slices()).isEmpty();
		assertThat(view.pieTotal()).isZero();
		assertThat(view.rows()).hasSize(3);                   // 使っていない科目も、メーターには出す
		assertThat(view.rows()).extracting(WeekRow::actual).containsOnly(0L);
	}

	// ---- 円グラフ ----

	@Test
	void pieShowsOnlyCategoriesUsedThisWeekWithOtherForSevenOrMore() {
		Owner a = createOwner("toptest14");
		for (int i = 1; i <= 8; i++) {
			Category c = category(a, "科目" + i);
			budget(a, c, AUTUMN_2026, 30_000);
			if (i <= 7) {
				spend(a, c, SUNDAY, i * 100);
			}
		}

		TopView view = top(a, SUNDAY);

		assertThat(view.slices()).hasSize(6);
		assertThat(view.slices()).extracting(s -> s.name())
				.containsExactly("科目7", "科目6", "科目5", "科目4", "科目3", PieSlices.OTHER_NAME);
		assertThat(view.slices().get(5).mergedCount()).isEqualTo(2);   // 科目2 と 科目1
		assertThat(view.pieTotal()).isEqualTo(2_800L);
		assertThat(view.pieStops()).startsWith("var(--hb-chart-1) 0.0%").endsWith("100.0%");
	}

	/** 円グラフの一覧は、判定を持たない（issue 024）。金額と割合だけ。判定は「今週の進み具合」の行（WeekRow）だけにある */
	@Test
	void thePieSlicesHaveNoJudgementWhileTheWeekRowsStillHaveIt() {
		Owner a = createOwner("toptest30");
		Category food = category(a, "食費");
		budget(a, food, AUTUMN_2026, 40_000);       // 週の予算 3,100
		spend(a, food, SUNDAY, 4_200);              // 超過 → 赤
		Category misc = category(a, "雑費");
		budget(a, misc, AUTUMN_2026, 30_000);       // 週の予算 2,400
		spend(a, misc, SUNDAY, 2_000);              // 1/3 を超えて予算以下 → 予算内
		Category transport = category(a, "交通費");
		budget(a, transport, AUTUMN_2026, 25_000);  // 週の予算 2,000
		spend(a, transport, SUNDAY, 600);           // 1/3 以下 → 青
		Category unset = category(a, "予算なし科目");
		spend(a, unset, SUNDAY, 500);               // 予算が未設定 → 色なし

		TopView view = top(a, SUNDAY);

		assertThat(view.slices()).extracting(s -> s.name()).containsExactly("食費", "雑費", "交通費", "予算なし科目");
		assertThat(view.slices()).extracting(s -> s.amount()).containsExactly(4_200L, 2_000L, 600L, 500L);
		assertThat(view.rows().get(0).color()).as("今週の進み具合の行には、判定が残る").isEqualTo(BudgetColor.RED);
		assertThat(view.rows().get(1).withinBudget()).isTrue();
		assertThat(view.rows().get(2).color()).isEqualTo(BudgetColor.BLUE);
	}

	@Test
	void theOtherSliceMergesTheRestOfTheCategories() {
		Owner a = createOwner("toptest31");
		for (int i = 1; i <= 8; i++) {
			Category c = category(a, "科目" + i);
			budget(a, c, AUTUMN_2026, 0);
			spend(a, c, SUNDAY, i * 100);
		}

		TopView view = top(a, SUNDAY);

		assertThat(view.slices()).hasSize(6);
		assertThat(view.slices().get(5).name()).isEqualTo(PieSlices.OTHER_NAME);
		assertThat(view.slices().get(5).mergedCount()).isEqualTo(3);
	}

	// ---- 季節の予算の状態（issue 036 の段階 5-2）：未設定・0 円・それ以外を、Service の 1 か所で決める ----

	@Test
	void seasonBudgetStateIsUnsetZeroOrSet() {
		Owner unset = createOwner("toptest95");
		category(unset, "食費");
		assertThat(top(unset, SUNDAY).seasonBudgetState()).isEqualTo(TopView.SeasonBudgetState.UNSET);

		Owner zero = createOwner("toptest96");
		Category z = category(zero, "食費");
		budget(zero, z, AUTUMN_2026, 0);
		spend(zero, z, SUNDAY, 500);
		assertThat(top(zero, SUNDAY).seasonBudgetState()).as("使っていても 0 円").isEqualTo(TopView.SeasonBudgetState.ZERO);

		Owner set = createOwner("toptest97");
		Category s1 = category(set, "食費");
		budget(set, s1, AUTUMN_2026, 1);
		assertThat(top(set, SUNDAY).seasonBudgetState()).as("1 円でも、予算がある").isEqualTo(TopView.SeasonBudgetState.SET);
	}

	// ---- 他の人のデータ ----

	@Test
	void otherUsersDataIsNeverMixedIn() {
		Owner a = createOwner("toptest15");
		Owner b = createOwner("toptest16");
		Category aFood = category(a, "食費");
		Category bFood = category(b, "Bの食費");
		budget(a, aFood, AUTUMN_2026, 30_000);
		budget(b, bFood, AUTUMN_2026, 99_000);
		spend(a, aFood, SUNDAY, 100);
		spend(b, bFood, SUNDAY, 50_000);
		// issue 036 の段階 5-2：B の取引を、A の科目の ID で 1 件入れる（DB の外部キーは科目の ID だけなので、入れられる）。
		// 科目の ID で集めるだけでは混ざってしまう形にして、検索の user_id の絞りが外れたら、必ず A の値が変わるようにする
		spend(b, aFood, SUNDAY, 7_000);

		TopView view = top(a, SUNDAY);

		assertThat(view.rows()).extracting(WeekRow::categoryName).containsExactly("食費");
		assertThat(view.rows().get(0).actual()).as("今週の行：自分の 100 円だけ（B の 7,000 円が混ざると 7,100 円）").isEqualTo(100L);
		assertThat(view.total().actual()).isEqualTo(100L);
		assertThat(view.total().budget()).isEqualTo(2_400L);
		assertThat(view.seasonBudget()).isEqualTo(30_000L);
		// 季節の実績（issue 036 の段階 5-2：画面に出ない seasonActual の代わりに、画面に出る値で確かめる）。自分の 100 円 ÷ 予算 30,000 円。
		// B の 50,000 円が混ざると、棒は 1000（右端で止まる）・over・「+67%」、使った割合は 167% になるので、必ず違う値になる
		assertThat(view.seasonMeter().barPermille()).isEqualTo(2);              // 100 × 700 ÷ 30,000 ＝ 2.3 → 2
		assertThat(view.seasonMeter().over()).isFalse();
		assertThat(view.seasonMeter().overflowPercent()).isNull();
		// 見込み（季節の実績から作る）も、自分の 100 円と予算 30,000 円だけから求めた値と同じ（数え始めの日も、自分の取引だけで決まる）
		assertThat(view.landingAmount()).isEqualTo(LandingForecast.of(30_000L, 100L, AUTUMN_2026, SUNDAY,
				comparisonService.countingStart(a.id(), AUTUMN_2026, SUNDAY)).orElseThrow().amount());
		assertThat(view.slices()).extracting(s -> s.name()).containsExactly("食費");
		assertThat(view.pieTotal()).as("円グラフの合計も、自分の 100 円だけ").isEqualTo(100L);
	}

	// ---- issue 017：見出しの行、季節のメーターの %、状態の短い文 ----

	@Test
	void headingRowValuesForAutumn() {
		Owner a = createOwner("toptest90");
		category(a, "食費");

		TopView view = top(a, SUNDAY);

		// issue 036 の段階 5-1・5-2：「今日は ○月○日（季節の終わりまで、あと ○ 日）」をなくしたので、today・seasonDaysLeft は TopView にない
		assertThat(view.seasonFirstMonth()).isEqualTo(9);
		assertThat(view.seasonLastMonth()).isEqualTo(11);
		assertThat(view.seasonElapsedPercent()).isEqualTo(76);
	}

	@Test
	void headingRowValuesForWinterCrossTheNewYear() {
		Owner a = createOwner("toptest91");
		category(a, "食費");

		TopView december = top(a, LocalDate.of(2026, 12, 15));
		TopView february = top(a, LocalDate.of(2027, 2, 28));

		assertThat(december.seasonFirstMonth()).isEqualTo(12);
		assertThat(december.seasonLastMonth()).isEqualTo(2);
		assertThat(february.season()).isEqualTo(WINTER_2026);
		assertThat(february.seasonElapsedPercent()).isEqualTo(100);
	}

	@Test
	void seasonBarFollowsTheUsedRatioAndGoesPastTheBudget() {
		Owner a = createOwner("toptest92");
		Category food = category(a, "食費");
		budget(a, food, AUTUMN_2026, 30_000);

		// issue 036 の段階 6-2：使った割合（「予算は ○% 使いました」）は画面に出さなくなったので、棒の長さで確かめる
		spend(a, food, LocalDate.of(2026, 9, 3), 10_000);
		assertThat(top(a, SUNDAY).seasonMeter().barPermille()).isEqualTo(233);      // 33.3％ × 0.7 → 233
		assertThat(top(a, SUNDAY).seasonMeter().over()).isFalse();

		spend(a, food, LocalDate.of(2026, 9, 4), 26_000);
		assertThat(top(a, SUNDAY).seasonMeter().barPermille()).isEqualTo(840);      // 120％ → 棒の長さ 840（全体が赤。issue 036）
		assertThat(top(a, SUNDAY).seasonMeter().over()).isTrue();
	}

	@Test
	void noSeasonMeterWithoutABudgetOrWithAZeroBudget() {
		Owner a = createOwner("toptest93");
		Category food = category(a, "食費");
		spend(a, food, SUNDAY, 500);
		assertThat(top(a, SUNDAY).seasonMeter().shown()).isFalse();               // 予算が未設定
		assertThat(top(a, SUNDAY).seasonBudgetState()).isEqualTo(TopView.SeasonBudgetState.UNSET);

		budget(a, food, AUTUMN_2026, 0);
		assertThat(top(a, SUNDAY).seasonMeter().shown()).isFalse();               // 予算が 0 円
		assertThat(top(a, SUNDAY).seasonBudgetState()).isEqualTo(TopView.SeasonBudgetState.ZERO);
	}

	@Test
	void statusOfEachRow() {
		Owner a = createOwner("toptest94");
		Category over = category(a, "超過");
		Category low = category(a, "少なめ");
		Category within = category(a, "予算内");
		category(a, "未設定");               // 予算を設定しない科目（4 番目の行。下で「予算なし」を確かめる）
		Category zero = category(a, "ゼロ");
		budget(a, over, AUTUMN_2026, 30_000);
		budget(a, low, AUTUMN_2026, 30_000);
		budget(a, within, AUTUMN_2026, 30_000);
		budget(a, zero, AUTUMN_2026, 0);
		spend(a, over, SUNDAY, 2_401);       // 2,500 > 2,400 → 100 円オーバー
		spend(a, within, SUNDAY, 2_000);

		TopView view = top(a, SUNDAY);

		// チップの種類は色と予算内の印（判定済み）で決まる。予算超えのときだけ、金額（実績 − 週の予算）を持つ（issue 024：「予算超え ＋100円」）
		// 行は、使った額の多い順。使っていない「未設定」と予算 0 円の科目は出ない（issue 036 の段階 7-3）
		assertThat(view.rows()).extracting(WeekRow::categoryName).containsExactly("超過", "予算内", "少なめ");
		assertThat(view.rows().get(0).color()).isEqualTo(BudgetColor.RED);
		assertThat(view.rows().get(0).overAmount()).isEqualTo(100L);
		assertThat(view.rows().get(1).withinBudget()).isTrue();
		assertThat(view.rows().get(1).overAmount()).isNull();
		assertThat(view.rows().get(2).color()).isEqualTo(BudgetColor.BLUE);
		assertThat(view.rows().get(2).overAmount()).isNull();
	}

	@Test
	void statusOfTheTotalRow() {
		Owner a = createOwner("toptest95");
		Category food = category(a, "食費");
		budget(a, food, AUTUMN_2026, 30_000);
		spend(a, food, SUNDAY, 3_000);        // 3,000 > 2,400 → 600 円オーバー

		WeekRow total = top(a, SUNDAY).total();

		assertThat(total.color()).isEqualTo(BudgetColor.RED);
		assertThat(total.overAmount()).isEqualTo(600L);
	}

	// ---- issue 018：着地見込み（トップの一文の数字） ----

	/**
	 * 2026-11-08 は秋の 69 日目（D ＝ 91、L ＝ 22。69/91 ＝ 75.8％ → 76％）。予算 100,000 円で、使った額を動かす。
	 * 期待値は、手と分数で計算した値（手順書 2.2）：見込み ＝（実績 × 91 × 113 ＋ 予算 × 22²）÷ 91²、100 円単位で切り上げ。
	 */
	@ParameterizedTest(name = "使った額 {0} 円 → 見込み {1} 円（予算の {2}％）")
	@CsvSource({
			"0,      5900,   6",
			"71000,  94100,  94",
			"72000,  95300,  95",
			"76000,  100300, 100",      // 100,218.33… → 100,300。予算を少し上回るが、％は 100
			"80000,  105200, 105",
			"120000, 154900, 155"       // 予算を超えている
	})
	void landingFollowsTheSeasonTotal(int spent, long amount, int percent) {
		Owner a = createOwner("toptest" + (300 + spent / 1000));
		Category food = category(a, "食費");
		recordingStartedLongAgo(a, food);
		budget(a, food, AUTUMN_2026, 100_000);
		if (spent > 0) {
			spend(a, food, LocalDate.of(2026, 9, 3), spent);
		}

		TopView view = top(a, SUNDAY);

		assertThat(view.seasonMeter().barPermille()).isEqualTo((int) Math.min(spent * 7L / 1_000, 1_000));   // 実績 × 700 ÷ 予算 100,000
		assertThat(view.landingAmount()).isEqualTo(amount);
		assertThat(view.landingPercent()).isEqualTo(percent);
	}

	/** 合計の予算は設定済みの科目の合計、合計の実績は全科目の合計（予実比較の合計行と同じ） */
	@Test
	void landingUsesTheSameTotalsAsTheComparisonTotalRow() {
		Owner a = createOwner("toptest40");
		Category food = category(a, "食費");
		recordingStartedLongAgo(a, food);
		Category transport = category(a, "交通費");
		Category unset = category(a, "予算なし科目");
		budget(a, food, AUTUMN_2026, 40_000);
		budget(a, transport, AUTUMN_2026, 60_000);
		spend(a, food, SUNDAY, 30_000);
		spend(a, transport, SUNDAY, 46_000);
		spend(a, unset, SUNDAY, 5_000);                      // 予算がない科目の実績も、合計の実績に入る

		TopView view = top(a, SUNDAY);

		// 予算 100,000、実績 81,000：（81,000 × 91 × 113 ＋ 100,000 × 484）÷ 8,281 ＝ 106,427.12… → 106,500
		assertThat(view.seasonBudget()).isEqualTo(100_000L);
		assertThat(view.seasonMeter().barPermille()).as("実績 81,000 円（予算がない科目の 5,000 円も入る。入らなければ 76,000 円で 532）").isEqualTo(567);
		assertThat(view.landingAmount()).isEqualTo(106_500L);
		assertThat(view.landingPercent()).isEqualTo(107);
	}

	@Test
	void noLandingWhenTheBudgetIsUnsetOrZero() {
		Owner a = createOwner("toptest96");
		Category food = category(a, "食費");
		spend(a, food, SUNDAY, 500);
		assertThat(top(a, SUNDAY).landingAmount()).isNull();             // 予算が未設定
		assertThat(top(a, SUNDAY).landingPercent()).isNull();

		budget(a, food, AUTUMN_2026, 0);
		assertThat(top(a, SUNDAY).landingAmount()).isNull();             // 予算の合計が 0 円（Q018-1 の A）
		assertThat(top(a, SUNDAY).landingPercent()).isNull();
	}

	@Test
	void landingUsesTheSeasonTheDateBelongsTo() {
		Owner a = createOwner("toptest97");
		Category food = category(a, "食費");
		budget(a, food, WINTER_2026, 90_000);
		spend(a, food, LocalDate.of(2026, 12, 2), 1_000);

		// 冬（90 日）の最後の日（2027-02-28）：残りの日数は 0。見込み ＝ 実績 ＝ 1,000 円。1,000 ÷ 90,000 ＝ 1.1％ → 1
		TopView view = top(a, LocalDate.of(2027, 2, 28));

		assertThat(view.landingAmount()).isEqualTo(1_000L);
		assertThat(view.landingPercent()).isEqualTo(1);
	}

	@Test
	void otherUsersDataIsNeverMixedIntoTheLanding() {
		Owner a = createOwner("toptest41");
		Owner b = createOwner("toptest42");
		Category foodA = category(a, "食費");
		recordingStartedLongAgo(a, foodA);
		budget(a, foodA, AUTUMN_2026, 100_000);
		spend(a, foodA, SUNDAY, 76_000);
		Category foodB = category(b, "食費");
		budget(b, foodB, AUTUMN_2026, 50_000);
		spend(b, foodB, SUNDAY, 900_000);

		TopView view = top(a, SUNDAY);

		assertThat(view.landingAmount()).isEqualTo(100_300L);
		assertThat(view.landingPercent()).isEqualTo(100);
	}

	/** 取引の上限 1,000,000 円の取引が、季節に数百件ある場合でも、集計から見込みまで、そのまま正しく計算される */
	@Test
	void manyLargeTransactionsAreCalculatedExactly() {
		Owner a = createOwner("toptest43");
		Category food = category(a, "食費");
		recordingStartedLongAgo(a, food);
		budget(a, food, AUTUMN_2026, 3_000_000);
		for (int i = 0; i < 500; i++) {
			spend(a, food, LocalDate.of(2026, 10, 1).plusDays(i % 30), 1_000_000);
		}

		TopView view = top(a, SUNDAY);

		// 実績 500,000,000、予算 3,000,000、D ＝ 91、L ＝ 22：（5 億 × 91 × 113 ＋ 300 万 × 484）÷ 8,281 ＝ 621,054,462.02… → 切り上げて 621,054,500 円
		assertThat(view.seasonMeter().overflowPercent()).isEqualTo(16_567);   // （5 億 − 300 万）÷ 300 万 ＝ 16,566.7% → 16,567%
		assertThat(view.landingAmount()).isEqualTo(621_054_500L);
		assertThat(view.landingPercent()).isEqualTo(20_702);           // 予算の約 207 倍（％は 100% をこえてもそのまま）
	}

}
