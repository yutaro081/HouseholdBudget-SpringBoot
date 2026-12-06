package io.github.yutaro081.householdbudget.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yutaro081.householdbudget.dto.CategoryActual;
import io.github.yutaro081.householdbudget.dto.DailyActual;
import io.github.yutaro081.householdbudget.dto.MonthlyActual;
import io.github.yutaro081.householdbudget.dto.ReceiptTotal;
import io.github.yutaro081.householdbudget.dto.UsualChoice;
import io.github.yutaro081.householdbudget.entity.Transaction;

/**
 * transactions の読み書き（設計書 4.6）。
 * <p>
 * 科目・取引先・支払方法が「取引で使われているか」の確認（設計書 5.5、Phase 4）と、
 * 一覧・1件取得（Phase 5）、期間内の科目ごとの合計（Phase 7）を持つ。
 * <p>
 * 【決まり】すべての検索を user_id で絞る。ID だけで探すメソッド（findById など）は、アプリのコードから使わない
 * （設計書 3.9）。
 * 一覧・1件取得では、科目・取引先・支払方法もまとめて読み込む（設計書 4.6、Q5-5 の A：@EntityGraph）。
 * 取引1件ごとに別々に読み込まないため。
 */
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

	/**
	 * 自分の取引の日付の最小値（いちばん最初の取引の日）。取引がなければ空（issue 020。着地見込み・自動予算のペースの数え始めの日。設計書 5.13）。
	 * パラメータ付きの JPQL。他人の取引は入らない（user_id で絞る。3.9）。
	 */
	@Query("select min(t.transactionDate) from Transaction t where t.userId = :userId")
	Optional<LocalDate> findFirstTransactionDate(@Param("userId") Long userId);

	/** 自分の取引で、その科目が使われているか。 */
	boolean existsByUserIdAndCategoryId(Long userId, Long categoryId);

	/** 自分の取引で、その取引先が使われているか。 */
	boolean existsByUserIdAndVendorId(Long userId, Long vendorId);

	/** 自分の取引で、その支払方法が使われているか。 */
	boolean existsByUserIdAndPaymentMethodId(Long userId, Long paymentMethodId);

	/**
	 * 自分の取引を、一覧の順で全件（Q4・Q5。issue 032 で並びを変えた。設計書 2.3、4.6）。
	 * 日付の新しい順 → まとまり（同じレシートの印。なければ id）の新しい順 → まとまりの中は id の順。
	 * 印は、まとまりの最初の行の id なので、「同じ日は登録の新しい順」を、レシートの単位で保ち、同じレシートの行は必ず隣に並ぶ。
	 * 印のない取引だけなら、今までと同じ並び（日付の新しい順、同じ日は id の新しい順）。
	 */
	@EntityGraph(attributePaths = { "category", "vendor", "paymentMethod" })
	@Query("""
			select t from Transaction t
			where t.userId = :userId
			order by t.transactionDate desc, coalesce(t.receiptGroup, t.id) desc, t.id asc
			""")
	List<Transaction> findForListByUserId(@Param("userId") Long userId);

	/**
	 * 自分の取引を、絞り込んで、一覧の順で全件（issue 023。設計書 4.6、5.17）。
	 * <p>
	 * <b>決まった JPQL 1 本</b>で、値が null の条件では絞らない（科目ID が null なら全科目、期間が null なら全期間）。
	 * 条件によって検索の文を組み立てない（文字列をつながない。設計書 7.4）。期間は「開始日以上、終了日の翌日未満」で、
	 * sumByCategory と同じ（SeasonPeriod.startDate() と endDateExclusive() を渡す）。user_id では必ず絞る（設計書 3.9）。
	 * <p>
	 * 並びと、科目・取引先・支払方法をまとめて読む指定は、{@link #findForListByUserId} と同じ（並びの指定が 2 か所にあるので、
	 * 同じ並びになることをテストで守る）。findForListByUserId は、テストの準備と SQL の本数のテストが使うので、残す。
	 */
	@EntityGraph(attributePaths = { "category", "vendor", "paymentMethod" })
	@Query("""
			select t from Transaction t
			where t.userId = :userId
			  and (:categoryId is null or t.category.id = :categoryId)
			  and (:start is null or t.transactionDate >= :start)
			  and (:endExclusive is null or t.transactionDate < :endExclusive)
			order by t.transactionDate desc, coalesce(t.receiptGroup, t.id) desc, t.id asc
			""")
	List<Transaction> findForListByUserIdAndFilter(@Param("userId") Long userId,
			@Param("categoryId") Long categoryId,
			@Param("start") LocalDate start,
			@Param("endExclusive") LocalDate endExclusive);

	/**
	 * 自分の、同じレシートの取引の、金額の合計と行の数を、印ごとにまとめて 1 回で返す（issue 023。削除の確認の文。設計書 4.6、5.17）。
	 * 必ず「印 と user_id」の両方で絞る（同じ印の値が他人の行に入っていても、数えない。設計書 3.9）。
	 * 渡した印のレシートだけ。印の並びが空のときは呼ばない（呼ぶ側の決まり）。
	 */
	@Query("""
			select new io.github.yutaro081.householdbudget.dto.ReceiptTotal(t.receiptGroup, sum(t.amount), count(t))
			from Transaction t
			where t.userId = :userId
			  and t.receiptGroup in :groups
			group by t.receiptGroup
			""")
	List<ReceiptTotal> sumByReceiptGroups(@Param("userId") Long userId, @Param("groups") Collection<Long> groups);

	/**
	 * 自分の、同じレシートの取引を、id の順（明細の行の順）で全件（issue 032。設計書 3.9、5.16）。
	 * 必ず「印 と user_id」の両方で絞る（同じ印の値が他人の行に入っていても、読まない）。入口の行は、先に findByIdAndUserId で探す。
	 */
	@EntityGraph(attributePaths = { "category", "vendor", "paymentMethod" })
	List<Transaction> findByUserIdAndReceiptGroupOrderByIdAsc(Long userId, Long receiptGroup);

	/**
	 * 自分の取引から、取引先ごとに「前回の取引」の 1 行の、取引先・科目・支払方法の ID を、1 回で読む（issue 042。いつもの科目。設計書 2.3、4.6）。
	 * <p>
	 * 前回は、取引一覧の並び（{@link #findForListByUserId} と同じ。日付の新しい順 → まとまりの新しい順 → id の順）で、
	 * その取引先のいちばん上の行。同じレシートなら、明細 1 行目（id がいちばん小さい行）になる。
	 * 取引先ごとに並びの番号を付け（row_number）、1 番だけを取る。取引先の数で検索の回数は増えない。
	 * 取引のない取引先は結果に出ない。HQL（Q042-2）。値はパラメータで渡し、文字列を連結しない（設計書 7.4）。
	 * user_id で必ず絞る（他人の取引は使わない。設計書 3.9）。
	 */
	@Query("""
			select new io.github.yutaro081.householdbudget.dto.UsualChoice(r.vendorId, r.categoryId, r.paymentMethodId)
			from (
			  select t.vendor.id as vendorId, t.category.id as categoryId, t.paymentMethod.id as paymentMethodId,
			         row_number() over (
			           partition by t.vendor.id
			           order by t.transactionDate desc, coalesce(t.receiptGroup, t.id) desc, t.id asc) as rowNo
			  from Transaction t
			  where t.userId = :userId
			) r
			where r.rowNo = 1
			""")
	List<UsualChoice> findUsualByUserId(@Param("userId") Long userId);

	/** ID と user_id の両方で1件探す。他人のものや、存在しない ID は見つからない。編集・複写・更新・削除に使う。 */
	@EntityGraph(attributePaths = { "category", "vendor", "paymentMethod" })
	Optional<Transaction> findByIdAndUserId(Long id, Long userId);

	/**
	 * 自分の取引を、期間内で科目ごとに合計する（予実比較の実績。設計書 5.9、4.6、Q7-3 の A）。
	 * <p>
	 * 期間は「開始日以上、終了日の翌日未満」（設計書 5.8）。SeasonPeriod.startDate() と endDateExclusive() を渡す。
	 * 値はすべてパラメータで渡し、文字列を連結しない（設計書 7.4）。
	 * 取引がない科目は結果に出ない（0円にするのは Service）。集計なので @EntityGraph は要らない（科目のIDと合計だけを返す）。
	 */
	@Query("""
			select new io.github.yutaro081.householdbudget.dto.CategoryActual(t.category.id, sum(t.amount))
			from Transaction t
			where t.userId = :userId
			  and t.transactionDate >= :start
			  and t.transactionDate < :endExclusive
			group by t.category.id
			""")
	List<CategoryActual> sumByCategory(@Param("userId") Long userId,
			@Param("start") LocalDate start,
			@Param("endExclusive") LocalDate endExclusive);

	/**
	 * 自分の取引を、期間内で科目・月ごとに合計する（自動予算の過去の実績。設計書 4.6、5.14、issue 019）。
	 * 期間は「開始日以上、終了日の翌日未満」（sumByCategory と同じ）。月は取引の日付の年と月（冬の 1 月・2 月も、その日付の年と月。
	 * 月を季節にまとめるのは Service）。取引のない科目・月は結果に出ない。
	 * 値はすべてパラメータで渡し、文字列を連結しない（設計書 7.4）。user_id で必ず絞る（設計書 3.9）。
	 */
	@Query("""
			select new io.github.yutaro081.householdbudget.dto.MonthlyActual(
			         t.category.id, year(t.transactionDate), month(t.transactionDate), sum(t.amount))
			from Transaction t
			where t.userId = :userId
			  and t.transactionDate >= :start
			  and t.transactionDate < :endExclusive
			group by t.category.id, year(t.transactionDate), month(t.transactionDate)
			""")
	List<MonthlyActual> sumByCategoryAndMonth(@Param("userId") Long userId,
			@Param("start") LocalDate start,
			@Param("endExclusive") LocalDate endExclusive);

	/**
	 * 自分の取引を、期間内で科目・日付ごとに、合計と件数にまとめる（トップの今週・先週の実績と、今週の件数。設計書 4.6、5.11、5.12、issue 028）。
	 * 期間は「開始日以上、終了日の翌日未満」（sumByCategory と同じ）。トップは、先週の日曜から今週の次の日曜までの 14 日分を 1 回で取る。
	 * 取引のない科目・日は結果に出ない。値はすべてパラメータで渡し、文字列を連結しない（設計書 7.4）。user_id で必ず絞る（設計書 3.9）。
	 */
	@Query("""
			select new io.github.yutaro081.householdbudget.dto.DailyActual(
			         t.category.id, t.transactionDate, sum(t.amount), count(t))
			from Transaction t
			where t.userId = :userId
			  and t.transactionDate >= :start
			  and t.transactionDate < :endExclusive
			group by t.category.id, t.transactionDate
			""")
	List<DailyActual> sumByCategoryAndDate(@Param("userId") Long userId,
			@Param("start") LocalDate start,
			@Param("endExclusive") LocalDate endExclusive);

}
