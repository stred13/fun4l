package com.fun4l.langrot_backend.library;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.library.LibrarySource.Item;
import com.fun4l.langrot_backend.library.LibrarySource.Type;
import com.fun4l.langrot_backend.phrase.Phrase;
import com.fun4l.langrot_backend.phrase.PhraseFinder;
import com.fun4l.langrot_backend.text.Span;
import com.fun4l.langrot_backend.text.TextService;
import com.fun4l.langrot_backend.web.PageView;

/** Content from open sources. It stays apart from the learner's texts until they save it. */
@Service
class LibraryService {

	private static final Logger log = LoggerFactory.getLogger(LibraryService.class);

	private static final int PAGE_SIZE = 20;

	private static final String FILTER = """
			FROM library_item i LEFT JOIN library_item_words w ON w.item_id = i.id
			WHERE i.language = :language
			  AND (:type::text IS NULL OR i.type = :type)
			  AND (:topic::text IS NULL OR i.topic = :topic)
			  AND (:ruleId::text IS NULL OR EXISTS (
			    SELECT FROM library_item_rule r WHERE r.item_id = i.id AND r.rule_id = :ruleId))
			""";

	private final Map<String, LibrarySource> sources;

	private final List<LibrarySource> sourceList;

	private final LibraryTopics topics;

	private final LibraryAnalysis analysis;

	private final LibraryWords words;

	private final PhraseFinder phrases;

	private final TextService texts;

	private final JdbcClient jdbc;

	private final JdbcTemplate batch;

	private final TransactionTemplate transaction;

	private final Object saving = new Object();

	/** DOWNLOADING or FAILED for a source whose last download did not finish well. */
	private final Map<String, State> states = new HashMap<>();

	LibraryService(List<LibrarySource> sources, LibraryTopics topics, LibraryAnalysis analysis, LibraryWords words,
			PhraseFinder phrases, TextService texts, JdbcClient jdbc, JdbcTemplate batch, TransactionTemplate transaction) {
		this.sourceList = sources;
		this.sources = sources.stream().collect(Collectors.toMap(LibrarySource::id, source -> source));
		this.topics = topics;
		this.analysis = analysis;
		this.words = words;
		this.phrases = phrases;
		this.texts = texts;
		this.jdbc = jdbc;
		this.batch = batch;
		this.transaction = transaction;
	}

	enum State {

		EMPTY, DOWNLOADING, FAILED, READY

	}

	record SourceView(String id, String name, Type type, String licence, String licenceUrl, String homepage, State state,
			long items) {
	}

	/** @param analyzing whether waiting items are being analyzed now, in any language */
	record Overview(List<SourceView> sources, List<LibraryTopics.Topic> topics, long waiting, boolean analyzing) {
	}

	record RuleName(String id, String name) {
	}

	/**
	 * @param textId the learner's text that was saved from this item, or null
	 * @param highlights the places of the phrase that the items are filtered by
	 */
	record ItemView(long id, Type type, String topic, String content, String source, String sourceUrl,
			List<RuleName> rules, Long textId, List<Span> highlights) {
	}

	/** The sources of one language. */
	Overview overview(String language) {
		// The order matters: a download starts the analysis before it stops, and when both have stopped the numbers are final.
		Map<String, State> current = currentStates();
		boolean analyzing = analysis.isRunning();
		var items = new HashMap<String, Long>();
		long[] waiting = { 0 };
		jdbc.sql("""
				SELECT source, count(*) AS items, count(*) FILTER (WHERE status = 'PENDING') AS waiting
				FROM library_item WHERE language = :language GROUP BY source
				""")
			.param("language", language)
			.query(row -> {
				items.put(row.getString("source"), row.getLong("items"));
				waiting[0] += row.getLong("waiting");
			});
		var views = sourceList.stream().filter(source -> source.language().equals(language)).map(source -> {
			long count = items.getOrDefault(source.id(), 0L);
			State state = current.getOrDefault(source.id(), State.EMPTY);
			if (count > 0 && state != State.DOWNLOADING) {
				state = State.READY;
			}
			return new SourceView(source.id(), source.name(), source.type(), source.licence(), source.licenceUrl(),
					source.homepage(), state, count);
		}).toList();
		return new Overview(views, topics.all(), waiting[0], analyzing);
	}

	private synchronized Map<String, State> currentStates() {
		return Map.copyOf(states);
	}

	/** Does nothing if the content is already here or on its way. Returns the language of the source. */
	synchronized String startDownload(String sourceId) {
		LibrarySource source = sources.get(sourceId);
		if (source == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no source with id " + sourceId + ".");
		}
		if (states.get(sourceId) == State.DOWNLOADING || hasItems(sourceId)) {
			return source.language();
		}
		states.put(sourceId, State.DOWNLOADING);
		Thread.ofVirtual().name("library-" + sourceId).start(() -> download(source));
		return source.language();
	}

	private void download(LibrarySource source) {
		State result = State.FAILED;
		try (var downloader = new Downloader()) {
			List<Item> items = source.load(downloader);
			if (items.isEmpty()) {
				throw new IOException("The files have no usable content");
			}
			save(source, items);
			result = State.READY;
			log.info("The library has {} new items from {}", items.size(), source.name());
			analysis.start();
		}
		catch (IOException | RuntimeException e) {
			log.error("The content of {} could not be loaded", source.name(), e);
		}
		finally {
			finish(source.id(), result);
		}
	}

	private synchronized void finish(String sourceId, State result) {
		if (result == State.FAILED) {
			states.put(sourceId, result);
		}
		else {
			states.remove(sourceId);
		}
	}

	private boolean hasItems(String sourceId) {
		return jdbc.sql("SELECT EXISTS (SELECT FROM library_item WHERE source = :source)")
			.param("source", sourceId)
			.query(Boolean.class)
			.single();
	}

	/** All or nothing, so that a source is never half there. */
	private void save(LibrarySource source, List<Item> items) {
		List<Object[]> rows = items.stream()
			.map(item -> new Object[] { source.language(), source.id(), item.externalId(), source.type().name(), item.topic(),
					item.content() })
			.toList();
		transaction.executeWithoutResult(tx -> batch.batchUpdate("""
				INSERT INTO library_item (language, source, external_id, type, topic, content) VALUES (?, ?, ?, ?, ?, ?)
				ON CONFLICT (source, external_id) DO NOTHING
				""", rows));
	}

	void continueAnalysis() {
		analysis.start();
	}

	/** A filter that is null is not used. */
	PageView<ItemView> find(String language, Type type, String topic, String ruleId, String phrase, int page) {
		var filter = new HashMap<String, Object>();
		filter.put("language", language);
		filter.put("type", type == null ? null : type.name());
		filter.put("topic", topic);
		filter.put("ruleId", ruleId);
		if (phrase != null && !phrase.isBlank()) {
			return findPhrase(language, phrase, filter, page);
		}
		long total = jdbc.sql("SELECT count(*) " + FILTER).params(filter).query(Long.class).single();
		List<Row> rows = jdbc
			.sql("SELECT i.id, i.type, i.topic, i.content, i.source, i.external_id, i.text_id " + FILTER
					+ " ORDER BY i.id LIMIT :limit OFFSET :offset")
			.params(filter)
			.param("limit", PAGE_SIZE)
			.param("offset", (long) page * PAGE_SIZE)
			.query(Row.class)
			.list();
		return new PageView<>(views(rows, Map.of()), page, pages(total), total);
	}

	private static int pages(long total) {
		return Math.toIntExact((total + PAGE_SIZE - 1) / PAGE_SIZE);
	}

	/** The database finds the items that have all words somewhere. The matcher then looks at their order. */
	private PageView<ItemView> findPhrase(String language, String typed, Map<String, Object> filter,
			int page) {
		Optional<Phrase> phrase = phrases.search(language, typed);
		if (phrase.isEmpty()) {
			return new PageView<>(List.of(), page, 0, 0);
		}
		var ids = new ArrayList<Long>();
		var places = new HashMap<Long, List<Span>>();
		jdbc.sql("SELECT i.id, w.sentences " + FILTER + " AND w.terms @> :words::text[] ORDER BY i.id")
			.params(filter)
			.param("words", phrase.get().lookupWords().toArray(String[]::new))
			.query(row -> {
				List<Span> spans = words.places(phrase.get(), row.getString("sentences"));
				if (!spans.isEmpty()) {
					ids.add(row.getLong("id"));
					places.put(row.getLong("id"), spans);
				}
			});
		List<Long> shown = ids.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).toList();
		List<Row> rows = shown.isEmpty() ? List.of() : jdbc.sql("""
				SELECT id, type, topic, content, source, external_id, text_id FROM library_item WHERE id IN (:ids) ORDER BY id
				""").param("ids", shown).query(Row.class).list();
		return new PageView<>(views(rows, places), page, pages(ids.size()), ids.size());
	}

	private List<ItemView> views(List<Row> rows, Map<Long, List<Span>> places) {
		Map<Long, List<RuleName>> rules = rulesOf(rows);
		return rows.stream().map(row -> {
			LibrarySource source = sources.get(row.source());
			return new ItemView(row.id(), Type.valueOf(row.type()), row.topic(), row.content(), source.name(),
					source.pageOf(row.externalId()), rules.getOrDefault(row.id(), List.of()), row.textId(),
					places.getOrDefault(row.id(), List.of()));
		}).toList();
	}

	private record Row(long id, String type, String topic, String content, String source, String externalId, Long textId) {
	}

	private record ItemRule(long itemId, String id, String name) {
	}

	private Map<Long, List<RuleName>> rulesOf(List<Row> rows) {
		if (rows.isEmpty()) {
			return Map.of();
		}
		return jdbc.sql("""
				SELECT ir.item_id, r.id, r.name FROM library_item_rule ir JOIN grammar_rule r ON r.id = ir.rule_id
				WHERE ir.item_id IN (:ids) ORDER BY r.position
				""")
			.param("ids", rows.stream().map(Row::id).toList())
			.query(ItemRule.class)
			.list()
			.stream()
			.collect(Collectors.groupingBy(ItemRule::itemId,
					Collectors.mapping(rule -> new RuleName(rule.id(), rule.name()), Collectors.toList())));
	}

	/** Returns the id of the learner's text. Saving twice gives the same text, also after a double click. */
	long saveToTexts(long itemId, Long collectionId) {
		// Not the lock of the downloads, because the analysis of a text can take a while.
		synchronized (saving) {
			return save(itemId, collectionId);
		}
	}

	private long save(long itemId, Long collectionId) {
		Row item = jdbc.sql("SELECT id, type, topic, content, source, external_id, text_id FROM library_item WHERE id = :id")
			.param("id", itemId)
			.query(Row.class)
			.optional()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
					"There is no library item with id " + itemId + "."));
		if (item.textId() != null) {
			return item.textId();
		}
		LibrarySource source = sources.get(item.source());
		String credit = source.name() + " " + item.externalId() + ", " + source.licence();
		long textId = texts.create(source.language(), item.content(), null, credit, collectionId).id();
		jdbc.sql("UPDATE library_item SET text_id = (SELECT id FROM text WHERE id = :textId) WHERE id = :id")
			.param("textId", textId)
			.param("id", itemId)
			.update();
		return textId;
	}

}
