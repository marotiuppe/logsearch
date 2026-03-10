package com.corpus.logsearch.helper;

import java.nio.file.Path;

public class SearchResult {
    private final String fullPath;
    private final String fileName;
    private final String downloadUrl;

    public SearchResult(Path fullPath, String downloadUrl) {
        this.fullPath = fullPath.toUri().toString();
        this.fileName = fullPath.getFileName().toString();
        this.downloadUrl = downloadUrl;
    }

    public String getFullPath() {
        return fullPath;
    }

    public String getFileName() {
        return fileName;
    }

    public String getDownloadUrl() {
        return downloadUrl;
    }
}
