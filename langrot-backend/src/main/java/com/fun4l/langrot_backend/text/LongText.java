package com.fun4l.langrot_backend.text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Splits a text that is too long to be saved as one. */
final class LongText {

	/** The best places to split come first: after a paragraph, a line, a sentence or a word. */
	private static final List<Pattern> BREAKS = List.of(Pattern.compile("\\n\\s*\\n"), Pattern.compile("\\n"),
			Pattern.compile("(?<=[.?!][\"')\u201D\u2019]?)\\s"), Pattern.compile("\\s"));

	private LongText() {
	}

	static List<String> split(String text, int maxLength) {
		var parts = new ArrayList<String>();
		String rest = text.strip();
		while (rest.length() > maxLength) {
			int end = endOfPart(rest, maxLength);
			parts.add(rest.substring(0, end).strip());
			rest = rest.substring(end).strip();
		}
		if (!rest.isEmpty()) {
			parts.add(rest);
		}
		return parts;
	}

	private static int endOfPart(String text, int maxLength) {
		for (Pattern pattern : BREAKS) {
			int last = 0;
			var matcher = pattern.matcher(text).region(0, maxLength + 1).useTransparentBounds(true);
			while (matcher.find()) {
				last = matcher.start();
			}
			// A break near the start would give a very short part.
			if (last >= maxLength / 2) {
				return last;
			}
		}
		// Never cut an emoji in half.
		return Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
	}

}
