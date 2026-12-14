package io.github.yutaro081.householdbudget.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * メモの文を、「ふつう」と「数字」（金額・割合）の部品の並びに区切る（issue 065、要件定義書 4.4、設計書 4.5）。
 * 画面は、数字の部品だけを太字にする。画面にもデータベースにも依存しない。
 * <p>
 * メモは Duet（AI）も書くので、文は信用しない入力として扱う。ここでは文を切り分けるだけで、HTML は作らない（出すのは th:text。設計書 7.5）。
 * 部品をつなぐと、元の文と 1 文字も違わない（足す・消す・変えるがない）。
 * <p>
 * 数字の部品：数字（半角・全角。途中の「,」「，」、小数点「.」「．」、「万」を含む）、そのあとの空白 1 つまで（半角の空白か全角の空白だけ。
 * 改行・タブは入れない）、単位（「円」「%」「％」）。符号「-」と「約」は入れない。数字の途中からは探し始めない。
 * 例：「約 3,000 円」は「3,000 円」、「予算の 77%」は「77%」、「1万2,000円」「3万円」「171.8円」「12.5％」はそのまま。
 */
public final class NoteText {

	/**
	 * 数字の部品の決まり。{@code \s} は改行も含むので使わない。
	 * 繰り返し（* +）の中に繰り返しを入れない（長い文でも、すぐ終わる）。前の文字の確かめ（(?<!…)）で、数字の途中から探し始めない。
	 */
	private static final Pattern NUMBER = Pattern.compile(
			"(?<![0-9０-９,，.．万])"          // 数字の途中から始めない
					+ "[0-9０-９][0-9０-９,，]*"   // 数字（途中の , ， を含む）
					+ "(?:[.．][0-9０-９]+)?"      // 小数点からあと
					+ "(?:万[0-9０-９,，]*)?"      // 万と、そのあとの数字（「1万2,000」「3万」）
					+ "[ 　]?"                 // 空白 1 つまで（半角・全角だけ）
					+ "[円%％]");                  // 単位

	private NoteText() {
	}

	/**
	 * 部品 1 つ。
	 *
	 * @param text   部品の文字（空ではない）
	 * @param number 数字の部品（金額・割合）なら true
	 */
	public record Part(String text, boolean number) {
	}

	/** 文を部品に区切る。空の文は、部品なし。 */
	public static List<Part> split(String body) {
		List<Part> parts = new ArrayList<>();
		Matcher matcher = NUMBER.matcher(body);
		int last = 0;
		while (matcher.find()) {
			if (matcher.start() > last) {
				parts.add(new Part(body.substring(last, matcher.start()), false));
			}
			parts.add(new Part(matcher.group(), true));
			last = matcher.end();
		}
		if (last < body.length()) {
			parts.add(new Part(body.substring(last), false));
		}
		return List.copyOf(parts);
	}

}
