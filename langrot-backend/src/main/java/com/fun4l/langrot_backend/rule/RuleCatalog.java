package com.fun4l.langrot_backend.rule;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** Brings the rules in line with the catalog file at startup, before the first request. */
@Component
public class RuleCatalog implements SmartInitializingSingleton {

	private static final String LANGUAGE = "en";

	private final GrammarRuleRepository rules;

	RuleCatalog(GrammarRuleRepository rules) {
		this.rules = rules;
	}

	@Override
	public void afterSingletonsInstantiated() {
		update();
	}

	/** Adds missing rules. The explanations of the others stay, because the learner may have edited them. */
	public void update() {
		rules.saveAll(read().stream().map(entry -> rules.findById(entry.getId()).map(existing -> {
			existing.updateFrom(entry);
			return existing;
		}).orElse(entry)).toList());
	}

	private static List<GrammarRule> read() {
		var file = new ClassPathResource("catalog/" + LANGUAGE + ".yaml");
		try (InputStream in = file.getInputStream()) {
			List<Map<String, Object>> entries = new Yaml(new SafeConstructor(new LoaderOptions())).load(in);
			return IntStream.range(0, entries.size()).mapToObj(i -> toRule(entries.get(i), i)).toList();
		}
		catch (IOException e) {
			throw new IllegalStateException("Cannot read " + file, e);
		}
	}

	private static GrammarRule toRule(Map<String, Object> entry, int position) {
		return new GrammarRule(required(entry, "id"), LANGUAGE, required(entry, "name"), required(entry, "structure"),
				required(entry, "explanationEn"), required(entry, "explanationVi"), required(entry, "level"),
				Boolean.TRUE.equals(entry.get("basic")), required(entry, "category"),
				entry.containsKey("subcategory") ? required(entry, "subcategory") : null, position);
	}

	private static String required(Map<String, Object> entry, String field) {
		if (entry.get(field) instanceof String value && !value.isBlank()) {
			return value;
		}
		throw new IllegalStateException("The catalog entry " + entry.get("id") + " has no " + field);
	}

}
