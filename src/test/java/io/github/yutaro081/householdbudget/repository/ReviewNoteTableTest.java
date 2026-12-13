package io.github.yutaro081.householdbudget.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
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
 * review_notes の表（issue 052。設計書 3.13）の、DB の最後の守り（CHECK・NOT NULL・外部キー・列の大きさ）を確かめる。
 * 開発用の DB につなぐが、各テストはトランザクションで包まれ、終わると取り消される（行は残らない）。
 * 行は、アプリのクラスに頼らず、JdbcTemplate で直接入れる（画面の入力チェックをすり抜けた値を、DB が断るかを見るため）。
 */
@SpringBootTest
@Transactional
class ReviewNoteTableTest {

	@Autowired
	private UserRepository userRepository;
	@Autowired
	private JdbcTemplate jdbc;

	private Long userId;

	@BeforeEach
	void createUser() {
		userId = userRepository.save(new User("rnotetbl", "dummy-hash-for-test")).getId();
	}

	private void insert(Long owner, Integer seasonYear, String season, String body, LocalDateTime createdAt) {
		jdbc.update("INSERT INTO review_notes (user_id, season_year, season, body, created_at) VALUES (?, ?, ?, ?, ?)",
				owner, seasonYear, season, body, createdAt == null ? null : Timestamp.valueOf(createdAt));
	}

	@Test
	void correctRowCanBeSavedUpToThousandCharacters() {
		insert(userId, 2000, "SPRING", "あ".repeat(1000), LocalDateTime.of(2026, 11, 11, 9, 0));
		insert(userId, 2100, "WINTER", "メモ", LocalDateTime.of(2026, 11, 11, 9, 0));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM review_notes WHERE user_id = ?", Integer.class, userId)).isEqualTo(2);
	}

	@ParameterizedTest(name = "DB が断る：year={0}, season={1}, body の長さ={2}, 日時あり={3} → {4}")
	@CsvSource(value = {
			"1999,AUTUMN,1,true,ck_review_notes_season_year",
			"2101,AUTUMN,1,true,ck_review_notes_season_year",
			"2026,FALL,1,true,ck_review_notes_season",
			"NULL,AUTUMN,1,true,'season_year' cannot be null",
			"2026,NULL,1,true,'season' cannot be null",
			"2026,AUTUMN,NULL,true,'body' cannot be null",
			"2026,AUTUMN,1001,true,Data too long for column 'body'",
			"2026,AUTUMN,1,false,'created_at' cannot be null" },
			nullValues = "NULL", quoteCharacter = '"')
	void wrongRowIsRefused(Integer seasonYear, String season, Integer bodyLength, boolean hasDate, String reason) {
		String body = bodyLength == null ? null : "あ".repeat(bodyLength);
		LocalDateTime createdAt = hasDate ? LocalDateTime.of(2026, 11, 11, 9, 0) : null;

		assertThatThrownBy(() -> insert(userId, seasonYear, season, body, createdAt))
				.isInstanceOf(DataAccessException.class)
				.rootCause().hasMessageContaining(reason);
	}

	@Test
	void rowWithoutAnExistingUserIsRefused() {
		Long missingUser = userId + 100000;
		assertThatThrownBy(() -> insert(missingUser, 2026, "AUTUMN", "メモ", LocalDateTime.of(2026, 11, 11, 9, 0)))
				.isInstanceOf(DataAccessException.class)
				.rootCause().hasMessageContaining("fk_review_notes_user");
	}

}
