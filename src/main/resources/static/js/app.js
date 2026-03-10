const API_BASE = "api/logs"; // Relative to context path
const searchForm = document.getElementById('searchForm');
const searchBtn = document.getElementById('searchBtn');
const clearBtn = document.getElementById('clearBtn');
const downloadBtn = document.getElementById('downloadBtn');
const statusMessage = document.getElementById('status-message');
const resultContainer = document.getElementById('result-container');
const searchInput = document.getElementById('searchText');
const selectFolder = document.getElementById('selectFolder');
const selectFile = document.getElementById('selectFile');
const historyTableBody = document.getElementById('historyTableBody');
const filterTextInput = document.getElementById('filterText');
const filterBtn = document.getElementById('filterBtn');

// Advanced inputs
const caseInsensitive = document.getElementById('caseInsensitive');
const isRegex = document.getElementById('isRegex');
const contextLines = document.getElementById('contextLines');

let lastFileUrl = null;
let lastFileName = null;
let fullHistory = [];
let fileData = {};

function downloadFile(url, fileName) {
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
}

async function loadFolders() {
    try {
        const res = await fetch(`${API_BASE}/list`);
        const data = await res.json();
        fileData = data.files || {};

        selectFolder.innerHTML = '<option value="__SELECT__">-- Select Folder --</option>';
        if (data.folders) {
            data.folders.forEach(f => {
                const opt = document.createElement('option');
                opt.value = f;
                opt.textContent = f || './ (Root)';
                selectFolder.appendChild(opt);
            });
        }

        selectFolder.onchange = () => {
            const folder = selectFolder.value;
            selectFile.innerHTML = '<option value="">Search all files in folder</option>';
            if (folder === "__SELECT__") {
                selectFile.disabled = true;
                return;
            }
            selectFile.disabled = false;
            // 'folder' might be "" for root
            const files = fileData[folder] || [];
            files.forEach(f => {
                const opt = document.createElement('option');
                opt.value = f;
                opt.textContent = f;
                selectFile.appendChild(opt);
            });
        };
    } catch (err) {
        console.error('Failed to load metadata', err);
    }
}

async function loadHistory() {
    try {
        const response = await fetch(`${API_BASE}/history`);
        const data = await response.json();
        fullHistory = Object.entries(data).map(([text, result]) => ({
            text,
            fileName: result.fileName,
            downloadUrl: result.downloadUrl
        }));
        renderHistoryTable(fullHistory);
    } catch (err) {
        console.error('History load failed', err);
    }
}

function renderHistoryTable(history) {
    historyTableBody.innerHTML = history.length ? '' : '<tr><td colspan="3" class="text-center py-5 text-muted"><i class="bi bi-inbox mb-2 d-block fs-2"></i>No search history found</td></tr>';
    history.forEach(item => {
        const tr = document.createElement('tr');
        tr.innerHTML = `
        <td><span class="clickable-text" onclick="populateSearch('${item.text}')">${item.text}</span></td>
        <td class="text-muted"><small>${item.fileName}</small></td>
        <td class="text-end">
            <button class="btn btn-sm btn-outline-success" onclick="downloadFile('${item.downloadUrl}', '${item.fileName}')" title="Download Results">
                <i class="bi bi-cloud-arrow-down-fill"></i>
            </button>
        </td>
    `;
        historyTableBody.appendChild(tr);
    });
}

window.populateSearch = (text) => {
    searchInput.value = text;
    searchInput.focus();
};

searchForm.onsubmit = async (e) => {
    e.preventDefault();
    const text = searchInput.value.trim();
    const folder = selectFolder.value;
    const file = selectFile.value;

    if (!text || folder === "__SELECT__") {
        showStatus('Please provide a search pattern and target location', 'danger');
        return;
    }

    const searchPath = file ? `${folder}/${file}` : folder;

    // Reset state
    resultContainer.style.display = 'block';
    statusMessage.innerHTML = '<div class="spinner-border text-info" role="status"></div><div class="mt-2 text-muted">Scanning high-volume logs...</div>';
    downloadBtn.style.display = 'none';
    searchBtn.disabled = true;

    const params = new URLSearchParams({
        text,
        path: searchPath,
        caseInsensitive: caseInsensitive.checked,
        isRegex: isRegex.checked,
        contextLines: contextLines.value
    });

    try {
        const res = await fetch(`${API_BASE}/search?${params.toString()}`);
        if (!res.ok) throw new Error(await res.text() || 'Search failed');
        const data = await res.json();

        if (data.result) {
            showStatus('<i class="bi bi-check-circle-fill me-2"></i> Intelligence gathering complete. Results available for review.', 'success');
            lastFileUrl = data.result.downloadUrl;
            lastFileName = data.result.fileName;
            downloadBtn.style.display = 'inline-block';
            loadHistory();
        } else {
            showStatus('<i class="bi bi-info-circle-fill me-2"></i> No matching logs found for the given pattern.', 'info');
            downloadBtn.style.display = 'none';
        }
    } catch (err) {
        showStatus(err.message, 'danger');
    } finally {
        searchBtn.disabled = false;
    }
};

function showStatus(msg, type) {
    statusMessage.innerHTML = `<div class="status-badge status-${type}">${msg}</div>`;
    resultContainer.style.display = 'block';
}

clearBtn.onclick = () => {
    searchForm.reset();
    selectFile.disabled = true;
    resultContainer.style.display = 'none';
    downloadBtn.style.display = 'none';
};

downloadBtn.onclick = () => {
    if (lastFileUrl) downloadFile(lastFileUrl, lastFileName);
};

filterBtn.onclick = () => {
    const query = filterTextInput.value.toLowerCase();
    renderHistoryTable(fullHistory.filter(h => h.text.toLowerCase().includes(query)));
};

window.onload = () => {
    loadFolders();
    loadHistory();
};
