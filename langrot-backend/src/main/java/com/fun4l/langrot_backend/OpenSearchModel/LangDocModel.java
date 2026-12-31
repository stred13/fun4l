package com.fun4l.langrot_backend.OpenSearchModel;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class LangDocModel {
    List<Vocabulary> vocabularyList;
    String context;
    String source;
    String tag;
    String contribution;
}
