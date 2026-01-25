package com.fun4l.langrot_backend.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.logging.Log;
import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.core5.http.HttpHost;
import org.apache.logging.log4j.Logger;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.transport.OpenSearchTransport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5Transport;
import org.opensearch.client.transport.httpclient5.ApacheHttpClient5TransportBuilder;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Slf4j
@Profile("dev")
@Configuration
public class OpenSearchConfig {

    @Value("${opensearch.host.openSearchHost}")
    final String host;

    @Value("${opensearch.hosts.port}")
    final String port;

    @Value("${opensearch.hosts.username}")
    final String username;

    @Value("${opensearch.hosts.password}")
    final String password;

    public OpenSearchConfig(String host, String port, String username, String password) {
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
    }



    ApacheHttpClient5TransportBuilder opensearchTransportBuilder() {
        HttpHost openSearchHost = new HttpHost("http", host, Integer.parseInt(port));
        BasicCredentialsProvider credentialsProvider = new BasicCredentialsProvider();
        credentialsProvider.setCredentials(new AuthScope(openSearchHost), new UsernamePasswordCredentials(username, password.toCharArray()));

        ApacheHttpClient5TransportBuilder builder = ApacheHttpClient5TransportBuilder
                .builder(openSearchHost);

        builder.setHttpClientConfigCallback(httpClientBuilder -> httpClientBuilder.setDefaultCredentialsProvider(credentialsProvider))
                .build();

        return builder;
    }

    @Bean
    OpenSearchClient openSearchClient() {
        OpenSearchTransport transport = this.opensearchTransportBuilder().build();
        return new OpenSearchClient(transport);
    }
}
