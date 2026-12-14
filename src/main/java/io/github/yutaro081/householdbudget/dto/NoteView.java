package io.github.yutaro081.householdbudget.dto;

import java.time.LocalDateTime;
import java.util.List;

import io.github.yutaro081.householdbudget.domain.NoteText;
import io.github.yutaro081.householdbudget.entity.ReviewNote;
import io.github.yutaro081.householdbudget.entity.WeekNote;

/**
 * 画面に出すメモ 1 件（issue 065、設計書 4.7）。ふり返りのメモ（issue 052）と今週のメモ（issue 054）で共有する。
 * 文は、NoteText が「ふつう」と「数字」（金額・割合）に区切った部品の並びで持つ。テンプレートは、部品ごとに th:text で出す（th:utext は使わない。7.5）。
 * Entity は画面に渡さない。
 *
 * @param id        メモの ID（削除のフォームの送り先）
 * @param createdAt 書いた日時（日本時間）
 * @param parts     文の部品の並び。つなぐと、保存した文と同じ
 */
public record NoteView(Long id, LocalDateTime createdAt, List<NoteText.Part> parts) {

	public static NoteView of(ReviewNote note) {
		return new NoteView(note.getId(), note.getCreatedAt(), NoteText.split(note.getBody()));
	}

	public static NoteView of(WeekNote note) {
		return new NoteView(note.getId(), note.getCreatedAt(), NoteText.split(note.getBody()));
	}

}
