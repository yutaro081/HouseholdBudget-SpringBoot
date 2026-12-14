package io.github.yutaro081.householdbudget.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.domain.Limits;
import io.github.yutaro081.householdbudget.domain.SeasonPeriod;
import io.github.yutaro081.householdbudget.dto.NoteView;
import io.github.yutaro081.householdbudget.entity.ReviewNote;
import io.github.yutaro081.householdbudget.exception.LimitExceededException;
import io.github.yutaro081.householdbudget.exception.NotFoundException;
import io.github.yutaro081.householdbudget.repository.ReviewNoteRepository;

/**
 * ふり返りのメモの一覧・保存・削除（issue 052、設計書 4.5、5.19）。
 * <p>
 * 【決まり】最初の引数は、ログイン中のユーザーのID（LoginUser から取り出したもの）。画面から送られた値は使わない（設計書 3.9）。
 * 読む・消すのは、自分のメモだけ。findById は使わない。
 * 書いた日時は、日本時間の Clock から入れる（画面から受け取らない）。秒まで（DB の DATETIME と同じ。設計書 3.13）。
 */
@Service
public class ReviewNoteService {

	private final ReviewNoteRepository reviewNoteRepository;
	private final Clock clock;

	public ReviewNoteService(ReviewNoteRepository reviewNoteRepository, Clock clock) {
		this.reviewNoteRepository = reviewNoteRepository;
		this.clock = clock;
	}

	/**
	 * 自分の、ある季節のメモを、書いた日時の新しい順に全件（同じ日時なら、あとから保存したものが先）。
	 * 画面に出す形（NoteView。文を「ふつう」と「数字」の部品に区切ったもの。issue 065）で返す。
	 */
	@Transactional(readOnly = true)
	public List<NoteView> list(Long userId, SeasonPeriod period) {
		return reviewNoteRepository.findByUserIdAndSeasonYearAndSeasonOrderByCreatedAtDescIdDesc(userId, period.year(), period.season())
				.stream().map(NoteView::of).toList();
	}

	/**
	 * メモを 1 件足す（上書きしない）。文は、入力チェック（ReviewNoteForm）を通ったもの。
	 *
	 * @throws LimitExceededException その季節に、すでに 256 件あるとき（256 件目までは保存でき、257 件目は保存できない）
	 */
	@Transactional
	public ReviewNote add(Long userId, SeasonPeriod period, String body) {
		if (reviewNoteRepository.countByUserIdAndSeasonYearAndSeason(userId, period.year(), period.season()) >= Limits.MAX_NOTES_PER_SEASON) {
			throw new LimitExceededException("review note limit exceeded");
		}
		LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
		return reviewNoteRepository.save(new ReviewNote(userId, period, body, now));
	}

	/**
	 * 自分のメモを 1 件消し、そのメモの季節を返す（戻る先。季節は画面から受け取らない）。
	 *
	 * @throws NotFoundException 他人のメモ・存在しないメモ（区別しない。設計書 7.8）
	 */
	@Transactional
	public SeasonPeriod delete(Long userId, Long id) {
		ReviewNote note = reviewNoteRepository.findByIdAndUserId(id, userId).orElseThrow(NotFoundException::new);
		reviewNoteRepository.delete(note);
		return note.getPeriod();
	}

}
