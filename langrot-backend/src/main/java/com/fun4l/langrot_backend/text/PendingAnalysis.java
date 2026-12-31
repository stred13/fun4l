package com.fun4l.langrot_backend.text;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.fun4l.langrot_backend.analyzer.AnalyzerException;

/** Analyzes all waiting texts in the background, one after the other. */
@Service
public class PendingAnalysis {

	private static final Logger log = LoggerFactory.getLogger(PendingAnalysis.class);

	private final TextRepository texts;

	private final TextService service;

	private boolean running;

	private boolean requested;

	PendingAnalysis(TextRepository texts, TextService service) {
		this.texts = texts;
		this.service = service;
	}

	/** @param running whether they are being analyzed now */
	public record State(long pending, boolean running) {
	}

	public synchronized State state() {
		return new State(texts.countByStatus(TextStatus.PENDING), running);
	}

	/** Texts that arrive while this is already running are analyzed too. */
	public synchronized void start() {
		requested = true;
		if (!running) {
			running = true;
			Thread.ofVirtual().name("pending-analysis").start(this::run);
		}
	}

	private void run() {
		while (takeRequest()) {
			try {
				analyzeAll();
			}
			catch (RuntimeException e) {
				log.error("The waiting texts could not be analyzed", e);
			}
		}
	}

	private synchronized boolean takeRequest() {
		running = requested;
		requested = false;
		return running;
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
