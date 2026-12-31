package com.fun4l.langrot_backend.text;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SentenceRepository extends JpaRepository<Sentence, Long> {

	@Query("select s.text.id from Sentence s where s.id = :id")
	Optional<Long> findTextId(long id);

}
