package io.github.yutaro081.householdbudget.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.yutaro081.householdbudget.entity.WeekNote;

/**
 * WeekNote（今週のメモ）の読み書き（issue 054、設計書 3.9、3.14、4.6）。
 * <p>
 * 【決まり】すべての検索は user_id で絞る（設計書 3.9）。ID だけで探すメソッド（findById など）は、
 * アプリのコード（Service）から使わない。削除は、ID と user_id で見つけた行だけを消す。
 */
public interface WeekNoteRepository extends JpaRepository<WeekNote, Long> {

	/** 自分の、ある週のメモを、書いた日時の新しい順に全件（同じ日時なら、あとから保存したもの〔id の大きいもの〕が先）。 */
	List<WeekNote> findByUserIdAndWeekStartOrderByCreatedAtDescIdDesc(Long userId, LocalDate weekStart);

	/** 自分の、ある週のメモの件数（64 件の上限の確かめ。Limits.MAX_NOTES_PER_WEEK）。 */
	long countByUserIdAndWeekStart(Long userId, LocalDate weekStart);

	/** ID と user_id の両方で 1 件（削除）。他人のメモ・存在しないメモは空（区別しない。設計書 7.8）。 */
	Optional<WeekNote> findByIdAndUserId(Long id, Long userId);

}
