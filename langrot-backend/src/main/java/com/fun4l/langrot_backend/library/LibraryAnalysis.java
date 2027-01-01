package com.fun4l.langrot_backend.library;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.fun4l.langrot_backend.BackgroundJob;
import com.fun4l.langrot_backend.analyzer.Analysis;
import com.fun4l.langrot_backend.analyzer.AnalyzerClient;
import com.fun4l.langrot_backend.analyzer.AnalyzerException;

/** Analyzes all waiting items in the background, so that the library can be filtered by rule and phrase. */
@Service
class LibraryAnalysis {

	private static final Logger log = LoggerFactory.getLogger(LibraryAnalysis.class);

	private static final int BATCH = 200;

	private final JdbcClient jdbc;

	private final AnalyzerClient analyzer;

	private final LibraryWords words;

	private final TransactionTemplate transaction;

	private final BackgroundJob job = new BackgroundJob("library-analysis", this::analyzeAll);

	LibraryAnalysis(JdbcClient jdbc, AnalyzerClient analyzer, LibraryWords words, TransactionTemplate transaction) {
		this.jdbc = jdbc;
		this.analyzer = analyzer;
		this.words = words;
		this.transaction = transaction;
	}

	private record Waiting(long id, String language, String content) {
	}

	void start() {
		job.start();
	}

	boolean isRunning() {
		return job.isRunning();
	}

	private void analyzeAll() {
		long lastId = 0;
		for (List<Waiting> items = waitingAfter(lastId); !items.isEmpty(); items = waitingAfter(lastId)) {
			for (Waiting item : items) {
				try {
					save(item, analyzer.analyze(item.language(), item.content()));
				}
				catch (AnalyzerException.Unavailable e) {
					log.warn("The analyzer is not available, so the rest of the library keeps waiting");
					return;
				}
				catch (AnalyzerException e) {
					log.warn("Library item {} was not analyzed: {}", item.id(), e.getMessage());
					setStatus(item.id(), "FAILED");
				}
				lastId = item.id();
			}
		}
	}

	private List<Waiting> waitingAfter(long id) {
		return jdbc.sql("""
				SELECT id, language, content FROM library_item
				WHERE status = 'PENDING' AND id > :id ORDER BY id LIMIT :limit
				""").param("id", id).param("limit", BATCH).query(Waiting.class).list();
	}

	private void save(Waiting item, Analysis analysis) {
		long id = item.id();
		List<String> rules = analysis.sentences()
			.stream()
			.flatMap(sentence -> sentence.rules().stream())
			.map(Analysis.Rule::id)
			.distinct()
			.toList();
		transaction.executeWithoutResult(tx -> {
			if (!rules.isEmpty()) {
				jdbc.sql("""
						INSERT INTO library_item_rule (item_id, rule_id)
						SELECT i.id, r.id FROM library_item i, grammar_rule r WHERE i.id = :id AND r.id IN (:rules)
						ON CONFLICT DO NOTHING
						""").param("id", id).param("rules", rules).update();
			}
			words.save(id, item.content(), analysis);
			setStatus(id, "ANALYZED");
		});
	}

	private void setStatus(long id, String status) {
		jdbc.sql("UPDATE library_item SET status = :status WHERE id = :id")
			.param("status", status)
			.param("id", id)
			.update();
	}

}
