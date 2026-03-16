package com.fun4l.langrot_backend.Service;

import com.fun4l.langrot_backend.OpenSearchModel.LangDocModel;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch.core.BulkRequest;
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

    public void insertDocument(LangDocModel langDocModel) throws IOException {
        openSearchClient.index(builder -> builder.index("public-document").document(langDocModel));
    }

    public void deleteDocument(String docId) throws IOException {
        openSearchClient.delete(doc ->doc.index("public-document").id(docId));
    }

    public void searchAllDoc() throws IOException {
        openSearchClient.search(doc -> doc
                .index("public-document")
                .scroll(t -> t.time("1m"))
                .size(1000)
                .query(
                        q -> q.matchAll(m->m)),LangDocModel.class);
    }

    public Object searchQuery(String query) throws IOException {
        return openSearchClient.search(s->s.index("Students").query(q->q.matchPhrase(m->m.field("content").query("query"))), Object.class);
    }
}
