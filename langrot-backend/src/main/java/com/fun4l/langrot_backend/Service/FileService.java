package com.fun4l.langrot_backend.Service;

import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;

@Service
public class FileService {


    public Object readFile(InputStream inputStream) {
        List<String> fileLines = new BufferedReader(new InputStreamReader(inputStream))
                .lines()
                .map(line -> line.concat("\\n"))
                .toList();

        return fileLines;
    }
}
