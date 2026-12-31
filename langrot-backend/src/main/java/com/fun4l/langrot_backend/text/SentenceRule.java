package com.fun4l.langrot_backend.text;

import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fun4l.langrot_backend.rule.GrammarRule;

/** A grammar rule on a sentence. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SentenceRule {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Sentence sentence;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private GrammarRule rule;

	/** One list of spans for each match, because the words of a match may be separated. */
	@JdbcTypeCode(SqlTypes.JSON)
	private List<List<Span>> spans;

	@Enumerated(EnumType.STRING)
	private Origin origin;

	/** The learner removed this rule. The row stays, so that a new analysis does not add it again. */
	private boolean removed;

	SentenceRule(Sentence sentence, GrammarRule rule, List<List<Span>> spans, Origin origin) {
		this.sentence = sentence;
		this.rule = rule;
		this.spans = spans;
		this.origin = origin;
	}

	/** A new analysis must not change a correction. */
	boolean isCorrection() {
		return origin == Origin.MANUAL || removed;
	}

	void setSpans(List<List<Span>> spans) {
		this.spans = spans;
	}

	void remove() {
		removed = true;
	}

	void addBack(List<List<Span>> matches) {
		removed = false;
		origin = Origin.MANUAL;
		if (!matches.isEmpty()) {
			spans = matches;
		}
	}

}
