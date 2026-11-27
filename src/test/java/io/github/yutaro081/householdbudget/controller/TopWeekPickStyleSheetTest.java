package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 「今週の科目のひとこと」の見せ方の CSS（設計書 5.15、issue 020）のテスト。
 * 文全体は、上の季節のカードの文の 2 行目（.top-season-pace）と同じ：16px・本文の色・太字にしない（issue 036 の段階 6。それまでは濃いターコイズの太字）。
 * 「予算の ○%」の部分だけ、予算を超えるときに赤（予算超過の色 #c62828。予実比較の「見込みとの差」の赤と同じ）。
 */
class TopWeekPickStyleSheetTest {

	private static String css() throws Exception {
		String css = Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css"));
		return css.replaceAll("(?s)/\\*.*?\\*/", "");
	}

	private static String rule(String css, String selector) {
		Matcher m = Pattern.compile("(?m)^" + Pattern.quote(selector) + "\\s*\\{([^}]*)\\}").matcher(css);
		assertThat(m.find()).as("規則 " + selector + " がある").isTrue();
		return m.group(1);
	}

	@Test
	void theSentenceIsBodyTextWithoutBoldLikeTheSecondLineOfTheSeasonSentence() throws Exception {
		String css = css();
		String pick = rule(css, ".top-week-pick");
		String season = rule(css, ".top-season-pace");

		assertThat(pick).contains("color: var(--hb-text)", "font-size: var(--hb-font-size-body)", "font-weight: 400").doesNotContain("--hb-teal-text", "font-weight: 700");
		assertThat(season).as("上の季節のカードの文（2 行目）と、同じ色・大きさ・太さ").contains("color: var(--hb-text)", "font-size: var(--hb-font-size-body)", "font-weight: 400");
	}

	@Test
	void onlyThePercentPartTurnsRed() throws Exception {
		assertThat(rule(css(), ".top-week-pick-over")).contains("color: var(--hb-over)");
	}
}
