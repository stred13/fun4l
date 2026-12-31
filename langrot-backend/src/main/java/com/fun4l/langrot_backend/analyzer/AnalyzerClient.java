package com.fun4l.langrot_backend.analyzer;

import java.util.Map;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class AnalyzerClient {

	private final RestClient http;

	AnalyzerClient(RestClient.Builder builder, AnalyzerProperties properties) {
		var requests = new SimpleClientHttpRequestFactory();
		requests.setConnectTimeout(properties.connectTimeout());
		requests.setReadTimeout(properties.readTimeout());
		this.http = builder.baseUrl(properties.url()).requestFactory(requests).build();
	}

	public Analysis analyze(String language, String text) {
		try {
			Analysis analysis = http.post()
				.uri("/analyze")
				.body(Map.of("language", language, "text", text))
				.retrieve()
				.body(Analysis.class);
			if (analysis == null || analysis.sentences() == null) {
				throw new RestClientException("The analyzer sent no sentences");
			}
			return analysis;
		}
		catch (ResourceAccessException | HttpServerErrorException.BadGateway
				| HttpServerErrorException.ServiceUnavailable | HttpServerErrorException.GatewayTimeout e) {
			throw new AnalyzerException.Unavailable(e);
		}
		catch (RestClientException e) {
			throw new AnalyzerException("The analyzer could not process this text.", e);
		}
	}

}
