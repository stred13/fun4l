package com.fun4l.langrot_backend.text;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fun4l.langrot_backend.BackgroundJob;
import com.fun4l.langrot_backend.analyzer.AnalyzerException;

/** Analyzes all waiting texts in the background, one after the other. */
@Service
public class PendingAnalysis {

	private static final Logger log = LoggerFactory.getLogger(PendingAnalysis.class);

	private final TextRepository texts;

	private final TextService service;

	private final BackgroundJob job = new BackgroundJob("pending-analysis", this::analyzeAll);

	PendingAnalysis(TextRepository texts, TextService service) {
		this.texts = texts;
		this.service = service;
	}

	/** @param running whether texts are being analyzed now, in any language */
	public record State(long pending, boolean running) {
	}

	public State state(String language) {
		// Ask this first: if it has stopped, the number is final.
		boolean running = job.isRunning();
		return new State(texts.countByStatusAndLanguage(TextStatus.PENDING, language), running);
	}

	/** Texts that arrive while this is already running are analyzed too. */
	public void start() {
		job.start();
	}

	private void analyzeAll() {
		for (long id : texts.findPendingIds()) {
			try {
				service.analyzeAgain(id);
			}
			catch (AnalyzerException.Unavailable e) {
				log.warn("The analyzer is not available, so the other texts keep waiting");
				return;
			}
			catch (RuntimeException e) {
				// The text may have been changed or deleted in the meantime, or it cannot be analyzed.
				log.warn("Text {} was not analyzed: {}", id, e.getMessage());
			}
		}
	}

}
