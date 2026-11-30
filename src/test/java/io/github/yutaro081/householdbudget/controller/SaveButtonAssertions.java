package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 画面の下の帯の「保存」（取引の登録・編集と、予算設定。設計書 2.3、issue 040 の段階 6-2）の確認用の部品。画面の HTML の文字列を読むだけ。
 * 2 つの帯の保存は同じ見た目にする決まりなので、同じ形をここで 1 回だけ書く。
 */
final class SaveButtonAssertions {

	/** 帯の保存の全体（SVG の中のタグの間の改行は、詰めた形）：チェックのアイコン（18px、線の太さ 2.4、飾り）→「保存」 */
	private static final String EXPECTED = "<button type=\"submit\" class=\"btn btn-primary\">"
			+ "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-linecap=\"round\" stroke-linejoin=\"round\" aria-hidden=\"true\""
			+ " focusable=\"false\" width=\"18\" height=\"18\" stroke-width=\"2.4\"><path d=\"M5 12l5 5 9-10\"></path></svg>保存</button>";

	private static final Pattern BUTTON = Pattern.compile("(?s)<button type=\"submit\"[^>]*>(?:(?!</button>).)*保存\\s*</button>");

	private SaveButtonAssertions() {
	}

	/** body の中の帯（barStart の位置から後ろ）の最初の送信ボタン「保存」が、アイコン付きの形で、ボタンとアイコン・アイコンと文字の間に空白がない */
	static void assertBarSaveHasTheCheckIcon(String body, String barStart) {
		int bar = body.indexOf(barStart);
		assertThat(bar).as("帯がある").isPositive();
		Matcher m = BUTTON.matcher(body);
		assertThat(m.find(bar)).as("帯の保存がある").isTrue();
		String button = m.group();
		assertThat(button).contains("btn-primary\"><svg ").endsWith("</svg>保存</button>");
		assertThat(button.replaceAll(">\\s+<", "><")).isEqualTo(EXPECTED);
		assertThat(m.find()).as("帯の保存は 1 つだけ").isFalse();
	}
}
