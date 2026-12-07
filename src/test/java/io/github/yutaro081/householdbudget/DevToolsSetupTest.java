package io.github.yutaro081.householdbudget;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * 開発用の起動の設定（issue 044 の段階 1。設計書 1.6）が、決まりを守っていることの確認。
 * pom.xml の DevTools（runtime・optional。jar に入れる指定をしない）、.vscode/launch.json（起動が終わったらブラウザを開く。
 * ない .env を指さない）、.gitignore（launch.json だけ除外から外す）。ファイルの文字を検索するだけ。Spring もデータベースも使わない。
 * 動き（ブラウザが開く、HTML・CSS が起動し直さずに変わる、Java を直すと起動し直す）は、本人がパソコンで確かめる。
 */
class DevToolsSetupTest {

	private static final Path POM = Path.of("pom.xml");
	private static final Path LAUNCH = Path.of(".vscode", "launch.json");
	private static final Path GITIGNORE = Path.of(".gitignore");

	/** pom.xml の、DevTools の dependency の中身（なければ空） */
	private static String devtoolsDependency() throws IOException {
		String pom = Files.readString(POM).replaceAll("(?s)<!--.*?-->", "");
		Matcher m = Pattern.compile("(?s)<dependency>(?:(?!</dependency>).)*spring-boot-devtools(?:(?!</dependency>).)*</dependency>")
				.matcher(pom);
		return m.find() ? m.group() : "";
	}

	@Test
	void devtoolsIsARuntimeOptionalDependency() throws IOException {
		String dependency = devtoolsDependency();

		assertThat(dependency).as("pom.xml に spring-boot-devtools がある").isNotEmpty();
		assertThat(dependency).contains("<groupId>org.springframework.boot</groupId>", "<scope>runtime</scope>", "<optional>true</optional>");
	}

	/** DevTools を jar に入れる指定（excludeDevtools を false にする）をしない。入れないのが、spring-boot-maven-plugin の標準 */
	@Test
	void pomDoesNotPutDevtoolsInTheJar() throws IOException {
		String pom = Files.readString(POM).replaceAll("(?s)<!--.*?-->", "");

		assertThat(pom).doesNotContain("excludeDevtools");
	}

	@Test
	void launchJsonOpensTheBrowserWhenTheApplicationHasStarted() throws IOException {
		String launch = Files.readString(LAUNCH);

		assertThat(launch).contains("\"serverReadyAction\"", "Started HouseholdBudgetApplication in",
				"http://localhost:8080/", "\"openExternally\"");
		assertThat(launch).contains("io.github.yutaro081.householdbudget.HouseholdBudgetApplication");
	}

	/** ない .env を指さない。DB の接続は、環境変数（ユーザーの範囲）から読む。値はこのファイルに書かない（設計書 1.5） */
	@Test
	void launchJsonDoesNotPointAtAnEnvFileOrHoldSecrets() throws IOException {
		String launch = Files.readString(LAUNCH);

		assertThat(launch).doesNotContain("envFile", ".env", "HB_DB_URL", "HB_DB_USER", "HB_DB_PASSWORD", "password", "jdbc:");
	}

	/** .vscode/ は、中身を除外し、launch.json だけを除外から外す（「.vscode/」の形では、中のファイルを外せない） */
	@Test
	void gitignoreExcludesVscodeExceptLaunchJson() throws IOException {
		List<String> lines = Files.readAllLines(GITIGNORE).stream().map(String::strip).toList();

		assertThat(lines).doesNotContain(".vscode/");
		assertThat(lines).contains(".vscode/*", "!.vscode/launch.json");
		assertThat(lines.indexOf("!.vscode/launch.json")).as("除外から外す行は、除外の行のあと").isGreaterThan(lines.indexOf(".vscode/*"));
	}
}
