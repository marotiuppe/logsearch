package com.corpus.logsearch.controller;

import org.springframework.web.bind.annotation.*;

import com.corpus.logsearch.helper.SearchResult;
import com.corpus.logsearch.service.LogSearchService;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/logs")
public class LogSearchController {

	private final LogSearchService service;

	public LogSearchController(LogSearchService service) {
		this.service = service;
	}

	@GetMapping("/search")
	public Map<String, Object> searchLogs(
			@RequestParam String text,
			@RequestParam String path,
			@RequestParam(defaultValue = "txt") String format,
			@RequestParam(defaultValue = "false") boolean caseInsensitive,
			@RequestParam(defaultValue = "false") boolean isRegex,
			@RequestParam(defaultValue = "5") int contextLines) {

		SearchResult result = service.searchAndWriteToFile(path, text, format, caseInsensitive, isRegex, contextLines);
		Map<String, Object> response = new HashMap<>();
		response.put("result", result);
		return response;
	}

	@GetMapping("/history")
	public Map<String, SearchResult> getSearchHistory() {
		return service.getAllSearches();
	}

	@GetMapping("/list")
	public Map<String, Object> listFoldersAndFiles() {
		return service.listFoldersWithFiles();
	}

}

// @RestController
// @RequestMapping("/api/logs")
// public class LogSearchController {
//
// private final LogSearchService service;
//
// public LogSearchController(LogSearchService service) {
// this.service = service;
// }
//
// @GetMapping("/search")
// public List<String> searchLogs(@RequestParam String text, @RequestParam
// String path) {
// return service.searchTextInPath(path, text);
// }
// }

// @RestController
// @RequestMapping("/api/logs")
// public class LogSearchController {
//
// private final LogSearchService service;
//
// public LogSearchController(LogSearchService service) {
// this.service = service;
// }
//
// // Accept 'text' and folder 'path'
// @GetMapping("/search")
// public List<String> searchLogs(
// @RequestParam String text,
// @RequestParam String path) {
// return service.searchTextInFolder(path, text);
// }
// }
