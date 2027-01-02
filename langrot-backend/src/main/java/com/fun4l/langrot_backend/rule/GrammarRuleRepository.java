package com.fun4l.langrot_backend.rule;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.fun4l.langrot_backend.text.SentenceRule;

public interface GrammarRuleRepository extends JpaRepository<GrammarRule, String> {

	@Query("""
			select new com.fun4l.langrot_backend.rule.RuleViews$Summary(r.id, r.name, r.structure, r.level, r.basic, r.category, r.subcategory,
			  (select count(tag) from SentenceRule tag where tag.rule = r and not tag.removed))
			from GrammarRule r where r.language = :language order by r.position""")
	List<RuleViews.Summary> findAllWithExampleCount(String language);

	@Query(value = """
			select tag from SentenceRule tag join fetch tag.sentence s join fetch s.text t
			where tag.rule.id = :id and not tag.removed
			order by t.createdAt desc, t.id desc, s.position""",
			countQuery = "select count(tag) from SentenceRule tag where tag.rule.id = :id and not tag.removed")
	Page<SentenceRule> findExamples(String id, Pageable page);

}
