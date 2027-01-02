package com.fun4l.langrot_backend.library;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import com.fun4l.langrot_backend.Language;

/** Tatoeba has the same kind of files for each language. */
@Configuration
class TatoebaConfiguration {

	@Bean
	@Order(1)
	TatoebaSource englishTatoeba(LibraryTopics topics, LibraryProperties properties) {
		return new TatoebaSource("tatoeba", Language.ENGLISH, topics, properties.tatoebaUrl() + "/eng/eng");
	}

	@Bean
	@Order(1)
	TatoebaSource germanTatoeba(LibraryTopics topics, LibraryProperties properties) {
		return new TatoebaSource("tatoeba-de", Language.GERMAN, topics, properties.tatoebaUrl() + "/deu/deu");
	}

}
