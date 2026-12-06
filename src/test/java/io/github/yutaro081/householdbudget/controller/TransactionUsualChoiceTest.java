package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
 * いつもの科目（issue 042。要件定義書 4.2、設計書 2.3、3.9）の、画面に出すもののテスト。
 * 登録の画面（複写・入力エラーで出し直した登録を含む）では、取引のある取引先の選択肢に、前回の科目と支払方法の ID を
 * data-usual-category・data-usual-payment-method で付け、取引先の下に、hidden の固定の文を置く。編集の画面には、どちらも出さない。
 * 値は、ログイン中の人の取引だけから取る。各テストはトランザクションで包まれ、終わると取り消される。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TransactionUsualChoiceTest {

	private static final String NOTE = "空いていた欄に、この取引先の前回の取引から入れました。";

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

	private record Owner(Long userId, String username, Category category1, Category category2,
			Vendor vendor1, Vendor vendor2, PaymentMethod payment1, PaymentMethod payment2) {
	}

	private Owner a;
	private Owner b;
	private RequestPostProcessor asA;
	private RequestPostProcessor asB;

	@BeforeEach
	void createUsers() {
		a = createOwner("usualform1");
		b = createOwner("usualform2");
		asA = user(new LoginUser(a.userId(), a.username(), "x"));
		asB = user(new LoginUser(b.userId(), b.username(), "x"));
	}

	private Owner createOwner(String username) {
		Long id = userRepository.save(new User(username, "dummy-hash-for-test")).getId();
		return new Owner(id, username,
				categoryRepository.save(new Category(id, "食費")), categoryRepository.save(new Category(id, "交通費")),
				vendorRepository.save(new Vendor(id, "コンビニ")), vendorRepository.save(new Vendor(id, "Amazon")),
				paymentMethodRepository.save(new PaymentMethod(id, "現金")),
				paymentMethodRepository.save(new PaymentMethod(id, "カード")));
	}

	/** a の取引先 1 の前回：科目 2・支払方法 2（初期値の「1 番目」と区別するため）。取引先 2 には取引がない */
	private Transaction saveForVendor1(LocalDate date) {
		Transaction t = transactionRepository.save(new Transaction(a.userId(), date, 500,
				a.category2(), null, a.vendor1(), a.payment2()));
		entityManager.flush();
		entityManager.clear();
		return t;
	}

	private String body(MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	/** 画面の中の、その取引先の option の開きタグ（属性の並びに頼らずに調べるため） */
	private static String optionTag(String body, Long vendorId) {
		Matcher m = Pattern.compile("<option value=\"" + vendorId + "\"[^>]*>").matcher(body);
		assertThat(m.find()).as("取引先 " + vendorId + " の選択肢がある").isTrue();
		return m.group();
	}

	private void assertUsualOn(String body) {
		assertThat(optionTag(body, a.vendor1().getId()))
				.contains("data-usual-category=\"" + a.category2().getId() + "\"")
				.contains("data-usual-payment-method=\"" + a.payment2().getId() + "\"");
		assertThat(optionTag(body, a.vendor2().getId())).doesNotContain("data-usual");   // 取引のない取引先には付けない
		assertThat(body).contains("<p class=\"form-text\" data-usual-note hidden>" + NOTE + "</p>");
	}

	@Test
	void newFormPutsThePreviousChoicesOnVendorsWithTransactions() throws Exception {
		saveForVendor1(LocalDate.of(2026, 11, 1));

		assertUsualOn(body(get("/transactions/new").with(asA)));
	}

	@Test
	void newFormHasTheHiddenNoteEvenWithoutAnyTransactions() throws Exception {
		String body = body(get("/transactions/new").with(asA));

		assertThat(body).doesNotContain("data-usual-category", "data-usual-payment-method");
		assertThat(body).contains("<p class=\"form-text\" data-usual-note hidden>" + NOTE + "</p>");
	}

	@Test
	void copyFormHasTheAttributesToo() throws Exception {
		Transaction src = saveForVendor1(LocalDate.of(2026, 11, 1));

		assertUsualOn(body(get("/transactions/new").param("copyFrom", String.valueOf(src.getId())).with(asA)));
	}

	@Test
	void registerRedisplayedWithAnErrorHasTheAttributesToo() throws Exception {
		saveForVendor1(LocalDate.of(2026, 11, 1));

		String body = body(post("/transactions/new").with(asA).with(csrf())
				.param("transactionDate", "2026-11-02").param("lines[0].amount", "abc")
				.param("lines[0].categoryId", String.valueOf(a.category1().getId()))
				.param("vendorId", String.valueOf(a.vendor1().getId()))
				.param("paymentMethodId", String.valueOf(a.payment1().getId())));

		assertThat(body).contains("class=\"field-error\"");   // 入力エラーで出し直した画面であること
		assertUsualOn(body);
	}

	@Test
	void editFormHasNeitherTheAttributesNorTheNote() throws Exception {
		Transaction t = saveForVendor1(LocalDate.of(2026, 11, 1));

		String body = body(get("/transactions/" + t.getId() + "/edit").with(asA));

		assertThat(body).doesNotContain("data-usual", NOTE);
	}

	/** usual-choice.js は、登録の画面（複写を含む）だけで読み込む（defer）。編集の画面では読み込まない（段階 2） */
	@Test
	void onlyTheRegisterFormLoadsTheScript() throws Exception {
		Transaction t = saveForVendor1(LocalDate.of(2026, 11, 1));
		String script = "<script defer src=\"/js/usual-choice.js\"></script>";

		assertThat(body(get("/transactions/new").with(asA))).contains(script);
		assertThat(body(get("/transactions/new").param("copyFrom", String.valueOf(t.getId())).with(asA))).contains(script);
		assertThat(body(get("/transactions/" + t.getId() + "/edit").with(asA))).doesNotContain("usual-choice.js");
	}

	@Test
	void doesNotUseOtherUsersTransactions() throws Exception {
		saveForVendor1(LocalDate.of(2026, 11, 1));
		// 他人（b）の、もっと新しい取引が、a の取引先 1 を指している（DB の外部キーは、持ち主までは確かめない）
		transactionRepository.save(new Transaction(b.userId(), LocalDate.of(2026, 11, 30), 900,
				b.category1(), null, a.vendor1(), b.payment1()));
		// 他人（b）の、自分の取引先の取引
		transactionRepository.save(new Transaction(b.userId(), LocalDate.of(2026, 11, 30), 900,
				b.category1(), null, b.vendor2(), b.payment1()));
		entityManager.flush();
		entityManager.clear();

		String bodyA = body(get("/transactions/new").with(asA));
		assertUsualOn(bodyA);
		assertThat(bodyA).doesNotContain("data-usual-category=\"" + b.category1().getId() + "\"",
				"data-usual-payment-method=\"" + b.payment1().getId() + "\"");

		String bodyB = body(get("/transactions/new").with(asB));
		assertThat(bodyB).doesNotContain("data-usual-category=\"" + a.category2().getId() + "\"",
				"data-usual-payment-method=\"" + a.payment2().getId() + "\"");
	}
}
