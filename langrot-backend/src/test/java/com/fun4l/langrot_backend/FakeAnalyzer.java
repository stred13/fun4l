package com.fun4l.langrot_backend;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

/** A small HTTP server that answers like the analyzer, with whatever a test gives it. */
public class FakeAnalyzer {

	private final JsonMapper json = new JsonMapper();

	private HttpServer server;

	private int port;

	private int status;

	private List<Sentence> sentences;

	private int calls;

	/** The language of the last request. */
	private String language;

	FakeAnalyzer() {
		start();
		returns();
	}

	String url() {
		return "http://127.0.0.1:" + port;
	}

	int calls() {
		return calls;
	}

	String language() {
		return language;
	}

	void returns(Sentence... sentences) {
		this.status = 200;
		this.sentences = List.of(sentences);
	}

	void fails(int status) {
		this.status = status;
	}

	void stop() {
		server.stop(0);
		server = null;
	}

	/** Uses the same port again after a stop. */
	void start() {
		if (server != null) {
			return;
		}
		try {
			server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		port = server.getAddress().getPort();
		server.createContext("/analyze", exchange -> {
			calls++;
			language = json.readTree(exchange.getRequestBody().readAllBytes()).get("language").asString();
			byte[] body = json.writeValueAsBytes(
					Map.of("sentences", sentences.stream().map(Sentence::toJson).toList()));
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			// Otherwise the backend may use a connection that a stop has closed.
			exchange.getResponseHeaders().add("Connection", "close");
			exchange.sendResponseHeaders(status, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
	}

	static Sentence sentence(String text) {
		return new Sentence(text);
	}

	static class Sentence {

		private final String text;

		private final List<Map<String, Object>> words = new ArrayList<>();

		/** Where the last word ends. */
		private int end;

		private final Map<String, List<List<Map<String, Integer>>>> rules = new LinkedHashMap<>();

		private Sentence(String text) {
			this.text = text;
		}

		Sentence word(String form, String lemma, String pos) {
			return word(form, lemma, pos, "");
		}

		Sentence word(String form, String lemma, String pos, String features) {
			// Look after the last word first, because "a" is also in "made".
			int start = text.indexOf(form, end);
			var word = new LinkedHashMap<String, Object>(start < 0 ? span(form) : span(start, form));
			end = (int) word.get("end");
			word.putAll(Map.of("form", form, "lemma", lemma, "pos", pos, "features", features));
			words.add(word);
			return this;
		}

		/** Call it again with the same rule for a second match. */
		Sentence rule(String id, String... words) {
			rules.computeIfAbsent(id, key -> new ArrayList<>()).add(Arrays.stream(words).map(this::span).toList());
			return this;
		}

		private Map<String, Integer> span(String word) {
			int start = text.indexOf(word);
			if (start < 0) {
				throw new IllegalArgumentException(word + " is not in: " + text);
			}
			return span(start, word);
		}

		private static Map<String, Integer> span(int start, String word) {
			return Map.of("start", start, "end", start + word.length());
		}

		private Map<String, Object> toJson() {
			return Map.of("text", text, "words", words, "rules",
					rules.entrySet()
						.stream()
						.map(rule -> Map.of("id", rule.getKey(), "matches", rule.getValue()))
						.toList());
		}

	}

}
