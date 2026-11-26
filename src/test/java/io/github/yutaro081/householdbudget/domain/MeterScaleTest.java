package io.github.yutaro081.householdbudget.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.yutaro081.householdbudget.domain.MeterScale.Meter;

/**
 * メーターの縮尺の単体テスト（設計書 2.3「メーターの見た目」、5.11、issue 020）。
 * 予算（100％）を、棒全体の 70％（700）の位置に置く。棒の右端は約 143％。この 70％ は、MeterScale だけで決める。
 * すべて 1000分率の整数（切り捨て）。Spring もデータベースも使わない。
 */
class MeterScaleTest {

	@Test
	void theBudgetIsAt70PercentOfTheBar() {
		assertThat(MeterScale.BUDGET_PERMILLE).isEqualTo(700);
		assertThat(MeterScale.of(2_400L, 0, 0).budgetPermille()).isEqualTo(700);
	}

	/**
	 * 棒は 1 本（issue 036）。長さ ＝ 実績 × 700 ÷ 予算（切り捨て）で、右端の 1000 で止まる。超えたら（over）、棒の全体が赤。
	 * 予算 2,400 円：実績 1,200（50％）→ 棒の 35％。超えていない
	 */
	@ParameterizedTest(name = "予算 {0}・実績 {1} → 棒の長さ {2}、超えた {3}")
	@CsvSource({
			"2400,    0,     0,    false",
			"2400,    1200,  350,  false",
			"2400,    2399,  699,  false",
			"2400,    2400,  700,  false",     // ちょうど予算：超えていない
			"2400,    3000,  875,  true",      // 125％ → 875。棒の全体が赤
			"2400,    3600,  1000, true",      // 150％ → 1050 → 右端の 1000 で止まる
			"2400,    24000, 1000, true"       // 10 倍でも、右端で止まる
	})
	void theBarIsOneLengthAndStopsAtTheRightEnd(long budget, long actual, int bar, boolean over) {
		Meter m = MeterScale.of(budget, actual, 0);

		assertThat(m.barPermille()).isEqualTo(bar);
		assertThat(m.over()).isEqualTo(over);
	}

	/** 1 円超えただけなら、棒の長さは予算の位置（700）のまま。超えたことは、棒の全体の赤で分かる（issue 036） */
	@Test
	void justOverTheBudgetKeepsTheLengthAtTheBudgetButTurnsRed() {
		Meter m = MeterScale.of(2_400L, 2_401, 0);

		assertThat(m.barPermille()).isEqualTo(700);
		assertThat(m.over()).isTrue();
	}

	@Test
	void overIsTrueOnlyWhenTheActualExceedsTheBudget() {
		assertThat(MeterScale.of(2_400L, 2_400, 0).over()).isFalse();
		assertThat(MeterScale.of(2_400L, 2_401, 0).over()).as("1 円超えただけでも、超えている（赤い部分の長さは 0 に近くても出す）").isTrue();
		assertThat(MeterScale.of(2_400L, 100, 0).over()).isFalse();
	}

	/** 143％ を超えたら（実績 × 700 ＞ 予算 × 1000）、「+○%」。○ ＝ （実績 − 予算）÷ 予算の四捨五入 */
	@ParameterizedTest(name = "予算 {0}・実績 {1} → +{2}%")
	@CsvSource({ "7000, 10001, 43", "2400, 3600, 50", "2400, 4800, 100", "10000, 25000, 150" })
	void overflowPercentIsShownOnlyOnceTheBarIsCapped(long budget, long actual, int percent) {
		assertThat(MeterScale.of(budget, actual, 0).overflowPercent()).isEqualTo(percent);
	}

	@ParameterizedTest(name = "予算 {0}・実績 {1} → 「+○%」なし")
	@CsvSource({ "10000, 0", "10000, 5000", "10000, 10000", "10000, 10000", "7000, 10000", "2400, 3000" })
	void noOverflowPercentWhileTheBarFits(long budget, long actual) {
		assertThat(MeterScale.of(budget, actual, 0).overflowPercent()).isNull();
	}

	/** 「今日」の線も同じ縮尺：日が進んだ割合（1000分率）× 0.7。季節の 79％ が過ぎた日（791）は、約 55％ */
	@ParameterizedTest(name = "日の進み {0} → 今日の線 {1}")
	@CsvSource({ "0, 0", "142, 99", "758, 530", "791, 553", "1000, 700" })
	void theTodayLineUsesTheSameScale(int elapsed, int expected) {
		assertThat(MeterScale.of(2_400L, 0, elapsed).todayPermille()).isEqualTo(expected);
	}

	/** 季節の最終日など、日が進んだ割合が 100％ のとき、「今日」の線は予算の線と同じ位置（700）になる。文字が重ならないことは、名前を上下に分けて保つ（HTML のテスト） */
	@Test
	void onTheLastDayTheTodayLineIsAtTheBudgetPosition() {
		Meter m = MeterScale.of(2_400L, 1_000, 1000);

		assertThat(m.todayPermille()).isEqualTo(m.budgetPermille()).isEqualTo(700);
	}

	@Test
	void anUnsetBudgetGivesAnEmptyMeter() {
		Meter m = MeterScale.of(null, 5_000, 500);

		assertThat(m.barPermille()).isZero();
		assertThat(m.over()).isFalse();
		assertThat(m.overflowPercent()).isNull();
	}

	/** 予算 0 円：実績がなければ空。あれば、使った分は全部が予算超えなので、棒の全体（左端から右端まで）を赤にする（割合が決められないので「+○%」は出さない。棒を出さなくするのは、issue 036 の段階 2） */
	@Test
	void aZeroBudgetMakesTheWholeBarRedWhenThereIsSpending() {
		Meter none = MeterScale.of(0L, 0, 0);
		Meter some = MeterScale.of(0L, 500, 0);

		assertThat(none.barPermille()).isZero();
		assertThat(none.over()).isFalse();
		assertThat(some.barPermille()).as("左端から右端まで").isEqualTo(1000);
		assertThat(some.over()).isTrue();
		assertThat(some.overflowPercent()).isNull();
	}

	/** 棒を出すかは、ここの 1 か所で決める（issue 036 の段階 2）：予算が 0 円より大きいときだけ。未設定・0 円は、使っていても出さない */
	@Test
	void theMeterIsShownOnlyWhenTheBudgetIsAboveZero() {
		assertThat(MeterScale.of(null, 500, 0).shown()).as("未設定").isFalse();
		assertThat(MeterScale.of(0L, 0, 0).shown()).as("0 円・使っていない").isFalse();
		assertThat(MeterScale.of(0L, 500, 0).shown()).as("0 円・使っている").isFalse();
		assertThat(MeterScale.of(1L, 0, 0).shown()).as("1 円・使っていない").isTrue();
		assertThat(MeterScale.of(2_400L, 3_600, 0).shown()).as("超えていても出す").isTrue();
	}

	@Test
	void hugeAmountsDoNotOverflow() {
		Meter m = MeterScale.of(3_000_000L, 700_000_000_000L, 1000);

		assertThat(m.barPermille()).isEqualTo(1000);
		assertThat(m.over()).isTrue();
		assertThat(m.overflowPercent()).isEqualTo(23_333_233);
	}

	/** 「+○%」の計算は long。実績が int の上限（約 21 億）を超える大きな額でも、あふれずに正しい％になる */
	@Test
	void overflowPercentIsCalculatedInLongForAmountsBeyondTheIntRange() {
		Meter m = MeterScale.of(1_000_000L, 3_000_000_000L, 1000);

		assertThat(m.overflowPercent()).isEqualTo(299_900);
	}
}
