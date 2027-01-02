package com.fun4l.langrot_backend.library;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

/** Short sentences. Two million of them are too many to browse, so the library takes some for every topic. */
class TatoebaSource implements LibrarySource {

	static final int PER_TOPIC = 1_540;

	private static final int MIN_LENGTH = 15;

	private static final int MAX_LENGTH = 150;

	/** Sentences with a tag come first, because people chose the tags. */
	private static final Comparator<Candidate> BEST_FIRST = Comparator.comparing((Candidate c) -> !c.tagged())
		.thenComparing(Candidate::order);

	private final String id;

	private final String language;

	private final LibraryTopics.Labels topics;

	private final String files;

	/** @param files where the files are, up to the part of the name that both have */
	TatoebaSource(String id, String language, LibraryTopics topics, String files) {
		this.id = id;
		this.language = language;
		this.topics = topics.of(language);
		this.files = files;
	}

	private record Candidate(long id, String topic, String text, boolean tagged) {

		/** Mixes the sentences in the same way every time. Neighbours in the file are often very similar. */
		long order() {
			return id * 0x9E3779B97F4A7C15L;
		}

	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public String language() {
		return language;
	}

	@Override
	public String name() {
		return "Tatoeba";
	}

	@Override
	public Type type() {
		return Type.SENTENCE;
	}

	@Override
	public String licence() {
		return "CC BY 2.0 FR";
	}

	@Override
	public String licenceUrl() {
		return "https://creativecommons.org/licenses/by/2.0/fr/";
	}

	@Override
	public String homepage() {
		return "https://tatoeba.org";
	}

	@Override
	public String pageOf(String externalId) {
		return homepage() + "/en/sentences/show/" + externalId;
	}

	@Override
	public List<Item> load(Downloader downloader) throws IOException {
		Path tagFile = downloader.download(files + "_tags.tsv.bz2");
		Path sentenceFile = downloader.download(files + "_sentences.tsv.bz2");

		var topicsById = new HashMap<Long, Set<String>>();
		var excluded = new HashSet<Long>();
		forEachRow(tagFile, 2, row -> {
			long id = Long.parseLong(row[0]);
			if (topics.excludesTag(row[1])) {
				excluded.add(id);
			}
			else if (topics.ofTag(row[1]) != null) {
				topicsById.computeIfAbsent(id, key -> new HashSet<>()).add(topics.ofTag(row[1]));
			}
		});

		var best = new HashMap<String, PriorityQueue<Candidate>>();
		forEachRow(sentenceFile, 3, row -> {
			long id = Long.parseLong(row[0]);
			String text = row[2].strip();
			if (excluded.contains(id) || text.length() < MIN_LENGTH || text.length() > MAX_LENGTH) {
				return;
			}
			Set<String> words = LibraryTopics.wordsOf(text);
			if (topics.excludesWords(words)) {
				return;
			}
			Set<String> tagged = topicsById.get(id);
			Optional<String> topic = tagged != null ? LibraryTopics.only(tagged) : topics.ofWords(words);
			topic.ifPresent(name -> {
				var queue = best.computeIfAbsent(name, key -> new PriorityQueue<>(BEST_FIRST.reversed()));
				queue.add(new Candidate(id, name, text, tagged != null));
				if (queue.size() > PER_TOPIC) {
					queue.remove();
				}
			});
		});

		var chosen = new ArrayList<Candidate>();
		best.values().forEach(chosen::addAll);
		chosen.sort(Comparator.comparing(Candidate::order));
		return chosen.stream().map(c -> new Item(Long.toString(c.id()), c.topic(), c.text())).toList();
	}

	private interface RowHandler {

		void handle(String[] row);

	}

	private static void forEachRow(Path file, int columns, RowHandler handler) throws IOException {
		try (var in = new BZip2CompressorInputStream(new BufferedInputStream(Files.newInputStream(file)), true);
				var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line = reader.readLine(); line != null; line = reader.readLine()) {
				String[] row = line.split("\t");
				if (row.length >= columns) {
					handler.handle(row);
				}
			}
		}
	}

}
