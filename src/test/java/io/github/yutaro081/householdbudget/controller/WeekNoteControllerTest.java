package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.domain.NoteText;
import io.github.yutaro081.householdbudget.domain.WeekPeriod;
import io.github.yutaro081.householdbudget.dto.NoteView;
import io.github.yutaro081.householdbudget.entity.Category;
import io.github.yutaro081.householdbudget.entity.User;
import io.github.yutaro081.householdbudget.repository.CategoryRepository;
import io.github.yutaro081.householdbudget.repository.UserRepository;
import io.github.yutaro081.householdbudget.security.LoginUser;
import io.github.yutaro081.householdbudget.service.WeekNoteService;
import jakarta.persistence.EntityManager;

/**
 * 今週のメモ（issue 054。要件定義書 4.5・5 章、設計書 2.2〜2.7、3.9、3.14、5.20、6.2、7.5、7.6、7.8）のテスト。
 * 開発用の DB につなぐが、各テストはトランザクションで包まれ、終わると取り消される（行は残らない）。
 * 「今日」は、日本時間の 2026-11-11（水曜）に固定した Clock（FixedClock20261111Config を共有する）。
 * 今週は 2026-11-08（日）〜11-14（土）、先週は 11-01（日）〜11-07（土）。
 * メモの行は、アプリのクラスに頼らず、JdbcTemplate で入れて、数える（書いた日時を自由に決めるため）。
 * テストのパスワードのハッシュは、ダミーの値。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClock20261111Config.class)
@Transactional
class WeekNoteControllerTest {

	private static final LocalDate THIS_WEEK = LocalDate.of(2026, 11, 8);
	private static final LocalDate LAST_WEEK = LocalDate.of(2026, 11, 1);
	private static final String SAVE_THIS_WEEK = "/week-notes?week=2026-11-08";
	private static final String SAVE_LAST_WEEK = "/week-notes?week=2026-11-01";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private CategoryRepository categoryRepository;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private EntityManager entityManager;

	private Long aId;
	private Long bId;
	private RequestPostProcessor asA;

	@BeforeEach
	void createUsers() {
		aId = userRepository.save(new User("wnote1", "dummy-hash-for-test")).getId();
		bId = userRepository.save(new User("wnote2", "dummy-hash-for-test")).getId();
		asA = user(new LoginUser(aId, "wnote1", "x"));
	}

	// ---- 手伝い ----

	/** メモを 1 行入れて、その ID を返す。 */
	private Long insertNote(Long userId, LocalDate weekStart, String body, LocalDateTime createdAt) {
		jdbc.update("INSERT INTO week_notes (user_id, week_start, body, created_at) VALUES (?, ?, ?, ?)",
				userId, Date.valueOf(weekStart), body, Timestamp.valueOf(createdAt));
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private int countNotes(Long userId) {
		entityManager.flush();
		return jdbc.queryForObject("SELECT COUNT(*) FROM week_notes WHERE user_id = ?", Integer.class, userId);
	}

	private boolean noteExists(Long id) {
		entityManager.flush();
		return jdbc.queryForObject("SELECT COUNT(*) FROM week_notes WHERE id = ?", Integer.class, id) == 1;
	}

	private String page(MockHttpServletRequestBuilder request) throws Exception {
		entityManager.flush();
		return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	/** 画面の、メモのカードから後ろだけ（円グラフやメーターの文と混ざらないように）。 */
	private static String notesSection(String html) {
		int start = html.indexOf("id=\"week-notes\"");
		assertThat(start).as("メモのカード（id=week-notes）がある").isGreaterThanOrEqualTo(0);
		return html.substring(start);
	}

	// ---- 表示（設計書 2.3、5.20） ----

	@Test
	void showsOnlyMyNotesOfThisWeekNewestFirst() throws Exception {
		insertNote(aId, THIS_WEEK, "古いメモ", LocalDateTime.of(2026, 11, 8, 10, 0));
		insertNote(aId, THIS_WEEK, "新しいメモ", LocalDateTime.of(2026, 11, 10, 9, 5));
		insertNote(aId, THIS_WEEK, "同じ時刻の1つ目", LocalDateTime.of(2026, 11, 10, 8, 0));
		insertNote(aId, THIS_WEEK, "同じ時刻の2つ目", LocalDateTime.of(2026, 11, 10, 8, 0));
		insertNote(aId, LAST_WEEK, "先週のメモ", LocalDateTime.of(2026, 11, 7, 23, 0));
		insertNote(aId, LocalDate.of(2026, 11, 15), "来週のメモ", LocalDateTime.of(2026, 11, 10, 7, 0));
		insertNote(bId, THIS_WEEK, "ほかの人のメモ", LocalDateTime.of(2026, 11, 10, 12, 0));

		String section = notesSection(page(get("/").with(asA)));

		assertThat(section).contains("今週のメモ", "2026/11/10 09:05", "2026/11/08 10:00")
				.doesNotContain("先週のメモ", "来週のメモ", "ほかの人のメモ", "今週のメモはまだありません。");
		int newest = section.indexOf("新しいメモ");
		int sameLater = section.indexOf("同じ時刻の2つ目");
		int sameEarlier = section.indexOf("同じ時刻の1つ目");
		int oldest = section.indexOf("古いメモ");
		assertThat(newest).as("新しい順。同じ日時なら、あとから保存したほうが先").isLessThan(sameLater);
		assertThat(sameLater).isLessThan(sameEarlier);
		assertThat(sameEarlier).isLessThan(oldest);
	}

	/** 季節をまたぐ週（11/29〜12/5）も、週の始まりの日で読む（季節は見ない） */
	@Test
	void aWeekAcrossTwoSeasonsIsReadByItsSunday(@Autowired WeekNoteService service) {
		insertNote(aId, LocalDate.of(2026, 11, 29), "秋と冬をまたぐ週", LocalDateTime.of(2026, 12, 2, 9, 0));
		insertNote(aId, LocalDate.of(2026, 12, 6), "次の週", LocalDateTime.of(2026, 12, 6, 9, 0));
		insertNote(bId, LocalDate.of(2026, 11, 29), "ほかの人", LocalDateTime.of(2026, 12, 2, 9, 0));

		assertThat(service.list(aId, new WeekPeriod(LocalDate.of(2026, 11, 29))))
				.extracting(note -> note.parts().stream().map(NoteText.Part::text).collect(Collectors.joining()))
				.containsExactly("秋と冬をまたぐ週");
	}

	@Test
	void cardIsBelowTheTwoColumnsWithTheWeekNextToTheHeading() throws Exception {
		categoryRepository.save(new Category(aId, "食費"));

		String html = page(get("/").with(asA));

		int columns = html.indexOf("class=\"top-columns\"");
		int card = html.indexOf("id=\"week-notes\"");
		assertThat(columns).as("2 列の部分がある").isGreaterThanOrEqualTo(0);
		assertThat(card).as("メモのカードは、2 列の部分のあと").isGreaterThan(columns);
		assertThat(html.substring(html.indexOf("class=\"top-col-right\""), card)).as("右の列の中には入れない")
				.doesNotContain("今週のメモ");
		assertThat(html.substring(card, html.indexOf("</main>"))).as("見出しの右に、今週の期間（円グラフと同じ形）")
				.containsPattern("<h2>今週のメモ</h2>\\s*<p class=\"top-note\">11月8日（日）〜 11月14日（土）</p>");
	}

	@Test
	void emptyWeekShowsTheMessageAndTheFormEvenWithoutCategories() throws Exception {
		String html = page(get("/").with(asA));

		assertThat(html).as("科目が 0 件の案内も出る").contains("先に科目を追加してください。");
		String section = notesSection(html);
		assertThat(section).contains("今週のメモはまだありません。", "name=\"body\"", "1,000 文字まで",
				"action=\"/week-notes?week=2026-11-08#week-note-form\"");
	}

	/** 書く欄と「保存」は、一覧（メモがないときは「まだありません」の文）の下。入力エラーで表示し直したときは、書く欄の位置が出る（issue 066） */
	@Test
	void theFormIsBelowTheListAndItsActionPointsBackToTheForm() throws Exception {
		String empty = notesSection(page(get("/").with(asA)));
		assertThat(empty.indexOf("class=\"week-notes-empty\"")).isPositive()
				.isLessThan(empty.indexOf("class=\"week-note-form\""));

		insertNote(aId, THIS_WEEK, "メモ", LocalDateTime.of(2026, 11, 10, 9, 0));
		String section = notesSection(page(get("/").with(asA)));
		int list = section.indexOf("class=\"week-note-list\"");
		assertThat(list).isPositive().isLessThan(section.indexOf("class=\"week-note-form\""));
		assertThat(section).contains("id=\"week-note-form\"", "action=\"/week-notes?week=2026-11-08#week-note-form\"");
	}

	@Test
	void textAreaHasNoMaxLength() throws Exception {
		String section = notesSection(page(get("/").with(asA)));
		assertThat(section).contains("<textarea").doesNotContain("maxlength");
	}

	@Test
	void noteIsShownAsTextWithItsLineBreaks() throws Exception {
		insertNote(aId, THIS_WEEK, "<script>alert(1)</script>", LocalDateTime.of(2026, 11, 10, 9, 0));
		insertNote(aId, THIS_WEEK, "1行目\n2行目", LocalDateTime.of(2026, 11, 10, 9, 1));

		String section = notesSection(page(get("/").with(asA)));

		assertThat(section).contains("&lt;script&gt;alert(1)&lt;/script&gt;").doesNotContain("<script>alert(1)");
		assertThat(section).as("改行は、そのまま文字として出す（<br> に置きかえない）").contains("1行目\n2行目").doesNotContain("<br");
		assertThat(section).as("文には、改行を見せるトップ用のクラス（CSS は lineBreaksAreShownWithPreWrap）").contains("<p class=\"week-note-body\">");
	}

	/** 文の中の金額と割合は、数字と単位だけを太字のクラスで囲む。「約」「予算の」は入れない。文の <p> の中に、余分な空白や改行を入れない（pre-wrap。issue 065） */
	@Test
	void amountsAndPercentagesAreShownBold() throws Exception {
		insertNote(aId, THIS_WEEK, "食費は約 3,000 円で、予算の 77%。\n残り1,200円🍙", LocalDateTime.of(2026, 11, 10, 9, 0));
		String section = notesSection(page(get("/").with(asA)));
		assertThat(section).contains("<p class=\"week-note-body\">食費は約 <span class=\"week-note-number\">3,000 円</span>で、予算の "
				+ "<span class=\"week-note-number\">77%</span>。\n残り<span class=\"week-note-number\">1,200円</span>🍙</p>");
	}

	/** メモは Duet（AI）も書くので、信用しない入力。数字と混ぜた文でも、< > & " ' は文字として出る（th:utext は使わない。設計書 7.5、issue 065） */
	@Test
	void unsafeTextMixedWithNumbersIsShownAsText() throws Exception {
		insertNote(aId, THIS_WEEK, "<script>alert(\"1,200円\")</script> & 'x' 77%<b>5円</b><span class=\"week-note-number\">9</span>", LocalDateTime.of(2026, 11, 10, 9, 0));
		String section = notesSection(page(get("/").with(asA)));
		assertThat(section).contains("<p class=\"week-note-body\">&lt;script&gt;alert(&quot;<span class=\"week-note-number\">1,200円</span>&quot;)"
				+ "&lt;/script&gt; &amp; &#39;x&#39; <span class=\"week-note-number\">77%</span>&lt;b&gt;<span class=\"week-note-number\">5円</span>"
				+ "&lt;/b&gt;&lt;span class=&quot;week-note-number&quot;&gt;9&lt;/span&gt;</p>");
		String body = section.substring(section.indexOf("<p class=\"week-note-body\">"), section.indexOf("</p>", section.indexOf("<p class=\"week-note-body\">")));
		assertThat(body).as("メモの文の中に、本物の印はない（画面の後ろの <script defer> は、アプリのもの）").doesNotContain("<script", "<b>", "\">9</span>");
	}

	/** 画面に渡す部品をつなぐと、保存した文と 1 文字も違わない（issue 065） */
	@Test
	void thePartsJoinToTheSavedText() throws Exception {
		List<String> bodies = List.of("約 3,000 円\n\n  予算の 77%🍙", "<&\"'> 1万2,000円 -500円 3,000-5,000円", "数字なし");
		for (int i = 0; i < bodies.size(); i++) {
			insertNote(aId, THIS_WEEK, bodies.get(i), LocalDateTime.of(2026, 11, 10, 9, i));
		}
		List<String> shown = modelNotes(get("/").with(asA)).stream()
				.map(note -> note.parts().stream().map(NoteText.Part::text).collect(Collectors.joining())).toList();
		assertThat(shown).containsExactlyInAnyOrderElementsOf(bodies);
	}

	@SuppressWarnings("unchecked")
	private List<NoteView> modelNotes(MockHttpServletRequestBuilder request) throws Exception {
		entityManager.flush();
		return (List<NoteView>) mockMvc.perform(request).andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("weekNotes");
	}

	/** 太字の規則は、太字だけ（色・下地・下線を付けない。リンクに見えないように。issue 065） */
	@Test
	void numberRuleIsBoldOnly() throws IOException {
		String css = css();
		int start = css.indexOf(".review-note-number,");
		assertThat(start).isPositive();
		String rule = css.substring(start, css.indexOf("}", start));
		assertThat(rule).containsPattern("font-weight:\\s*700").doesNotContain("color", "background", "text-decoration", "border");
	}

	/** 改行を見せる CSS（white-space: pre-wrap）は、ふり返りのメモと 1 つの規則を共有する */
	@Test
	void lineBreaksAreShownWithPreWrap() throws IOException {
		assertThat(css()).containsPattern("(?m)^\\.review-note-body,\\s*\\.week-note-body\\s*\\{[^}]*white-space:\\s*pre-wrap");
	}

	/**
	 * トップのメモは、トップ用のクラス（week-note…）を付け、予実比較のクラス（review-note…）は使い回さない。
	 * 見た目は、ふり返りのメモと値が全部同じなので、CSS はセレクタを並べて 1 つの規則を共有する
	 * （値は 1 か所。設計書 2.3。issue 041 の .top-note, .comparison-note と同じ形）。片方だけの規則は置かない（見た目がそろわなくなるため）。
	 */
	@Test
	void usesItsOwnClassesAndSharesTheRulesWithTheReviewNotes() throws Exception {
		String empty = page(get("/").with(asA));
		insertNote(aId, THIS_WEEK, "メモ 500円", LocalDateTime.of(2026, 11, 10, 9, 0));
		String withNote = page(get("/").with(asA));

		assertThat(empty).contains("class=\"week-note-form\"", "class=\"week-note-actions\"", "class=\"week-notes-empty\"")
				.doesNotContain("review-note");
		assertThat(withNote).contains("class=\"week-note-list\"", "class=\"week-note\"", "class=\"week-note-head\"",
				"class=\"week-note-date\"", "class=\"week-note-body\"", "class=\"week-note-number\"")
				.doesNotContain("review-note");

		String css = css();
		for (String name : List.of("note-form", "note-actions", "note-number", "notes-empty", "note-list", "note", "note-head", "note-date", "note-body")) {
			String review = "\\.review-" + name;
			String week = "\\.week-" + name;
			assertThat(css).as(".review-" + name + " と .week-" + name + " を並べた規則がある")
					.containsPattern("(?m)^" + review + ",\\s*" + week + "\\s*\\{");
			assertThat(css.split(week + "(?![\\w-])", -1).length - 1).as(".week-" + name + " を書くのは、共有の規則の 1 か所だけ")
					.isEqualTo(1);
			assertThat(css).as(".review-" + name + " だけの規則はない").doesNotContainPattern("(?m)^" + review + "\\s*\\{");
		}
	}

	/** style.css の中身（コメントの中の文字は数えない） */
	private static String css() throws IOException {
		return Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css")).replaceAll("(?s)/\\*.*?\\*/", "");
	}

	@Test
	void deleteButtonAsksWithTheDateOnlyAndTheScriptIsLoadedOnce() throws Exception {
		Long id = insertNote(aId, THIS_WEEK, "ひみつの文", LocalDateTime.of(2026, 11, 10, 9, 5));

		String html = page(get("/").with(asA));
		String section = notesSection(html);

		assertThat(section).contains("action=\"/week-notes/" + id + "/delete\"")
				.contains("data-confirm=\"2026/11/10 09:05 のメモを削除します。よろしいですか？\"");
		assertThat(html.split("/js/confirm-submit.js", -1).length - 1).as("確認の部品を 1 回だけ読み込む").isEqualTo(1);
		assertThat(html).contains("<script defer src=\"/js/confirm-submit.js\"></script>");
	}

	@Test
	void resultMessageIsShownInTheNotesCard() throws Exception {
		String html = page(get("/").with(asA).flashAttr("noteMessageKey", "success.saved"));
		assertThat(notesSection(html)).contains("保存しました");
	}

	@Test
	void lastWeekMessageIsShownInTheNotesCard() throws Exception {
		String html = page(get("/").with(asA).flashAttr("savedToLastWeek", new WeekPeriod(LAST_WEEK)));
		assertThat(notesSection(html)).contains("先週（11月1日〜11月7日）のメモとして保存しました。トップには、今週のメモだけが出ます。")
				.doesNotContain("保存しました</span>");
	}

	// ---- 保存（設計書 5.20） ----

	@Test
	void saveToThisWeekAddsANoteAndGoesBackToTheNotes() throws Exception {
		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", "今週のふり返り"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/#week-notes"))
				.andExpect(flash().attribute("noteMessageKey", "success.saved"))
				.andExpect(flash().attributeCount(1));

		entityManager.flush();
		var row = jdbc.queryForMap("SELECT user_id, week_start, body, created_at FROM week_notes WHERE user_id = ?", aId);
		assertThat(row.get("user_id")).isEqualTo(aId);
		assertThat(row.get("week_start")).isEqualTo(Date.valueOf(THIS_WEEK));
		assertThat(row.get("body")).isEqualTo("今週のふり返り");
		assertThat(row.get("created_at")).isEqualTo(LocalDateTime.of(2026, 11, 11, 0, 0));
	}

	@Test
	void saveToLastWeekGoesToLastWeekAndSaysSo() throws Exception {
		mockMvc.perform(post(SAVE_LAST_WEEK).with(asA).with(csrf()).param("body", "週の変わり目に書いたメモ"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/#week-notes"))
				.andExpect(flash().attribute("savedToLastWeek", new WeekPeriod(LAST_WEEK)))
				.andExpect(flash().attributeCount(1));

		entityManager.flush();
		assertThat(jdbc.queryForObject("SELECT week_start FROM week_notes WHERE user_id = ?", LocalDate.class, aId)).isEqualTo(LAST_WEEK);
		assertThat(notesSection(page(get("/").with(asA)))).as("トップには、今週のメモだけが出る").doesNotContain("週の変わり目に書いたメモ");
	}

	@Test
	void saveDoesNotOverwriteButAddsOneByOne() throws Exception {
		insertNote(aId, THIS_WEEK, "前のメモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", "次のメモ"))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(2);
	}

	@Test
	void saveIgnoresTheUserAndTheDateSentFromTheScreen() throws Exception {
		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", "メモ")
				.param("userId", String.valueOf(bId)).param("user_id", String.valueOf(bId)).param("id", "1")
				.param("createdAt", "2000-01-01T00:00").param("weekStart", "2000-02-27").param("week_start", "2000-02-27"))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(1);
		assertThat(countNotes(bId)).isZero();
		var row = jdbc.queryForMap("SELECT week_start, created_at FROM week_notes WHERE user_id = ?", aId);
		assertThat(row.get("week_start")).isEqualTo(Date.valueOf(THIS_WEEK));
		assertThat(row.get("created_at")).isEqualTo(LocalDateTime.of(2026, 11, 11, 0, 0));
	}

	@Test
	void crLfCountsAsOneCharacterAndIsSavedAsLf() throws Exception {
		String body = "a".repeat(500) + "\r\n" + "b".repeat(499);

		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", body))
				.andExpect(status().is3xxRedirection());

		entityManager.flush();
		String saved = jdbc.queryForObject("SELECT body FROM week_notes WHERE user_id = ?", String.class, aId);
		assertThat(saved).isEqualTo("a".repeat(500) + "\n" + "b".repeat(499)).hasSize(1000);
	}

	@Test
	void surroundingSpacesAndLineBreaksAreRemoved() throws Exception {
		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", "\r\n　 1行目\r\n\r\n2行目 \r\n"))
				.andExpect(status().is3xxRedirection());

		entityManager.flush();
		assertThat(jdbc.queryForObject("SELECT body FROM week_notes WHERE user_id = ?", String.class, aId))
				.isEqualTo("1行目\n\n2行目");
	}

	@Test
	void thousandCharactersCanBeSaved() throws Exception {
		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", "あ".repeat(1000)))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(1);
	}

	@Test
	void moreThanThousandCharactersIsAnErrorAndKeepsTheText() throws Exception {
		String body = "い".repeat(1001);

		String html = mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", body))
				.andExpect(status().isOk())
				.andExpect(view().name("top/index"))
				.andReturn().getResponse().getContentAsString();

		String section = notesSection(html);
		assertThat(section).contains("メモは1,000文字以内で入力してください", "class=\"field-error\"", body);
		assertThat(html).as("トップとして表示し直す（見出しの季節も出る）").contains("2026年 秋（9月〜11月）");
		assertThat(countNotes(aId)).isZero();
	}

	@ParameterizedTest(name = "空・空白だけ・改行だけ（{0}）は、入力エラー")
	@ValueSource(strings = { "", " ", "　", "\r\n", " \r\n　\t" })
	void blankIsAnError(String body) throws Exception {
		String html = mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", body))
				.andExpect(status().isOk())
				.andExpect(view().name("top/index"))
				.andReturn().getResponse().getContentAsString();

		assertThat(notesSection(html)).contains("メモを入力してください");
		assertThat(countNotes(aId)).isZero();
	}

	@Test
	void bodyMissingIsAnErrorToo() throws Exception {
		String html = mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(view().name("top/index"))
				.andReturn().getResponse().getContentAsString();

		assertThat(notesSection(html)).contains("メモを入力してください");
		assertThat(countNotes(aId)).isZero();
	}

	/** 先週あての保存がエラーのとき：一覧は今週のまま、書く欄の送り先は送られてきた週（先週）のまま */
	@Test
	void errorRedisplayKeepsThisWeeksListAndThePostedWeek() throws Exception {
		insertNote(aId, THIS_WEEK, "今週の前のメモ", LocalDateTime.of(2026, 11, 9, 21, 30));
		insertNote(aId, LAST_WEEK, "先週の前のメモ", LocalDateTime.of(2026, 11, 2, 21, 30));

		String html = mockMvc.perform(post(SAVE_LAST_WEEK).with(asA).with(csrf()).param("body", ""))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(notesSection(html)).contains("今週の前のメモ", "action=\"/week-notes?week=2026-11-01#week-note-form\"")
				.doesNotContain("先週の前のメモ", "week=2026-11-08");
	}

	@Test
	void the65thNoteOfAWeekIsRefused() throws Exception {
		for (int i = 0; i < 64; i++) {
			insertNote(aId, THIS_WEEK, "メモ" + i, LocalDateTime.of(2026, 11, 9, 0, 0));
		}

		String html = mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", "65 件目"))
				.andExpect(status().isOk())
				.andExpect(view().name("top/index"))
				.andReturn().getResponse().getContentAsString();

		assertThat(notesSection(html)).contains("この週のメモは64件までです。要らないメモを削除してから保存してください", "65 件目");
		assertThat(countNotes(aId)).isEqualTo(64);
	}

	@Test
	void the65thNoteOfLastWeekIsRefusedToo() throws Exception {
		for (int i = 0; i < 64; i++) {
			insertNote(aId, LAST_WEEK, "メモ" + i, LocalDateTime.of(2026, 11, 2, 0, 0));
		}

		mockMvc.perform(post(SAVE_LAST_WEEK).with(asA).with(csrf()).param("body", "65 件目"))
				.andExpect(status().isOk());

		assertThat(countNotes(aId)).isEqualTo(64);
	}

	@Test
	void the64thNoteCanBeSavedAndOtherPeopleAndWeeksAreNotCounted() throws Exception {
		for (int i = 0; i < 63; i++) {
			insertNote(aId, THIS_WEEK, "メモ" + i, LocalDateTime.of(2026, 11, 9, 0, 0));
		}
		for (int i = 0; i < 64; i++) {
			insertNote(bId, THIS_WEEK, "B のメモ" + i, LocalDateTime.of(2026, 11, 9, 0, 0));
			insertNote(aId, LAST_WEEK, "先週のメモ" + i, LocalDateTime.of(2026, 11, 2, 0, 0));
		}

		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).with(csrf()).param("body", "64 件目"))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(63 + 64 + 1);
	}

	/**
	 * 週が、日曜でない・形が違う・実在しない・2 週以上前・来週・空 なら 404 で、保存しない（設計書 5.20、7.8）。
	 * null は、week を送らないとき。
	 */
	@ParameterizedTest(name = "保存の週（week={0}）が不正なら 404 で、保存しない")
	@NullSource
	@ValueSource(strings = { "", "2026-11-09", "2026-11-11", "2026-11-8", "20261108", "2026/11/08", "2026-11-08 ", "２０２６-11-08",
			"2026-10-25", "2026-11-15", "2026-11-22", "2000-02-27", "2027-02-29", "abc" })
	void invalidWeekIsNotFound(String week) throws Exception {
		MockHttpServletRequestBuilder request = post("/week-notes").with(asA).with(csrf()).param("body", "メモ");
		if (week != null) {
			request.param("week", week);
		}

		mockMvc.perform(request).andExpect(status().isNotFound());

		assertThat(countNotes(aId)).isZero();
	}

	@Test
	void weekGivenTwiceIsNotFound() throws Exception {
		mockMvc.perform(post("/week-notes").param("week", "2026-11-08", "2026-11-08").with(asA).with(csrf()).param("body", "メモ"))
				.andExpect(status().isNotFound());

		assertThat(countNotes(aId)).isZero();
	}

	/** 週は、入力チェックより先に確かめる（文がだめでも、週がだめなら 404） */
	@Test
	void invalidWeekIsNotFoundEvenWhenTheTextIsAlsoWrong() throws Exception {
		mockMvc.perform(post("/week-notes?week=2026-10-25").with(asA).with(csrf()).param("body", ""))
				.andExpect(status().isNotFound());
	}

	// ---- 削除（設計書 5.20、7.8） ----

	@Test
	void deleteRemovesMyNoteAndGoesBackToTheNotes() throws Exception {
		Long id = insertNote(aId, THIS_WEEK, "今週のメモ", LocalDateTime.of(2026, 11, 10, 21, 30));

		mockMvc.perform(post("/week-notes/" + id + "/delete").with(asA).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/#week-notes"))
				.andExpect(flash().attribute("noteMessageKey", "success.deleted"));

		assertThat(noteExists(id)).isFalse();
	}

	/** 週は問わない（先週より前のメモも、ID が分かれば消せる。画面には出ない。Q054-12） */
	@Test
	void deleteWorksForAnOlderWeekToo() throws Exception {
		Long id = insertNote(aId, LocalDate.of(2026, 10, 4), "前のメモ", LocalDateTime.of(2026, 10, 5, 21, 30));

		mockMvc.perform(post("/week-notes/" + id + "/delete").with(asA).with(csrf()))
				.andExpect(status().is3xxRedirection());

		assertThat(noteExists(id)).isFalse();
	}

	@Test
	void otherPersonsNoteCannotBeDeleted() throws Exception {
		Long id = insertNote(bId, THIS_WEEK, "B のメモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post("/week-notes/" + id + "/delete").with(asA).with(csrf()))
				.andExpect(status().isNotFound());

		assertThat(noteExists(id)).isTrue();
	}

	@Test
	void missingNoteIsNotFound() throws Exception {
		Long id = insertNote(aId, THIS_WEEK, "メモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post("/week-notes/" + (id + 1000) + "/delete").with(asA).with(csrf()))
				.andExpect(status().isNotFound());

		assertThat(noteExists(id)).isTrue();
	}

	@ParameterizedTest(name = "削除の ID（{0}）が数字でない・範囲外なら 404")
	@ValueSource(strings = { "abc", "99999999999999999999", "-1" })
	void badIdIsNotFound(String id) throws Exception {
		mockMvc.perform(post("/week-notes/" + id + "/delete").with(asA).with(csrf()))
				.andExpect(status().isNotFound());
	}

	// ---- ログインと CSRF（設計書 7.3、7.6） ----

	@ParameterizedTest(name = "未ログインで POST {0} は、ログイン画面へ移動し、何も変わらない")
	@ValueSource(strings = { SAVE_THIS_WEEK, "/week-notes/1/delete" })
	void notLoggedInIsRedirected(String path) throws Exception {
		mockMvc.perform(post(path).with(csrf()).param("body", "メモ"))
				.andExpect(status().is3xxRedirection())
				.andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).endsWith("/login"));
	}

	@Test
	void saveWithoutCsrfTokenIsForbidden() throws Exception {
		mockMvc.perform(post(SAVE_THIS_WEEK).with(asA).param("body", "メモ"))
				.andExpect(status().isForbidden());

		assertThat(countNotes(aId)).isZero();
	}

	@Test
	void deleteWithoutCsrfTokenIsForbidden() throws Exception {
		Long id = insertNote(aId, THIS_WEEK, "メモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post("/week-notes/" + id + "/delete").with(asA))
				.andExpect(status().isForbidden());

		assertThat(noteExists(id)).isTrue();
	}

}
