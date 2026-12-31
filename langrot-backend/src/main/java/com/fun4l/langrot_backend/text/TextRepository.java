package com.fun4l.langrot_backend.text;

import java.util.Optional;

import jakarta.persistence.LockModeType;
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

	/** The database also deletes the sentences, words and rules of the text. */
	@Transactional
	@Modifying
	@Query("delete from Text t where t.id = :id")
	int deleteText(long id);

}
