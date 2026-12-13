// Registracija ir JWT prisijungimas
const authView = document.getElementById('auth-view');
const appView = document.getElementById('app-view');
const loginPanel = document.getElementById('login-panel');
const registrationPanel = document.getElementById('registration-panel');
const registrationForm = document.getElementById('registration-form');
const registrationFields = document.getElementById('registration-fields');
const registrationStatus = document.getElementById('registration-status');
const loginForm = document.getElementById('login-form');
const loginFields = document.getElementById('login-fields');
const loginEmail = document.getElementById('login-email');
const loginPassword = document.getElementById('login-password');
const loginStatus = document.getElementById('login-status');
const accountStatus = document.getElementById('account-status');
const showRegistrationButton = document.getElementById('show-registration');
const showLoginButton = document.getElementById('show-login');
const logoutButton = document.getElementById('logout-button');
const accessTokenKey = 'natomanija.accessToken';
let sessionVersion = 0;

function showStatus(element, message, state = '') {
    element.textContent = message;
    element.dataset.state = state;
}

function showAuthPanel(panel) {
    appView.hidden = true;
    authView.hidden = false;
    loginPanel.hidden = panel !== loginPanel;
    registrationPanel.hidden = panel !== registrationPanel;
}

async function showAccount(user) {
    sessionVersion++;
    accountStatus.textContent = `Prisijungta: ${user.name} (${user.email}).`;
    authView.hidden = true;
    appView.hidden = false;
    await loadWorkspaces();
}

function endSession(message, state) {
    sessionVersion++;
    sessionStorage.removeItem(accessTokenKey);
    resetLibrary();
    accountStatus.textContent = '';
    showAuthPanel(loginPanel);
    showStatus(loginStatus, message, state);
    loginPassword.value = '';
}

function setLoginBusy(busy) {
    loginFields.disabled = busy;
    showRegistrationButton.disabled = busy;
    loginForm.setAttribute('aria-busy', String(busy));
}

async function apiResponse(path, options = {}) {
    const token = sessionStorage.getItem(accessTokenKey);
    const version = sessionVersion;
    const headers = { ...options.headers, Authorization: `Bearer ${token || ''}` };
    let body = options.body;
    if (body !== undefined && !(body instanceof FormData)) {
        headers['Content-Type'] = 'application/json';
        body = JSON.stringify(body);
    }
    const response = await fetch(path, { ...options, headers, body });

    if (version !== sessionVersion) throw new Error('Užklausa nebeaktuali.');
    if (response.status === 401) {
        endSession('Prisijungimas nebegalioja. Prisijunkite iš naujo.', 'error');
        throw new Error('Prisijunkite iš naujo.');
    }
    if (!response.ok) {
        const data = await response.json().catch(() => ({}));
        const error = new Error(data.message || 'Užklausos nepavyko atlikti.');
        error.status = response.status;
        throw error;
    }
    return response;
}

async function apiRequest(path, options = {}) {
    const response = await apiResponse(path, options);
    return response.status === 204 ? null : response.json();
}

async function apiBlob(path) {
    const response = await apiResponse(path);
    return response.blob();
}

showRegistrationButton.addEventListener('click', () => {
    loginPassword.value = '';
    registrationStatus.textContent = '';
    showAuthPanel(registrationPanel);
    document.getElementById('registration-name').focus();
});
showLoginButton.addEventListener('click', () => {
    registrationForm.reset();
    showStatus(loginStatus, '');
    showAuthPanel(loginPanel);
    loginEmail.focus();
});

registrationForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (registrationFields.disabled || !registrationForm.reportValidity()) return;
    const request = Object.fromEntries(new FormData(registrationForm));
    request.instrument = request.instrument || null;
    registrationFields.disabled = true;
    showLoginButton.disabled = true;
    showStatus(registrationStatus, 'Paskyra kuriama...', 'pending');
    try {
        const response = await fetch('/api/auth/register', {
            method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(request)
        });
        const data = await response.json();
        if (!response.ok) throw new Error(data.message || 'Nepavyko sukurti paskyros.');
        registrationForm.reset();
        showAuthPanel(loginPanel);
        loginEmail.value = data.email;
        showStatus(loginStatus, 'Paskyra sukurta. Dabar galite prisijungti.', 'success');
        loginPassword.focus();
    } catch (error) {
        showStatus(registrationStatus, error.message, 'error');
    } finally {
        registrationFields.disabled = false;
        showLoginButton.disabled = false;
    }
});

loginForm.addEventListener('submit', async event => {
    event.preventDefault();
    if (loginFields.disabled || !loginForm.reportValidity()) return;
    const request = Object.fromEntries(new FormData(loginForm));
    setLoginBusy(true);
    showStatus(loginStatus, 'Jungiamasi...', 'pending');
    try {
        const response = await fetch('/api/auth/login', {
            method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(request)
        });
        const data = await response.json();
        if (!response.ok) throw new Error(data.message || 'Nepavyko prisijungti.');
        const accountResponse = await fetch('/api/me', { headers: { Authorization: `Bearer ${data.accessToken}` } });
        if (!accountResponse.ok) throw new Error('Nepavyko patikrinti paskyros.');
        const user = await accountResponse.json();
        sessionStorage.setItem(accessTokenKey, data.accessToken);
        loginForm.reset();
        await showAccount(user);
        if (!appView.hidden) logoutButton.focus();
    } catch (error) {
        showStatus(loginStatus, error.message, 'error');
    } finally {
        loginPassword.value = '';
        setLoginBusy(false);
    }
});

logoutButton.addEventListener('click', () => {
    endSession('Atsijungta.', 'success');
    loginEmail.focus();
});

async function restoreLogin() {
    try {
        if (!sessionStorage.getItem(accessTokenKey)) return;
        setLoginBusy(true);
        showStatus(loginStatus, 'Tikrinamas prisijungimas...', 'pending');
        const user = await apiRequest('/api/me');
        await showAccount(user);
    } catch (error) {
        showStatus(loginStatus, error.message || 'Nepavyko atkurti prisijungimo.', 'error');
    } finally {
        setLoginBusy(false);
    }
}
