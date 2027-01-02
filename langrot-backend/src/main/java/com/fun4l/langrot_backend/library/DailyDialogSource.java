package com.fun4l.langrot_backend.library;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.json.JsonMapper;

import com.fun4l.langrot_backend.Language;

/** Everyday conversations between two people, who always take turns. */
@Component
@Order(2)
class DailyDialogSource implements LibrarySource {

	private static final String FILE = "data/dialogues.json";

	private static final Pattern SPACE_BEFORE_MARK = Pattern.compile("(?<=\\p{L}) (?=[,?!](\\s|$))");

	/** The file has "I'Ve" and "I'Ll" in many places. */
	private static final Pattern CAPITAL_IN_CONTRACTION = Pattern.compile("(?<=\\p{L}')(Ve|Ll|Re|S|D|M|T)\\b");

	private final LibraryTopics topics;

	private final JsonMapper json;

	private final String url;

	DailyDialogSource(LibraryTopics topics, JsonMapper json, LibraryProperties properties) {
		this.topics = topics;
		this.json = json;
		this.url = properties.dailydialogUrl();
	}

	private record Dialogue(@JsonProperty("original_id") String id, List<String> domains, List<Turn> turns) {
	}

	private record Turn(String utterance) {
	}

	@Override
	public String id() {
		return "dailydialog";
	}

	@Override
	public String language() {
		return Language.ENGLISH;
	}

	@Override
	public String name() {
		return "DailyDialog";
	}

	@Override
	public Type type() {
		return Type.CONVERSATION;
	}

	@Override
	public String licence() {
		return "CC BY-NC-SA 4.0";
	}

	@Override
	public String licenceUrl() {
		return "https://creativecommons.org/licenses/by-nc-sa/4.0/";
	}

	@Override
	public String homepage() {
		return "https://aclanthology.org/I17-1099/";
	}

	@Override
	public String pageOf(String externalId) {
		return homepage();
	}

	@Override
	public List<Item> load(Downloader downloader) throws IOException {
		Path file = downloader.download(url);
		var items = new ArrayList<Item>();
		var contents = new HashSet<String>();
		try (var zip = new ZipFile(file.toFile())) {
			var entry = zip.getEntry(FILE);
			if (entry == null) {
				throw new IOException("The file from " + url + " has no " + FILE);
			}
			try (MappingIterator<Dialogue> dialogues = json.readerFor(Dialogue.class).readValues(zip.getInputStream(entry))) {
				while (dialogues.hasNext()) {
					Dialogue dialogue = dialogues.next();
					String content = contentOf(dialogue);
					topics.ofDialog(dialogue.domains().getFirst())
						.filter(topic -> contents.add(content))
						.ifPresent(topic -> items.add(new Item(dialogue.id(), topic, content)));
				}
			}
		}
		return items;
	}

	/** A blank line always ends a sentence for the analyzer, so turns never run together. */
	private static String contentOf(Dialogue dialogue) {
		return dialogue.turns()
			.stream()
			.map(turn -> tidy(turn.utterance()))
			.filter(turn -> !turn.isEmpty())
			.collect(Collectors.joining("\n\n"));
	}

	private static String tidy(String turn) {
		String text = SPACE_BEFORE_MARK.matcher(turn.strip().replaceAll("\\s+", " ")).replaceAll("");
		return CAPITAL_IN_CONTRACTION.matcher(text).replaceAll(match -> match.group().toLowerCase(Locale.ROOT));
	}

}
