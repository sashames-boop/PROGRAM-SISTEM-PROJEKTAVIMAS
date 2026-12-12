// Paskyros registracija
const registrationForm = document.getElementById('registration-form');
const registrationFields = document.getElementById('registration-fields');
const registrationStatus = document.getElementById('registration-status');
const registrationPanel = document.getElementById('registration-panel');
const showLoginButton = document.getElementById('show-login');

registrationForm.addEventListener('submit', async event => {
    event.preventDefault();

    if (registrationFields.disabled || !registrationForm.reportValidity()) return;

    const request = Object.fromEntries(new FormData(registrationForm));
    request.instrument = request.instrument || null;

    registrationFields.disabled = true;
    showLoginButton.disabled = true;
    registrationForm.setAttribute('aria-busy', 'true');
    registrationStatus.dataset.state = 'pending';
    registrationStatus.textContent = 'Paskyra kuriama...';

    try {
        const response = await fetch('/api/auth/register', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(request)
        });
        const data = await response.json();

        if (!response.ok) {
            registrationStatus.dataset.state = 'error';
            registrationStatus.textContent = data.message || 'Nepavyko sukurti paskyros.';
            return;
        }

        registrationForm.reset();
        showAuthPanel(loginPanel);
        loginEmail.value = data.email;
        showLoginStatus('Paskyra sukurta. Dabar galite prisijungti.', 'success');
        loginPassword.focus();
    } catch (error) {
        registrationStatus.dataset.state = 'error';
        registrationStatus.textContent =
            'Registracijos užklausos nepavyko užbaigti. Patikrinkite ryšį ir bandykite dar kartą.';
    } finally {
        registrationFields.disabled = false;
        showLoginButton.disabled = false;
        registrationForm.removeAttribute('aria-busy');
    }
});

// Paskyros prisijungimas
const authView = document.getElementById('auth-view');
const appView = document.getElementById('app-view');
const loginPanel = document.getElementById('login-panel');
const loginForm = document.getElementById('login-form');
const loginFields = document.getElementById('login-fields');
const loginEmail = document.getElementById('login-email');
const loginPassword = document.getElementById('login-password');
const loginStatus = document.getElementById('login-status');
const accountStatus = document.getElementById('account-status');
const showRegistrationButton = document.getElementById('show-registration');
const logoutButton = document.getElementById('logout-button');
const accessTokenKey = 'natomanija.accessToken';

function showLoginStatus(message, state) {
    loginStatus.textContent = message;
    loginStatus.dataset.state = state;
}

function showAccount(user) {
    accountStatus.textContent = `Prisijungta: ${user.name} (${user.email}).`;
    authView.hidden = true;
    appView.hidden = false;
}

function showAuthPanel(panel) {
    appView.hidden = true;
    authView.hidden = false;
    loginPanel.hidden = panel !== loginPanel;
    registrationPanel.hidden = panel !== registrationPanel;
}

showRegistrationButton.addEventListener('click', () => {
    loginPassword.value = '';
    registrationStatus.textContent = '';
    showAuthPanel(registrationPanel);
    document.getElementById('registration-name').focus();
});

showLoginButton.addEventListener('click', () => {
    registrationForm.reset();
    showLoginStatus('', '');
    showAuthPanel(loginPanel);
    loginEmail.focus();
});

function setLoginBusy(busy) {
    loginFields.disabled = busy;
    showRegistrationButton.disabled = busy;
    loginForm.setAttribute('aria-busy', String(busy));
}

function requestCurrentUser(token) {
    return fetch('/api/me', {
        headers: { Authorization: `Bearer ${token}` }
    });
}

loginForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (loginFields.disabled || !loginForm.reportValidity()) return;

    const request = Object.fromEntries(new FormData(loginForm));
    setLoginBusy(true);
    showLoginStatus('Jungiamasi...', 'pending');

    try {
        const response = await fetch('/api/auth/login', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(request)
        });

        if (response.status === 401) {
            showLoginStatus('Neteisingas el. paštas arba slaptažodis.', 'error');
            return;
        }
        if (!response.ok) throw new Error('Prisijungimo užklausa nepavyko.');

        const { accessToken } = await response.json();
        const accountResponse = await requestCurrentUser(accessToken);
        if (!accountResponse.ok) throw new Error('Nepavyko patikrinti paskyros.');

        const user = await accountResponse.json();
        sessionStorage.setItem(accessTokenKey, accessToken);
        loginForm.reset();
        showAccount(user);
        logoutButton.focus();
    } catch (error) {
        showLoginStatus('Nepavyko prisijungti. Bandykite dar kartą.', 'error');
    } finally {
        loginPassword.value = '';
        setLoginBusy(false);
    }
});

logoutButton.addEventListener('click', () => {
    sessionStorage.removeItem(accessTokenKey);
    accountStatus.textContent = '';
    showAuthPanel(loginPanel);
    showLoginStatus('Atsijungta.', 'success');
    loginEmail.focus();
});

async function restoreLogin() {
    try {
        const token = sessionStorage.getItem(accessTokenKey);
        if (!token) return;

        setLoginBusy(true);
        showLoginStatus('Tikrinamas prisijungimas...', 'pending');
        const response = await requestCurrentUser(token);

        if (response.status === 401) {
            sessionStorage.removeItem(accessTokenKey);
            showLoginStatus('Prisijunkite iš naujo.', 'error');
            return;
        }
        if (!response.ok) throw new Error('Nepavyko patikrinti paskyros.');

        showAccount(await response.json());
    } catch (error) {
        showLoginStatus('Nepavyko atkurti prisijungimo. Bandykite prisijungti dar kartą.', 'error');
    } finally {
        setLoginBusy(false);
    }
}

restoreLogin();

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
const songList = document.getElementById('song-list');
const newSongForm = document.getElementById('add-song-form');
const newSongFields = document.getElementById('new-song-fields');
const addSongStatus = document.getElementById('add-song-status');

libraryForm.addEventListener('submit', async event => {
    event.preventDefault();

    newSongFields.disabled = true;
    newSongForm.reset();
    addSongStatus.textContent = '';

    librarySubmit.disabled = true;
    profileSelect.disabled = true;
    songList.replaceChildren();
    libraryStatus.textContent = 'Biblioteka atidaroma...';

    try {
        const selectResponse = await fetch("/api/demo/select-user", {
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
            songList.appendChild(createSongItem(song));
        }

        libraryStatus.textContent = songs.length === 0 ? `${userMessage}. Biblioteka tuščia.` : userMessage;
        newSongFields.disabled = false;
    } catch (error) {
        libraryStatus.textContent = error.message;
    } finally {
        librarySubmit.disabled = false;
        profileSelect.disabled = false;
    }
})

function createSongItem(song) {
    const item = document.createElement('li');
    const description = document.createElement('p');

    description.textContent = `${song.artist}. Tonacija: ${song.originalKey}. ` +
        `Akordai: ${song.progression}`;

    const editFrom = document.createElement('form');
    const label = document.createElement('label');
    label.textContent = 'Pavadinimas';

    const titleInput = document.createElement('input');
    titleInput.value = song.title;
    titleInput.required = true;
    titleInput.maxLength = 255;
    label.appendChild(titleInput);

    const saveButton = document.createElement('button');
    saveButton.type = 'submit';
    saveButton.textContent = 'Išsaugoti';

    const message = document.createElement('p')
    message.setAttribute('aria-live', 'polite');

    editFrom.append(label, saveButton);
    item.append(editFrom, description, message);

    editFrom.addEventListener('submit', async event => {
        event.preventDefault();

        if(!editFrom.reportValidity()) return;

        const controls = [librarySubmit, profileSelect, newSongFields, ...songList.querySelectorAll('input, button')];

        controls.forEach(control => {
            control.disabled = true;
        });

        message.textContent = 'Išsaugoma...';

        try {
            const response = await fetch(`/api/songs/${song.id}/title`, {
                method: 'PATCH',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({title: titleInput.value})
            })

            if(response.status === 400) {
                message.textContent = 'Įvesk netuščią pavadinimą iki 255 simbolių.';
                return;
            }

            if(response.status === 401 || response.status === 404) {
                message.textContent = 'Kūrinys neprieinamas. Pabandykite iš naujo atidaryti biblioteką.';
                return;
            }

            if(!response.ok){
                message.textContent = 'Nepavyko išsaugoti pavadinimo';
                return;
            }

            const updateSong = await response.json();
            titleInput.value = updateSong.title;
            message.textContent = 'Pavadinimas išsaugotas!';
        } catch (error) {
            message.textContent = 'Nepavyko susisiekti su serveriu.';
        } finally {
            controls.forEach(control => {
                control.disabled = false;
            })
        }
    })
    // transponuoti daina
    const transposeButton = document.createElement('button');
    transposeButton.type = 'button';
    transposeButton.textContent = 'Pasirinkite transponavimui';

    transposeButton.addEventListener('click', () => {
        document.getElementById('startKey').value = song.originalKey;
        document.getElementById('endKey').value = song.originalKey;
        document.getElementById('key-progression').value = song.progression;

        keyResult.textContent = 'Pasirink tikslinę tonaciją ir transponuok.';

        keyForm.scrollIntoView({
            behavior: 'smooth',
            block: 'center'
        });

        document.getElementById('endKey').focus({
            preventScroll: true
        });
    });

    item.appendChild(transposeButton);

    return item;
}


// Naujo kurinio pridejimas
profileSelect.addEventListener('change', () => {
    newSongFields.disabled = true;
    songList.replaceChildren();
    addSongStatus.textContent = '';
    libraryStatus.textContent =
        'Paspauskite „Atidaryti biblioteką“, kad tęstumėte.';
});

newSongForm.addEventListener('submit', async event => {
    event.preventDefault();

    if (!newSongForm.reportValidity()) return;

    const request = Object.fromEntries(new FormData(newSongForm));

    const controls = [
        librarySubmit,
        profileSelect,
        newSongFields,
        ...songList.querySelectorAll('input, button')
    ];

    controls.forEach(control => {
        control.disabled = true;
    });

    addSongStatus.textContent = 'Kūrinys pridedamas...';

    try {
        const response = await fetch('/api/songs', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify(request)
        });

        if (response.status === 401) {
            addSongStatus.textContent =
                'Iš naujo pasirink naudotoją ir atidaryk biblioteką.';
            return;
        }

        if (response.status === 400) {
            addSongStatus.textContent =
                'Patikrink tonaciją, akordus ir laukų ilgį (iki 255 simbolių).';
            return;
        }

        if (!response.ok) {
            addSongStatus.textContent = 'Nepavyko pridėti kūrinio.';
            return;
        }

        const song = await response.json();
        songList.appendChild(createSongItem(song));

        newSongForm.reset();
        libraryStatus.textContent = 'Biblioteka atnaujinta.';
        addSongStatus.textContent = 'Kūrinys pridėtas.';
    } catch (error) {
        addSongStatus.textContent = 'Nepavyko susisiekti su serveriu.';
    } finally {
        controls.forEach(control => {
            control.disabled = false;
        });
    }
});

