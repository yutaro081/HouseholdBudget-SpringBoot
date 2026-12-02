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
 * 取引一覧の列の幅（設計書 2.3「列の幅」、issue 037 の段階 2。案 B：表は自動の決め方のまま）。
 * 科目（「分割」の印も）・支払方法・金額は折り返さない。取引先は見出しに割合で上限を付け、摘要は残りの幅。表の最小の幅がある。
 * 実際の見た目（折り返し、取引先が 16% を超えないか）は、本人がブラウザで確かめる。ここは HTML の印と CSS の指定を見る。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TransactionListColumnWidthTest {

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
	private RequestPostProcessor asUser;

	@BeforeEach
	void setUp() {
		userId = userRepository.save(new User("colwidth1", "dummy-hash-for-test")).getId();
		asUser = user(new LoginUser(userId, "colwidth1", "x"));
	}

	/** 分けて登録した 2 件と、ふつうの 1 件 */
	private String list() throws Exception {
		Category category = categoryRepository.save(new Category(userId, "身だしなみ"));
		Vendor vendor = vendorRepository.save(new Vendor(userId, "コンビニ"));
		PaymentMethod payment = paymentMethodRepository.save(new PaymentMethod(userId, "クレジットカード"));
		for (int i = 0; i < 2; i++) {
			Transaction t = new Transaction(userId, LocalDate.of(2026, 10, 19), 100 + i, category, "分けた" + i, vendor, payment);
			t.changeReceiptGroup(1L);
			transactionRepository.save(t);
		}
		transactionRepository.save(new Transaction(userId, LocalDate.of(2026, 10, 18), 300, category, "単独", vendor, payment));
		entityManager.flush();
		entityManager.clear();
		String body = mockMvc.perform(get("/transactions").with(asUser)).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
		return body.substring(body.indexOf("<main"), body.indexOf("</main>"));
	}

	/** 取引の行（td が 7 つの行）の td の開きタグと中身を、行ごとに */
	private static List<List<String>> transactionRows(String main) {
		Matcher rows = Pattern.compile("(?s)<tr[^>]*>(.*?)</tr>").matcher(main);
		List<List<String>> result = new ArrayList<>();
		while (rows.find()) {
			Matcher td = Pattern.compile("(?s)<td[^>]*>.*?</td>").matcher(rows.group(1));
			List<String> cells = new ArrayList<>();
			while (td.find()) {
				cells.add(td.group());
			}
			if (cells.size() == 7) {
				result.add(cells);
			}
		}
		return result;
	}

	// ---- HTML ----

	/** 科目のマスは list-category。科目名と「分割」の印が、同じマスの中（まとめて折り返さない） */
	@Test
	void theCategoryCellIsMarkedAndHoldsTheNameAndTheSplitMark() throws Exception {
		List<List<String>> rows = transactionRows(list());

		assertThat(rows).hasSize(3).allSatisfy(cells -> assertThat(cells.get(1)).startsWith("<td class=\"list-category\">").contains(">身だしなみ</span>"));
		assertThat(rows.stream().filter(cells -> cells.get(1).contains("<span class=\"split-mark\">分割</span>")).count()).isEqualTo(2);
	}

	/** 支払方法のマスは、補足の色（list-muted）に list-method を足す。ほかのマスには付けない */
	@Test
	void thePaymentMethodCellIsMarkedAndOnlyThatCell() throws Exception {
		List<List<String>> rows = transactionRows(list());

		assertThat(rows).hasSize(3).allSatisfy(cells -> {
			assertThat(cells.get(3)).isEqualTo("<td class=\"list-muted list-method\">クレジットカード</td>");
			assertThat(cells.get(0)).startsWith("<td class=\"list-muted\">");
			assertThat(cells.get(4)).startsWith("<td class=\"list-muted\">").doesNotContain("list-method", "list-category");
			assertThat(cells.get(2)).isEqualTo("<td>コンビニ</td>");
		});
	}

	/** 取引先の見出しは col-vendor。ほかの見出しにはクラスを足さない（金額と操作の見出しは今のまま） */
	@Test
	void onlyTheVendorHeadingHasTheWidthClass() throws Exception {
		String main = list();
		String head = main.substring(main.indexOf("<thead>"), main.indexOf("</thead>"));

		assertThat(head.replaceAll("\\s+", "")).isEqualTo(("<thead><tr><th>日付</th><th>科目</th><th class=\"col-vendor\">取引先</th><th>支払方法</th><th>摘要</th>"
				+ "<th class=\"num\">金額（円）</th><th class=\"row-actions-head\">操作</th></tr>").replaceAll("\\s+", ""));
		assertThat(main).as("列の幅を HTML に直接書かない（アイコンの svg の width は関係ない）").doesNotContain("<col").doesNotContainPattern("<(table|th|td)\\b[^>]*\\s(width|style)=");
	}

	// ---- CSS ----

	private static String css() throws Exception {
		return Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css")).replace("\r\n", "\n").replaceAll("(?s)/\\*.*?\\*/", "");
	}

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

	/** 科目・支払方法・金額は折り返さない。.list-card td.○○ の形（Bootstrap のマスの指定より強い） */
	@Test
	void categoryMethodAndAmountDoNotWrap() throws Exception {
		Map<String, List<String>> all = declarationsBySelector(css());

		for (String selector : List.of(".list-card td.list-category", ".list-card td.list-method", ".list-card td.num")) {
			assertThat(declarations(all, selector)).as(selector).contains("white-space: nowrap");
		}
	}

	/** 摘要・取引先・日付のマスは、折り返しを止めない（摘要は、入らないときだけ折り返す） */
	@Test
	void theOtherCellsMayStillWrap() throws Exception {
		Map<String, List<String>> all = declarationsBySelector(css());

		for (String selector : List.of(".list-card td", ".list-card td.list-muted")) {
			assertThat(declarations(all, selector)).as(selector).noneMatch(d -> d.startsWith("white-space"));
		}
	}

	/** 取引先の見出しの幅と、表の最小の幅は、:root の変数。値は 16% と 60rem（ブラウザで見て決める） */
	@Test
	void theVendorWidthAndTheTableMinimumWidthComeFromVariables() throws Exception {
		Map<String, List<String>> all = declarationsBySelector(css());

		assertThat(declarations(all, ":root")).contains("--hb-list-col-vendor: 16%", "--hb-list-min-width: 60rem");
		assertThat(declarations(all, ".list-card th.col-vendor")).contains("width: var(--hb-list-col-vendor)");
		assertThat(declarations(all, ".list-card table.list")).contains("min-width: var(--hb-list-min-width)");
	}

	/** 案 B：表の決め方（table-layout）は指定しない。calc() は使わない。ほかの表に効く規則を作らない */
	@Test
	void theTransactionListKeepsAutoLayoutWithoutCalc() throws Exception {
		Map<String, List<String>> all = declarationsBySelector(css());

		List<String> checked = new ArrayList<>();
		all.forEach((selector, declarations) -> {
			if (selector.contains("list-card")) {
				checked.add(selector);
				assertThat(declarations).as(selector).noneMatch(d -> d.startsWith("table-layout") || d.contains("calc("));
			}
		});
		assertThat(checked).isNotEmpty();
		assertThat(all.keySet()).as("取引先の幅は取引一覧だけ").noneMatch(s -> s.contains("col-vendor") && !s.startsWith(".list-card"));
	}
}
