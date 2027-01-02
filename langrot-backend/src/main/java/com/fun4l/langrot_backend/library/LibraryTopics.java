package com.fun4l.langrot_backend.library;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import com.fun4l.langrot_backend.Language;

/** The fixed topics, and how content gets one of them. */
@Component
class LibraryTopics {

	private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

	record Topic(String id, String name) {
	}

	private final List<Topic> topics;

	private final Map<String, String> byDialogTopic = new HashMap<>();

	private final Map<String, Labels> byLanguage;

	LibraryTopics() {
		List<Map<String, Object>> entries = read("topics.yaml");
		topics = entries.stream().map(entry -> new Topic((String) entry.get("id"), (String) entry.get("name"))).toList();
		entries.forEach(entry -> putAll(byDialogTopic, entry, "dialogTopics"));
		byLanguage = Map.of(Language.ENGLISH, new Labels(entries, read("excluded.yaml")), Language.GERMAN,
				new Labels(read("topics-de.yaml"), read("excluded-de.yaml")));
	}

	/** The tags and words that give a Tatoeba sentence of one language its topic, or leave it out. */
	static final class Labels {

		private final Map<String, String> byTag = new HashMap<>();

		private final Map<String, String> byWord = new HashMap<>();

		private final List<String> excludedPrefixes;

		private final Set<String> excludedTags;

		private final Set<String> excludedWords;

		private Labels(List<Map<String, Object>> topics, Map<String, Object> excluded) {
			for (Map<String, Object> topic : topics) {
				putAll(byTag, topic, "tags");
				putAll(byWord, topic, "words");
			}
			excludedPrefixes = strings(excluded, "tagPrefixes");
			excludedTags = Set.copyOf(strings(excluded, "tags"));
			excludedWords = Set.copyOf(strings(excluded, "words"));
		}

		/** Returns null if the tag says nothing about the topic. */
		String ofTag(String tag) {
			return byTag.get(tag);
		}

		boolean excludesTag(String tag) {
			return excludedTags.contains(tag) || excludedPrefixes.stream().anyMatch(tag::startsWith);
		}

		boolean excludesWords(Set<String> words) {
			return words.stream().anyMatch(excludedWords::contains);
		}

		/** Words of two topics say too little, so then there is none. */
		Optional<String> ofWords(Set<String> words) {
			return only(words.stream().map(byWord::get).filter(topic -> topic != null).collect(Collectors.toSet()));
		}

	}

	Labels of(String language) {
		return byLanguage.get(language);
	}

	List<Topic> all() {
		return topics;
	}

	Optional<String> ofDialog(String dialogTopic) {
		return Optional.ofNullable(byDialogTopic.get(dialogTopic));
	}

	static Set<String> wordsOf(String text) {
		return new HashSet<>(Arrays.asList(NOT_A_WORD.split(text.toLowerCase(Locale.ROOT))));
	}

	static Optional<String> only(Collection<String> found) {
		return found.size() == 1 ? Optional.of(found.iterator().next()) : Optional.empty();
	}

	private static void putAll(Map<String, String> target, Map<String, Object> entry, String field) {
		for (String label : strings(entry, field)) {
			if (target.put(label, (String) entry.get("id")) != null) {
				throw new IllegalStateException("The topics have " + label + " in two places in " + field);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static List<String> strings(Map<String, Object> entry, String field) {
		return (List<String>) entry.getOrDefault(field, List.of());
	}

	private static <T> T read(String name) {
		try (InputStream in = new ClassPathResource("library/" + name).getInputStream()) {
			return new Yaml(new SafeConstructor(new LoaderOptions())).load(in);
		}
		catch (IOException e) {
			throw new IllegalStateException("Cannot read library/" + name, e);
		}
	}

}
