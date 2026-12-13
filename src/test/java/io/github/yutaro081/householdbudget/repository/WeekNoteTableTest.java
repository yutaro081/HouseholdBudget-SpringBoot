package io.github.yutaro081.householdbudget.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import io.github.yutaro081.householdbudget.entity.User;

/**
 * week_notes の表（issue 054。設計書 3.14）の、DB の最後の守り（CHECK・NOT NULL・外部キー・列の大きさ）を確かめる。
 * 開発用の DB につなぐが、各テストはトランザクションで包まれ、終わると取り消される（行は残らない）。
 * 行は、アプリのクラスに頼らず、JdbcTemplate で直接入れる（画面の入力チェックをすり抜けた値を、DB が断るかを見るため）。
 */
@SpringBootTest
@Transactional
class WeekNoteTableTest {

	@Autowired
	private UserRepository userRepository;
	@Autowired
	private JdbcTemplate jdbc;

	private Long userId;

	@BeforeEach
	void createUser() {
		userId = userRepository.save(new User("wnotetbl", "dummy-hash-for-test")).getId();
	}

	private void insert(Long owner, LocalDate weekStart, String body, LocalDateTime createdAt) {
		jdbc.update("INSERT INTO week_notes (user_id, week_start, body, created_at) VALUES (?, ?, ?, ?)",
				owner, weekStart == null ? null : Date.valueOf(weekStart), body, createdAt == null ? null : Timestamp.valueOf(createdAt));
	}

	/** 範囲の両はし（2000-02-27 と 2100-12-26。どちらも日曜）と、1,000 文字は入る */
	@Test
	void correctRowCanBeSavedAtBothEndsUpToThousandCharacters() {
		insert(userId, LocalDate.of(2000, 2, 27), "あ".repeat(1000), LocalDateTime.of(2026, 11, 11, 9, 0));
		insert(userId, LocalDate.of(2100, 12, 26), "メモ", LocalDateTime.of(2026, 11, 11, 9, 0));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM week_notes WHERE user_id = ?", Integer.class, userId)).isEqualTo(2);
	}

	@ParameterizedTest(name = "DB が断る：week_start={0}, body の長さ={1}, 日時あり={2} → {3}")
	@CsvSource(value = {
			"2026-11-09,1,true,ck_week_notes_week_start_sunday",
			"2026-11-14,1,true,ck_week_notes_week_start_sunday",
			"2000-02-20,1,true,ck_week_notes_week_start_range",
			"2101-01-02,1,true,ck_week_notes_week_start_range",
			"NULL,1,true,'week_start' cannot be null",
			"2026-11-08,NULL,true,'body' cannot be null",
			"2026-11-08,1001,true,Data too long for column 'body'",
			"2026-11-08,1,false,'created_at' cannot be null" },
			nullValues = "NULL", quoteCharacter = '"')
	void wrongRowIsRefused(LocalDate weekStart, Integer bodyLength, boolean hasDate, String reason) {
		String body = bodyLength == null ? null : "あ".repeat(bodyLength);
		LocalDateTime createdAt = hasDate ? LocalDateTime.of(2026, 11, 11, 9, 0) : null;

		assertThatThrownBy(() -> insert(userId, weekStart, body, createdAt))
				.isInstanceOf(DataAccessException.class)
				.rootCause().hasMessageContaining(reason);
	}

	@Test
	void rowWithoutAnExistingUserIsRefused() {
		Long missingUser = userId + 100000;
		assertThatThrownBy(() -> insert(missingUser, LocalDate.of(2026, 11, 8), "メモ", LocalDateTime.of(2026, 11, 11, 9, 0)))
				.isInstanceOf(DataAccessException.class)
				.rootCause().hasMessageContaining("fk_week_notes_user");
	}

}
