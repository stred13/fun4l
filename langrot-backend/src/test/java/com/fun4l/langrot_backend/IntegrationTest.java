package com.fun4l.langrot_backend;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the whole backend on a real PostgreSQL. Only the analyzer is a fake. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTest.Database.class)
abstract class IntegrationTest {

	static final FakeAnalyzer analyzer = new FakeAnalyzer();

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	JsonMapper json;

	@TestConfiguration(proxyBeanMethods = false)
	static class Database {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer("postgres:17");
		}

	}

	@DynamicPropertySource
	static void analyzerUrl(DynamicPropertyRegistry properties) {
		properties.add("langrot.analyzer.url", analyzer::url);
	}

	@BeforeEach
	void startClean() {
		jdbc.update("DELETE FROM text");
		analyzer.start();
		analyzer.returns();
	}

	ResultActions send(MockHttpServletRequestBuilder request, Object body) throws Exception {
		return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
	}

	/** Creates a text and returns its id. */
	int addText(Object body) throws Exception {
		return read(send(post("/api/texts"), body).andExpect(status().isCreated()), "$.id");
	}

	ResultActions getText(int id) throws Exception {
		return mvc.perform(get("/api/texts/{id}", id));
	}

	static <T> T read(ResultActions response, String path) throws Exception {
		return JsonPath.read(response.andReturn().getResponse().getContentAsString(), path);
	}

}
