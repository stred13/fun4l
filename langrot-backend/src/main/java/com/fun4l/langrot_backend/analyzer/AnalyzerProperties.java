package com.fun4l.langrot_backend.analyzer;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("langrot.analyzer")
public record AnalyzerProperties(String url, Duration connectTimeout, Duration readTimeout) {
}
