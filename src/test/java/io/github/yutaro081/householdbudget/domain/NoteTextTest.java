package io.github.yutaro081.householdbudget.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * メモの文を「ふつう」と「数字」（金額・割合）に区切る決まり（issue 065、設計書 4.5）。
 * 数字の部品は [ ] で囲んで書き、期待する区切り方と比べる（[ ] は、テストの中だけの書き方）。
 * メモは Duet（AI）も書くので、文は信用しない入力として扱う。区切った部品をつなぐと、いつも元の文と同じであること。
 */
class NoteTextTest {

	/** 数字の部品を [ ] で囲んでつなぐ。 */
	private static String marked(String body) {
		return NoteText.split(body).stream()
				.map(part -> part.number() ? "[" + part.text() + "]" : part.text())
				.collect(Collectors.joining());
	}

	/** 部品をそのままつなぐ。 */
	private static String joined(String body) {
		return NoteText.split(body).stream().map(NoteText.Part::text).collect(Collectors.joining());
	}

	// ---- 目立たせるもの ----

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"レシートは1,200円だった|レシートは[1,200円]だった",
			"食費は約 3,000 円の見込み|食費は約 [3,000 円]の見込み",
			"予算の 77%|予算の [77%]",
			"ガソリン 171.8円|ガソリン [171.8円]",
			"家賃は1万2,000円|家賃は[1万2,000円]",
			"お祝いに3万円|お祝いに[3万円]",
			"全角で３００円|全角で[３００円]",
			"全角の割合 12.5％|全角の割合 [12.5％]",
			"全角の記号 １，２００．５円|全角の記号 [１，２００．５円]",
			"全角の空白 3,000　円|全角の空白 [3,000　円]",
			"値引き -500円|値引き -[500円]",
			"3,000-5,000円くらい|3,000-[5,000円]くらい",
			"100円ショップ|[100円]ショップ",
			"10%と20%|[10%]と[20%]",
			"1,200円|[1,200円]",
	})
	void amountsAndPercentagesAreNumbers(String body, String expected) {
		assertThat(marked(body)).isEqualTo(expected);
	}

	// ---- 目立たせないもの ----

	@ParameterizedTest
	@ValueSource(strings = {
			"円だけ",
			"%だけ",
			"¥1,200",
			"1200 yen",
			"2026年12月の予算",
			"数字と単位の間が空白 2 つ 3,000  円",
			"1.2.3%",
	})
	void otherTextIsNotANumber(String body) {
		assertThat(marked(body)).isEqualTo(body);
	}

	/** 数字と単位の間に認める空白は、半角の空白 1 つか、全角の空白 1 つだけ。改行・タブは入れない（\s は使わない） */
	@ParameterizedTest
	@ValueSource(strings = { "3,000\n円", "3,000\r\n円", "3,000\t円", "77\n%" })
	void lineBreaksAndTabsBetweenTheNumberAndTheUnitAreNotAllowed(String body) {
		assertThat(marked(body)).isEqualTo(body);
	}

	@Test
	void lineBreaksAndEmojiAroundNumbersAreKept() {
		assertThat(marked("1行目 500円🍙\n2行目 30%😀")).isEqualTo("1行目 [500円]🍙\n2行目 [30%]😀");
	}

	@Test
	void emptyTextHasNoParts() {
		assertThat(NoteText.split("")).isEmpty();
	}

	@Test
	void partsAreMergedPlainAndNumberInTurn() {
		List<NoteText.Part> parts = NoteText.split("あ1円い2%");
		assertThat(parts).containsExactly(new NoteText.Part("あ", false), new NoteText.Part("1円", true),
				new NoteText.Part("い", false), new NoteText.Part("2%", true));
	}

	// ---- 元の文と同じ（足す・消す・変えるがない） ----

	@ParameterizedTest
	@ValueSource(strings = {
			"",
			"<script>alert(\"1,200円\")</script> & 'x' 77%<b>5円</b>",
			"1行目\r\n2行目\n\n 前後の空白 ",
			"🍙🍙 1,200円 🍙 　 全角の空白",
			"&lt;すでに文字にしたもの&gt; 3%",
			"1,,,,円 1..5% 万円 1万万円",
	})
	void joiningThePartsGivesTheOriginalText(String body) {
		assertThat(joined(body)).isEqualTo(body);
	}

	// ---- 長い文でも、すぐ終わる（正規表現が遅くならない） ----

	@ParameterizedTest
	@ValueSource(strings = { "1", "1,", "1.", "1万", "1 ", "１，", "<&\"'", "9,9.", "%円" })
	void thousandCharactersOfDigitsOrSymbolsFinishQuickly(String unit) {
		String body = unit.repeat(1000 / unit.length());
		assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
			for (int i = 0; i < 100; i++) {
				assertThat(joined(body)).isEqualTo(body);
			}
		});
	}

	@Test
	void aThousandDigitNumberWithAUnitIsOneNumber() {
		String body = "1".repeat(999) + "円";
		assertTimeoutPreemptively(Duration.ofSeconds(1), () -> assertThat(marked(body)).isEqualTo("[" + body + "]"));
	}

}
