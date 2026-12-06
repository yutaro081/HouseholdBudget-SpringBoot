package io.github.yutaro081.householdbudget;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * いつもの科目の JavaScript（static/js/usual-choice.js。issue 042）が、決まりを守っていることの確認
 * （設計書 1.1、2.3、7.5。要件定義書 7 章「画面を JavaScript で組み立てない」「サーバーへの通信はしない」）。
 * ブラウザで動かすものではなく、ファイルの文字を検索するだけ。Spring もデータベースも使わない。動きは、本人がブラウザで確かめる。
 */
class UsualChoiceScriptTest {

	private static final Path SCRIPT = Path.of("src", "main", "resources", "static", "js", "usual-choice.js");

	/** コメント行（// で始まる行）を除いた、コードの部分。説明の文章に、禁止の言葉が出てきても、引っかからないようにする。 */
	private String code() throws IOException {
		return String.join("\n", Files.readAllLines(SCRIPT).stream().filter(line -> !line.strip().startsWith("//")).toList());
	}

	@Test
	void scriptExistsAndIsShort() throws IOException {
		List<String> lines = Files.readAllLines(SCRIPT);
		assertThat(lines).as("短い自作の JavaScript（100 行以内）").hasSizeBetween(20, 100);
	}

	@Test
	void scriptDoesNotBuildHtmlOrRunStrings() throws IOException {
		assertThat(code()).doesNotContain("innerHTML", "outerHTML", "insertAdjacentHTML", "document.write", "eval(",
				"new Function", "setTimeout(\"", "setInterval(\"");
	}

	/** サーバーには問い合わせない（値は、画面を作るときに選択肢に付けてある。設計書 4.8） */
	@Test
	void scriptDoesNotTouchOtherSitesOrSendData() throws IOException {
		assertThat(code()).doesNotContain("http://", "https://", "XMLHttpRequest", "fetch(", "sendBeacon", "WebSocket",
				"localStorage", "sessionStorage", "document.cookie", "FormData", ".submit(");
	}

	/** 要素を作らない・写さない。書き込むのは、欄の値（.value）と、文の hidden だけ */
	@Test
	void scriptDoesNotCreateElementsAndWritesOnlyValuesAndHidden() throws IOException {
		String code = code();
		assertThat(code).doesNotContain("createElement", "createTextNode", "cloneNode", "importNode", "appendChild", "insertBefore",
				".append(", ".prepend(", ".remove(", "removeChild", "replaceChild", "innerText", "textContent", "setAttribute",
				"<template");
		assertThat(code).contains(".hidden = ", ".value = ");
	}

	/** 目印の文は、HTML に書いてある固定の文。ここには書かない */
	@Test
	void scriptHasNoSentencesOfItsOwn() throws IOException {
		assertThat(code()).doesNotContain("空いていた欄", "前回", "入れました");
	}

	/** 取引先の選択肢の data- 属性を読み、取引先の欄の change で動く。入れる欄は、支払方法と、明細 1 の科目だけ */
	@Test
	void scriptReadsTheVendorOptionAttributesOnChange() throws IOException {
		String code = code();
		assertThat(code).contains("'data-usual-category'", "'data-usual-payment-method'", "[data-usual-note]",
				"getElementById('vendorId')", "getElementById('paymentMethodId')", "getElementById('lines0.categoryId')",
				"addEventListener('change', ");
		assertThat(code).doesNotContain("lines1", "querySelectorAll('select')");
	}

	/** 入れる値が、欄の選択肢にないときは入れない（選択肢を調べる） */
	@Test
	void scriptChecksTheValueIsAChoiceBeforeSettingIt() throws IOException {
		assertThat(code()).contains(".options");
	}

	/**
	 * 目印の文の場所は、隠れているあいだも 1 行分空けておく（段階 3 の案 A）。Bootstrap の [hidden]（display: none !important）より強い指定で、
	 * 見えないまま高さを残す。文が出たり消えたりしても、下の明細の行が上下に動かない。動かないことは、本人がブラウザで確かめる
	 */
	@Test
	void theNoteKeepsItsSpaceWhileHidden() throws IOException {
		String css = Files.readString(Path.of("src", "main", "resources", "static", "css", "style.css"))
				.replaceAll("(?s)/\\*.*?\\*/", "");
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^\\[data-usual-note\\]\\[hidden\\]\\s*\\{([^}]*)\\}").matcher(css);
		assertThat(m.find()).as("規則 [data-usual-note][hidden] がある").isTrue();
		assertThat(m.group(1)).contains("display: block !important", "visibility: hidden");
	}

	/** 画面を開いたときには入れない（入力エラーで出し直した画面・複写の画面の値を変えない）。取引先を選んだときだけ */
	@Test
	void scriptDoesNothingWhenThePageOpens() throws IOException {
		assertThat(code()).doesNotContain("DOMContentLoaded", "addEventListener('load'", "dispatchEvent");
	}
}
