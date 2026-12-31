package com.fun4l.langrot_backend.text;

public enum TextStatus {

	/** Saved, but not analyzed yet. */
	PENDING,
	ANALYZED,
	/** The analyzer answered with an error. */
	FAILED

}
