package com.corpus.logsearch.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.corpus.logsearch.helper.SearchResult;
import javax.annotation.PostConstruct;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

@Service
public class LogSearchService {

	@Value("${tomcat.base}") // inject property from application.properties
	private String catalinaBase;

	// In-memory store: search text -> output file path
	private final Map<String, SearchResult> searchResults = new HashMap<>();

	@PostConstruct
	public void loadPastSearches() {
		Path baseFolder = Paths.get(catalinaBase, "webapps", "logsearchContent");
		if (!Files.exists(baseFolder)) {
			return;
		}

		try (Stream<Path> stream = Files.walk(baseFolder)) {
			stream.filter(Files::isRegularFile)
					.forEach(path -> {
						String fileName = path.getFileName().toString();
						if (fileName.startsWith("search_results_for(") && fileName.contains(")_")) {
							try {
								int start = fileName.indexOf("(") + 1;
								int end = fileName.indexOf(")_");
								String searchText = fileName.substring(start, end);
								String downloadUrl = getDownloadUrl(path);
								// Use computeIfAbsent to avoid overwriting if there are multiple files for same
								// text
								// (though usually we'd want the latest one, but this is a simple restore)
								searchResults.putIfAbsent(searchText, new SearchResult(path, downloadUrl));
							} catch (Exception e) {
								// Skip invalid files
							}
						}
					});
		} catch (IOException e) {
			// Log error or ignore
		}
	}

	public SearchResult searchAndWriteToFile(String pathStr, String text, String format, boolean caseInsensitive,
			boolean isRegex, int contextLines) {
		Path path = Paths.get(catalinaBase, "logs", pathStr);
		validatePath(path);

		List<String> results = collectSearchResults(path, text, caseInsensitive, isRegex, contextLines);

		if (results.isEmpty()) {
			return null;
		}

		Path outputPath = determineOutputPath(text, format);
		writeResultsToFile(results, outputPath, format);

		String downloadUrl = getDownloadUrl(outputPath);
		SearchResult searchResult = new SearchResult(outputPath, downloadUrl);
		searchResults.put(text, searchResult);

		return searchResult;
	}

	// ---- Helper Methods ----
	private void validatePath(Path path) {
		try {
			String canonicalBase = new File(catalinaBase, "logs").getCanonicalPath();
			String canonicalPath = path.toFile().getCanonicalPath();

			if (!canonicalPath.startsWith(canonicalBase)) {
				throw new SecurityException("Access denied: Path is outside the logs directory.");
			}

			if (!Files.exists(path)) {
				throw new RuntimeException("Path not found: " + path);
			}
		} catch (IOException e) {
			throw new RuntimeException("Error validating path: " + e.getMessage());
		}
	}

	// ---- Updated method ----
	private String getDownloadUrl(Path outputPath) {
		Path webappsPath = Paths.get(catalinaBase, "webapps");
		try {
			// Get relative path from webapps: e.g., logsearchContent/10_03_2026/file.txt
			Path relativePath = webappsPath.relativize(outputPath);
			// Convert to URL format: /logsearchContent/10_03_2026/file.txt
			return "/" + relativePath.toString().replace("\\", "/");
		} catch (Exception e) {
			return outputPath.getFileName().toString();
		}
	}

	private Path determineOutputPath(String text, String format) {
		Path baseFolder = Paths.get(catalinaBase, "webapps", "logsearchContent");

		LocalDate today = LocalDate.now();
		String todayStr = today.format(DateTimeFormatter.ofPattern("dd_MM_yyyy"));
		Path folderPath = baseFolder.resolve(todayStr);

		try {
			Files.createDirectories(folderPath);
		} catch (IOException e) {
			throw new RuntimeException("Failed to create folder: " + folderPath, e);
		}

		String safeText = text.replaceAll("[^a-zA-Z0-9.-]", "_");
		if (safeText.length() > 50)
			safeText = safeText.substring(0, 50);

		String todayDateTimeStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd_MM_yy_HH_mm_ss"));
		String fileName = "search_results_for(" + safeText + ")_" + todayDateTimeStr + "." + format;

		return folderPath.resolve(fileName);
	}

	private List<String> collectSearchResults(Path path, String text, boolean caseInsensitive, boolean isRegex,
			int contextLines) {
		List<String> results = new ArrayList<>();

		try {
			if (Files.isRegularFile(path)) {
				searchInFile(path, text, results, caseInsensitive, isRegex, contextLines);
			} else if (Files.isDirectory(path)) {
				try (Stream<Path> paths = Files.walk(path)) {
					List<Path> files = paths.filter(Files::isRegularFile).collect(Collectors.toList());
					if (files.isEmpty())
						throw new RuntimeException("No files found in folder: " + path);
					for (Path file : files)
						searchInFile(file, text, results, caseInsensitive, isRegex, contextLines);
				}
			} else {
				throw new RuntimeException("Invalid path: " + path);
			}
		} catch (IOException e) {
			throw new RuntimeException("Error accessing path: " + e.getMessage());
		}

		return results;
	}

	private void writeResultsToFile(List<String> results, Path outputPath, String format) {
		try {
			if ("json".equalsIgnoreCase(format)) {
				writeJson(results, outputPath);
			} else {
				Files.write(outputPath, results, StandardCharsets.UTF_8);
			}
		} catch (IOException e) {
			throw new RuntimeException("Error writing output file: " + e.getMessage());
		}
	}

	private void writeJson(List<String> results, Path outputPath) throws IOException {
		try (BufferedWriter writer = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8)) {
			writer.write("[\n");
			for (int i = 0; i < results.size(); i++) {
				writer.write("\"" + results.get(i).replace("\"", "\\\"") + "\"");
				if (i < results.size() - 1)
					writer.write(",");
				writer.write("\n");
			}
			writer.write("]");
		}
	}

	private void searchInFile(Path path, String text, List<String> results, boolean caseInsensitive, boolean isRegex,
			int contextLines) {
		boolean isGzip = path.toString().endsWith(".gz");
		java.util.regex.Pattern pattern = null;
		String searchText = caseInsensitive ? text.toLowerCase() : text;

		if (isRegex) {
			int flags = caseInsensitive ? java.util.regex.Pattern.CASE_INSENSITIVE : 0;
			pattern = java.util.regex.Pattern.compile(text, flags);
		}

		try (BufferedReader reader = isGzip
				? new BufferedReader(new InputStreamReader(
						new GZIPInputStream(new FileInputStream(path.toFile())),
						StandardCharsets.UTF_8))
				: Files.newBufferedReader(path, StandardCharsets.UTF_8)) {

			Deque<String> previousLines = new ArrayDeque<>();
			String line;
			int afterMatchRemaining = 0;

			while ((line = reader.readLine()) != null) {
				String formattedLine = path.getFileName() + " " + line;

				boolean isMatch = false;
				if (isRegex) {
					isMatch = pattern.matcher(line).find();
				} else {
					String lineTosearch = caseInsensitive ? line.toLowerCase() : line;
					isMatch = lineTosearch.contains(searchText);
				}

				if (isMatch) {
					for (String prev : previousLines) {
						results.add(prev);
					}
					results.add(formattedLine);
					afterMatchRemaining = contextLines;
					previousLines.clear();
				} else if (afterMatchRemaining > 0) {
					results.add(formattedLine);
					afterMatchRemaining--;
				} else {
					if (previousLines.size() >= contextLines && contextLines > 0) {
						previousLines.pollFirst();
					}
					if (contextLines > 0) {
						previousLines.addLast(formattedLine);
					}
				}
			}
		} catch (IOException e) {
			results.add("Error reading file " + path.getFileName() + ": " + e.getMessage());
		}
	}

	public Map<String, SearchResult> getAllSearches() {
		return Collections.unmodifiableMap(searchResults);
	}

	/**
	 * List folders and their files in hierarchical JSON structure
	 */
	public Map<String, Object> listFoldersWithFiles() {
		Path basePath = Paths.get(catalinaBase, "logs");

		if (!Files.exists(basePath)) {
			Map<String, Object> map = new HashMap<>();
			map.put("folders", new ArrayList<>());
			map.put("files", new HashMap<>());
			return map;
		}

		List<String> folders = new ArrayList<>();
		Map<String, List<String>> filesMap = new HashMap<>();

		try (Stream<Path> stream = Files.walk(basePath)) {
			stream.filter(Files::isDirectory)
					.forEach(dir -> {
						String relativeFolder = basePath.relativize(dir).toString().replace("\\", "/");
						// Allow empty relative folder (Root) or subfolders
						folders.add(relativeFolder);
						try (Stream<Path> fileStream = Files.list(dir)) {
							List<String> files = fileStream.filter(Files::isRegularFile)
									.map(Path::getFileName)
									.map(Path::toString)
									.collect(Collectors.toList());
							filesMap.put(relativeFolder, files);
						} catch (IOException e) {
							filesMap.put(relativeFolder, Collections.emptyList());
						}

					});
		} catch (IOException e) {
			throw new RuntimeException("Error listing folders: " + e.getMessage());
		}

		Map<String, Object> result = new HashMap<>();
		result.put("folders", folders);
		result.put("files", filesMap);

		return result;
	}

}

// @Service
// public class LogSearchService {
//
// public List<String> searchTextInPath(String pathStr, String text) {
// List<String> results = new ArrayList<>();
// Path path = Paths.get(pathStr);
//
// if (!Files.exists(path)) {
// results.add("Path not found: " + pathStr);
// return results;
// }
//
// try {
// if (Files.isRegularFile(path)) {
// // Single file
// searchInFile(path, text, results);
// } else if (Files.isDirectory(path)) {
// // Folder: search all files recursively
// try (Stream<Path> paths = Files.walk(path)) {
// List<Path> files =
// paths.filter(Files::isRegularFile).collect(Collectors.toList());
//
// if (files.isEmpty()) {
// results.add("No files found in folder: " + pathStr);
// return results;
// }
//
// for (Path file : files) {
// searchInFile(file, text, results);
// }
// }
// } else {
// results.add("Invalid path: " + pathStr);
// }
//
// } catch (IOException e) {
// results.add("Error accessing path: " + e.getMessage());
// }
//
// return results;
// }
//
// private void searchInFile(Path path, String text, List<String> results) {
// boolean isGzip = path.toString().endsWith(".gz");
//
// try (BufferedReader reader = isGzip
// ? new BufferedReader(new InputStreamReader(new GZIPInputStream(new
// FileInputStream(path.toFile())),
// StandardCharsets.UTF_8))
// : Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
//
// String line;
// boolean inBlock = false;
// List<String> blockLines = new ArrayList<>();
// boolean matchFound = false;
//
// while ((line = reader.readLine()) != null) {
//
// if (line.contains("BEGIN")) {
// inBlock = true;
// blockLines.clear();
// matchFound = false;
// blockLines.add(path.getFileName() + " " + line);
// continue;
// }
//
// if (inBlock) {
// blockLines.add(path.getFileName() + " " + line);
//
// if (line.contains(text)) {
// matchFound = true;
// }
//
// if (line.contains("END")) {
// if (matchFound) {
// results.addAll(blockLines);
// }
// inBlock = false;
// blockLines.clear();
// matchFound = false;
// }
// }
// }
//
// } catch (IOException e) {
// results.add("Error reading file " + path.getFileName() + ": " +
// e.getMessage());
// }
// }
// }

// @Service
// public class LogSearchService {
//
// // Search inside all log files in a folder
// public List<String> searchTextInFolder(String folderPath, String text) {
// List<String> results = new ArrayList<>();
// Path folder = Paths.get(folderPath);
//
// if (!Files.exists(folder) || !Files.isDirectory(folder)) {
// results.add("Folder not found: " + folderPath);
// return results;
// }
//
// try (Stream<Path> paths = Files.walk(folder)) {
// List<Path> logFiles = paths.filter(Files::isRegularFile)
// .filter(path -> path.toString().endsWith(".log") ||
// path.toString().endsWith(".log.gz"))
// .collect(Collectors.toList());
//
// if (logFiles.isEmpty()) {
// results.add("No log files found in folder: " + folderPath);
// return results;
// }
//
// // Search in each log file
// for (Path path : logFiles) {
// searchInFile(path, text, results);
// }
//
// } catch (IOException e) {
// results.add("Error accessing folder: " + e.getMessage());
// }
//
// return results;
// }
//
// private void searchInFile(Path path, String text, List<String> results) {
// boolean isGzip = path.toString().endsWith(".gz");
//
// try (BufferedReader reader = isGzip
// ? new BufferedReader(new InputStreamReader(new GZIPInputStream(new
// FileInputStream(path.toFile())),
// StandardCharsets.UTF_8))
// : Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
//
// String line;
// boolean inBlock = false; // Are we currently inside a BEGIN–END block?
// List<String> blockLines = new ArrayList<>(); // Lines of the current block
// boolean matchFound = false; // Does this block contain the search text?
//
// while ((line = reader.readLine()) != null) {
//
// if (line.contains("BEGIN")) {
// // Start a new block
// inBlock = true;
// blockLines.clear();
// matchFound = false;
// blockLines.add(path.getFileName() + " " + line);
// continue;
// }
//
// if (inBlock) {
// blockLines.add(path.getFileName() + " " + line);
//
// // Check if the search text is in this block
// if (line.contains(text)) {
// matchFound = true;
// }
//
// // Check if this is the END of the block
// if (line.contains("END")) {
// if (matchFound) {
// // Add the entire block to results
// results.addAll(blockLines);
// }
// inBlock = false; // End the block
// blockLines.clear();
// matchFound = false;
// }
// }
// }
//
// } catch (IOException e) {
// results.add("Error reading file " + path.getFileName() + ": " +
// e.getMessage());
// }
// }
//
// }
