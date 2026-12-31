package com.fun4l.langrot_backend.analyzer;

/** The analyzer answered, but it could not analyze the text. */
public class AnalyzerException extends RuntimeException {

	public AnalyzerException(String message, Throwable cause) {
		super(message, cause);
	}

	/** The analyzer could not be reached, so the same text may work later. */
	public static class Unavailable extends AnalyzerException {

		public Unavailable(Throwable cause) {
			super("The analyzer is not available. Try again in a moment.", cause);
		}

	}

}
