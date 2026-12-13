package io.github.yutaro081.householdbudget.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import io.github.yutaro081.householdbudget.domain.WeekPeriod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 今週のメモ（テーブル week_notes、issue 054、設計書 3.14）。トップの画面の下で、週ごとに書く。
 * user_id は数値のIDで持つ（P7。ReviewNote と同じ）。week_start は週の始まりの日曜（WeekPeriod.start）。
 * created_at は日本時間の日時（サーバーが入れる）。
 * <p>
 * 保存のたびに 1 行足し、上書きしない（要件定義書 4.5）。そのため、値を変えるメソッドは作らない。
 */
@Entity
@Table(name = "week_notes")
public class WeekNote {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "week_start", nullable = false)
	private LocalDate weekStart;

	@Column(name = "body", nullable = false, length = 1000)
	private String body;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	/** JPA が使う。アプリのコードからは使わない。 */
	protected WeekNote() {
	}

	public WeekNote(Long userId, WeekPeriod week, String body, LocalDateTime createdAt) {
		this.userId = userId;
		this.weekStart = week.start();
		this.body = body;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public Long getUserId() {
		return userId;
	}

	public LocalDate getWeekStart() {
		return weekStart;
	}

	public String getBody() {
		return body;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

}
