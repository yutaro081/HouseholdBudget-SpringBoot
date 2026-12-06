package io.github.yutaro081.householdbudget.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;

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
import io.github.yutaro081.householdbudget.repository.CategoryRepository;
import io.github.yutaro081.householdbudget.repository.PaymentMethodRepository;
import io.github.yutaro081.householdbudget.repository.TransactionRepository;
import io.github.yutaro081.householdbudget.repository.UserRepository;
import io.github.yutaro081.householdbudget.repository.VendorRepository;
import jakarta.persistence.EntityManager;

/**
 * TransactionService.usualByVendor（取引先の ID から、前回の科目と支払方法を引く入れ物。issue 042。設計書 2.3、4.6、3.9）のテスト。
 * 前回の決め方は TransactionRepositoryUsualTest で確かめる。ここでは、取引先の ID で引けることと、他人の取引を使わないことを確かめる。
 */
@SpringBootTest
@Transactional
class TransactionServiceUsualTest {

	@Autowired
	private TransactionService transactionService;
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

	@Test
	void mapsEachVendorWithTransactionsToItsPreviousChoices() {
		Long a = userRepository.save(new User("usualsvc1", "dummy-hash-for-test")).getId();
		Long b = userRepository.save(new User("usualsvc2", "dummy-hash-for-test")).getId();
		Category food = categoryRepository.save(new Category(a, "食費"));
		Category daily = categoryRepository.save(new Category(a, "日用品"));
		Vendor shop = vendorRepository.save(new Vendor(a, "コンビニ"));
		Vendor station = vendorRepository.save(new Vendor(a, "駅"));
		Vendor unused = vendorRepository.save(new Vendor(a, "使っていない"));
		PaymentMethod cash = paymentMethodRepository.save(new PaymentMethod(a, "現金"));
		PaymentMethod card = paymentMethodRepository.save(new PaymentMethod(a, "カード"));
		transactionRepository.save(new Transaction(a, LocalDate.of(2026, 11, 1), 100, food, null, shop, cash));
		transactionRepository.save(new Transaction(a, LocalDate.of(2026, 11, 2), 100, daily, null, station, card));
		// 他人（b）の、もっと新しい取引が、a の取引先を指している（DB の外部キーは、持ち主までは確かめない）
		transactionRepository.save(new Transaction(b, LocalDate.of(2026, 11, 30), 100, daily, null, shop, card));
		entityManager.flush();
		entityManager.clear();

		Map<Long, UsualChoice> usual = transactionService.usualByVendor(a);

		assertThat(usual).containsOnlyKeys(shop.getId(), station.getId()).doesNotContainKey(unused.getId());
		assertThat(usual.get(shop.getId())).isEqualTo(new UsualChoice(shop.getId(), food.getId(), cash.getId()));
		assertThat(usual.get(station.getId())).isEqualTo(new UsualChoice(station.getId(), daily.getId(), card.getId()));
	}

	@Test
	void isEmptyWhenThereAreNoTransactions() {
		Long a = userRepository.save(new User("usualsvc3", "dummy-hash-for-test")).getId();
		vendorRepository.save(new Vendor(a, "コンビニ"));

		assertThat(transactionService.usualByVendor(a)).isEmpty();
	}
}
