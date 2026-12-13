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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.github.yutaro081.householdbudget.domain.SeasonPeriod;
import io.github.yutaro081.householdbudget.exception.LimitExceededException;
import io.github.yutaro081.householdbudget.exception.NotFoundException;
import io.github.yutaro081.householdbudget.form.ReviewNoteForm;
import io.github.yutaro081.householdbudget.security.LoginUser;
import io.github.yutaro081.householdbudget.service.ComparisonService;
import io.github.yutaro081.householdbudget.service.ReviewNoteService;
import jakarta.validation.Valid;

/**
 * 予実比較の表示（設計書 2.2、2.4、4.4、5.9）と、画面の下のふり返りのメモの保存・削除（issue 052、設計書 5.19）。
 * 表のデータは変えない。変えるのは、メモだけ。
 * <p>
 * 【決まり】ログイン中のユーザーのIDは、LoginUser から取り出して、Service に必ず渡す。
 * 画面から送られたユーザーIDは使わない（設計書 3.9、6.1）。
 * 年と季節は URL で受け取る。指定しないときは今の季節。範囲外・不正・片方だけの指定は 404 の画面になる。
 * <p>
 * 画面に出す値（科目名・メモの文など）は、テンプレートで th:text を使って出す（th:utext は使わない、設計書 7.5）。
 * メモの保存・削除は POST で、CSRF のトークンが要る（7.6）。
 */
@Controller
@RequestMapping("/comparison")
public class ComparisonController {

	/** メモの結果の文（「保存しました」「削除しました」）を、画面の上ではなく、メモのカードに出すためのキーの名前（設計書 5.19） */
	static final String NOTE_MESSAGE_KEY = "noteMessageKey";

	private final ComparisonService comparisonService;
	private final ReviewNoteService reviewNoteService;
	private final Clock clock;

	public ComparisonController(ComparisonService comparisonService, ReviewNoteService reviewNoteService, Clock clock) {
		this.comparisonService = comparisonService;
		this.reviewNoteService = reviewNoteService;
		this.clock = clock;
	}

	/**
	 * 予実比較の画面。年と季節を指定しないときは、今の季節（日本時間）。
	 * 年と季節の判定は、予算設定と同じ SeasonPeriod.resolve（Q7-1）。空なら NotFoundException（404）。
	 * <p>
	 * 「今日」は 1 回だけ取り、季節の判定にも、見込みにも、同じ日を使う（日付が変わる瞬間でも食い違わない。設計書 B6）。
	 * 表の行・見込み・要約カードの値は、ComparisonService.view が作る。ここでは計算しない（issue 027）。
	 */
	@GetMapping
	public String show(@AuthenticationPrincipal LoginUser loginUser,
			@RequestParam(required = false) String year,
			@RequestParam(required = false) String season,
			Model model) {
		LocalDate today = LocalDate.now(clock);
		SeasonPeriod period = SeasonPeriod.resolve(year, season, today).orElseThrow(NotFoundException::new);
		model.addAttribute("reviewNoteForm", new ReviewNoteForm());
		return showPage(loginUser.getUserId(), period, today, model);
	}

	/**
	 * ふり返りのメモの保存（issue 052、設計書 5.19）。保存するたびに 1 件足す（上書きしない）。
	 * 年と季節は、両方必須（SeasonPeriod.parse。指定なしを「今の季節」にしない。設計書 2.4）。だめなら、入力チェックより先に 404。
	 * 入力エラー・256 件の上限のときは、リダイレクトせずに予実比較を表示し直す（書いた文とエラーを、メモの欄に出す。設計書 6.9）。
	 * 成功したら、同じ季節の予実比較の、メモの位置（#review-notes）へ移る。
	 */
	@PostMapping("/notes")
	public String addNote(@AuthenticationPrincipal LoginUser loginUser,
			@RequestParam(required = false) String year,
			@RequestParam(required = false) String season,
			@Valid @ModelAttribute("reviewNoteForm") ReviewNoteForm reviewNoteForm,
			BindingResult bindingResult,
			Model model,
			RedirectAttributes redirectAttributes) {
		Long userId = loginUser.getUserId();
		SeasonPeriod period = SeasonPeriod.parse(year, season).orElseThrow(NotFoundException::new);
		if (!bindingResult.hasErrors()) {
			try {
				reviewNoteService.add(userId, period, reviewNoteForm.getBody());
				redirectAttributes.addFlashAttribute(NOTE_MESSAGE_KEY, "success.saved");
				return redirectToNotes(period);
			} catch (LimitExceededException e) {
				bindingResult.rejectValue("body", "error.limit.reviewNote");
			}
		}
		return showPage(userId, period, LocalDate.now(clock), model);
	}

	/**
	 * ふり返りのメモの削除（issue 052、設計書 5.19）。ID と user_id で探し、なければ 404（他人のメモと区別しない。7.8）。
	 * 戻る先は、消したメモの季節（画面から季節を受け取らない）。
	 */
	@PostMapping("/notes/{id}/delete")
	public String deleteNote(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long id,
			RedirectAttributes redirectAttributes) {
		SeasonPeriod period = reviewNoteService.delete(loginUser.getUserId(), id);
		redirectAttributes.addFlashAttribute(NOTE_MESSAGE_KEY, "success.deleted");
		return redirectToNotes(period);
	}

	/** 予実比較の画面（表・カード・メモの一覧）。表示と、メモの入力エラーの表示し直しで、同じものを作る。 */
	private String showPage(Long userId, SeasonPeriod period, LocalDate today, Model model) {
		model.addAttribute("view", comparisonService.view(userId, period, today));
		model.addAttribute("notes", reviewNoteService.list(userId, period));
		return "comparison/index";
	}

	/** 同じ季節の予実比較の、メモの位置へ。年と季節は、確かめ済みの値（SeasonPeriod）から作る（数字と決まった英語だけ）。 */
	private static String redirectToNotes(SeasonPeriod period) {
		return "redirect:/comparison?year=" + period.year() + "&season=" + period.season().getUrlName() + "#review-notes";
	}

}
