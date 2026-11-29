package io.github.yutaro081.householdbudget.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import io.github.yutaro081.householdbudget.domain.MeterScale;
import io.github.yutaro081.householdbudget.domain.PieSlices;
import io.github.yutaro081.householdbudget.domain.SeasonPeriod;

/**
 * トップの画面全体の表示データ（設計書 4.7、5.11）。
 * 画面が読む値は、すべてこの中に入れて渡す（open-in-view=false。実行計画書 ルール8）。
 * 長さ・位置は、1000分率の整数（0〜1000。500 なら 50.0％）。画面で「整数部.小数1桁%」にして、style 属性に入れる。
 * <p>
 * issue 036 の段階 5-2 で、画面が読まなくなった値を消した：seasonActual（使った額）・seasonRemaining（残り）〔季節のカードの左のまとまりをなくしたため〕、
 * today・seasonDaysLeft〔「今日は ○月○日（季節の終わりまで、あと ○ 日）」をなくしたため〕。段階 6-2 で seasonUsedPercent〔見込みの文の 1 行目「予算は ○% 使いました」をなくしたため〕。
 *
 * @param season              今日が属する季節（季節のメーターの季節。週の予算の元の季節）
 * @param seasonBudget        今の季節の予算の合計（予実比較の合計行と同じ）。全科目が未設定なら null。季節のメーターの「予算 ○円」に出す
 * @param seasonBudgetState   季節の予算の状態（未設定・0 円・それ以外）。見出しのカードの右に、メーター・0 円の文・未設定の文のどれを出すかを決める（issue 036 の段階 5-2。テンプレートでは数字を比べない）
 * @param seasonMeter         季節のメーターの値（棒、予算の線、「今日」の線、「+○%」。縮尺は MeterScale。issue 020）
 * @param weekStart           今週の開始日（日曜）
 * @param weekEnd             今週の最後の日（土曜）
 * @param hasCategories       科目が1つでもあるか。ないときは、画面は案内だけを出す
 * @param slices              円グラフの並び（使った科目だけ。7科目以上は上位5科目＋その他）。今週の取引がなければ空
 * @param pieTotal            円の真ん中に出す今週の合計（切り上げた額の和）
 * @param pieStops            conic-gradient の中身（数字と固定の文字だけ。{@link PieSlices#cssStops}）。円がなければ空
 * @param rows                画面に出す今週の科目の行。今週の実績（100 円単位に切り上げた額）の多い順（同じなら科目の登録順）。週の予算が 0 円か未設定で、今週の実績が 0 円の科目は含まない（issue 036 の段階 7-3。並べかえとしぼりこみは TopService の 1 か所）
 * @param total               合計の行。科目が0件のときも値は作るが、画面は出さない
 * @param hitokoto            きょうのひとこと（暦のひとこと、グラフへのひとこと。設計書 5.12）
 * @param seasonFirstMonth    今の季節の最初の月（秋＝9、冬＝12）。見出し「（9月〜11月）」
 * @param seasonLastMonth     今の季節の最後の月（秋＝11、冬＝2）
 * @param seasonElapsedPercent 季節の何％まで日が進んだか（四捨五入）。棒の上の「今日（○%）」
 * @param todayDayOfWeek      今日の曜日。今週の合計のメーターの「今日（水）」に出す（issue 036 の段階 7、案 A）。画面は、円グラフの期間と同じく {@code value}〔月曜＝1、日曜＝7〕で weekday.N を引く。
 *                            （段階 7 で、「点線は『今日』（週の ○ 日目）」とともに weekDayNumber〔日曜＝1〕をなくした。日曜＝1 の数で weekday.N を引くと、曜日がずれるため、値も分けた）
 * @param landingAmount      着地見込みの額（円。100 円単位。予算が未設定・0 円なら null）〔issue 018。issue 017 のペースの一言のキー `paceKey` を置きかえた〕
 * @param landingPercent     着地見込みの、予算に対する％（なければ null）
 * @param landingOverBudget  着地見込みの額が予算を超えるか（今週のひとこと・予実比較の「見込みとの差」の赤と同じ決まり）。画面は、true のときだけ「予算の ○%」を赤にする（テンプレートでは計算しない）。見込みがなければ false
 * @param weekPick           今週の科目のひとこと（今週いちばん進んでいる科目と、その季節の見込み。出さないときは null。issue 020）
 */
public record TopView(SeasonPeriod season, Long seasonBudget, SeasonBudgetState seasonBudgetState,
		MeterScale.Meter seasonMeter, LocalDate weekStart, LocalDate weekEnd,
		boolean hasCategories, List<PieSlices.Slice> slices, long pieTotal, String pieStops,
		List<WeekRow> rows, WeekRow total, HitokotoView hitokoto, int seasonFirstMonth,
		int seasonLastMonth, int seasonElapsedPercent, DayOfWeek todayDayOfWeek,
		Long landingAmount, Integer landingPercent, boolean landingOverBudget, WeekPickView weekPick) {

	/**
	 * 季節の予算の状態（issue 036 の段階 5-2）。分かれ道は、ここの 1 か所（{@link #of}）で決める。
	 * 画面は、この名前を見て、見出しのカードの右に出すもの（メーター・0 円の文・未設定の文）を選ぶだけ（テンプレートでは数字を比べない。段階 2 の「棒を出すか」と同じ考え方）。
	 */
	public enum SeasonBudgetState {
		/** 予算の行が 1 つもない（「今の季節の予算がまだありません。」） */
		UNSET,
		/** 予算の合計が 0 円（「今の季節の予算が 0 円です。」。棒も見込みの文も出さない） */
		ZERO,
		/** 予算の合計が 0 円より大きい（季節のメーターと見込みの文を出す） */
		SET;

		/** @param budget 季節の予算の合計。未設定なら null */
		public static SeasonBudgetState of(Long budget) {
			if (budget == null) {
				return UNSET;
			}
			return budget > 0 ? SET : ZERO;
		}
	}
}
