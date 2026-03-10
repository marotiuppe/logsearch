# LogSearch - Advanced Log Retrieval & Analysis

LogSearch is a powerful Spring Boot application designed to search through large volumes of log files with precision and speed. It provides an intuitive web interface for querying logs across multiple folders, supporting both standard keywords and complex regular expressions.

## ✨ Key Features

- **Hierarchical Log Discovery**: Automatically crawls the Tomcat `logs` directory. It supports a recursive folder structure, making it easy to navigate through categorized logs.
- **High-Performance Search**:
  - **Text Match**: Standard substring searching.
  - **Regex support**: Full Java-style Regular Expression support for complex patterns.
  - **Case Sensitivity**: Toggleable search precision.
- **Contextual Awareness**: Provides "Context Lines" (N lines before/after a match) to help you understand the events surrounding a log entry without opening the full file.
- **Persistence & History**: 
  - **Live History**: Tracks all searches in a "Recent Discoveries" panel.
  - **Auto-Recovery**: On application startup, it automatically scans previous results in `logsearchContent` to restore your session.
- **Direct Asset Management**:
  - Results are saved as separate `.txt` files.
  - One-click **Direct Download** for all history and search results.
- **Developer Friendly**: 
  - Integrated **Swagger UI** for API testing.
  - Standardized JSON responses for easy integration with other tools.

## ⚙️ Configuration

The application is configured via `src/main/resources/application.properties`.

| Property | Description | Default / Example |
| :--- | :--- | :--- |
| `server.servlet.context-path` | The base URL path for the app | `/logsearch` |
| `tomcat.base` | The root of your Tomcat installation | `${catalina.base:.}` |
| `springdoc.swagger-ui.path` | Entry point for Swagger UI | `/swagger-ui.html` |
| `springdoc.api-docs.path` | OpenAPI spec endpoint | `/v3/api-docs` |

> [!TIP]
> The `tomcat.base` property uses `${catalina.base:.}` which means it will automatically find your Tomcat folder when deployed, but defaults to the current directory during local development.

## 📖 How to Use

1. **Select Location**: Choose a folder (e.g., `./ (Root)` or a sub-directory like `newsmslogs`).
2. **Select File (Optional)**: Either search all files in that folder or pick one specific log.
3. **Set Pattern**: Enter your search term or regex (e.g., `ERROR` or `\d{3}-FAIL`).
4. **Configure Options**:
   - Turn on **Regex Pattern** if using regular expressions.
   - Adjust **Context Lines** to see more or less of the surrounding log lines.
5. **Execute**: Click "Execute Search".
6. **Download/View**: Once complete, use the **Download Result** button or the history table to retrieve your report.

## 📁 Project Structure

- `src/main/java`: Backend controller and services.
- `src/main/resources/static`: Responsive frontend (HTML/JS/CSS).
- `src/main/resources/application.properties`: Configuration for Tomcat paths and Swagger.
- `webapps/logsearchContent`: (Runtime) Stores search result history files.

## 📜 Configuration

Configuration is managed in `src/main/resources/application.properties`:

- `tomcat.base`: Set to `${catalina.base}` for dynamic log path resolution.
- `springdoc.swagger-ui.path`: Custom path for API documentation.
- `server.servlet.context-path`: Defaults to `/logsearch`.

## 🤝 Contribution

Feel free to fork this project and submit Pull Requests!
- Ensure code follows standard Java conventions.
- Test new features locally before submitting.

---
*Developed with ❤️ for Advanced Log Intelligence.*
