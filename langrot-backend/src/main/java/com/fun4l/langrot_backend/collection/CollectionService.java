package com.fun4l.langrot_backend.collection;

import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.Language;

/** Every text is in exactly one collection, and every collection has one language. */
@Service
public class CollectionService {

	private static final String SELECT = """
			SELECT c.id, c.language, c.name, c.is_default, (SELECT count(*) FROM text t WHERE t.collection_id = c.id) AS texts
			FROM collection c
			""";

	private final JdbcClient jdbc;

	CollectionService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** @param texts the number of texts */
	public record Collection(long id, String language, String name, boolean isDefault, long texts) {
	}

	/** What happens to the texts of a deleted collection. */
	enum Texts {

		MOVE, DELETE

	}

	List<Collection> list(String language) {
		return jdbc.sql(SELECT + " WHERE c.language = :language ORDER BY c.is_default DESC, lower(c.name)")
			.param("language", language)
			.query(Collection.class)
			.list();
	}

	public Collection get(long id) {
		return jdbc.sql(SELECT + " WHERE c.id = :id")
			.param("id", id)
			.query(Collection.class)
			.optional()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no collection with id " + id + "."));
	}

	/**
	 * Where a text goes.
	 *
	 * @param id null for the default collection of the language
	 * @param language the language of the text, or null to take the one of the collection
	 */
	public Collection target(Long id, String language) {
		if (id == null) {
			return get(defaultId(Language.orDefault(language)));
		}
		Collection collection = get(id);
		if (language != null && !language.equals(collection.language())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"The collection “" + collection.name() + "” is for another language.");
		}
		return collection;
	}

	private long defaultId(String language) {
		return jdbc.sql("SELECT id FROM collection WHERE is_default AND language = :language")
			.param("language", language)
			.query(Long.class)
			.single();
	}

	Collection add(String name, String language) {
		try {
			return get(jdbc.sql("INSERT INTO collection (language, name) VALUES (:language, :name) RETURNING id")
				.param("language", language)
				.param("name", name.strip())
				.query(Long.class)
				.single());
		}
		catch (DuplicateKeyException e) {
			throw nameTaken(name);
		}
	}

	/** The collection with this name, in upper or lower case. It is created if I do not have it. */
	public long findOrAdd(String name, String language) {
		return jdbc.sql("SELECT id FROM collection WHERE language = :language AND lower(name) = lower(:name)")
			.param("language", language)
			.param("name", name)
			.query(Long.class)
			.optional()
			.orElseGet(() -> add(name, language).id());
	}

	Collection rename(long id, String name) {
		get(id);
		try {
			jdbc.sql("UPDATE collection SET name = :name WHERE id = :id").param("name", name.strip()).param("id", id).update();
		}
		catch (DuplicateKeyException e) {
			throw nameTaken(name);
		}
		return get(id);
	}

	private static ResponseStatusException nameTaken(String name) {
		return new ResponseStatusException(HttpStatus.CONFLICT, "You already have a collection “" + name.strip() + "”.");
	}

	@Transactional
	void delete(long id, Texts texts) {
		Collection collection = get(id);
		if (collection.isDefault()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The default collection cannot be deleted.");
		}
		// No text can come into the collection after this lock.
		jdbc.sql("SELECT id FROM collection WHERE id = :id FOR UPDATE").param("id", id).query(Long.class).optional();
		if (texts == Texts.DELETE) {
			jdbc.sql("DELETE FROM text WHERE collection_id = :id").param("id", id).update();
		}
		else {
			jdbc.sql("UPDATE text SET collection_id = :target WHERE collection_id = :id")
				.param("target", defaultId(collection.language()))
				.param("id", id)
				.update();
		}
		jdbc.sql("DELETE FROM collection WHERE id = :id").param("id", id).update();
	}

}
