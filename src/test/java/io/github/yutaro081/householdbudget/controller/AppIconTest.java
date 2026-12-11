package io.github.yutaro081.householdbudget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import io.github.yutaro081.householdbudget.security.LoginUser;

/**
 * アプリのアイコン（v1.30.2。設計書 4.3、4.4.2、7.3）の確認。
 * ①アイコンの 2 つのファイルが、ログインなしで、置いたファイルのとおりに返る。
 * ②全画面（ログイン前の画面も）の head に、2 つのアイコンを指す link がある（全画面は common.html の head を使う）。
 * タブやホーム画面に実際に出ることは、MockMvc では確かめられないので、ブラウザと iPad で確かめる。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AppIconTest {

	private static final String ICON_LINK = "<link rel=\"icon\" href=\"/favicon.ico\">";
	private static final String TOUCH_ICON_LINK = "<link rel=\"apple-touch-icon\" href=\"/apple-touch-icon.png\">";

	@Autowired
	private MockMvc mockMvc;

	@ParameterizedTest(name = "未ログインでも /{0} が、static に置いたファイルのとおりに返る")
	@ValueSource(strings = { "favicon.ico", "apple-touch-icon.png" })
	void iconFilesAreServedAsIsWithoutLogin(String name) throws Exception {
		byte[] body = mockMvc.perform(get("/" + name)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();

		assertThat(body).isEqualTo(Files.readAllBytes(Path.of("src", "main", "resources", "static", name)));
	}

	@ParameterizedTest(name = "未ログインの {0} の head に、2 つのアイコンの link がある")
	@ValueSource(strings = { "/login", "/register" })
	void screensWithoutLoginPointToTheIcons(String path) throws Exception {
		assertHeadHasIcons(mockMvc.perform(get(path)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString());
	}

	@ParameterizedTest(name = "ログイン中の {0} の head に、2 つのアイコンの link がある")
	@ValueSource(strings = { "/", "/transactions", "/categories" })
	void screensWithLoginPointToTheIcons(String path) throws Exception {
		assertHeadHasIcons(mockMvc.perform(get(path).with(user(new LoginUser(1L, "someone", "x"))))
				.andReturn().getResponse().getContentAsString());
	}

	private static void assertHeadHasIcons(String html) {
		String head = html.substring(0, html.indexOf("</head>"));
		assertThat(head).contains(ICON_LINK, TOUCH_ICON_LINK);
	}
}
