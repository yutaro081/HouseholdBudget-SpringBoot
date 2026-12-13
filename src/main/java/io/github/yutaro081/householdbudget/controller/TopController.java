package io.github.yutaro081.householdbudget.controller;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.github.yutaro081.householdbudget.domain.WeekPeriod;
import io.github.yutaro081.householdbudget.exception.LimitExceededException;
import io.github.yutaro081.householdbudget.exception.NotFoundException;
import io.github.yutaro081.householdbudget.form.ReviewNoteForm;
import io.github.yutaro081.householdbudget.security.LoginUser;
import io.github.yutaro081.householdbudget.service.TopService;
import io.github.yutaro081.householdbudget.service.WeekNoteService;
import jakarta.validation.Valid;

/**
 * トップ（GET /）の表示（設計書 2.2、2.3、5.11、Q010-1）と、画面の下の今週のメモの保存・削除（issue 054、設計書 5.20）。
 * ログイン後の最初の画面。ログインしていなければ、先にログイン画面へ移動する。データを変えるのは、メモだけ。
 * <p>
 * 【決まり】ログイン中のユーザーのIDは、LoginUser から取り出して、Service に必ず渡す（設計書 3.9）。
 * 「今日」は日本時間の Clock から1回だけ取る（設計書 B6）。
 * 画面に出す値（科目名・メモの文など）は、テンプレートで th:text を使って出す（th:utext は使わない、設計書 7.5）。
 * メモの保存・削除は POST で、CSRF のトークンが要る（7.6）。
 */
@Controller
public class TopController {

	/** メモの結果の文（「保存しました」「削除しました」）を、画面の上ではなく、メモのカードに出すためのキーの名前（設計書 5.20） */
	static final String NOTE_MESSAGE_KEY = "noteMessageKey";

	/** 先週に保存したときに渡す、先週の週（画面が「先週（○月○日〜○月○日）のメモとして保存しました。…」を出す。Q054-5） */
	static final String SAVED_TO_LAST_WEEK = "savedToLastWeek";

	private final TopService topService;
	private final WeekNoteService weekNoteService;
	private final Clock clock;

	public TopController(TopService topService, WeekNoteService weekNoteService, Clock clock) {
		this.topService = topService;
		this.weekNoteService = weekNoteService;
		this.clock = clock;
	}

	@GetMapping("/")
	public String show(@AuthenticationPrincipal LoginUser loginUser, Model model) {
		LocalDate today = LocalDate.now(clock);
		model.addAttribute("weekNoteForm", new ReviewNoteForm());
		return showPage(loginUser.getUserId(), today, WeekPeriod.containing(today), model);
	}

	/**
	 * 今週のメモの保存（issue 054、設計書 5.20）。保存するたびに 1 件足す（上書きしない）。
	 * 週は必須で、今週か先週だけ（WeekPeriod.parse。指定なしを「今週」にしない）。だめなら、入力チェックより先に 404。
	 * 入力エラー・64 件の上限のときは、リダイレクトせずにトップを表示し直す（書いた文とエラーを、メモの欄に出す。
	 * 一覧は今週のまま、書く欄の送り先は送られてきた週のまま）。
	 * 成功したら、トップのメモの位置（#week-notes）へ移る。先週に入ったときは、先週に入ったことを知らせる。
	 */
	@PostMapping("/week-notes")
	public String addNote(@AuthenticationPrincipal LoginUser loginUser,
			@RequestParam(required = false) String week,
			@Valid @ModelAttribute("weekNoteForm") ReviewNoteForm weekNoteForm,
			BindingResult bindingResult,
			Model model,
			RedirectAttributes redirectAttributes) {
		Long userId = loginUser.getUserId();
		LocalDate today = LocalDate.now(clock);
		WeekPeriod thisWeek = WeekPeriod.containing(today);
		WeekPeriod noteWeek = WeekPeriod.parse(week)
				.filter(w -> w.equals(thisWeek) || w.equals(thisWeek.previous()))
				.orElseThrow(NotFoundException::new);
		if (!bindingResult.hasErrors()) {
			try {
				weekNoteService.add(userId, noteWeek, weekNoteForm.getBody());
				if (noteWeek.equals(thisWeek)) {
					redirectAttributes.addFlashAttribute(NOTE_MESSAGE_KEY, "success.saved");
				} else {
					redirectAttributes.addFlashAttribute(SAVED_TO_LAST_WEEK, noteWeek);
				}
				return "redirect:/#week-notes";
			} catch (LimitExceededException e) {
				bindingResult.rejectValue("body", "error.limit.weekNote");
			}
		}
		return showPage(userId, today, noteWeek, model);
	}

	/**
	 * 今週のメモの削除（issue 054、設計書 5.20）。ID と user_id で探し、なければ 404（他人のメモと区別しない。7.8）。
	 * 週は問わない。戻る先は、トップのメモの位置。
	 */
	@PostMapping("/week-notes/{id}/delete")
	public String deleteNote(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long id,
			RedirectAttributes redirectAttributes) {
		weekNoteService.delete(loginUser.getUserId(), id);
		redirectAttributes.addFlashAttribute(NOTE_MESSAGE_KEY, "success.deleted");
		return "redirect:/#week-notes";
	}

	/**
	 * トップの画面（メーター・円グラフ・今週のメモの一覧）。表示と、メモの入力エラーの表示し直しで、同じものを作る。
	 * 一覧は、いつも今週のメモ。noteWeek は、書く欄の送り先の週（表示のときは今週、表示し直しのときは送られてきた週）。
	 */
	private String showPage(Long userId, LocalDate today, WeekPeriod noteWeek, Model model) {
		model.addAttribute("top", topService.top(userId, today));
		model.addAttribute("weekNotes", weekNoteService.list(userId, WeekPeriod.containing(today)));
		model.addAttribute("noteWeek", noteWeek);
		return "top/index";
	}

}
