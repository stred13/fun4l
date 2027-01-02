package com.fun4l.langrot_backend.vocabulary;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.fun4l.langrot_backend.text.Sentence;

public interface VocabularyRepository extends JpaRepository<Vocabulary, Long> {

	boolean existsByLanguageAndLemmaAndPos(String language, String lemma, String pos);

	/** A null filter matches everything. */
	@Query("""
			select v from Vocabulary v
			where v.language = :language and (:status is null or v.status = :status) and (:lemma is null or v.lemma = :lemma)
			  and (:pos is null or v.pos = :pos)
			order by lower(v.lemma), v.pos""")
	Page<Vocabulary> find(String language, WordStatus status, String lemma, String pos, Pageable page);

	@Query("""
			select s from Sentence s join fetch s.text t
			where exists (select w.id from SentenceWord w where w.sentence = s and w.language = :language
			  and w.lemma = :lemma and w.pos = :pos)
			order by t.id desc, s.position""")
	Page<Sentence> findSentences(String language, String lemma, String pos, Pageable page);

}
