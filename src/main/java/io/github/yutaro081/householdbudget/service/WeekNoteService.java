package io.github.yutaro081.householdbudget.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.domain.Limits;
import io.github.yutaro081.householdbudget.domain.WeekPeriod;
import io.github.yutaro081.householdbudget.dto.NoteView;
import io.github.yutaro081.householdbudget.entity.WeekNote;
import io.github.yutaro081.householdbudget.exception.LimitExceededException;
import io.github.yutaro081.householdbudget.exception.NotFoundException;
import io.github.yutaro081.householdbudget.repository.WeekNoteRepository;

/**
 * 今週のメモの一覧・保存・削除（issue 054、設計書 4.5、5.20）。決まりは、ふり返りのメモ（ReviewNoteService）と同じ。
 * <p>
 * 【決まり】最初の引数は、ログイン中のユーザーのID（LoginUser から取り出したもの）。画面から送られた値は使わない（設計書 3.9）。
 * 読む・消すのは、自分のメモだけ。findById は使わない。
 * 書いた日時は、日本時間の Clock から入れる（画面から受け取らない）。秒まで（DB の DATETIME と同じ。設計書 3.14）。
 * 週が今週か先週かは、Controller が確かめてから呼ぶ。
 */
@Service
public class WeekNoteService {

	private final WeekNoteRepository weekNoteRepository;
	private final Clock clock;

	public WeekNoteService(WeekNoteRepository weekNoteRepository, Clock clock) {
		this.weekNoteRepository = weekNoteRepository;
		this.clock = clock;
	}

	/**
	 * 自分の、ある週のメモを、書いた日時の新しい順に全件（同じ日時なら、あとから保存したものが先）。
	 * 画面に出す形（NoteView。文を「ふつう」と「数字」の部品に区切ったもの。issue 065）で返す。
	 */
	@Transactional(readOnly = true)
	public List<NoteView> list(Long userId, WeekPeriod week) {
		return weekNoteRepository.findByUserIdAndWeekStartOrderByCreatedAtDescIdDesc(userId, week.start())
				.stream().map(NoteView::of).toList();
	}

	/**
	 * メモを 1 件足す（上書きしない）。文は、入力チェック（ReviewNoteForm）を通ったもの。
	 *
	 * @throws LimitExceededException その週に、すでに 64 件あるとき（64 件目までは保存でき、65 件目は保存できない）
	 */
	@Transactional
	public WeekNote add(Long userId, WeekPeriod week, String body) {
		if (weekNoteRepository.countByUserIdAndWeekStart(userId, week.start()) >= Limits.MAX_NOTES_PER_WEEK) {
			throw new LimitExceededException("week note limit exceeded");
		}
		LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
		return weekNoteRepository.save(new WeekNote(userId, week, body, now));
	}

	/**
	 * 自分のメモを 1 件消す。週は問わない（先週より前のメモも、ID が分かれば消せる。Q054-12）。
	 *
	 * @throws NotFoundException 他人のメモ・存在しないメモ（区別しない。設計書 7.8）
	 */
	@Transactional
	public void delete(Long userId, Long id) {
		WeekNote note = weekNoteRepository.findByIdAndUserId(id, userId).orElseThrow(NotFoundException::new);
		weekNoteRepository.delete(note);
	}

}
