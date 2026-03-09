package com.fun4l.langrot_backend.OpenSearchModel;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class LangDocModel {
    String vocab;
    String context;
}
