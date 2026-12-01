package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.entity.User;
import io.github.yutaro081.householdbudget.repository.UserRepository;
import io.github.yutaro081.householdbudget.security.LoginUser;

/**
 * 予算設定・予実比較の「前の季節」「次の季節」（設計書 2.3、2.4、issue 025 の「季節の移動」）。
 * 画面の両端にあって押しにくかったので、季節の名前のすぐ左右に寄せて、名前と一緒に中央にまとめる。
 * ボタンの言葉は「‹ 前の季節」「次の季節 ›」。ボタンと名前の間は 16px。リンク先（URL）は、今のまま。
 * issue 040 の段階 6：右に「今の季節」と「ほかの季節を選ぶ」（details。中に年と季節を選ぶ欄と「表示」）を並べて、1 行にする。
 * 狭い幅で折り返しても、順が崩れない（HTML の順のまま、CSS で順を入れかえない）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SeasonNavLayoutTest {

	private static final List<String> PATHS = List.of("/budgets", "/comparison");

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UserRepository userRepository;

	private RequestPostProcessor asUser;

	@BeforeEach
	void setUp() {
		Long id = userRepository.save(new User("seasonnav1", "dummy-hash-for-test")).getId();
		asUser = user(new LoginUser(id, "seasonnav1", "x"));
	}

	private String page(String path, String query) throws Exception {
		return mockMvc.perform(get(path + query).with(asUser)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	/** 季節の行（season-nav）の中身。次の「年と季節を選ぶ欄」（form）の前まで */
	private static String nav(String body) {
		int start = body.indexOf("<div class=\"season-nav\">");
		assertThat(start).as("季節の行がある").isPositive();
		int end = body.indexOf("<form", start);
		return body.substring(start, end);
	}

	/** 中央にまとまる並び：「‹ 前の季節」→ 季節の名前（見出し）→「次の季節 ›」。両端に寄せるための、空の入れ物（span）は使わない */
	@Test
	void thePreviousLinkTheNameAndTheNextLinkAreInThatOrder() throws Exception {
		for (String path : PATHS) {
			String nav = nav(page(path, "?year=2026&season=autumn"));

			int previous = nav.indexOf("‹ 前の季節</a>");
			int title = nav.indexOf("<h2 class=\"season-title\">");
			int next = nav.indexOf("次の季節 ›</a>");
			assertThat(previous).as(path).isPositive().isLessThan(title);
			assertThat(title).as(path).isLessThan(next);
			assertThat(nav).as(path + "：両端に寄せるための入れ物は使わない").doesNotContain("season-link");
			assertThat(nav.replaceAll("(?s)<[^>]*>", "").replaceAll("\\s+", " ")).as(path).contains("2026年 秋 （9月〜11月）");
		}
	}

	/** リンク先（URL）は変えない：前の季節・次の季節の、年と季節を含む URL。ボタンの見た目（btn）も今のまま */
	@Test
	void theLinkTargetsAreUnchanged() throws Exception {
		for (String path : PATHS) {
			String nav = nav(page(path, "?year=2026&season=autumn"));

			assertThat(nav).as(path).containsPattern("<a class=\"btn btn-outline-secondary btn-sm\" href=\"" + path + "\\?year=2026&amp;season=summer\">‹ 前の季節</a>");
			assertThat(nav).as(path).containsPattern("<a class=\"btn btn-outline-secondary btn-sm\" href=\"" + path + "\\?year=2026&amp;season=winter\">次の季節 ›</a>");
		}
	}

	/** 範囲の端：2000 年春は「前の季節」を、2100 年冬は「次の季節」を出さない。出さない側に、空の場所を残さない */
	@Test
	void theEndsOfTheRangeShowOnlyOneLinkWithoutEmptyPlaceholders() throws Exception {
		for (String path : PATHS) {
			String first = nav(page(path, "?year=2000&season=spring"));
			String last = nav(page(path, "?year=2100&season=winter"));

			assertThat(first).as(path).doesNotContain("前の季節").contains("次の季節 ›</a>").doesNotContain("season-link");
			assertThat(last).as(path).doesNotContain("次の季節").contains("‹ 前の季節</a>").doesNotContain("season-link");
		}
	}

	// ---- issue 040 の段階 6：季節の移動を 1 行にする（「今の季節」と「ほかの季節を選ぶ」を右に並べる） ----

	/** 季節の行の全体（&lt;div class="season-nav"&gt; から、対応する閉じの &lt;/div&gt; まで） */
	private static String wholeRow(String body) {
		int start = body.indexOf("<div class=\"season-nav\">");
		assertThat(start).as("季節の行がある").isPositive();
		Matcher tag = Pattern.compile("<div\\b|</div>").matcher(body);
		tag.region(start, body.length());
		int depth = 0;
		while (tag.find()) {
			depth += tag.group().equals("</div>") ? -1 : 1;
			if (depth == 0) {
				return body.substring(start, tag.end());
			}
		}
		throw new AssertionError("季節の行の終わりがない");
	}

	/** 1 行の並び：前の季節 → 見出し → 次の季節 → 右の 2 つ（今の季節 → ほかの季節を選ぶ）。全部が同じ行（season-nav）の中。行の外に、ほかの選ぶ欄はない */
	@Test
	void everythingToMoveBetweenSeasonsIsInOneRow() throws Exception {
		for (String path : PATHS) {
			String body = page(path, "?year=2026&season=autumn");
			String row = wholeRow(body);

			assertThat(row).as(path).containsSubsequence("‹ 前の季節</a>", "<h2 class=\"season-title\">", "次の季節 ›</a>",
					"<div class=\"season-others\">", ">今の季節</a>", "<details class=\"season-more\">", "<summary>ほかの季節を選ぶ</summary>",
					"<form method=\"get\"", "class=\"season-select\"", "id=\"season-year\"", "id=\"season-name\"", ">表示</button>", "</form>", "</details>");
			assertThat(body.replace(row, "")).as(path + "：行の外に、選ぶ欄・今の季節はない").doesNotContain("season-select", "season-year", ">今の季節</a>");
		}
	}

	/**
	 * 「ほかの季節を選ぶ」は、閉じた details（open を付けない）。summary は文字だけ（アイコンなし）。選ぶ欄と「表示」は中、「今の季節」と前・次のリンクと見出しは外。
	 * 範囲の端でも出る
	 */
	@Test
	void theSelectFormIsInsideAClosedDetailsAndTheCurrentSeasonLinkIsOutside() throws Exception {
		for (String path : PATHS) {
			for (String query : List.of("?year=2026&season=autumn", "?year=2000&season=spring", "?year=2100&season=winter", "")) {
				String body = page(path, query);
				Matcher m = Pattern.compile("(?s)<details([^>]*class=\"season-more\"[^>]*)>(.*?)</details>").matcher(body);
				assertThat(m.find()).as(path + query + "：details がある").isTrue();
				assertThat(m.group(1)).as("閉じた形で出す").doesNotContain("open");
				String inside = m.group(2);
				assertThat(inside).as(path + query).containsPattern("^\\s*<summary>ほかの季節を選ぶ</summary>\\s*<form ")
						.contains("name=\"year\"", "name=\"season\"", ">表示</button>");
				assertThat(inside).as("「今の季節」、前・次のリンク、見出しは外").doesNotContain("今の季節", "前の季節", "次の季節", "<h2");
				assertThat(m.find()).as("details は 1 つだけ").isFalse();
			}
		}
	}

	/** JavaScript を使わない：選んだだけでは移らず、「表示」（type=submit）で GET を送る */
	@Test
	void theSeasonIsSentByTheShowButtonWithoutJavaScript() throws Exception {
		for (String path : PATHS) {
			String row = wholeRow(page(path, "?year=2026&season=autumn"));

			assertThat(row).as(path).containsPattern("<button type=\"submit\"[^>]*>表示</button>")
					.containsPattern("<form method=\"get\" action=\"" + path + "\"")
					.doesNotContain("<script", "onchange", "onclick", "ontoggle", "data-bs-", "javascript:");
		}
	}

	private static String css() throws Exception {
		return Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css")).replace("\r\n", "\n").replaceAll("(?s)/\\*.*?\\*/", "");
	}

	private static String rule(String css, String selector) {
		Matcher m = Pattern.compile("(?m)^" + Pattern.quote(selector) + "\\s*\\{([^}]*)\\}").matcher(css);
		assertThat(m.find()).as("規則 " + selector + " がある").isTrue();
		return m.group(1);
	}

	/** 中央にまとめる：左右の端に離す（space-between）をやめ、中央（center）に寄せる。ボタンと名前の間は 16px。幅がせまいときは折り返す */
	@Test
	void theRowIsCenteredWithA16pxGapAndWrapsWhenNarrow() throws Exception {
		String nav = rule(css(), ".season-nav");

		assertThat(nav).contains("display: flex", "justify-content: center", "flex-wrap: wrap", "gap: var(--hb-space-4)", "align-items: center");
		assertThat(nav).doesNotContain("space-between");
		assertThat(css()).as("両端に寄せるための最小の幅の規則は、なくした").doesNotContain(".season-nav .season-link");
	}

	/** 折り返しても、前・名前・次の順が崩れない：順を入れかえる指定（order、row-reverse）を使わない。HTML の順がそのまま並ぶ */
	@Test
	void noRuleReordersThePreviousTheNameAndTheNext() throws Exception {
		String css = css();
		String block = css.substring(css.indexOf(".season-nav {"), css.indexOf(".budget-table input"));

		assertThat(block).doesNotContain("order:", "reverse", "float");
	}

	// ---- issue 040 の段階 6：右の 2 つと、「ほかの季節を選ぶ」の CSS。貼り付き方・重なり方は、ブラウザで確かめる ----

	/** CSS の規則（セレクタの並び → 宣言の並び）。@media の中の規則も含む。セレクタは「,」で分けて、1 つずつ */
	private static Map<String, List<String>> declarationsBySelector(String css) {
		Map<String, List<String>> result = new LinkedHashMap<>();
		Matcher block = Pattern.compile("([^{}]+)\\{([^{}]*)\\}").matcher(css);
		while (block.find()) {
			List<String> declarations = Arrays.stream(block.group(2).split(";")).map(String::strip).filter(d -> !d.isEmpty()).toList();
			for (String selector : block.group(1).split(",")) {
				result.computeIfAbsent(selector.strip(), s -> new ArrayList<>()).addAll(declarations);
			}
		}
		return result;
	}

	/**
	 * 見張り：ヘッダーの「設定」の見た目が変わらないこと（issue 040 の段階 6 で、規則を季節の「ほかの季節を選ぶ」と共有したため）。
	 * .menu-group を含む全部の規則を、セレクタごとの宣言にして、共有する前の値とそのまま比べる。足しても、消しても、変えても落ちる
	 */
	@Test
	void theLookOfTheSettingsMenuOfTheHeaderIsUnchanged() throws Exception {
		Map<String, List<String>> expected = new LinkedHashMap<>();
		expected.put(".menu-group", List.of("position: relative"));
		expected.put(".menu-group summary", List.of("display: inline-flex", "align-items: center", "gap: 6px", "min-height: 44px",
				"padding: 0 8px", "border-radius: 10px", "color: var(--hb-text-sub)", "list-style: none", "cursor: pointer"));
		expected.put(".menu-group summary::-webkit-details-marker", List.of("display: none"));
		expected.put(".menu-group summary::after", List.of("content: \"\"", "width: 6px", "height: 6px", "margin: -3px 0 0 2px",
				"border-right: 1.5px solid currentColor", "border-bottom: 1.5px solid currentColor", "transform: rotate(45deg)"));
		expected.put(".menu-group[open] summary::after", List.of("margin-top: 3px", "transform: rotate(-135deg)"));
		expected.put(".menu-group summary svg", List.of("flex: none"));
		expected.put(".menu-group summary:hover", List.of("color: var(--hb-teal-text)"));
		expected.put(".menu-group summary:focus-visible", List.of("outline: 2px solid var(--hb-teal-button)", "outline-offset: -2px"));
		expected.put(".menu-group summary[aria-current=\"true\"]",
				List.of("background-color: var(--hb-teal-pale)", "color: var(--hb-teal-text)", "font-weight: 700"));
		expected.put(".menu-group-items", List.of("position: absolute", "top: 100%", "left: 0", "z-index: 10", "display: flex",
				"flex-direction: column", "gap: 2px", "min-width: 100%", "margin-top: 4px", "padding: 4px",
				"background-color: var(--hb-input-bg)", "border: 1px solid var(--hb-line)", "border-radius: 10px", "white-space: nowrap"));

		Map<String, List<String>> actual = declarationsBySelector(css());
		actual.keySet().removeIf(selector -> !selector.contains(".menu-group"));

		assertThat(actual).isEqualTo(expected);
	}

	/**
	 * summary と開いた箱の規則は、「設定」と共有する（セレクタを並べて書く）。アイコンと「今の画面」の印は、ヘッダーだけ。
	 * issue 037 の段階 1：取引一覧の行の「操作」のメニューが、3 つ目として並ぶことがある（その確かめは TransactionRowMenuTest）
	 */
	@Test
	void theSeasonDetailsSharesTheRulesOfTheSettingsMenu() throws Exception {
		String css = css();

		for (String[] pair : new String[][] {
				{ ".menu-group", ".season-more" },
				{ ".menu-group summary", ".season-more summary" },
				{ ".menu-group summary::-webkit-details-marker", ".season-more summary::-webkit-details-marker" },
				{ ".menu-group summary::after", ".season-more summary::after" },
				{ ".menu-group[open] summary::after", ".season-more[open] summary::after" },
				{ ".menu-group summary:hover", ".season-more summary:hover" },
				{ ".menu-group summary:focus-visible", ".season-more summary:focus-visible" },
				{ ".menu-group-items", ".season-select" } }) {
			assertThat(css).as(pair[1] + " は " + pair[0] + " と同じ規則")
					.containsPattern("(?m)^" + Pattern.quote(pair[0]) + ",\\n" + Pattern.quote(pair[1]) + "(,\\n[^,{]+)?\\s*\\{");
		}
		assertThat(css).doesNotContain(".season-more summary svg", ".season-more summary[aria-current");
	}

	/**
	 * 開いた箱だけの指定：重なりの順は、予算の下の帯より上、ヘッダーより下。間は余白の変数。共有の規則より強い指定（.season-more .season-select）なので、
	 * 書く順に頼らない
	 */
	@Test
	void theOpenBoxIsAboveTheBudgetBarAndBelowTheHeader() throws Exception {
		String css = css();
		String box = rule(css, ".season-more .season-select");

		assertThat(box).contains("gap: var(--hb-space-2)", "padding: var(--hb-space-3)");
		int boxZ = zIndex(box);
		assertThat(boxZ).as("下の帯より上").isGreaterThan(zIndex(rule(css, ".budget-bar")));
		assertThat(boxZ).as("ヘッダーより下").isLessThan(zIndex(rule(css, ".app-header")));
	}

	private static int zIndex(String rule) {
		Matcher m = Pattern.compile("z-index:\\s*(\\d+)").matcher(rule);
		assertThat(m.find()).as("z-index がある").isTrue();
		return Integer.parseInt(m.group(1));
	}

	/** 右の 2 つはまとまり（折り返すときも一緒に、中央に）。間は余白の変数で、幅の数・折り返す幅の @media は書かない。年と季節の言葉の幅はそろえる（em） */
	@Test
	void theTwoItemsOnTheRightWrapTogetherWithSpaceVariables() throws Exception {
		String css = css();
		String others = rule(css, ".season-others");

		assertThat(others).contains("display: flex", "flex-wrap: wrap", "justify-content: center", "align-items: center", "gap: var(--hb-space-3)");
		assertThat(others).doesNotContainPattern("[0-9](px|%|rem)");
		assertThat(rule(css, ".season-field")).contains("display: flex", "align-items: center", "gap: var(--hb-space-2)");
		assertThat(rule(css, ".season-field .form-label")).contains("min-width: 2em");
	}
}
