// Erdvės ir jų bibliotekos
const libraryForm = document.getElementById('library-form');
const workspaceSelect = document.getElementById('workspace-select');
const librarySubmit = document.getElementById('library-submit');
const libraryStatus = document.getElementById('library-status');
const workspaceContent = document.getElementById('workspace-content');
const transpositionFields = document.getElementById('transposition-fields');
const ownerPanel = document.getElementById('owner-panel');
const membersPanel = document.getElementById('members-panel');
const songList = document.getElementById('song-list');
const newSongForm = document.getElementById('add-song-form');
const addSongStatus = document.getElementById('add-song-status');
const searchForm = document.getElementById('search-form');
const searchInput = document.getElementById('search-query');
const memberForm = document.getElementById('member-form');
const memberStatus = document.getElementById('member-status');
const memberList = document.getElementById('member-list');
const workspaceSettingsPanel = document.getElementById('workspace-settings-panel');
const workspaceSettings = document.getElementById('workspace-settings');
const workspaceSettingsForm = document.getElementById('workspace-settings-form');
const workspaceNameInput = document.getElementById('workspace-name');
const outputNotationInput = document.getElementById('output-notation');
const preferredKeyInputs = workspaceSettingsForm.querySelectorAll('input[name="preferredKeys"]');
const workspaceSettingsStatus = document.getElementById('workspace-settings-status');
let workspaces = [];
let activeWorkspace = null;
let libraryVersion = 0;
let libraryBusy = false;
const scoreDialog = document.getElementById('score-dialog');
const scoreFrame = document.getElementById('score-frame');
const scoreDownload = document.getElementById('score-download');
let scoreUrl = null;

function closeScoreViewer() {
    scoreDialog.close();
    scoreFrame.removeAttribute('src');
    scoreDownload.removeAttribute('href');
    document.getElementById('score-title').textContent = 'Kūrinio PDF';
    if (scoreUrl) URL.revokeObjectURL(scoreUrl);
    scoreUrl = null;
}

document.getElementById('score-close').addEventListener('click', closeScoreViewer);
scoreDialog.addEventListener('cancel', event => { event.preventDefault(); closeScoreViewer(); });

function workspacePath(id = activeWorkspace.id) {
    return `/api/workspaces/${id}`;
}

function workspaceLabel(workspace) {
    const role = workspace.role === 'OWNER' ? 'mano erdvė' : 'bendrinama, skaitytojas';
    return `${workspace.name} — ${role} (#${workspace.id})`;
}

function setPreferredKeys(keys) {
    for (const input of preferredKeyInputs) input.checked = keys.includes(input.value);
}

document.getElementById('clear-preferred-keys').addEventListener('click', () => {
    if (!libraryBusy) setPreferredKeys([]);
});

function setLibraryBusy(busy) {
    libraryBusy = busy;
    workspaceContent.disabled = busy || !activeWorkspace;
    transpositionFields.disabled = busy || !activeWorkspace;
    workspaceSelect.disabled = busy || workspaces.length === 0;
    librarySubmit.disabled = busy;
}

function resetLibrary() {
    closeScoreViewer();
    libraryVersion++;
    activeWorkspace = null;
    workspaces = [];
    workspaceSelect.replaceChildren();
    songList.replaceChildren();
    memberList.replaceChildren();
    ownerPanel.hidden = true;
    membersPanel.hidden = true;
    workspaceSettingsPanel.hidden = true;
    workspaceSettings.open = false;
    workspaceSettingsForm.reset();
    showStatus(workspaceSettingsStatus, '');
    newSongForm.reset();
    memberForm.reset();
    searchForm.reset();
    document.getElementById('transpose-form').reset();
    document.getElementById('transpose-by-key-form').reset();
    for (const id of ['result', 'key-result', 'library-status', 'add-song-status', 'member-status']) {
        document.getElementById(id).textContent = '';
    }
    setLibraryBusy(false);
}

async function loadWorkspaces(preferredId) {
    resetLibrary();
    const version = libraryVersion;
    setLibraryBusy(true);
    showStatus(libraryStatus, 'Ieškoma jūsų erdvių...', 'pending');
    try {
        const data = await apiRequest('/api/workspaces');
        if (version !== libraryVersion) return;
        workspaces = data;
        for (const workspace of workspaces) {
            const option = document.createElement('option');
            option.value = workspace.id;
            option.textContent = workspaceLabel(workspace);
            workspaceSelect.append(option);
        }
        if (workspaces.length === 0) {
            showStatus(libraryStatus, 'Prieinamų erdvių nėra.');
            return;
        }
        if (workspaces.some(workspace => String(workspace.id) === String(preferredId))) {
            workspaceSelect.value = preferredId;
        }
        await openWorkspace();
    } catch (error) {
        if (version === libraryVersion) showStatus(libraryStatus, error.message, 'error');
    } finally {
        if (version === libraryVersion) setLibraryBusy(false);
    }
}

async function openWorkspace() {
    const selected = workspaces.find(workspace => String(workspace.id) === workspaceSelect.value);
    if (!selected) return;
    closeScoreViewer();
    const version = ++libraryVersion;
    activeWorkspace = selected;
    workspaceSettingsPanel.hidden = true;
    workspaceSettings.open = false;
    workspaceSettingsForm.reset();
    showStatus(workspaceSettingsStatus, '');
    songList.replaceChildren();
    memberList.replaceChildren();
    ownerPanel.hidden = true;
    membersPanel.hidden = true;
    newSongForm.reset();
    memberForm.reset();
    searchForm.reset();
    showStatus(addSongStatus, '');
    showStatus(memberStatus, '');
    document.getElementById('result').textContent = '';
    document.getElementById('key-result').textContent = '';
    setLibraryBusy(true);
    showStatus(libraryStatus, 'Biblioteka atidaroma...', 'pending');
    try {
        const workspace = await apiRequest(workspacePath(selected.id));
        const [songs, members] = await Promise.all([
            apiRequest(workspacePath(selected.id) + '/songs'),
            workspace.role === 'OWNER' ? apiRequest(workspacePath(selected.id) + '/members') : Promise.resolve([])
        ]);
        if (version !== libraryVersion) return;
        activeWorkspace = workspace;
        workspaceSettingsPanel.hidden = workspace.role !== 'OWNER';
        workspaceNameInput.value = workspace.name;
        outputNotationInput.value = workspace.outputNotation;
        setPreferredKeys(workspace.preferredKeys);
        ownerPanel.hidden = workspace.role !== 'OWNER';
        membersPanel.hidden = workspace.role !== 'OWNER';
        renderSongs(songs);
        renderMembers(members);
    } catch (error) {
        if (version !== libraryVersion) return;
        activeWorkspace = null;
        showStatus(libraryStatus, error.message + ' Galite atnaujinti erdvių sąrašą.', 'error');
    } finally {
        if (version === libraryVersion) setLibraryBusy(false);
    }
}

libraryForm.addEventListener('submit', event => {
    event.preventDefault();
    if (!libraryBusy) loadWorkspaces(workspaceSelect.value);
});
workspaceSelect.addEventListener('change', () => {
    if (!libraryBusy) openWorkspace();
});

workspaceSettingsForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (libraryBusy || !activeWorkspace || activeWorkspace.role !== 'OWNER' || !workspaceSettingsForm.reportValidity()) return;
    const name = workspaceNameInput.value;
    const outputNotation = outputNotationInput.value;
    const preferredKeys = Array.from(preferredKeyInputs).filter(input => input.checked).map(input => input.value);
    const version = libraryVersion;
    setLibraryBusy(true);
    showStatus(workspaceSettingsStatus, 'Išsaugoma...', 'pending');
    try {
        const updated = await apiRequest(workspacePath(), { method: 'PATCH', body: { name, outputNotation, preferredKeys } });
        if (version !== libraryVersion) return;
        activeWorkspace = updated;
        workspaces = workspaces.map(workspace => workspace.id === updated.id ? updated : workspace);
        const option = Array.from(workspaceSelect.options).find(option => option.value === String(updated.id));
        if (option) option.textContent = workspaceLabel(updated);
        workspaceNameInput.value = updated.name;
        outputNotationInput.value = updated.outputNotation;
        setPreferredKeys(updated.preferredKeys);
        showStatus(workspaceSettingsStatus, 'Nustatymai išsaugoti. Pasirinkta rašyba bus taikoma kitam transponavimui.', 'success');
    } catch (error) {
        if (version === libraryVersion) showStatus(workspaceSettingsStatus, error.message, 'error');
    } finally {
        if (version === libraryVersion) setLibraryBusy(false);
    }
});

async function refreshSongs(version) {
    const songs = await apiRequest(workspacePath() + '/songs?q=' + encodeURIComponent(searchInput.value.trim()));
    if (version === libraryVersion) renderSongs(songs);
}

function renderSongs(songs) {
    songList.replaceChildren();
    for (const song of songs) songList.append(createSongItem(song));
    const role = activeWorkspace.role === 'OWNER' ? 'Savininko prieiga.' : 'Skaitytojo prieiga.';
    showStatus(libraryStatus, `${role} Rasta kūrinių: ${songs.length}.`, 'success');
}

searchForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (libraryBusy || !activeWorkspace || !searchForm.reportValidity()) return;
    const version = libraryVersion;
    setLibraryBusy(true);
    try {
        await refreshSongs(version);
    } catch (error) {
        if (version === libraryVersion) showStatus(libraryStatus, error.message, 'error');
    } finally {
        if (version === libraryVersion) setLibraryBusy(false);
    }
});

function songRequest(form) {
    const request = Object.fromEntries(new FormData(form));
    request.bpm = request.bpm === '' ? null : Number(request.bpm);
    return request;
}

newSongForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (libraryBusy || !activeWorkspace || !newSongForm.reportValidity()) return;
    const request = songRequest(newSongForm); // Prieš išjungiant fieldset.
    const version = libraryVersion;
    setLibraryBusy(true);
    showStatus(addSongStatus, 'Kūrinys pridedamas...', 'pending');
    try {
        await apiRequest(workspacePath() + '/songs', { method: 'POST', body: request });
        if (version !== libraryVersion) return;
        newSongForm.reset();
        await refreshSongs(version);
        if (version === libraryVersion) showStatus(addSongStatus, 'Kūrinys pridėtas.', 'success');
    } catch (error) {
        if (version === libraryVersion) showStatus(addSongStatus, error.message, 'error');
    } finally {
        if (version === libraryVersion) setLibraryBusy(false);
    }
});


function createField(caption, name, value, type = 'text') {
    const label = document.createElement('label');
    label.textContent = caption;
    const input = document.createElement(name === 'progression' ? 'textarea' : 'input');
    input.name = name;
    input.value = value ?? '';
    if (input.tagName === 'INPUT') input.type = type;
    if (type !== 'number') input.maxLength = name === 'progression' ? 10000 : name === 'originalKey' ? 3 : 255;
    if (name === 'title') input.required = true;
    if (type === 'number') { input.min = '1'; input.step = '1'; }
    label.append(input);
    return label;
}

function createSongItem(song) {
    const item = document.createElement('li');
    const title = document.createElement('h3');
    title.textContent = song.title;
    const description = document.createElement('p');
    description.textContent = `Autorius: ${song.artist || '—'}. Tonacija: ${song.originalKey || '—'}. BPM: ${song.bpm || '—'}.`;
    const chords = document.createElement('p');
    chords.textContent = `Akordai: ${song.progression || 'Nepridėti'}`;
    item.append(title, description, chords);
    item.append(createProgressForm(song));
    item.append(createScoreSection(song));

    if (activeWorkspace.role === 'OWNER') {
        const details = document.createElement('details');
        const summary = document.createElement('summary');
        summary.textContent = 'Redaguoti kūrinį';
        const editForm = document.createElement('form');
        editForm.className = 'song-editor';
        editForm.append(
            createField('Pavadinimas', 'title', song.title),
            createField('Autorius', 'artist', song.artist),
            createField('Pradinė tonacija', 'originalKey', song.originalKey),
            createField('Akordų seka', 'progression', song.progression),
            createField('BPM', 'bpm', song.bpm, 'number')
        );
        const save = document.createElement('button');
        save.type = 'submit';
        save.textContent = 'Išsaugoti';
        const remove = document.createElement('button');
        remove.type = 'button';
        remove.textContent = 'Ištrinti kūrinį';
        const message = document.createElement('p');
        message.className = 'status';
        message.setAttribute('aria-live', 'polite');
        editForm.append(save, remove);
        details.append(summary, editForm, message);
        item.append(details);

        editForm.addEventListener('submit', async event => {
            event.preventDefault();
            if (libraryBusy || !editForm.reportValidity()) return;
            const request = songRequest(editForm);
            const version = libraryVersion;
            setLibraryBusy(true);
            showStatus(message, 'Išsaugoma...', 'pending');
            try {
                await apiRequest(workspacePath() + `/songs/${song.id}`, { method: 'PUT', body: request });
                if (version === libraryVersion) await refreshSongs(version);
            } catch (error) {
                if (version === libraryVersion) showStatus(message, error.message, 'error');
            } finally {
                if (version === libraryVersion) setLibraryBusy(false);
            }
        });
        remove.addEventListener('click', async () => {
            if (libraryBusy || !confirm(`Ištrinti kūrinį „${song.title}“?`)) return;
            const version = libraryVersion;
            setLibraryBusy(true);
            try {
                await apiRequest(workspacePath() + `/songs/${song.id}`, { method: 'DELETE' });
                if (version === libraryVersion) await refreshSongs(version);
            } catch (error) {
                if (version === libraryVersion) showStatus(message, error.message, 'error');
            } finally {
                if (version === libraryVersion) setLibraryBusy(false);
            }
        });
    }

    const transposeForm = document.createElement('form');
    transposeForm.className = 'song-transpose';
    const targetLabel = createField('Tikslinė tonacija', 'endKey', song.originalKey);
    const targetInput = targetLabel.querySelector('input');
    targetInput.required = true;
    targetInput.maxLength = 3;
    const transposeButton = document.createElement('button');
    transposeButton.textContent = 'Transponuoti kūrinį';
    transposeButton.type = 'submit';
    const preferredButton = document.createElement('button');
    preferredButton.textContent = 'Pritaikyti man';
    preferredButton.type = 'button';
    preferredButton.className = 'preferred-transpose';
    preferredButton.title = 'Naudoja jūsų asmeninės erdvės patogias tonacijas.';
    const result = document.createElement('p');
    result.className = 'result-box';
    result.setAttribute('aria-live', 'polite');
    if (!song.originalKey || !song.progression) {
        transposeButton.disabled = true;
        preferredButton.disabled = true;
        targetInput.disabled = true;
        result.textContent = 'Transponavimui reikia pradinės tonacijos ir tekstinių akordų.';
    }
    transposeForm.append(targetLabel, transposeButton, preferredButton);
    item.append(transposeForm, result);
    transposeForm.addEventListener('submit', async event => {
        event.preventDefault();
        if (libraryBusy || !transposeForm.reportValidity()) return;
        const version = libraryVersion;
        const endKey = targetInput.value;
        setLibraryBusy(true);
        result.textContent = 'Transponuojama...';
        try {
            const data = await apiRequest(workspacePath() + `/songs/${song.id}/transpose`, {
                method: 'POST', body: { endKey }
            });
            if (version === libraryVersion) result.textContent = formatTransposition(data);
        } catch (error) {
            if (version === libraryVersion) result.textContent = error.message;
        } finally {
            if (version === libraryVersion) setLibraryBusy(false);
        }
    });
    preferredButton.addEventListener('click', async () => {
        if (libraryBusy) return;
        const version = libraryVersion;
        setLibraryBusy(true);
        result.textContent = 'Parenkama tonacija...';
        try {
            const data = await apiRequest(workspacePath() + `/songs/${song.id}/transpose-preferred`, { method: 'POST' });
            if (version === libraryVersion) result.textContent = `${data.startKey} → ${data.endKey} | ${formatTransposition(data)}`;
        } catch (error) {
            if (version === libraryVersion) result.textContent = error.message;
        } finally {
            if (version === libraryVersion) setLibraryBusy(false);
        }
    });
    return item;
}

function createProgressForm(song) {
    const form = document.createElement('form');
    form.className = 'progress-form';
    const label = document.createElement('label');
    label.textContent = 'Mano mokymosi būsena';
    const select = document.createElement('select');
    select.name = 'learningStatus';
    for (const [value, caption] of [['', 'Nepasirinkta'], ['PLANNED', 'Planuoju mokytis'], ['LEARNING', 'Mokausi'], ['LEARNED', 'Išmokta']]) {
        const option = document.createElement('option');
        option.value = value;
        option.textContent = caption;
        select.append(option);
    }
    label.append(select);
    const save = document.createElement('button');
    save.type = 'submit';
    save.textContent = 'Išsaugoti būseną';
    const updated = document.createElement('small');
    updated.className = 'progress-updated';
    const message = document.createElement('p');
    message.className = 'status';
    message.setAttribute('aria-live', 'polite');
    function showProgress(data) {
        select.value = data.learningStatus || '';
        updated.textContent = data.progressUpdatedAt ? 'Atnaujinta: ' + new Date(data.progressUpdatedAt).toLocaleString('lt-LT') : '';
    }
    showProgress(song);
    form.append(label, save, updated, message);
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (libraryBusy) return;
        const status = select.value;
        const version = libraryVersion;
        setLibraryBusy(true);
        showStatus(message, 'Išsaugoma...', 'pending');
        try {
            const data = await apiRequest(workspacePath() + `/songs/${song.id}/progress`, {
                method: status ? 'PUT' : 'DELETE', body: status ? { status } : undefined
            });
            if (version !== libraryVersion) return;
            showProgress(data || {});
            showStatus(message, status ? 'Mokymosi būsena išsaugota.' : 'Mokymosi būsena išvalyta.', 'success');
        } catch (error) {
            if (version === libraryVersion) showStatus(message, error.message, 'error');
        } finally {
            if (version === libraryVersion) setLibraryBusy(false);
        }
    });
    return form;
}

function createScoreSection(song) {
    const section = document.createElement('div');
    section.className = 'song-score';
    const caption = document.createElement('p');
    caption.textContent = song.hasScore ? `PDF: ${song.scoreOriginalName}` : 'PDF nepridėtas.';
    const status = document.createElement('p');
    status.className = 'status';
    status.setAttribute('aria-live', 'polite');
    section.append(caption);
    const path = workspacePath() + `/songs/${song.id}/score`;

    if (song.hasScore) {
        const view = document.createElement('button');
        view.type = 'button';
        view.textContent = 'Peržiūrėti PDF';
        view.addEventListener('click', async () => {
            if (libraryBusy) return;
            const version = libraryVersion;
            setLibraryBusy(true);
            showStatus(status, 'PDF atidaromas...', 'pending');
            try {
                const blob = await apiBlob(path);
                if (version !== libraryVersion) return;
                closeScoreViewer();
                scoreUrl = URL.createObjectURL(blob);
                scoreFrame.src = scoreUrl;
                scoreDownload.href = scoreUrl;
                scoreDownload.download = song.scoreOriginalName;
                document.getElementById('score-title').textContent = song.title;
                scoreDialog.showModal();
                showStatus(status, '');
            } catch (error) {
                if (version === libraryVersion) showStatus(status, error.message, 'error');
            } finally {
                if (version === libraryVersion) setLibraryBusy(false);
            }
        });
        section.append(view);
    }

    if (activeWorkspace.role === 'OWNER') {
        const details = document.createElement('details');
        const summary = document.createElement('summary');
        summary.textContent = song.hasScore ? 'Pakeisti arba pašalinti PDF' : 'Pridėti PDF';
        const form = document.createElement('form');
        form.className = 'score-upload';
        const label = createField('PDF failas (iki 10 MiB)', 'file', '', 'file');
        const fileInput = label.querySelector('input');
        fileInput.accept = '.pdf,application/pdf';
        fileInput.required = true;
        const upload = document.createElement('button');
        upload.type = 'submit';
        upload.textContent = song.hasScore ? 'Pakeisti PDF' : 'Įkelti PDF';
        form.append(label, upload);
        form.addEventListener('submit', async event => {
            event.preventDefault();
            if (libraryBusy || !form.reportValidity()) return;
            if (fileInput.files[0].size > 10 * 1024 * 1024) {
                showStatus(status, 'PDF negali viršyti 10 MiB.', 'error');
                return;
            }
            const body = new FormData(form);
            const version = libraryVersion;
            setLibraryBusy(true);
            showStatus(status, 'PDF įkeliamas...', 'pending');
            try {
                await apiRequest(path, { method: 'PUT', body });
                if (version === libraryVersion) await refreshSongs(version);
            } catch (error) {
                if (version === libraryVersion) showStatus(status, error.message, 'error');
            } finally {
                if (version === libraryVersion) setLibraryBusy(false);
            }
        });
        details.append(summary, form);
        if (song.hasScore) {
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.textContent = 'Pašalinti PDF';
            remove.addEventListener('click', async () => {
                if (libraryBusy || !confirm(`Pašalinti kūrinio „${song.title}“ PDF?`)) return;
                const version = libraryVersion;
                setLibraryBusy(true);
                try {
                    await apiRequest(path, { method: 'DELETE' });
                    if (version === libraryVersion) await refreshSongs(version);
                } catch (error) {
                    if (version === libraryVersion) showStatus(status, error.message, 'error');
                } finally {
                    if (version === libraryVersion) setLibraryBusy(false);
                }
            });
            details.append(remove);
        }
        section.append(details);
    }
    section.append(status);
    return section;
}

function renderMembers(members) {
    memberList.replaceChildren();
    for (const member of members) {
        const item = document.createElement('li');
        const text = document.createElement('span');
        text.textContent = `${member.name} (${member.email}) — ${member.role === 'OWNER' ? 'savininkas' : 'skaitytojas'}`;
        item.append(text);
        if (member.role === 'READER') {
            const remove = document.createElement('button');
            remove.type = 'button';
            remove.textContent = 'Pašalinti prieigą';
            item.append(remove);
            remove.addEventListener('click', async () => {
                if (libraryBusy) return;
                const version = libraryVersion;
                setLibraryBusy(true);
                try {
                    await apiRequest(workspacePath() + `/members/${member.membershipId}`, { method: 'DELETE' });
                    if (version !== libraryVersion) return;
                    renderMembers(await apiRequest(workspacePath() + '/members'));
                    if (version === libraryVersion) showStatus(memberStatus, 'Skaitytojo prieiga pašalinta.', 'success');
                } catch (error) {
                    if (version === libraryVersion) showStatus(memberStatus, error.message, 'error');
                } finally {
                    if (version === libraryVersion) setLibraryBusy(false);
                }
            });
        }
        memberList.append(item);
    }
}

memberForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (libraryBusy || !activeWorkspace || !memberForm.reportValidity()) return;
    const email = new FormData(memberForm).get('email');
    const version = libraryVersion;
    setLibraryBusy(true);
    showStatus(memberStatus, 'Suteikiama prieiga...', 'pending');
    try {
        await apiRequest(workspacePath() + '/members', { method: 'POST', body: { email } });
        if (version !== libraryVersion) return;
        const members = await apiRequest(workspacePath() + '/members');
        if (version !== libraryVersion) return;
        renderMembers(members);
        memberForm.reset();
        showStatus(memberStatus, 'Skaitytojas pridėtas. Jis matys erdvę atnaujinęs savo erdvių sąrašą.', 'success');
    } catch (error) {
        if (version === libraryVersion) showStatus(memberStatus, error.message, 'error');
    } finally {
        if (version === libraryVersion) setLibraryBusy(false);
    }
});


const stepForm = document.getElementById('transpose-form');
const stepsInput = document.getElementById('steps');
const stepResult = document.getElementById('result');
const keyForm = document.getElementById('transpose-by-key-form');
const keyResult = document.getElementById('key-result');
let latestStepRequest = 0;
let latestKeyRequest = 0;

function formatTransposition(data) {
    const interval = data.semitones > 0 ? '+' + data.semitones : data.semitones;
    return `${interval} pustoniai | ${data.progression}`;
}

async function transposeSteps() {
    if (!activeWorkspace || libraryBusy || !stepForm.reportValidity()) return;
    const request = Object.fromEntries(new FormData(stepForm));
    request.steps = Number(request.steps);
    const version = libraryVersion;
    const requestId = ++latestStepRequest;
    stepResult.textContent = 'Transponuojama...';
    try {
        const data = await apiRequest(workspacePath() + '/transpose', { method: 'POST', body: request });
        if (version === libraryVersion && requestId === latestStepRequest) stepResult.textContent = formatTransposition(data);
    } catch (error) {
        if (version === libraryVersion && requestId === latestStepRequest) stepResult.textContent = error.message;
    }
}
stepForm.addEventListener('submit', event => { event.preventDefault(); transposeSteps(); });
document.getElementById('plus').addEventListener('click', () => {
    stepsInput.value = Number(stepsInput.value) + 1;
    transposeSteps();
});
document.getElementById('minus').addEventListener('click', () => {
    stepsInput.value = Number(stepsInput.value) - 1;
    transposeSteps();
});
stepsInput.addEventListener('change', transposeSteps);

keyForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (!activeWorkspace || libraryBusy || !keyForm.reportValidity()) return;
    const version = libraryVersion;
    const requestId = ++latestKeyRequest;
    const request = Object.fromEntries(new FormData(keyForm));
    keyResult.textContent = 'Transponuojama...';
    try {
        const data = await apiRequest(workspacePath() + '/transpose-by-key', { method: 'POST', body: request });
        if (version === libraryVersion && requestId === latestKeyRequest) keyResult.textContent = formatTransposition(data);
    } catch (error) {
        if (version === libraryVersion && requestId === latestKeyRequest) keyResult.textContent = error.message;
    }
});

resetLibrary();
restoreLogin();
