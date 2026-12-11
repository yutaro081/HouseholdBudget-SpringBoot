package io.github.yutaro081.householdbudget;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 毎日用の起動のスクリプト（issue 044 の段階 2。設計書 1.6）が、決まりを守っていることの確認。
 * scripts/install-daily.ps1（jar を作って %LOCALAPPDATA%\HouseholdBudget\ に写し、スタートメニューにアイコンを作る。本人が実行する）と、
 * scripts/start-daily.ps1（アイコンから動く。jar を最小化した窓で起動し、つながったらブラウザを開く）。
 * ファイルの文字を検索するだけで、スクリプトは動かさない。動きは、本人がパソコンで確かめる。
 */
class DailyScriptsTest {

	private static final Path INSTALL = Path.of("scripts", "install-daily.ps1");
	private static final Path START = Path.of("scripts", "start-daily.ps1");

	/** コメント行（# で始まる行）を除いた、コードの部分 */
	private static String code(Path script) throws IOException {
		return String.join("\n", Files.readAllLines(script, StandardCharsets.UTF_8).stream()
				.filter(line -> !line.strip().startsWith("#")).toList());
	}

	private static int count(String text, String word) {
		return text.split(java.util.regex.Pattern.quote(word), -1).length - 1;
	}

	/** Windows PowerShell 5.1 は、BOM のない UTF-8 の日本語を読み違える。BOM 付きの UTF-8 で保存する */
	@ParameterizedTest(name = "{0} は BOM 付きの UTF-8")
	@ValueSource(strings = { "install-daily.ps1", "start-daily.ps1" })
	void scriptsAreUtf8WithBom(String name) throws IOException {
		byte[] bytes = Files.readAllBytes(Path.of("scripts", name));

		assertThat(bytes.length).isGreaterThan(3);
		assertThat(new byte[] { bytes[0], bytes[1], bytes[2] }).containsExactly(0xEF, 0xBB, 0xBF);
	}

	/** .ps1 の改行は CRLF（Q044-4。.cmd と同じ） */
	@Test
	void gitattributesKeepsPs1InCrlf() throws IOException {
		List<String> lines = Files.readAllLines(Path.of(".gitattributes")).stream().map(String::strip).toList();

		assertThat(lines).contains("*.ps1 text eol=crlf");
	}

	/** 環境変数の値・パスワードを、読まない・出さない（DB の接続は、アプリが環境変数から読む。設計書 1.5） */
	@ParameterizedTest(name = "{0} は、接続の値を扱わない")
	@ValueSource(strings = { "install-daily.ps1", "start-daily.ps1" })
	void scriptsDoNotTouchTheDatabaseSettings(String name) throws IOException {
		String code = code(Path.of("scripts", name));

		assertThat(code).doesNotContainIgnoringCase("HB_DB").doesNotContainIgnoringCase("password")
				.doesNotContain("jdbc:", "Get-ChildItem env:", "Get-ChildItem Env:", "Get-Content env:");
	}

	// ---- start-daily.ps1 ----

	/** 自分のパソコンからだけ開けるようにする（application.properties は変えない。ipad-demo の手順は、開発用の起動を使う） */
	@Test
	void startListensOnlyOnThisComputer() throws IOException {
		String code = code(START);

		assertThat(code).contains("'--server.address=127.0.0.1'");
		assertThat(code).doesNotContain("0.0.0.0");
	}

	/** 最小化した窓で起動する（窓を閉じれば止まる）。ログはファイルにも残す。Java は JAVA_HOME から探す */
	@Test
	void startRunsTheJarInAMinimizedWindowWithALogFile() throws IOException {
		String code = code(START);

		assertThat(code).contains("-WindowStyle Minimized", "-PassThru", "--logging.file.name=", "household-budget.jar",
				"$env:JAVA_HOME", "$PSScriptRoot");
	}

	/** 8080 番が使われていたら、起動せずにブラウザだけ開く。使っているのが毎日用でないときだけ知らせる */
	@Test
	void startOnlyOpensTheBrowserWhenPort8080IsInUse() throws IOException {
		String code = code(START);

		assertThat(code).contains("Get-NetTCPConnection -LocalPort 8080 -State Listen", "CommandLine", "開発用");
	}

	/** つながるまで 1 秒ごとに確かめ、上限は 90 秒（Q044-3）。Java が止まったとき・時間切れのときは知らせる */
	@Test
	void startWaitsUntilTheAppAnswersAndTellsWhenItFails() throws IOException {
		String code = code(START);

		assertThat(code).contains("$TimeoutSeconds = 90", "Invoke-WebRequest", "-UseBasicParsing", "http://127.0.0.1:8080/login",
				"HasExited", "MessageBox", "MySQL", "Start-Sleep -Seconds 1");
	}

	// ---- install-daily.ps1 ----

	/** main で、コミットしていない変更がないときだけ作る */
	@Test
	void installBuildsOnlyFromACleanMain() throws IOException {
		String code = code(INSTALL);

		assertThat(code).contains("git rev-parse --abbrev-ref HEAD", "-ne 'main'", "git status --porcelain");
	}

	/** clean が、動いているアプリの target を消すので、8080 番が使われていたら止まって知らせる */
	@Test
	void installStopsWhenPort8080IsInUse() throws IOException {
		assertThat(code(INSTALL)).contains("Get-NetTCPConnection -LocalPort 8080 -State Listen");
	}

	/** 今の main がタグそのもののときだけ、テストを飛ばす。どちらにしたかを画面に出す */
	@Test
	void installSkipsTestsOnlyForATaggedCommitAndSaysWhich() throws IOException {
		String code = code(INSTALL);

		assertThat(code).contains("git describe --tags --exact-match", "テストを飛ばして", "テストを流してから");
		assertThat(count(code, "-DskipTests")).as("-DskipTests は、タグのときの 1 か所だけ").isEqualTo(1);
		assertThat(count(code, "clean package")).as("タグのときと、そうでないときの 2 か所").isEqualTo(2);
		assertThat(code.indexOf("-DskipTests")).as("-DskipTests は、タグを調べたあと")
				.isGreaterThan(code.indexOf("git describe --tags --exact-match"));
	}

	/** できた jar の中に DevTools があれば、入れ替えずに止まる（段階 1 の守りの 3 つ目） */
	@Test
	void installRefusesAJarWithDevtools() throws IOException {
		assertThat(code(INSTALL)).contains("ZipFile", "spring-boot-devtools");
	}

	/** %LOCALAPPDATA%\HouseholdBudget\ に写し、スタートメニューのアイコン（デスクトップには作らない）は、実行ポリシーを変えずに起動のスクリプトを動かす */
	@Test
	void installCopiesToLocalAppDataAndMakesTheShortcut() throws IOException {
		String code = code(INSTALL);

		assertThat(code).contains("$env:LOCALAPPDATA", "'HouseholdBudget'", "household-budget.jar", "start-daily.ps1", "version.txt",
				"CreateShortcut", "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File");
		assertThat(code).contains("$env:APPDATA", "Microsoft\\Windows\\Start Menu\\Programs");
		assertThat(code).doesNotContain("GetFolderPath('Desktop')");
		assertThat(code).doesNotContain("Set-ExecutionPolicy");
	}

	/** スタートメニューの「家計簿」のアイコンは、アプリの favicon.ico（v1.30.2）。リポジトリから毎日用の場所へ写し、そこを指す */
	@Test
	void installUsesTheAppIconForTheShortcut() throws IOException {
		String code = code(INSTALL);

		assertThat(code).contains("'src\\main\\resources\\static\\favicon.ico'", "(Join-Path $AppDir 'favicon.ico')");
		assertThat(code).contains("$shortcut.IconLocation");
		assertThat(code.indexOf("$shortcut.IconLocation")).as("保存の前に指定する").isLessThan(code.indexOf("$shortcut.Save()"));
	}

	/** リポジトリの記録を変えない（コミット・タグ・push・ブランチの切り替えをしない） */
	@Test
	void installDoesNotChangeTheRepository() throws IOException {
		assertThat(code(INSTALL)).doesNotContain("git commit", "git tag", "git push", "git checkout", "git switch", "git reset",
				"git add", "git merge");
	}
}
