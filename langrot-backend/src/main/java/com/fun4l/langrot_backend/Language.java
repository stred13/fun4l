package com.fun4l.langrot_backend;

/** The languages that the learner can choose. The analyzer knows the same codes. */
public final class Language {

	public static final String ENGLISH = "en";

	public static final String GERMAN = "de";

	/** For requests that name no language. */
	public static final String DEFAULT = ENGLISH;

	/** To check a request. */
	public static final String PATTERN = ENGLISH + "|" + GERMAN;

	public static final String MESSAGE = "must be en or de";

	private Language() {
	}

	public static String orDefault(String language) {
		return language == null ? DEFAULT : language;
	}

}
