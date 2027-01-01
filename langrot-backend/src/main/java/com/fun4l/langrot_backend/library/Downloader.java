package com.fun4l.langrot_backend.library;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Downloads files into a folder that is deleted afterwards. */
class Downloader implements AutoCloseable {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(20);

	private static final int MAX_MINUTES = 15;

	private final HttpClient http = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(CONNECT_TIMEOUT)
		.build();

	private final Path folder;

	Downloader() throws IOException {
		folder = Files.createTempDirectory("library");
	}

	Path download(String url) throws IOException {
		Path file = Files.createTempFile(folder, "download", null);
		var download = http.sendAsync(HttpRequest.newBuilder(URI.create(url)).build(), BodyHandlers.ofFile(file));
		try {
			int status = download.get(MAX_MINUTES, TimeUnit.MINUTES).statusCode();
			if (status != 200) {
				throw new IOException(url + " answered with status " + status);
			}
			return file;
		}
		catch (ExecutionException | TimeoutException e) {
			throw new IOException("Cannot download " + url, e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("The download of " + url + " was interrupted", e);
		}
		finally {
			download.cancel(true);
		}
	}

	@Override
	public void close() throws IOException {
		http.shutdownNow();
		try (var files = Files.list(folder)) {
			for (Path file : files.toList()) {
				Files.deleteIfExists(file);
			}
		}
		Files.deleteIfExists(folder);
	}

}
