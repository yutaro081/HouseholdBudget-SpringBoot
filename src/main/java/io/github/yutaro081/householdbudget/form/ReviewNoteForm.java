package io.github.yutaro081.householdbudget.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * ふり返りのメモの入力を受け取るクラス（issue 052、設計書 4.7、6.2、6.4）。
 * 文は、必須、1,000文字以下（要件定義書 5章）。1 季節 256 件の上限は、Service が確認する。
 * エラーメッセージのキーは、注釈の名前.reviewNoteForm.body（messages.properties、G6）。
 * <p>
 * user_id・年・季節・書いた日時・ID は持たない（画面から指定させない。設計書 3.9、6.1）。
 * 年と季節は URL から受け取り、Controller が確かめる。
 */
public class ReviewNoteForm {

	@NotBlank
	@Size(max = 1000)
	private String body;

	public String getBody() {
		return body;
	}

	/**
	 * 改行（CRLF・CR）を LF にそろえてから、前後の空白（全角を含む）と改行を取り除く（設計書 6.4）。途中の空白と改行は残す。
	 * ブラウザは改行を CRLF で送るので、そろえないと、改行を 2 文字と数えてしまう（要件定義書 5章：改行は 1 文字）。
	 */
	public void setBody(String body) {
		this.body = (body == null) ? null : body.replace("\r\n", "\n").replace('\r', '\n').strip();
	}

}
