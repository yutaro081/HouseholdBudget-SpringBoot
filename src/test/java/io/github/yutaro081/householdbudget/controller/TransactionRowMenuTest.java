package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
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

import io.github.yutaro081.householdbudget.entity.Category;
import io.github.yutaro081.householdbudget.entity.PaymentMethod;
import io.github.yutaro081.householdbudget.entity.Transaction;
import io.github.yutaro081.householdbudget.entity.User;
import io.github.yutaro081.householdbudget.entity.Vendor;
import io.github.yutaro081.householdbudget.repository.CategoryRepository;
import io.github.yutaro081.householdbudget.repository.PaymentMethodRepository;
import io.github.yutaro081.householdbudget.repository.TransactionRepository;
import io.github.yutaro081.householdbudget.repository.UserRepository;
import io.github.yutaro081.householdbudget.repository.VendorRepository;
import io.github.yutaro081.householdbudget.security.LoginUser;
import jakarta.persistence.EntityManager;

/**
 * 取引一覧の行の「操作」のメニュー（設計書 2.3「操作のメニュー」、issue 037 の段階 1）。
 * 行ごとに閉じた details を 1 つ。summary は「操作」。開くと、すぐ下に白い箱を重ねて、編集・複写・削除を縦に並べる。
 * 箱は、表のカード（横スクロールの囲み）ではなく、ページ全体を基準に置く（M1）。カードに切られないことは、本人がブラウザで確かめる。
 * 中の 3 つの言葉・title・アイコン・削除の確認と CSRF は TransactionRowActionsTest。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TransactionRowMenuTest {

	private static final String OPEN_TAG = "<details class=\"row-menu\" name=\"row-menu\">";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private CategoryRepository categoryRepository;
	@Autowired
	private VendorRepository vendorRepository;
	@Autowired
	private PaymentMethodRepository paymentMethodRepository;
	@Autowired
	private TransactionRepository transactionRepository;
	@Autowired
	private EntityManager entityManager;

	private Long userId;
	private Category category;
	private Vendor vendor;
	private PaymentMethod payment;
	private RequestPostProcessor asUser;

	@BeforeEach
	void setUp() {
		userId = userRepository.save(new User("rowmenu1", "dummy-hash-for-test")).getId();
		category = categoryRepository.save(new Category(userId, "食費"));
		vendor = vendorRepository.save(new Vendor(userId, "コンビニ"));
		payment = paymentMethodRepository.save(new PaymentMethod(userId, "現金"));
		asUser = user(new LoginUser(userId, "rowmenu1", "x"));
	}

	/** 2 か月に 3 件（10 月に 2 件、11 月に 1 件）を登録して、一覧の main を返す */
	private String listOfThree() throws Exception {
		transactionRepository.save(new Transaction(userId, LocalDate.of(2026, 10, 19), 100, category, null, vendor, payment));
		transactionRepository.save(new Transaction(userId, LocalDate.of(2026, 10, 20), 200, category, "昼食", vendor, payment));
		transactionRepository.save(new Transaction(userId, LocalDate.of(2026, 11, 2), 300, category, null, vendor, payment));
		entityManager.flush();
		entityManager.clear();
		String body = mockMvc.perform(get("/transactions").with(asUser)).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
		return body.substring(body.indexOf("<main"), body.indexOf("</main>"));
	}

	/** 取引の行（td が 7 つの行）の、7 つ目の td の中身 */
	private static List<String> actionCells(String main) {
		Matcher rows = Pattern.compile("(?s)<tr[^>]*>(.*?)</tr>").matcher(main);
		List<String> cells = new ArrayList<>();
		while (rows.find()) {
			Matcher td = Pattern.compile("(?s)<td[^>]*>(.*?)</td>").matcher(rows.group(1));
			List<String> texts = new ArrayList<>();
			while (td.find()) {
				texts.add(td.group(1));
			}
			if (texts.size() == 7) {
				cells.add(texts.get(6));
			}
		}
		return cells;
	}

	private static int count(String text, String part) {
		return text.split(Pattern.quote(part), -1).length - 1;
	}

	// ---- HTML ----

	/** 取引の行ごとに、閉じた details が 1 つ（同じ name で、1 つ開くとほかが閉じる）。月の見出しの行にはない */
	@Test
	void eachTransactionRowHasOneClosedMenuAndTheMonthRowsHaveNone() throws Exception {
		String main = listOfThree();

		assertThat(count(main, OPEN_TAG)).as("取引の行の数と同じ").isEqualTo(3);
		assertThat(count(main, "<details")).as("一覧の中のメニューは、行の 3 つだけ").isEqualTo(3);
		assertThat(main).as("閉じた形で出す").doesNotContainPattern("<details[^>]*\\bopen\\b");
		List<String> cells = actionCells(main);
		assertThat(cells).hasSize(3).allSatisfy(cell -> assertThat(count(cell, OPEN_TAG)).isEqualTo(1));
		Matcher monthRow = Pattern.compile("(?s)<tr class=\"month-row\">(.*?)</tr>").matcher(main);
		int months = 0;
		while (monthRow.find()) {
			months++;
			assertThat(monthRow.group(1)).as("月の見出しの行").doesNotContain("<details", "row-menu");
		}
		assertThat(months).isEqualTo(2);
	}

	/** 中の並び：summary（文字は「操作」だけ。アイコンなし）→ 右寄せの入れ物 → 箱 → 編集・複写・削除のフォーム。マスの中は、メニューだけ */
	@Test
	void theMenuIsTheSummaryThenARightAlignedPlaceHoldingTheBox() throws Exception {
		for (String cell : actionCells(listOfThree())) {
			assertThat(cell).containsPattern("^\\s*" + Pattern.quote(OPEN_TAG)
					+ "\\s*<summary>操作</summary>\\s*<div class=\"row-menu-place\">\\s*<div class=\"row-menu-items\">\\s*<a ");
			assertThat(cell).containsPattern("(?s)<div class=\"row-menu-items\">\\s*<a [^>]*/edit\">.*?</a>\\s*<a [^>]*copyFrom=\\d+\">.*?</a>\\s*<form [^>]*>.*?</form>"
					+ "\\s*</div>\\s*</div>\\s*</details>\\s*$");
		}
	}

	/** JavaScript を使わない（開閉は details に任せる）。矢印キーの JavaScript が要る role="menu" は付けない。Bootstrap の JavaScript の印もない */
	@Test
	void theMenuUsesNoScriptAndNoMenuRole() throws Exception {
		for (String cell : actionCells(listOfThree())) {
			assertThat(cell).doesNotContain("role=", "<script", "onclick", "ontoggle", "onsubmit", "data-bs-", "javascript:", "tabindex", "aria-haspopup");
		}
	}

	// ---- CSS ----

	private static String css() throws Exception {
		return Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css")).replace("\r\n", "\n").replaceAll("(?s)/\\*.*?\\*/", "");
	}

	/** CSS の規則（セレクタ → 宣言の並び）。セレクタは「,」で分けて、1 つずつ */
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

	private static List<String> declarations(Map<String, List<String>> all, String selector) {
		assertThat(all).as("規則 " + selector + " がある").containsKey(selector);
		return all.get(selector);
	}

	private static int zIndex(List<String> declarations) {
		for (String d : declarations) {
			Matcher m = Pattern.compile("^z-index:\\s*(\\d+)$").matcher(d);
			if (m.find()) {
				return Integer.parseInt(m.group(1));
			}
		}
		throw new AssertionError("z-index がない：" + declarations);
	}

	/**
	 * summary と箱の見た目は、ヘッダーの「設定」・「ほかの季節を選ぶ」と共有する（3 つ目として、セレクタを並べる）。
	 * details の position: relative は共有しない。summary のアイコンと「今の画面」の印は、ヘッダーだけ
	 */
	@Test
	void theMenuSharesTheRulesOfTheSettingsMenuAsTheThirdSelector() throws Exception {
		String css = css();

		for (String[] three : new String[][] {
				{ ".menu-group summary", ".season-more summary", ".row-menu summary" },
				{ ".menu-group summary::-webkit-details-marker", ".season-more summary::-webkit-details-marker", ".row-menu summary::-webkit-details-marker" },
				{ ".menu-group summary::after", ".season-more summary::after", ".row-menu summary::after" },
				{ ".menu-group[open] summary::after", ".season-more[open] summary::after", ".row-menu[open] summary::after" },
				{ ".menu-group summary:hover", ".season-more summary:hover", ".row-menu summary:hover" },
				{ ".menu-group summary:focus-visible", ".season-more summary:focus-visible", ".row-menu summary:focus-visible" },
				{ ".menu-group-items", ".season-select", ".row-menu-items" } }) {
			assertThat(css).as(three[2] + " は " + three[0] + " と同じ規則")
					.containsPattern("(?m)^" + Pattern.quote(three[0]) + ",\\n" + Pattern.quote(three[1]) + ",\\n" + Pattern.quote(three[2]) + "\\s*\\{");
		}
		assertThat(css).as("details の位置の基準は共有しない").containsPattern("(?m)^\\.menu-group,\\n\\.season-more\\s*\\{");
		assertThat(css).doesNotContain(".row-menu summary svg", ".row-menu summary[aria-current");
	}

	/**
	 * M1 の置き方：details には位置の指定（position）を付けない。箱は、共有の上・左・最小の幅を、表の中だけ本来の値に戻す（auto・auto・0）。
	 * 右寄せの入れ物（高さ 0）で、箱の右の端を summary の右の端にそろえる。重なりの順は、ヘッダー（40）より下
	 */
	@Test
	void theBoxStandsWhereItIsAndIsAlignedToTheRightOfTheSummary() throws Exception {
		Map<String, List<String>> all = declarationsBySelector(css());

		all.forEach((selector, declarations) -> {
			if (selector.matches(".*\\.row-menu(\\[open\\])?")) {
				assertThat(declarations).as(selector + "：details に position を付けない").noneMatch(d -> d.startsWith("position"));
			}
		});
		assertThat(declarations(all, ".row-menu-items")).as("共有の箱の規則").contains("position: absolute");
		assertThat(declarations(all, ".list-card .row-menu-items")).contains("top: auto", "left: auto", "min-width: 0");
		assertThat(declarations(all, ".row-menu-place")).contains("display: flex", "justify-content: flex-end", "height: 0");
		assertThat(zIndex(declarations(all, ".row-menu-items"))).as("ヘッダーより下").isLessThan(zIndex(declarations(all, ".app-header")));
	}

	/**
	 * 見張り：取引一覧のカード・表・本体には、位置の基準になる指定（position・transform・filter など）がない。
	 * 付けると、箱の基準がカードになり、カード（横スクロールの囲み）の中で切れる
	 */
	@Test
	void noAncestorOfTheTableBecomesTheBaseOfTheBox() throws Exception {
		Map<String, List<String>> all = declarationsBySelector(css());

		List<String> checked = new ArrayList<>();
		all.forEach((selector, declarations) -> {
			if (selector.matches(".*(list-card|table-card|list-wide|table\\.list).*") && !selector.contains("row-menu")) {
				checked.add(selector);
				assertThat(declarations).as(selector).noneMatch(d -> d.matches("(position|transform|filter|backdrop-filter|perspective|contain|will-change|container-type)\\s*:.*"));
			}
		});
		assertThat(checked).as("見張る規則がある").isNotEmpty();
	}

	/**
	 * 表の中だけの値：summary の高さは 1.75rem（28px。行の高さが前の約 46px を超えない。共有の 44px を上書き）。「操作」は折り返さず、右に寄せる。
	 * 中の項目は、「設定」の中の項目（.menu a）と同じ形：枠なし、高さ 44px、左右 8px、角 10px、補足の文字の色、マウスを載せるとターコイズ。削除だけエラーの赤
	 */
	@Test
	void theSummaryKeepsTheRowLowAndTheItemsLookLikeTheSettingsItems() throws Exception {
		Map<String, List<String>> all = declarationsBySelector(css());

		assertThat(declarations(all, ".list-card .row-menu")).contains("text-align: right", "white-space: nowrap");
		assertThat(declarations(all, ".list-card .row-menu summary")).contains("min-height: 1.75rem");
		List<String> settingsItem = declarations(all, ".menu a");
		for (String item : List.of(".row-menu-items a", ".row-menu-items button")) {
			assertThat(declarations(all, item)).as(item).contains("align-items: center", "gap: 6px", "min-height: 44px", "padding: 0 8px",
					"border-radius: 10px", "color: var(--hb-text-sub)", "text-decoration: none");
			assertThat(settingsItem).as("「設定」の中の項目と同じ値").contains("align-items: center", "gap: 6px", "min-height: 44px", "padding: 0 8px",
					"border-radius: 10px", "color: var(--hb-text-sub)", "text-decoration: none");
		}
		assertThat(declarations(all, ".row-menu-items button")).as("button の地と枠を消して、a と同じ見た目に").contains("border: 0", "background: none", "font: inherit");
		assertThat(declarations(all, ".row-menu-items a:hover")).contains("color: var(--hb-teal-text)");
		assertThat(declarations(all, ".row-menu-items .row-menu-danger")).contains("color: var(--hb-danger)").noneMatch(d -> d.contains("--hb-over"));
		assertThat(declarations(all, ".row-menu-items .row-menu-danger:hover")).contains("color: var(--hb-danger)");
	}
}
