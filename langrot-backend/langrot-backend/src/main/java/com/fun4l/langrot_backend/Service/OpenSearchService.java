package com.fun4l.langrot_backend.Service;

import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Map;

@Service
public class OpenSearchService {
    private final OpenSearchClient openSearchClient;

    public OpenSearchService(OpenSearchClient openSearchClient) {
        this.openSearchClient = openSearchClient;
    }

    public Object searchQuery(String query) throws IOException {
        return openSearchClient.search(s->s.index("Students").query(q->q.matchPhrase(m->m.field("content").query("Because"))), Object.class);
    }
}
