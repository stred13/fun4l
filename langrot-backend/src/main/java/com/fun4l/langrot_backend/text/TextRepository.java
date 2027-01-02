package com.fun4l.langrot_backend.text;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface TextRepository extends JpaRepository<Text, Long> {

	/** Every change to a text or its sentences takes this lock first, so that changes do not mix. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from Text t where t.id = :id")
	Optional<Text> findForUpdate(long id);

	Page<Text> findByLanguage(String language, Pageable page);

	Page<Text> findByCollectionId(long collectionId, Pageable page);

	@Query("select t.id from Text t where t.status = com.fun4l.langrot_backend.text.TextStatus.PENDING order by t.id")
	List<Long> findPendingIds();

	long countByStatusAndLanguage(TextStatus status, String language);

	/** The database also deletes the sentences, words and rules of the text. */
	@Transactional
	@Modifying
	@Query("delete from Text t where t.id = :id")
	int deleteText(long id);

}
