const form = document.getElementById('transpose-form');
const steps = document.getElementById('steps');
const result = document.getElementById('result');
let latestRequest = 0;

async function updateResult() {
    const requestId = ++latestRequest;

    if(!form.reportValidity()){
        result.textContent = '';
        return;
    }

    result.textContent = 'Transponuojama...';

    try {
        const response = await fetch("/api/transpose", {
            method: 'POST',
            body: new URLSearchParams(new FormData(form))
        });
        const text = await response.text();
        if(requestId !== latestRequest) return;

        result.textContent = text;

    } catch (error) {
        if(requestId !== latestRequest) return;
        result.textContent = 'Klaida: nepavyko susisiekti su serveriu.';
    }
}

form.addEventListener('submit', event => {
    event.preventDefault();
    updateResult();
});
document.getElementById("plus").addEventListener('click', () => {
    steps.value = parseInt(steps.value) + 1;
    updateResult();
});
document.getElementById("minus").addEventListener('click', () => {
    steps.value = parseInt(steps.value) - 1;
    updateResult();
});
steps.addEventListener("change", updateResult);


//Antra forma
const keyForm = document.getElementById('transpose-by-key-form');
const keyResult = document.getElementById('key-result');
let latestKeyRequest = 0;

keyForm.addEventListener('submit', async event => {
    event.preventDefault();
    const requestId = ++latestKeyRequest;

    keyResult.textContent = "Transponuojama...";

    try {
        const response = await fetch("/api/transpose-by-key", {
            method: 'POST',
            body: new URLSearchParams(new FormData(keyForm))
        });
        const text = await response.text();
        if(requestId !== latestKeyRequest) return;
        keyResult.textContent = text;
    } catch (error) {
        if(requestId !== latestKeyRequest) return;
        keyResult.textContent = 'Klaida: Nepavyko susisiekti su serveriu:<';
    }
})

// Bibliotekos logika
const libraryForm = document.getElementById('library-form');
const profileSelect = document.getElementById('demo-profile');
const librarySubmit = document.getElementById('library-submit');
const libraryStatus = document.getElementById('library-status');
const songList = document.getElementById('songs-list');

libraryForm.addEventListener('submit', async event => {
    event.preventDefault();

    librarySubmit.disabled = true;
    profileSelect.disabled = true;
    songList.replaceChildren();
    libraryStatus.textContent = 'Biblioteka atidaroma...';

    try {
        const selectResponse = await fetch("/api/select-user", {
            method: 'POST',
            body: new URLSearchParams({profile: profileSelect.value})
        });
        if(!selectResponse.ok){
            throw new Error('Nepavyko gauti bibliotekos:(');
        }

        const userMessage = await selectResponse.text();
        const libraryResponse = await fetch("/api/songs");

        if(!libraryResponse.ok){
            throw new Error('Nepavyko gauti bibliotekos:(');
        }

        const songs = await libraryResponse.json();
        for (const song of songs){
            const item = document.createElement('li');

            item.textContent = `${song.title} - ${song.artist}. ` + `Tonacija: ${song.originalKey}. ` +
                `Akordai: ${song.progression}`;
            songList.appendChild(item);
        }

        libraryStatus.textContent = songs.length === 0 ? `${userMessage}. Biblioteka tuščia.` : userMessage;

    } catch (error) {
        libraryStatus.textContent = error.message;
    } finally {
        librarySubmit.disabled = false;
        profileSelect.disabled = false;
    }
})