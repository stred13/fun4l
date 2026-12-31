package com.fun4l.langrot_backend.Controller;

import com.fun4l.langrot_backend.OpenSearchModel.LangDocModel;
import com.fun4l.langrot_backend.Service.FileService;
import com.fun4l.langrot_backend.Service.OpenSearchService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.nio.file.Files;

@Profile("dev")
@RestController
@RequestMapping("/document")
public class DocumentController {

    private final FileService fileService;
    private final OpenSearchService openSearchService;

    public DocumentController(FileService fileService, OpenSearchService openSearchService) {
        this.fileService = fileService;
        this.openSearchService = openSearchService;
    }

    @PutMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<String> uploadDocument(@RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body("No file provided");
        }
        fileService.readFile(file.getInputStream());
        return ResponseEntity.ok("Document '" + file.getName() + "' uploaded successfully");
    }

//    @PostMapping("/test")
//    public String test(@RequestBody LangDocModel langDocModel) throws IOException {
//        openSearchService.insertDocument();
//        return "test";
//    }

    @PostMapping("insert-document")
    public String insertDocument(@RequestBody LangDocModel langDocModel) throws IOException {
        openSearchService.insertDocument(langDocModel);
        return "test";
    }

    @DeleteMapping("delete-document/{doc-id}")
    public void deleteDocument(@PathVariable("doc-id") String docId) throws IOException {
        openSearchService.deleteDocument(docId);
    }
}
