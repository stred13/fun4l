package com.fun4l.langrot_backend.library;

import java.io.IOException;
import java.util.List;

/** An open collection of content in one language. */
interface LibrarySource {

	enum Type {

		SENTENCE, CONVERSATION

	}

	/** @param topic an id from topics.yaml */
	record Item(String externalId, String topic, String content) {
	}

	String id();

	String language();

	String name();

	Type type();

	String licence();

	String licenceUrl();

	/** The page of one item, or of the whole collection if items have no page. */
	String pageOf(String externalId);

	String homepage();

	/** Downloads the collection and picks the items for the library. */
	List<Item> load(Downloader downloader) throws IOException;

}
