package com.fun4l.langrot_backend.library;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the content comes from. */
@ConfigurationProperties("langrot.library")
public record LibraryProperties(String tatoebaUrl, String dailydialogUrl) {
}
