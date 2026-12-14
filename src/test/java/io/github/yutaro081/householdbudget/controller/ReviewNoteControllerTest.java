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
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import io.github.yutaro081.householdbudget.dto.NoteView;
import io.github.yutaro081.householdbudget.entity.User;
import io.github.yutaro081.householdbudget.repository.UserRepository;
import io.github.yutaro081.householdbudget.security.LoginUser;
import jakarta.persistence.EntityManager;

/**
 * ふり返りのメモ（issue 052。要件定義書 4.4・5 章、設計書 2.2〜2.7、3.9、3.13、5.19、6.2、6.4、7.5、7.6、7.8）のテスト。
 * 開発用の DB につなぐが、各テストはトランザクションで包まれ、終わると取り消される（行は残らない）。
 * 「今日」は、日本時間の 2026-11-11 00:00（2026年の秋）に固定した Clock（FixedClock20261111Config を共有する）。
 * メモの行は、アプリのクラスに頼らず、JdbcTemplate で入れて、数える（書いた日時を自由に決めるため）。
 * テストのパスワードのハッシュは、ダミーの値。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClock20261111Config.class)
@Transactional
class ReviewNoteControllerTest {

	private static final String SAVE_AUTUMN = "/comparison/notes?year=2026&season=autumn";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private EntityManager entityManager;

	private Long aId;
	private Long bId;
	private RequestPostProcessor asA;

	@BeforeEach
	void createUsers() {
		aId = userRepository.save(new User("rnote1", "dummy-hash-for-test")).getId();
		bId = userRepository.save(new User("rnote2", "dummy-hash-for-test")).getId();
		asA = user(new LoginUser(aId, "rnote1", "x"));
	}

	// ---- 手伝い ----

	/** メモを 1 行入れて、その ID を返す。 */
	private Long insertNote(Long userId, int seasonYear, String season, String body, LocalDateTime createdAt) {
		jdbc.update("INSERT INTO review_notes (user_id, season_year, season, body, created_at) VALUES (?, ?, ?, ?, ?)",
				userId, seasonYear, season, body, Timestamp.valueOf(createdAt));
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}

	private int countNotes(Long userId) {
		entityManager.flush();
		return jdbc.queryForObject("SELECT COUNT(*) FROM review_notes WHERE user_id = ?", Integer.class, userId);
	}

	private boolean noteExists(Long id) {
		entityManager.flush();
		return jdbc.queryForObject("SELECT COUNT(*) FROM review_notes WHERE id = ?", Integer.class, id) == 1;
	}

	private String page(MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	/** 画面の、メモのカードから後ろだけ（表やカードの文と混ざらないように）。 */
	private static String notesSection(String html) {
		int start = html.indexOf("id=\"review-notes\"");
		assertThat(start).as("メモのカード（id=review-notes）がある").isGreaterThanOrEqualTo(0);
		return html.substring(start);
	}

	// ---- 表示（設計書 2.3） ----

	@Test
	void showsOnlyMyNotesOfTheDisplayedSeasonNewestFirst() throws Exception {
		insertNote(aId, 2026, "AUTUMN", "古いメモ", LocalDateTime.of(2026, 11, 9, 10, 0));
		insertNote(aId, 2026, "AUTUMN", "新しいメモ", LocalDateTime.of(2026, 11, 10, 9, 5));
		insertNote(aId, 2026, "AUTUMN", "同じ時刻の1つ目", LocalDateTime.of(2026, 11, 10, 8, 0));
		insertNote(aId, 2026, "AUTUMN", "同じ時刻の2つ目", LocalDateTime.of(2026, 11, 10, 8, 0));
		insertNote(aId, 2026, "SUMMER", "夏のメモ", LocalDateTime.of(2026, 8, 1, 12, 0));
		insertNote(bId, 2026, "AUTUMN", "ほかの人のメモ", LocalDateTime.of(2026, 11, 10, 12, 0));

		String section = notesSection(page(get("/comparison").with(asA)));

		assertThat(section).contains("ふり返りのメモ", "2026/11/10 09:05", "2026/11/09 10:00")
				.doesNotContain("夏のメモ", "ほかの人のメモ", "この季節のメモはまだありません。");
		int newest = section.indexOf("新しいメモ");
		int sameLater = section.indexOf("同じ時刻の2つ目");
		int sameEarlier = section.indexOf("同じ時刻の1つ目");
		int oldest = section.indexOf("古いメモ");
		assertThat(newest).as("新しい順。同じ日時なら、あとから保存したほうが先").isLessThan(sameLater);
		assertThat(sameLater).isLessThan(sameEarlier);
		assertThat(sameEarlier).isLessThan(oldest);
	}

	@Test
	void winterNotesAreShownOnTheWinterPage() throws Exception {
		insertNote(aId, 2025, "WINTER", "冬のメモ", LocalDateTime.of(2026, 1, 5, 21, 30));

		assertThat(notesSection(page(get("/comparison").param("year", "2025").param("season", "winter").with(asA))))
				.contains("冬のメモ", "2026/01/05 21:30");
		assertThat(notesSection(page(get("/comparison").with(asA)))).doesNotContain("冬のメモ");
	}

	@Test
	void emptySeasonShowsTheMessageAndTheFormEvenWithoutCategories() throws Exception {
		String html = page(get("/comparison").with(asA));

		assertThat(html).as("科目が 0 件の案内も出る").contains("先に科目を追加してください。");
		String section = notesSection(html);
		assertThat(section).contains("この季節のメモはまだありません。", "name=\"body\"", "1,000 文字まで",
				"/comparison/notes?year=2026&amp;season=autumn");
	}

	@Test
	void textAreaHasNoMaxLength() throws Exception {
		String section = notesSection(page(get("/comparison").with(asA)));
		assertThat(section).contains("<textarea").doesNotContain("maxlength");
	}

	@Test
	void noteIsShownAsTextWithItsLineBreaks() throws Exception {
		insertNote(aId, 2026, "AUTUMN", "<script>alert(1)</script>", LocalDateTime.of(2026, 11, 10, 9, 0));
		insertNote(aId, 2026, "AUTUMN", "1行目\n2行目", LocalDateTime.of(2026, 11, 10, 9, 1));

		String section = notesSection(page(get("/comparison").with(asA)));

		assertThat(section).contains("&lt;script&gt;alert(1)&lt;/script&gt;").doesNotContain("<script>alert(1)");
		assertThat(section).as("改行は、そのまま文字として出す（<br> に置きかえない）").contains("1行目\n2行目").doesNotContain("<br");
	}

	/** 文の中の金額と割合は、数字と単位だけを太字のクラスで囲む。「約」「予算の」は入れない。文の <p> の中に、余分な空白や改行を入れない（pre-wrap。issue 065） */
	@Test
	void amountsAndPercentagesAreShownBold() throws Exception {
		insertNote(aId, 2026, "AUTUMN", "食費は約 3,000 円で、予算の 77%。\n残り1,200円🍙", LocalDateTime.of(2026, 11, 10, 9, 0));
		String section = notesSection(page(get("/comparison").with(asA)));
		assertThat(section).contains("<p class=\"review-note-body\">食費は約 <span class=\"review-note-number\">3,000 円</span>で、予算の "
				+ "<span class=\"review-note-number\">77%</span>。\n残り<span class=\"review-note-number\">1,200円</span>🍙</p>");
	}

	/** メモは Duet（AI）も書くので、信用しない入力。数字と混ぜた文でも、< > & " ' は文字として出る（th:utext は使わない。設計書 7.5、issue 065） */
	@Test
	void unsafeTextMixedWithNumbersIsShownAsText() throws Exception {
		insertNote(aId, 2026, "AUTUMN", "<script>alert(\"1,200円\")</script> & 'x' 77%<b>5円</b><span class=\"review-note-number\">9</span>", LocalDateTime.of(2026, 11, 10, 9, 0));
		String section = notesSection(page(get("/comparison").with(asA)));
		assertThat(section).contains("<p class=\"review-note-body\">&lt;script&gt;alert(&quot;<span class=\"review-note-number\">1,200円</span>&quot;)"
				+ "&lt;/script&gt; &amp; &#39;x&#39; <span class=\"review-note-number\">77%</span>&lt;b&gt;<span class=\"review-note-number\">5円</span>"
				+ "&lt;/b&gt;&lt;span class=&quot;review-note-number&quot;&gt;9&lt;/span&gt;</p>");
		String body = section.substring(section.indexOf("<p class=\"review-note-body\">"), section.indexOf("</p>", section.indexOf("<p class=\"review-note-body\">")));
		assertThat(body).as("メモの文の中に、本物の印はない（画面の後ろの <script defer> は、アプリのもの）").doesNotContain("<script", "<b>", "\">9</span>");
	}

	/** 画面に渡す部品をつなぐと、保存した文と 1 文字も違わない（issue 065） */
	@Test
	void thePartsJoinToTheSavedText() throws Exception {
		List<String> bodies = List.of("約 3,000 円\n\n  予算の 77%🍙", "<&\"'> 1万2,000円 -500円 3,000-5,000円", "数字なし");
		for (int i = 0; i < bodies.size(); i++) {
			insertNote(aId, 2026, "AUTUMN", bodies.get(i), LocalDateTime.of(2026, 11, 10, 9, i));
		}
		List<String> shown = modelNotes(get("/comparison").with(asA)).stream()
				.map(note -> note.parts().stream().map(NoteText.Part::text).collect(Collectors.joining())).toList();
		assertThat(shown).containsExactlyInAnyOrderElementsOf(bodies);
	}

	@SuppressWarnings("unchecked")
	private List<NoteView> modelNotes(MockHttpServletRequestBuilder request) throws Exception {
		entityManager.flush();
		return (List<NoteView>) mockMvc.perform(request).andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("notes");
	}

	@Test
	void lineBreaksAreShownWithPreWrap() throws IOException {
		String css = Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css"));
		// 今週のメモ（issue 054）の .week-note-body と、セレクタを並べて共有する形（.review-note-body, .week-note-body { … }）も、この規則として読む
		assertThat(css).containsPattern("(?m)^\\.review-note-body(?![\\w-])[^{]*\\{[^}]*white-space:\\s*pre-wrap");
	}

	@Test
	void deleteButtonAsksWithTheDateOnly() throws Exception {
		Long id = insertNote(aId, 2026, "AUTUMN", "ひみつの文", LocalDateTime.of(2026, 11, 10, 9, 5));

		String html = page(get("/comparison").with(asA));
		String section = notesSection(html);

		assertThat(section).contains("action=\"/comparison/notes/" + id + "/delete\"")
				.contains("data-confirm=\"2026/11/10 09:05 のメモを削除します。よろしいですか？\"");
		assertThat(html).as("確認の部品を読み込む").contains("/js/confirm-submit.js");
	}

	@Test
	void resultMessageIsShownInTheNotesCard() throws Exception {
		String html = page(get("/comparison").with(asA).flashAttr("noteMessageKey", "success.saved"));
		assertThat(notesSection(html)).contains("保存しました");
	}

	// ---- 保存（設計書 5.19） ----

	/** 書く欄と「保存」は、一覧（メモがないときは「まだありません」の文）の下。入力エラーで表示し直したときは、書く欄の位置が出る（issue 066） */
	@Test
	void theFormIsBelowTheListAndItsActionPointsBackToTheForm() throws Exception {
		String empty = notesSection(page(get("/comparison").with(asA)));
		assertThat(empty.indexOf("class=\"review-notes-empty\"")).isPositive()
				.isLessThan(empty.indexOf("class=\"review-note-form\""));

		insertNote(aId, 2026, "AUTUMN", "メモ", LocalDateTime.of(2026, 11, 10, 9, 0));
		String section = notesSection(page(get("/comparison").with(asA)));
		int list = section.indexOf("class=\"review-note-list\"");
		assertThat(list).isPositive().isLessThan(section.indexOf("class=\"review-note-form\""));
		assertThat(section).contains("id=\"review-note-form\"", "action=\"/comparison/notes?year=2026&amp;season=autumn#review-note-form\"");
	}

	@Test
	void saveAddsANoteAndGoesBackToTheNotesOfTheSameSeason() throws Exception {
		mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", "今季のふり返り"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/comparison?year=2026&season=autumn#review-notes"))
				.andExpect(flash().attribute("noteMessageKey", "success.saved"));

		entityManager.flush();
		var row = jdbc.queryForMap("SELECT user_id, season_year, season, body, created_at FROM review_notes WHERE user_id = ?", aId);
		assertThat(row.get("user_id")).isEqualTo(aId);
		assertThat(row.get("season_year")).isEqualTo(2026);
		assertThat(row.get("season")).isEqualTo("AUTUMN");
		assertThat(row.get("body")).isEqualTo("今季のふり返り");
		assertThat(((java.time.LocalDateTime) row.get("created_at"))).isEqualTo(LocalDateTime.of(2026, 11, 11, 0, 0));
	}

	@Test
	void saveDoesNotOverwriteButAddsOneByOne() throws Exception {
		insertNote(aId, 2026, "AUTUMN", "前のメモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", "次のメモ"))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(2);
	}

	@Test
	void saveToAnotherSeasonGoesBackToThatSeason() throws Exception {
		mockMvc.perform(post("/comparison/notes?year=2025&season=winter").with(asA).with(csrf()).param("body", "冬のふり返り"))
				.andExpect(redirectedUrl("/comparison?year=2025&season=winter#review-notes"));

		entityManager.flush();
		assertThat(jdbc.queryForObject("SELECT CONCAT(season_year, season) FROM review_notes WHERE user_id = ?", String.class, aId))
				.isEqualTo("2025WINTER");
	}

	@Test
	void saveIgnoresTheUserAndTheDateSentFromTheScreen() throws Exception {
		mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", "メモ")
				.param("userId", String.valueOf(bId)).param("user_id", String.valueOf(bId)).param("id", "1")
				.param("createdAt", "2000-01-01T00:00").param("seasonYear", "2000"))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(1);
		assertThat(countNotes(bId)).isZero();
		assertThat(jdbc.queryForObject("SELECT created_at FROM review_notes WHERE user_id = ?", LocalDateTime.class, aId))
				.isEqualTo(LocalDateTime.of(2026, 11, 11, 0, 0));
	}

	@Test
	void crLfCountsAsOneCharacterAndIsSavedAsLf() throws Exception {
		String body = "a".repeat(500) + "\r\n" + "b".repeat(499);

		mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", body))
				.andExpect(status().is3xxRedirection());

		entityManager.flush();
		String saved = jdbc.queryForObject("SELECT body FROM review_notes WHERE user_id = ?", String.class, aId);
		assertThat(saved).isEqualTo("a".repeat(500) + "\n" + "b".repeat(499)).hasSize(1000);
	}

	@Test
	void surroundingSpacesAndLineBreaksAreRemoved() throws Exception {
		mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", "\r\n　 1行目\r\n\r\n2行目 \r\n"))
				.andExpect(status().is3xxRedirection());

		entityManager.flush();
		assertThat(jdbc.queryForObject("SELECT body FROM review_notes WHERE user_id = ?", String.class, aId))
				.isEqualTo("1行目\n\n2行目");
	}

	@Test
	void thousandCharactersCanBeSaved() throws Exception {
		mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", "あ".repeat(1000)))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(1);
	}

	@Test
	void moreThanThousandCharactersIsAnErrorAndKeepsTheText() throws Exception {
		String body = "い".repeat(1001);

		String html = mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", body))
				.andExpect(status().isOk())
				.andExpect(view().name("comparison/index"))
				.andReturn().getResponse().getContentAsString();

		String section = notesSection(html);
		assertThat(section).contains("メモは1,000文字以内で入力してください", "class=\"field-error\"", body);
		assertThat(html).as("予実比較の画面として表示し直す").contains("<h1>予実比較</h1>");
		assertThat(countNotes(aId)).isZero();
	}

	@ParameterizedTest(name = "空・空白だけ・改行だけ（{0}）は、入力エラー")
	@ValueSource(strings = { "", " ", "　", "\r\n", " \r\n　\t" })
	void blankIsAnError(String body) throws Exception {
		String html = mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", body))
				.andExpect(status().isOk())
				.andExpect(view().name("comparison/index"))
				.andReturn().getResponse().getContentAsString();

		assertThat(notesSection(html)).contains("メモを入力してください");
		assertThat(countNotes(aId)).isZero();
	}

	@Test
	void errorRedisplayKeepsTheNotesListAndTheSeason() throws Exception {
		insertNote(aId, 2025, "WINTER", "冬の前のメモ", LocalDateTime.of(2026, 1, 5, 21, 30));

		String html = mockMvc.perform(post("/comparison/notes?year=2025&season=winter").with(asA).with(csrf()).param("body", ""))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(notesSection(html)).contains("冬の前のメモ", "/comparison/notes?year=2025&amp;season=winter");
	}

	@Test
	void the257thNoteOfASeasonIsRefused() throws Exception {
		for (int i = 0; i < 256; i++) {
			insertNote(aId, 2026, "AUTUMN", "メモ" + i, LocalDateTime.of(2026, 11, 1, 0, 0));
		}

		String html = mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", "257 件目"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(notesSection(html)).contains("この季節のメモは256件までです。要らないメモを削除してから保存してください", "257 件目");
		assertThat(countNotes(aId)).isEqualTo(256);
	}

	@Test
	void the256thNoteCanBeSavedAndOtherPeopleAndSeasonsAreNotCounted() throws Exception {
		for (int i = 0; i < 255; i++) {
			insertNote(aId, 2026, "AUTUMN", "メモ" + i, LocalDateTime.of(2026, 11, 1, 0, 0));
		}
		for (int i = 0; i < 256; i++) {
			insertNote(bId, 2026, "AUTUMN", "B のメモ" + i, LocalDateTime.of(2026, 11, 1, 0, 0));
			insertNote(aId, 2026, "SUMMER", "夏のメモ" + i, LocalDateTime.of(2026, 8, 1, 0, 0));
		}

		mockMvc.perform(post(SAVE_AUTUMN).with(asA).with(csrf()).param("body", "256 件目"))
				.andExpect(status().is3xxRedirection());

		assertThat(countNotes(aId)).isEqualTo(255 + 256 + 1);
	}

	@ParameterizedTest(name = "保存の季節（year={0}, season={1}）が不正なら 404 で、保存しない")
	@CsvSource(value = { "1999,autumn", "2101,spring", "2026,fall", "2026,Autumn", "02026,autumn", "2026,NULL", "NULL,autumn",
			"NULL,NULL", "'',''" }, nullValues = "NULL")
	void invalidSeasonIsNotFound(String year, String season) throws Exception {
		MockHttpServletRequestBuilder request = post("/comparison/notes").with(asA).with(csrf()).param("body", "メモ");
		if (year != null) {
			request.param("year", year);
		}
		if (season != null) {
			request.param("season", season);
		}

		mockMvc.perform(request).andExpect(status().isNotFound());

		assertThat(countNotes(aId)).isZero();
	}

	@Test
	void invalidSeasonIsNotFoundEvenWhenTheTextIsAlsoWrong() throws Exception {
		mockMvc.perform(post("/comparison/notes?year=1999&season=autumn").with(asA).with(csrf()).param("body", ""))
				.andExpect(status().isNotFound());
	}

	// ---- 削除（設計書 5.19、7.8） ----

	@Test
	void deleteRemovesMyNoteAndGoesBackToItsSeason() throws Exception {
		Long id = insertNote(aId, 2025, "WINTER", "冬のメモ", LocalDateTime.of(2026, 1, 5, 21, 30));

		mockMvc.perform(post("/comparison/notes/" + id + "/delete").with(asA).with(csrf()))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/comparison?year=2025&season=winter#review-notes"))
				.andExpect(flash().attribute("noteMessageKey", "success.deleted"));

		assertThat(noteExists(id)).isFalse();
	}

	@Test
	void otherPersonsNoteCannotBeDeleted() throws Exception {
		Long id = insertNote(bId, 2026, "AUTUMN", "B のメモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post("/comparison/notes/" + id + "/delete").with(asA).with(csrf()))
				.andExpect(status().isNotFound());

		assertThat(noteExists(id)).isTrue();
	}

	@Test
	void missingNoteIsNotFound() throws Exception {
		Long id = insertNote(aId, 2026, "AUTUMN", "メモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post("/comparison/notes/" + (id + 1000) + "/delete").with(asA).with(csrf()))
				.andExpect(status().isNotFound());

		assertThat(noteExists(id)).isTrue();
	}

	@ParameterizedTest(name = "削除の ID（{0}）が数字でない・範囲外なら 404")
	@ValueSource(strings = { "abc", "99999999999999999999", "-1" })
	void badIdIsNotFound(String id) throws Exception {
		mockMvc.perform(post("/comparison/notes/" + id + "/delete").with(asA).with(csrf()))
				.andExpect(status().isNotFound());
	}

	// ---- ログインと CSRF（設計書 7.3、7.6） ----

	@ParameterizedTest(name = "未ログインで POST {0} は、ログイン画面へ移動し、何も変わらない")
	@ValueSource(strings = { SAVE_AUTUMN, "/comparison/notes/1/delete" })
	void notLoggedInIsRedirected(String path) throws Exception {
		mockMvc.perform(post(path).with(csrf()).param("body", "メモ"))
				.andExpect(status().is3xxRedirection())
				.andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).endsWith("/login"));
	}

	@Test
	void saveWithoutCsrfTokenIsForbidden() throws Exception {
		mockMvc.perform(post(SAVE_AUTUMN).with(asA).param("body", "メモ"))
				.andExpect(status().isForbidden());

		assertThat(countNotes(aId)).isZero();
	}

	@Test
	void deleteWithoutCsrfTokenIsForbidden() throws Exception {
		Long id = insertNote(aId, 2026, "AUTUMN", "メモ", LocalDateTime.of(2026, 11, 10, 9, 0));

		mockMvc.perform(post("/comparison/notes/" + id + "/delete").with(asA))
				.andExpect(status().isForbidden());

		assertThat(noteExists(id)).isTrue();
	}

}
