package io.github.yutaro081.householdbudget.entity;

import java.time.LocalDateTime;

import io.github.yutaro081.householdbudget.domain.Season;
import io.github.yutaro081.householdbudget.domain.SeasonPeriod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * ふり返りのメモ（テーブル review_notes、issue 052、設計書 3.13）。予実比較の画面の下で、季節ごとに書く。
 * user_id は数値のIDで持つ（P7。Budget と同じ）。season は、Season の名前（SPRING など）を文字で保存する。
 * season_year は季節の年で、冬は12月がある年（2.4、5.8）。created_at は日本時間の日時（サーバーが入れる）。
 * <p>
 * 保存のたびに 1 行足し、上書きしない（要件定義書 4.4）。そのため、値を変えるメソッドは作らない。
 */
@Entity
@Table(name = "review_notes")
public class ReviewNote {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "season_year", nullable = false)
	private int seasonYear;

	@Enumerated(EnumType.STRING)
	@Column(name = "season", nullable = false, length = 6)
	private Season season;

	@Column(name = "body", nullable = false, length = 1000)
	private String body;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	/** JPA が使う。アプリのコードからは使わない。 */
	protected ReviewNote() {
	}

	public ReviewNote(Long userId, SeasonPeriod period, String body, LocalDateTime createdAt) {
		this.userId = userId;
		this.seasonYear = period.year();
		this.season = period.season();
		this.body = body;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public Long getUserId() {
		return userId;
	}

	public int getSeasonYear() {
		return seasonYear;
	}

	public Season getSeason() {
		return season;
	}

	/** このメモの季節（削除のあとに戻る先。設計書 5.19）。 */
	public SeasonPeriod getPeriod() {
		return new SeasonPeriod(seasonYear, season);
	}

	public String getBody() {
		return body;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

}
