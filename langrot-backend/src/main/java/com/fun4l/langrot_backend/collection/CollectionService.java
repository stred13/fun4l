package com.fun4l.langrot_backend.collection;

import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Every text is in exactly one collection. */
@Service
public class CollectionService {

	private static final String SELECT = """
			SELECT c.id, c.name, c.is_default, (SELECT count(*) FROM text t WHERE t.collection_id = c.id) AS texts
			FROM collection c
			""";

	private final JdbcClient jdbc;

	CollectionService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** @param texts the number of texts */
	public record Collection(long id, String name, boolean isDefault, long texts) {
	}

	/** What happens to the texts of a deleted collection. */
	enum Texts {

		MOVE, DELETE

	}

	List<Collection> list() {
		return jdbc.sql(SELECT + " ORDER BY c.is_default DESC, lower(c.name)").query(Collection.class).list();
	}

	public Collection get(long id) {
		return jdbc.sql(SELECT + " WHERE c.id = :id")
			.param("id", id)
			.query(Collection.class)
			.optional()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no collection with id " + id + "."));
	}

	/** Null means the default collection. */
	public long idOrDefault(Long id) {
		return id == null ? defaultId() : get(id).id();
	}

	private long defaultId() {
		return jdbc.sql("SELECT id FROM collection WHERE is_default").query(Long.class).single();
	}

	Collection add(String name) {
		try {
			return get(jdbc.sql("INSERT INTO collection (name) VALUES (:name) RETURNING id")
				.param("name", name.strip())
				.query(Long.class)
				.single());
		}
		catch (DuplicateKeyException e) {
			throw nameTaken(name);
		}
	}

	/** The collection with this name, in upper or lower case. It is created if I do not have it. */
	public long findOrAdd(String name) {
		return jdbc.sql("SELECT id FROM collection WHERE lower(name) = lower(:name)")
			.param("name", name)
			.query(Long.class)
			.optional()
			.orElseGet(() -> add(name).id());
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
		if (get(id).isDefault()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The default collection cannot be deleted.");
		}
		// No text can come into the collection after this lock.
		jdbc.sql("SELECT id FROM collection WHERE id = :id FOR UPDATE").param("id", id).query(Long.class).optional();
		if (texts == Texts.DELETE) {
			jdbc.sql("DELETE FROM text WHERE collection_id = :id").param("id", id).update();
		}
		else {
			jdbc.sql("UPDATE text SET collection_id = :target WHERE collection_id = :id")
				.param("target", defaultId())
				.param("id", id)
				.update();
		}
		jdbc.sql("DELETE FROM collection WHERE id = :id").param("id", id).update();
	}

}
