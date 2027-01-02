package com.fun4l.langrot_backend.text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.analyzer.Analysis;
import com.fun4l.langrot_backend.analyzer.AnalyzerClient;
import com.fun4l.langrot_backend.analyzer.AnalyzerException;
import com.fun4l.langrot_backend.collection.CollectionService;
import com.fun4l.langrot_backend.phrase.PhraseFinder;
import com.fun4l.langrot_backend.rule.GrammarRule;
import com.fun4l.langrot_backend.rule.GrammarRuleRepository;
import com.fun4l.langrot_backend.web.PageView;

/** The analyzer is always called outside a transaction, because it can be slow. */
@Service
public class TextService {

	private static final Logger log = LoggerFactory.getLogger(TextService.class);

	static final int MAX_LENGTH = 10_000;

	private static final int PAGE_SIZE = 20;

	private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

	private final TextRepository texts;

	private final GrammarRuleRepository rules;

	private final AnalyzerClient analyzer;

	private final PhraseFinder phrases;

	private final CollectionService collections;

	private final TransactionTemplate transaction;

	TextService(TextRepository texts, GrammarRuleRepository rules, AnalyzerClient analyzer, PhraseFinder phrases,
			CollectionService collections, TransactionTemplate transaction) {
		this.texts = texts;
		this.rules = rules;
		this.analyzer = analyzer;
		this.phrases = phrases;
		this.collections = collections;
		this.transaction = transaction;
	}

	/** Shows what saving the text would find. Nothing is saved. */
	public TextViews.Preview preview(String language, String content) {
		var text = new Text(language, joinAccents(content), null, null, null);
		Analysis analysis = analyzer.analyze(text.getLanguage(), text.getContent());
		text.apply(analysis, catalogFor(analysis));
		return TextViews.Preview.of(text, phrases);
	}

	/**
	 * Saves the text even if it cannot be analyzed now. The status shows what happened.
	 *
	 * @param language null for the language of the collection
	 * @param collectionId null for the default collection of the language
	 */
	public TextViews.Detail create(String language, String content, String note, String source, Long collectionId) {
		var collection = collections.target(collectionId, language);
		long id = texts
			.save(new Text(collection.language(), joinAccents(content), emptyToNull(note), emptyToNull(source),
					collection.id()))
			.getId();
		return analyzeIfPossible(id);
	}

	/** Saves a long text as several texts without analyzing them. Returns how many. */
	public int createParts(String language, String content, String note, String source, Long collectionId) {
		var collection = collections.target(collectionId, language);
		List<String> parts = LongText.split(joinAccents(content), MAX_LENGTH);
		var saved = new ArrayList<Text>();
		// The newest text is the first in the list, so the first part is saved last.
		for (int i = parts.size(); i > 0; i--) {
			String part = parts.size() == 1 ? "" : "part " + i + " of " + parts.size();
			String partSource = Stream.of(source == null ? "" : source.strip(), part)
				.filter(text -> !text.isEmpty())
				.collect(Collectors.joining(", "));
			saved.add(new Text(collection.language(), parts.get(i - 1), emptyToNull(note), emptyToNull(partSource),
					collection.id()));
		}
		texts.saveAll(saved);
		return saved.size();
	}

	/** @param collectionId null for the texts of all collections of the language */
	public PageView<TextViews.Summary> list(Long collectionId, String language, int page) {
		var request = PageRequest.of(page, PAGE_SIZE, NEWEST_FIRST);
		var found = collectionId == null ? texts.findByLanguage(language, request) : texts.findByCollectionId(collectionId, request);
		return PageView.of(found.map(TextViews.Summary::of));
	}

	public TextViews.Detail get(long id) {
		return transaction.execute(tx -> detailOf(texts.findById(id).orElseThrow(() -> notFound(id))));
	}

	private TextViews.Detail detailOf(Text text) {
		return TextViews.Detail.of(text, collections.get(text.getCollectionId()), phrases);
	}

	public TextViews.Detail analyzeAgain(long id) {
		Text text = texts.findById(id).orElseThrow(() -> notFound(id));
		Analysis analysis;
		try {
			analysis = analyzer.analyze(text.getLanguage(), text.getContent());
		}
		catch (AnalyzerException.Unavailable e) {
			throw e;
		}
		catch (AnalyzerException e) {
			transaction.executeWithoutResult(tx -> texts.findForUpdate(id).ifPresent(Text::analysisFailed));
			throw e;
		}
		return transaction.execute(tx -> {
			Text current = texts.findForUpdate(id).orElseThrow(() -> notFound(id));
			if (!current.getContent().equals(text.getContent())) {
				throw new ResponseStatusException(HttpStatus.CONFLICT,
						"The card was changed during the analysis. Analyze it again.");
			}
			current.apply(analysis, catalogFor(analysis));
			texts.flush();
			return detailOf(current);
		});
	}

	/** Null leaves a field as it is, and a blank note or source is cleared. Only new content needs a new analysis. */
	public TextViews.Detail edit(long id, String newText, String note, String source, Long collectionId) {
		String content = newText == null ? null : joinAccents(newText);
		boolean newContent = transaction.execute(tx -> {
			Text text = texts.findForUpdate(id).orElseThrow(() -> notFound(id));
			if (note != null) {
				text.setNote(emptyToNull(note));
			}
			if (source != null) {
				text.setSource(emptyToNull(source));
			}
			if (collectionId != null) {
				text.setCollectionId(collections.target(collectionId, text.getLanguage()).id());
			}
			if (content == null || content.equals(text.getContent())) {
				return false;
			}
			text.replaceContent(content);
			return true;
		});
		return newContent ? analyzeIfPossible(id) : get(id);
	}

	public void delete(long id) {
		if (texts.deleteText(id) == 0) {
			throw notFound(id);
		}
	}

	private TextViews.Detail analyzeIfPossible(long id) {
		try {
			return analyzeAgain(id);
		}
		catch (AnalyzerException e) {
			log.warn("Text {} was saved without an analysis: {}", id, e.getMessage(), e.getCause());
			return get(id);
		}
	}

	private Map<String, GrammarRule> catalogFor(Analysis analysis) {
		var ids = analysis.sentences()
			.stream()
			.flatMap(sentence -> sentence.rules().stream())
			.map(Analysis.Rule::id)
			.collect(Collectors.toSet());
		var catalog = rules.findAllById(ids).stream().collect(Collectors.toMap(GrammarRule::getId, Function.identity()));
		ids.removeAll(catalog.keySet());
		if (!ids.isEmpty()) {
			log.warn("The analyzer found rules that are not in the catalog: {}", ids);
		}
		return catalog;
	}

	static String emptyToNull(String value) {
		return value == null || value.isBlank() ? null : joinAccents(value);
	}

	/** Some keyboards type an accent as a separate character. Search needs one form of each letter. */
	static String joinAccents(String value) {
		return Normalizer.normalize(value, Normalizer.Form.NFC);
	}

	private static ResponseStatusException notFound(long id) {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no card with id " + id + ".");
	}

}
