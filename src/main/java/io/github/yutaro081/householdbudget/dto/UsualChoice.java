package io.github.yutaro081.householdbudget.dto;

/**
 * 取引先ごとの「前回の取引」の科目と支払方法（issue 042。いつもの科目。設計書 2.3、4.6）。
 * TransactionRepository.findUsualByUserId の結果。登録の画面で、取引先の選択肢の data- 属性に出す（ID の数字だけ）。
 *
 * @param vendorId        取引先の ID
 * @param categoryId      前回の取引（同じレシートなら明細 1 行目）の科目の ID
 * @param paymentMethodId 前回の取引の支払方法の ID
 */
public record UsualChoice(Long vendorId, Long categoryId, Long paymentMethodId) {
}
