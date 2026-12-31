package com.fun4l.langrot_backend.text;

/** UTF-16 code units from the start of the sentence. The end is exclusive. */
public record Span(int start, int end) {
}
