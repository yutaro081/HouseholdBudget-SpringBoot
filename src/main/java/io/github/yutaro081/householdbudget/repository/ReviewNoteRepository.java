package io.github.yutaro081.householdbudget.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import io.github.yutaro081.householdbudget.domain.Season;
import io.github.yutaro081.householdbudget.entity.ReviewNote;

/**
 * ReviewNote（ふり返りのメモ）の読み書き（issue 052、設計書 3.9、3.13、4.6）。
 * <p>
 * 【決まり】すべての検索は user_id で絞る（設計書 3.9）。ID だけで探すメソッド（findById など）は、
 * アプリのコード（Service）から使わない。削除は、ID と user_id で見つけた行だけを消す。
 */
public interface ReviewNoteRepository extends JpaRepository<ReviewNote, Long> {

	/** 自分の、ある季節のメモを、書いた日時の新しい順に全件（同じ日時なら、あとから保存したもの〔id の大きいもの〕が先）。 */
	List<ReviewNote> findByUserIdAndSeasonYearAndSeasonOrderByCreatedAtDescIdDesc(Long userId, int seasonYear, Season season);

	/** 自分の、ある季節のメモの件数（256 件の上限の確かめ。Limits.MAX_NOTES_PER_SEASON）。 */
	long countByUserIdAndSeasonYearAndSeason(Long userId, int seasonYear, Season season);

	/** ID と user_id の両方で 1 件（削除）。他人のメモ・存在しないメモは空（区別しない。設計書 7.8）。 */
	Optional<ReviewNote> findByIdAndUserId(Long id, Long userId);

}
