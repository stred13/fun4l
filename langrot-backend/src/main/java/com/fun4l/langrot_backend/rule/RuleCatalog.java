package com.fun4l.langrot_backend.rule;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/** Adds missing rules from the catalog file at startup, before the first request. */
@Component
public class RuleCatalog implements SmartInitializingSingleton {

	private static final String LANGUAGE = "en";

	private final GrammarRuleRepository rules;

	RuleCatalog(GrammarRuleRepository rules) {
		this.rules = rules;
	}

	@Override
	public void afterSingletonsInstantiated() {
		addMissingRules();
	}

	/** Never changes a rule that exists, because its explanations may have been edited. */
	public void addMissingRules() {
		rules.saveAll(read().stream().filter(rule -> !rules.existsById(rule.getId())).toList());
	}

	private static List<GrammarRule> read() {
		var file = new ClassPathResource("catalog/" + LANGUAGE + ".yaml");
		try (InputStream in = file.getInputStream()) {
			List<Map<String, Object>> entries = new Yaml(new SafeConstructor(new LoaderOptions())).load(in);
			return entries.stream().map(RuleCatalog::toRule).toList();
		}
		catch (IOException e) {
			throw new IllegalStateException("Cannot read " + file, e);
		}
	}

	private static GrammarRule toRule(Map<String, Object> entry) {
		return new GrammarRule(required(entry, "id"), LANGUAGE, required(entry, "name"), required(entry, "structure"),
				required(entry, "explanationEn"), required(entry, "explanationVi"), required(entry, "level"),
				Boolean.TRUE.equals(entry.get("basic")));
	}

	private static String required(Map<String, Object> entry, String field) {
		if (entry.get(field) instanceof String value && !value.isBlank()) {
			return value;
		}
		throw new IllegalStateException("The catalog entry " + entry.get("id") + " has no " + field);
	}

}
