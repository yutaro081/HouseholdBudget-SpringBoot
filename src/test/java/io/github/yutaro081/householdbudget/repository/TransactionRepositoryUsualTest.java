package io.github.yutaro081.householdbudget.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.dto.UsualChoice;
import io.github.yutaro081.householdbudget.entity.Category;
import io.github.yutaro081.householdbudget.entity.PaymentMethod;
import io.github.yutaro081.householdbudget.entity.Transaction;
import io.github.yutaro081.householdbudget.entity.User;
import io.github.yutaro081.householdbudget.entity.Vendor;
import jakarta.persistence.EntityManager;

/**
 * TransactionRepository.findUsualByUserId（取引先ごとの前回の取引の科目と支払方法。issue 042。設計書 2.3、4.6、3.9）のテスト。
 * 前回は、取引一覧の並び（日付の新しい順 → まとまりの新しい順 → id の順）で、その取引先のいちばん上の行。
 * 他人の取引は使わない。各テストはトランザクションで包まれ、終わると取り消される。
 */
@SpringBootTest
@Transactional
class TransactionRepositoryUsualTest {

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

	/** 1 人分の、科目 2 つ・取引先 2 つ・支払方法 2 つ。 */
	private record Owner(Long id, Category food, Category daily, Vendor shop, Vendor station,
			PaymentMethod cash, PaymentMethod card) {
	}

	private Owner createOwner(String username) {
		Long id = userRepository.save(new User(username, "dummy-hash-for-test")).getId();
		return new Owner(id,
				categoryRepository.save(new Category(id, "食費")),
				categoryRepository.save(new Category(id, "日用品")),
				vendorRepository.save(new Vendor(id, "コンビニ")),
				vendorRepository.save(new Vendor(id, "駅")),
				paymentMethodRepository.save(new PaymentMethod(id, "現金")),
				paymentMethodRepository.save(new PaymentMethod(id, "カード")));
	}

	private Transaction save(Long userId, LocalDate date, Category category, Vendor vendor, PaymentMethod pm) {
		return transactionRepository.save(new Transaction(userId, date, 100, category, null, vendor, pm));
	}

	/** 同じレシートの取引（印は 1 行目の id）。 */
	private void saveReceipt(Long userId, LocalDate date, Vendor vendor, PaymentMethod pm, Category... categories) {
		Long group = null;
		for (Category c : categories) {
			Transaction t = save(userId, date, c, vendor, pm);
			if (group == null) {
				group = t.getId();
			}
			t.changeReceiptGroup(group);
		}
	}

	private List<UsualChoice> usual(Long userId) {
		entityManager.flush();
		entityManager.clear();
		return transactionRepository.findUsualByUserId(userId);
	}

	@Test
	void usesTheNewestDateEvenIfAnOlderOneWasRegisteredLater() {
		Owner a = createOwner("usual1");
		save(a.id(), LocalDate.of(2026, 11, 10), a.food(), a.shop(), a.cash());
		save(a.id(), LocalDate.of(2026, 11, 1), a.daily(), a.shop(), a.card());   // あとから入れた、古い日付

		assertThat(usual(a.id())).containsExactly(new UsualChoice(a.shop().getId(), a.food().getId(), a.cash().getId()));
	}

	@Test
	void onTheSameDayUsesTheNewerRegistration() {
		Owner a = createOwner("usual2");
		save(a.id(), LocalDate.of(2026, 11, 10), a.food(), a.shop(), a.cash());
		save(a.id(), LocalDate.of(2026, 11, 10), a.daily(), a.shop(), a.card());

		assertThat(usual(a.id())).containsExactly(new UsualChoice(a.shop().getId(), a.daily().getId(), a.card().getId()));
	}

	@Test
	void forAReceiptUsesItsFirstLine() {
		Owner a = createOwner("usual3");
		save(a.id(), LocalDate.of(2026, 11, 1), a.daily(), a.shop(), a.cash());
		saveReceipt(a.id(), LocalDate.of(2026, 11, 10), a.shop(), a.card(), a.food(), a.daily());

		assertThat(usual(a.id())).containsExactly(new UsualChoice(a.shop().getId(), a.food().getId(), a.card().getId()));
	}

	@Test
	void onTheSameDayASingleLineRegisteredAfterAReceiptWins() {
		Owner a = createOwner("usual4");
		saveReceipt(a.id(), LocalDate.of(2026, 11, 10), a.shop(), a.card(), a.food(), a.food());
		save(a.id(), LocalDate.of(2026, 11, 10), a.daily(), a.shop(), a.cash());

		assertThat(usual(a.id())).containsExactly(new UsualChoice(a.shop().getId(), a.daily().getId(), a.cash().getId()));
	}

	@Test
	void onTheSameDayAReceiptRegisteredAfterASingleLineWins() {
		Owner a = createOwner("usual5");
		save(a.id(), LocalDate.of(2026, 11, 10), a.daily(), a.shop(), a.cash());
		saveReceipt(a.id(), LocalDate.of(2026, 11, 10), a.shop(), a.card(), a.food(), a.daily());

		assertThat(usual(a.id())).containsExactly(new UsualChoice(a.shop().getId(), a.food().getId(), a.card().getId()));
	}

	@Test
	void returnsOneRowPerVendorAndSkipsVendorsWithoutTransactions() {
		Owner a = createOwner("usual6");
		Vendor unused = vendorRepository.save(new Vendor(a.id(), "使っていない"));
		save(a.id(), LocalDate.of(2026, 11, 1), a.food(), a.shop(), a.cash());
		save(a.id(), LocalDate.of(2026, 11, 2), a.food(), a.shop(), a.card());
		save(a.id(), LocalDate.of(2026, 11, 3), a.daily(), a.station(), a.card());

		List<UsualChoice> result = usual(a.id());
		assertThat(result).containsExactlyInAnyOrder(
				new UsualChoice(a.shop().getId(), a.food().getId(), a.card().getId()),
				new UsualChoice(a.station().getId(), a.daily().getId(), a.card().getId()));
		assertThat(result).extracting(UsualChoice::vendorId).doesNotContain(unused.getId());
	}

	@Test
	void isEmptyWhenThereAreNoTransactions() {
		Owner a = createOwner("usual7");

		assertThat(usual(a.id())).isEmpty();
	}

	@Test
	void doesNotUseOtherUsersTransactions() {
		Owner a = createOwner("usual8");
		Owner b = createOwner("usual9");
		save(a.id(), LocalDate.of(2026, 11, 1), a.food(), a.shop(), a.cash());
		save(b.id(), LocalDate.of(2026, 11, 20), b.daily(), b.shop(), b.card());
		// 他人（b）の、もっと新しい取引が、a の取引先・科目・支払方法を指している（DB の外部キーは、持ち主までは確かめない）
		save(b.id(), LocalDate.of(2026, 11, 30), a.daily(), a.shop(), a.card());

		assertThat(usual(a.id())).containsExactly(new UsualChoice(a.shop().getId(), a.food().getId(), a.cash().getId()));
		assertThat(usual(b.id())).extracting(UsualChoice::vendorId).containsExactlyInAnyOrder(b.shop().getId(), a.shop().getId());
	}
}
