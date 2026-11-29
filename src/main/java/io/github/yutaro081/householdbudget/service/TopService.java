package io.github.yutaro081.householdbudget.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.domain.BudgetColor;
import io.github.yutaro081.householdbudget.domain.BudgetColorJudge;
import io.github.yutaro081.householdbudget.domain.GraphComment;
import io.github.yutaro081.householdbudget.domain.LandingForecast;
import io.github.yutaro081.householdbudget.domain.MeterScale;
import io.github.yutaro081.householdbudget.domain.PeriodProgress;
import io.github.yutaro081.householdbudget.domain.PieSlices;
import io.github.yutaro081.householdbudget.domain.SeasonPeriod;
import io.github.yutaro081.householdbudget.domain.WeekPeriod;
import io.github.yutaro081.householdbudget.domain.WeekPick;
import io.github.yutaro081.householdbudget.domain.WeeklyAmount;
import io.github.yutaro081.householdbudget.dto.ComparisonResult;
import io.github.yutaro081.householdbudget.dto.ComparisonRow;
import io.github.yutaro081.householdbudget.dto.DailyActual;
import io.github.yutaro081.householdbudget.dto.HitokotoView;
import io.github.yutaro081.householdbudget.dto.TopView;
import io.github.yutaro081.householdbudget.dto.WeekPickView;
import io.github.yutaro081.householdbudget.dto.WeekRow;
import io.github.yutaro081.householdbudget.entity.Budget;
import io.github.yutaro081.householdbudget.entity.Category;
import io.github.yutaro081.householdbudget.repository.BudgetRepository;
import io.github.yutaro081.householdbudget.repository.TransactionRepository;

/**
 * トップの画面用のデータの組み立て（設計書 5.11、要件定義書 4.5）。データベースには何も書かない（readOnly）。
 * <p>
 * 【決まり】メソッドの最初の引数は userId（ログイン中のユーザーのID。Controller が LoginUser から取り出して渡す）。
 * 科目・予算・取引は、すべて自分の分だけを取り出す（設計書 3.9）。
 * 「今日」は呼ぶ側（Controller）が日本時間の Clock から取って渡す。ここで LocalDate.now() を呼ばない（設計書 B6）。
 * <p>
 * 計算は domain に置いてある（WeekPeriod、WeeklyAmount、PeriodProgress、PieSlices、BudgetColorJudge）。ここは、
 * DB から取り出した値を、それらに渡して、画面用のデータ（TopView）にまとめるだけ。
 * 季節のメーターは、予実比較の合計行（ComparisonService.compare）をそのまま使う（予実比較と同じ数字になる）。
 */
@Service
public class TopService {

	private final CategoryService categoryService;
	private final BudgetRepository budgetRepository;
	private final TransactionRepository transactionRepository;
	private final ComparisonService comparisonService;
	private final HitokotoService hitokotoService;

	public TopService(CategoryService categoryService, BudgetRepository budgetRepository,
			TransactionRepository transactionRepository, ComparisonService comparisonService,
			HitokotoService hitokotoService) {
		this.categoryService = categoryService;
		this.budgetRepository = budgetRepository;
		this.transactionRepository = transactionRepository;
		this.comparisonService = comparisonService;
		this.hitokotoService = hitokotoService;
	}

	@Transactional(readOnly = true)
	public TopView top(Long userId, LocalDate today) {
		SeasonPeriod season = SeasonPeriod.from(today);
		WeekPeriod week = WeekPeriod.containing(today);
		int weekElapsedPermille = PeriodProgress.weekElapsedPermille(week.dayNumber(today));   // 「今日」の線の位置の元（メーターの縮尺は MeterScale）

		// 季節のメーター：予実比較の合計行（予算は設定済みの科目の合計、実績は全科目の合計）
		ComparisonResult seasonComparison = comparisonService.compare(userId, season);
		ComparisonRow seasonTotal = seasonComparison.total();

		List<Category> categories = categoryService.list(userId);

		// 週の予算の元：今日が入っている季節の予算（行がなければ未設定）
		Map<Long, Integer> seasonBudgetOf = new HashMap<>();
		for (Budget budget : budgetRepository.findByUserIdAndSeasonYearAndSeason(userId, season.year(), season.season())) {
			seasonBudgetOf.put(budget.getCategory().getId(), budget.getAmount());
		}

		// 今週の実績：日曜から次の日曜の前日まで。季節をまたいでも、そのまま入れる。
		// issue 028：先週の日曜から今週の土曜までを、科目・日付ごとに 1 回で取り（検索の本数は増やさない）、
		// 今週の日付の分は、今週の実績と件数に、先週の日曜から今日と同じ曜日（今日 − 7 日）までの分は、先週の実績に、科目ごとに足す
		Map<Long, Long> weekActualOf = new HashMap<>();
		Map<Long, Long> weekCountOf = new HashMap<>();
		Map<Long, Long> lastWeekActualOf = new HashMap<>();
		LocalDate sameDayLastWeek = today.minusDays(WeekPeriod.DAYS);
		for (DailyActual daily : transactionRepository.sumByCategoryAndDate(userId,
				week.start().minusDays(WeekPeriod.DAYS), week.endDateExclusive())) {
			if (!daily.date().isBefore(week.start())) {
				weekActualOf.merge(daily.categoryId(), daily.total(), Long::sum);
				weekCountOf.merge(daily.categoryId(), daily.count(), Long::sum);
			} else if (!daily.date().isAfter(sameDayLastWeek)) {
				lastWeekActualOf.merge(daily.categoryId(), daily.total(), Long::sum);
			}
		}

		List<WeekRow> rows = new ArrayList<>();
		List<PieSlices.Entry> pieEntries = new ArrayList<>();
		List<GraphComment.Row> commentRows = new ArrayList<>();
		long totalActual = 0;
		long totalBudget = 0;
		boolean anyBudget = false;
		for (Category category : categories) {
			Long seasonBudget = seasonBudgetOf.containsKey(category.getId())
					? Long.valueOf(seasonBudgetOf.get(category.getId())) : null;
			Long weeklyBudget = WeeklyAmount.weeklyBudget(seasonBudget);
			long actual = WeeklyAmount.roundUpActual(weekActualOf.getOrDefault(category.getId(), 0L));
			WeekRow weekRow = row(category.getId(), category.getName(), weeklyBudget, actual, weekElapsedPermille);
			rows.add(weekRow);
			// 円グラフの一覧の判定（issue 036 の段階 7-2）：今週の予算を超えたかだけ。今週の行（weekRow）の判定済みの色をそのまま渡す（予算超えのチップと同じ値。2 回別に計算しない）
			pieEntries.add(new PieSlices.Entry(category.getName(), actual, weekRow.color() == BudgetColor.RED));
			// グラフへのひとこと（issue 028）：先週の実績も、今週と同じように科目ごとに100円単位で切り上げる
			commentRows.add(new GraphComment.Row(category.getName(), weeklyBudget, actual,
					weekCountOf.getOrDefault(category.getId(), 0L),
					WeeklyAmount.roundUpActual(lastWeekActualOf.getOrDefault(category.getId(), 0L))));

			totalActual += actual;
			if (weeklyBudget != null) {
				totalBudget += weeklyBudget;
				anyBudget = true;
			}
		}
		WeekRow total = row(null, null, anyBudget ? Long.valueOf(totalBudget) : null, totalActual, weekElapsedPermille);

		List<PieSlices.Slice> slices = PieSlices.of(pieEntries);
		long pieTotal = slices.stream().mapToLong(PieSlices.Slice::amount).sum();

		// きょうのひとこと：暦のひとこと + 今週の数字から作る一言（画面に出ている額と同じ数字を使う。設計書 5.12）
		HitokotoView hitokoto = hitokotoService.hitokoto(today, commentRows, anyBudget ? Long.valueOf(totalBudget) : null,
				totalActual);

		// 季節の％（棒の上の「今日（○%）」）と、見込みの文（issue 018）：着地見込み〔予実比較の合計行と同じ値から、同じ式で〕。予算が未設定・0円なら出さない。
		// issue 036 の段階 6-2：見込みの文の 1 行目「季節は ○% 過ぎて、予算は ○% 使いました。」をなくしたので、使った割合（PeriodProgress.usedPercent）は、ここでは求めない（予実比較のカードは使う）
		int elapsedPercent = PeriodProgress.seasonElapsedPercent(season, today);
		// 数え始めの日は、検索を 1 回だけにして、着地見込みと今週の科目のひとことの両方に渡す
		LocalDate countFrom = comparisonService.countingStart(userId, season, today);
		Optional<LandingForecast.Result> landing = LandingForecast.of(seasonTotal.budget(), seasonTotal.actual(), season, today,
				countFrom);

		WeekPickView weekPick = weekPick(rows, seasonComparison, season, today, countFrom);   // 選び方は変えないので、登録順のままの行を渡す（割合が同じなら先の科目。issue 036 の段階 7-3）

		return new TopView(season, seasonTotal.budget(), TopView.SeasonBudgetState.of(seasonTotal.budget()),
				MeterScale.of(seasonTotal.budget(), seasonTotal.actual(), PeriodProgress.seasonElapsedPermille(season, today)),
				week.start(), week.endDate(),
				!categories.isEmpty(), slices, pieTotal, PieSlices.cssStops(slices), shownRows(rows), total, hitokoto,
				season.startDate().getMonthValue(), season.endDateExclusive().minusDays(1).getMonthValue(),
				elapsedPercent, today.getDayOfWeek(),
				landing.map(LandingForecast.Result::amount).orElse(null),
				landing.map(LandingForecast.Result::percentOfBudget).orElse(null),
				landing.map(LandingForecast.Result::overBudget).orElse(false), weekPick);
	}

	/**
	 * 今週の科目のひとこと（issue 020。設計書 5.15）：今週いちばん進んでいる科目（WeekPick）の、季節の見込み。
	 * 見込みは、予実比較の同じ科目の行の予算・実績から、予実比較と同じ式（LandingForecast）で求める。
	 * 同じ科目の行は、選ばれた今週の行が持つ科目の ID で探す（名前でも、並びの番号でも探さない。issue 027）。
	 * 科目が選ばれないとき、選んだ科目の季節の見込みが出ないときは、null（文を出さない）。
	 */
	private static WeekPickView weekPick(List<WeekRow> rows, ComparisonResult seasonComparison, SeasonPeriod season,
			LocalDate today, LocalDate countFrom) {
		List<WeekPick.Candidate> candidates = rows.stream()
				.map(r -> new WeekPick.Candidate(r.categoryName(), r.budget(), r.actual())).toList();
		OptionalInt picked = WeekPick.choose(candidates);
		if (picked.isEmpty()) {
			return null;
		}
		WeekRow pickedRow = rows.get(picked.getAsInt());
		String name = pickedRow.categoryName();
		Optional<ComparisonRow> seasonRow = seasonComparison.rows().stream()
				.filter(r -> pickedRow.categoryId().equals(r.categoryId())).findFirst();
		if (seasonRow.isEmpty()) {
			return null;
		}
		return LandingForecast.of(seasonRow.get().budget(), seasonRow.get().actual(), season, today, countFrom)
				.map(f -> new WeekPickView(name, f.amount(), f.percentOfBudget(), f.overBudget())).orElse(null);
	}

	/**
	 * 画面に出す今週の科目の行（issue 036 の段階 7-3）。出す行をしぼって、並べかえるのは、ここの 1 か所だけ（テンプレートでは並べかえない）。
	 * <ol>
	 * <li>週の予算が 0 円か未設定で、今週の実績も 0 円の科目は出さない（棒もチップもなく、伝えることがないため）。週の予算がある科目は、使っていなくても出す（「使い残し」）</li>
	 * <li>今週の実績（100 円単位に切り上げた額。円グラフの一覧と同じ）の多い順。同じ金額なら、元の並び（科目の登録順）のまま（並べかえは安定）</li>
	 * </ol>
	 */
	private static List<WeekRow> shownRows(List<WeekRow> rows) {
		return rows.stream()
				.filter(r -> (r.budget() != null && r.budget() > 0) || r.actual() > 0)
				.sorted(Comparator.comparingLong(WeekRow::actual).reversed())
				.toList();
	}

	/** 週の予算（未設定なら null）と、切り上げた実績から、1行（科目の行も合計の行も同じ）を作る。 */
	private static WeekRow row(Long categoryId, String name, Long weeklyBudget, long actual, int weekElapsedPermille) {
		Long difference = weeklyBudget == null ? null : weeklyBudget - actual;
		BudgetColor color = BudgetColorJudge.judge(weeklyBudget, actual);
		boolean within = BudgetColorJudge.isWithinBudget(weeklyBudget, actual);
		// 状態のチップ（issue 024）：予算超え・使い残し・予算内は、色と予算内の印（判定済み）から、画面が決める。予算超えのときだけ、金額（実績 − 週の予算）を持つ
		Long overAmount = color == BudgetColor.RED && weeklyBudget != null ? Long.valueOf(actual - weeklyBudget) : null;
		return new WeekRow(categoryId, name, weeklyBudget, actual, difference, color, within,
				MeterScale.of(weeklyBudget, actual, weekElapsedPermille), overAmount);
	}

}
