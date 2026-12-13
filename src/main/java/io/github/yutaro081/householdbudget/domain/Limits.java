package io.github.yutaro081.householdbudget.domain;

/**
 * 上限の数（設計書 5.4、5.7、P11、要件定義書 5章 R14）。画面にもデータベースにも依存しない定数だけを持つ。
 */
public final class Limits {

	/**
	 * 科目・取引先・支払方法の、1人あたりの個数の上限（それぞれ256個まで）。
	 * 予算設定画面は、行を Spring の標準で256行までしか受け取れない（BudgetForm.rows）。
	 * 科目が257個以上あると、普通に使っていても予算を保存できなくなるため、その行数と同じ256個までにした。
	 * 予算の画面で受け取れる行の数は、標準の256のまま変えない（BudgetControllerTest で、256行は保存でき、257行は400になることを確かめている）。
	 */
	public static final int MAX_MASTERS_PER_USER = 256;

	/**
	 * ふり返りのメモの、1人・1季節あたりの件数の上限（256件まで。issue 052、要件定義書 4.4、設計書 6.2）。
	 * 保存のたびに 1 件ずつ足す決まりなので、くり返し保存しても増え続けないようにする。数は、科目などと同じにした。
	 */
	public static final int MAX_NOTES_PER_SEASON = 256;

	/**
	 * 今週のメモの、1人・1週あたりの件数の上限（64件まで。issue 054、要件定義書 4.5、設計書 6.2）。
	 * ふり返りのメモと同じく、くり返し保存しても増え続けないようにする。週は季節より短いので、少なくした。
	 */
	public static final int MAX_NOTES_PER_WEEK = 64;

	private Limits() {
	}

}
