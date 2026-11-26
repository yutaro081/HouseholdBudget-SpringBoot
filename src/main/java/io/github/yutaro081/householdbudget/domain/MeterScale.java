package io.github.yutaro081.householdbudget.domain;

/**
 * メーターの縮尺（設計書 2.3「メーターの見た目」、5.11、issue 020）。
 * <b>予算（100％）を、棒全体の 70％（700）の位置に置く</b>。棒の右端は約 143％（100 ÷ 0.7）。
 * トップの季節のメーター、今週の合計・科目ごとのメーター、予実比較のカードの、すべてのメーターが、この 1 か所の数字を使う（CSS・テンプレートに 70 を書かない）。
 * 整数（long）だけで計算する。長さ・位置は 1000分率（0〜1000。切り捨て）。画面は「整数部.小数1桁%」にして style 属性に入れる。
 * <ul>
 * <li>棒：1 本で、長さは {@code barPermille}（左端から。右端の 1000 で止まる）。予算を超えたら（{@code over}）、棒の全体が赤（issue 036。それまでは超えた部分だけ赤だった）。予算が 0 円で使ったときは、長さ 1000 の赤。</li>
 * <li>実績 × 700 が 予算 × 1000 を超えたら、棒は右端（1000）で止まり、棒の右に「+○%」（予算を超えた割合）を出す。</li>
 * <li>「今日」の線も同じ縮尺（日が進んだ割合 × 0.7）。</li>
 * <li>メーターを出すのは、予算が 0 円より大きいときだけ（{@code shown}。未設定・0 円は出さない。issue 036 の段階 2）。</li>
 * </ul>
 */
public final class MeterScale {

	/** 予算（100％）の位置（棒全体の 1000分率）。この数字は、ここだけで決める */
	public static final int BUDGET_PERMILLE = 700;

	private static final int FULL = 1000;

	private MeterScale() {
	}

	/**
	 * 1 つのメーターの、画面に渡す値。
	 *
	 * @param budgetPermille  予算の線（と「予算」の文字）の位置 ＝ {@link #BUDGET_PERMILLE}
	 * @param barPermille     棒の長さ（左端から。実績 × 700 ÷ 予算の切り捨て。右端の 1000 を超えない）。テンプレートは足し算をせず、この値をそのまま幅にする
	 * @param over            実績が予算を超えているか（1 円でも超えたら true。棒の全体を赤にする）
	 * @param todayPermille   「今日」の線の位置
	 * @param overflowPercent 棒が右端で止まったとき（約 143％ を超えたとき）の「+○%」（（実績 − 予算）÷ 予算の四捨五入）。止まっていない、または予算が 0 円のときは null
	 * @param shown           メーターを出すか（予算が 0 円より大きいときだけ true。未設定・0 円は、使っていても出さない。issue 036 の段階 2）。
	 *                        この判定は、ここの 1 か所だけで決める。季節・今週の合計・今週の科目のどれも、部品 fragments/meter がこの値を見る（テンプレートに式を書かない）
	 */
	public record Meter(int budgetPermille, int barPermille, boolean over, int todayPermille, Integer overflowPercent,
			boolean shown) {
	}

	/**
	 * @param budget          予算（円）。未設定なら null（空のメーター。画面はメーターを出さない）
	 * @param actual          実績（円）
	 * @param elapsedPermille 日が進んだ割合（1000分率。0〜1000）
	 * @throws ArithmeticException あふれたとき
	 */
	public static Meter of(Long budget, long actual, int elapsedPermille) {
		int today = (int) ((long) elapsedPermille * BUDGET_PERMILLE / FULL);
		if (budget == null) {
			return new Meter(BUDGET_PERMILLE, 0, false, today, null, false);
		}
		if (budget == 0) {
			// 予算 0 円：画面には出さない（shown = false。issue 036 の段階 2）。値は、使っていれば長さ 1000 の赤（使った分は全部が予算超え。割合が決められないので「+○%」なし）、使っていなければ空
			return actual > 0
					? new Meter(BUDGET_PERMILLE, FULL, true, today, null, false)
					: new Meter(BUDGET_PERMILLE, 0, false, today, null, false);
		}
		long scaled = Math.multiplyExact(actual, (long) BUDGET_PERMILLE) / budget;     // 実績 × 700 ÷ 予算
		boolean over = actual > budget;
		int bar = (int) Math.min(scaled, FULL);                                          // 右端の 1000 で止める
		boolean capped = Math.multiplyExact(actual, (long) BUDGET_PERMILLE) > Math.multiplyExact(budget, (long) FULL);
		Integer overflow = capped ? PeriodProgress.roundedPercent(actual - budget, budget) : null;
		return new Meter(BUDGET_PERMILLE, bar, over, today, overflow, true);
	}
}
