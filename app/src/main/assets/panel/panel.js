'use strict';
// Język panelu ustawia monitor w <html lang>; polski jest domyślny, angielski tłumaczy ten słownik
const ENGLISH = document.documentElement.lang === 'en';
const EN = {
 'Kamera':'Camera','Brak kamer. Wybierz kamery w zakładce Elementy albo ustaw kamerę stacji.':'No cameras. Choose cameras on the Items tab or set the station camera.','Podgląd kamery':'Camera view','Brak obrazu':'No picture',
 "Adres": "Address",
 "Adres Music Assistant (puste: adres Home Assistant)": "Music Assistant address (empty: Home Assistant address)",
 "Aktualizacje": "Updates",
 "Aplikacja": "App",
 "Bez hasła": "No password",
 "Co pokazywać na monitorze": "What to show on the monitor",
 "Czułość mikrofonu": "Microphone sensitivity",
 "Diagnostyka": "Diagnostics",
 "Domofon": "Doorphone",
 "Dostępne": "Available",
 "Drugie wejście (druga stacja dodana w HA)": "Second entrance (second station added in HA)",
 "Dzwonek": "Ringtone",
 "Długoterminowy token": "Long-lived token",
 "Ekran monitora": "Monitor screen",
 "Ekran startowy": "Home screen",
 "Elementy": "Items",
 "Grupa": "Group",
 "Głośność dzwonka": "Ringtone volume",
 "Hasło": "Password",
 "Hasło panelu": "Panel password",
 "Hasło stacji": "Station password",
 "IP stacji (puste: zdjęcia przez HA)": "Station IP (empty: stills via HA)",
 "Instalację trzeba potwierdzić na monitorze. Postęp widać w diagnostyce.": "Confirm the installation on the monitor. Progress is visible in diagnostics.",
 "Kod parowania (wklej w Music Assistant)": "Pairing code (paste into Music Assistant)",
 "Kolor akcentu": "Accent color",
 "Kolory": "Colors",
 "Kopia i hasło": "Backup and password",
 "Kopia ustawień": "Settings backup",
 "Mikrofon w trybie rozmowy (usuwanie echa)": "Microphone in call mode (echo cancellation)",
 "Mniejszy strumień wideo": "Smaller video stream",
 "Monitor jako głośnik": "Monitor as a speaker",
 "Motyw": "Theme",
 "Muzyka": "Music",
 "Nazwa": "Name",
 "Nazwa głośnika": "Speaker name",
 "Nowe hasło": "New password",
 "Numer zamka": "Lock number",
 "Oba wejścia": "Both entrances",
 "Obecne hasło": "Current password",
 "Odsłuchaj na monitorze": "Preview on the monitor",
 "Odśwież": "Refresh",
 "Otwórz ustawienia Androida": "Open Android settings",
 "Pierwsze wejście": "First entrance",
 "Plik nie zawiera tokenu ani haseł. Przy wczytaniu zapisane na monitorze zostają bez zmian.": "The file contains no token or passwords. On import, those saved on the monitor stay unchanged.",
 "Pobierz kopię": "Download backup",
 "Pobierz raport": "Download report",
 "Pobrać i zainstalować nowe wydanie?": "Download and install the new release?",
 "Pobrać i zainstalować wersję debug?": "Download and install the debug version?",
 "Podgląd tapety": "Wallpaper preview",
 "Pokazywane (w tej kolejności)": "Shown (in this order)",
 "Pokaż MD Home": "Show MD Home",
 "Pokaż ekran fabryczny": "Show the factory screen",
 "Powtórz hasło": "Repeat password",
 "Powtórz nowe": "Repeat new",
 "Połącz ponownie": "Reconnect",
 "Połączenie": "Connection",
 "Przydatne, gdy na monitorze brakuje przycisków nawigacji.": "Useful when the monitor has no navigation buttons.",
 "Przywróć fabryczny": "Restore factory",
 "Restart aplikacji": "Restart the app",
 "Rozmowa bez przycisku": "Hands-free talking",
 "Scena": "Scene",
 "Sprawdź": "Check",
 "Szukaj po nazwie lub identyfikatorze": "Search by name or identifier",
 "Tapeta": "Wallpaper",
 "Tapeta ekranu głównego": "Home screen wallpaper",
 "Tapeta także na pozostałych ekranach (przyciemniona)": "Wallpaper on the other screens too (dimmed)",
 "Test: dzwonek za 10 s": "Test: ring in 10 s",
 "Ustawić MD Home jako ekran startowy?": "Set MD Home as the home screen?",
 "Usuń hasło": "Remove password",
 "Usuń zapis awarii": "Remove the crash record",
 "Usuń zdjęcie": "Remove photo",
 "Użytkownik stacji": "Station user",
 "Wczytaj kopię": "Import backup",
 "Wybierz zdjęcie": "Choose a photo",
 "Wyczyść cache": "Clear cache",
 "Wygląd": "Appearance",
 "Wyloguj": "Log out",
 "Własne zdjęcie": "Own photo",
 "Włącz MD Home": "Set MD Home as home",
 "Włącz głośnik Music Assistant": "Enable the Music Assistant speaker",
 "Zainstaluj debug": "Install debug",
 "Zainstaluj wydanie": "Install release",
 "Zapisz": "Save",
 "Zapisz wybór": "Save selection",
 "Zdjęcie zostanie zmniejszone w przeglądarce, a po wgraniu od razu stanie się tapetą.": "The photo is shrunk in the browser and becomes the wallpaper as soon as it is uploaded.",
 "Zrestartować aplikację?": "Restart the app?",
 "Plan domu": "Floor plan",
 "Plik planu": "Plan file",
 "Aplikacja nie ma wbudowanego planu. Wgraj własny plik karty (.js); zostanie tylko na tym monitorze.": "The app has no built-in plan. Upload your own card file (.js); it stays on this monitor only.",
 "Wybierz plik": "Choose a file",
 "Usuń plan": "Remove the plan",
 "Usunąć plan z monitora? Przypisane encje zostaną.": "Remove the plan from the monitor? The assigned entities stay.",
 "Gdzie pokazać": "Where to show it",
 "Plan na monitorze": "Plan on the monitor",
 "Wyłączony": "Off",
 "Osobny przycisk na ekranie głównym": "A separate button on the home screen",
 "Zamiast ekranu Światła": "Instead of the Lights screen",
 "Encje w pomieszczeniach": "Entities in the rooms",
 "Rozwiń pomieszczenie, wpisz nazwę lub identyfikator i wybierz z listy.": "Open a room, type a name or identifier and pick from the list.",
 "Nie ma jeszcze pliku.": "There is no file yet.",
 "Plik jest za duży (najwięcej 3 MB)": "The file is too large (3 MB at most)",
 "Światła": "Lights",
 "Temperatura": "Temperature",
 "Wilgotność": "Humidity",
 "Ruch lub obecność": "Motion or presence",
 "Okna i drzwi": "Windows and doors",
 "TV: co jest na ekranie": "TV: what is on the screen",
 "Wybierz encję z listy": "Pick an entity from the list",
 "Monitor": "Monitor",
 "Zaloguj": "Sign in",
 "Logowanie": "Sign in",
 "Ustaw hasło panelu": "Set the panel password",
 "Ustaw hasło": "Set password",
 "Zmień hasło": "Change password",
 "Stan": "Status",
 "Pamięć na pliki": "File storage",
 "Pamięć RAM": "RAM",
 "Aplikacja i monitor": "App and monitor",
 "Zgody": "Permissions",
 "Ekran i pasek nawigacji": "Screen and navigation bar",
 "Monitor nie odpowiada": "The monitor does not respond",
 "Hasła się różnią": "The passwords differ",
 "Nie można odczytać zdjęcia": "Could not read the photo",
 "Nie można przygotować zdjęcia": "Could not prepare the photo",
 "W pliku nie ma ustawień": "The file has no settings",
 "Wczytano kopię": "Backup imported",
 "Wpisz obecne hasło": "Enter the current password",
 "Nowe hasła się różnią": "The new passwords differ",
 "Hasło zapisane": "Password saved",
 "Hasło usunięte": "Password removed",
 "Zapisano": "Saved",
 "Nic nie wybrano": "Nothing selected",
 "Dodaj": "Add",
 "Wyżej": "Up",
 "Niżej": "Down",
 "Usuń": "Remove",
 "Największe pliki z danymi": "Largest data files",
 "brak pomiarów": "no measurements",
 "brak": "none",
 "pusty": "empty",
 "Dziennik": "Log",
 "Ostatnia awaria": "Last crash",
 "zapisane – puste zostawia bez zmian": "saved – leave empty to keep",
 "Kodu jeszcze nie ma. Włącz głośnik, zapisz i poczekaj na połączenie.": "There is no code yet. Enable the speaker, save and wait for the connection.",
 "Teraz: MD Home jest włączony jako ekran startowy.": "Now: MD Home is set as the home screen.",
 "Teraz: MD Home nie jest ekranem startowym.": "Now: MD Home is not the home screen.",
 "Pobieram listę z Home Assistanta…": "Loading the list from Home Assistant…",
 "Jest więcej wyników – zawęź wyszukiwanie.": "There are more results – narrow the search.",
 "Bez hasła każdy w sieci domowej może zmieniać ustawienia monitora. Kontynuować?": "Without a password anyone on the home network can change the monitor settings. Continue?",
 "Usunąć zdjęcie z monitora?": "Remove the photo from the monitor?",
 "Zastąpić ustawienia monitora danymi z pliku?": "Replace the monitor settings with the data from the file?",
 "Usunąć hasło? Każdy w sieci domowej będzie mógł zmieniać ustawienia.": "Remove the password? Anyone on the home network will be able to change the settings.",
 "Otwórz panel po adresie IP monitora.": "Open the panel using the monitor's IP address.",
 "Nie ma takiej strony": "No such page"
};
const EN_PATTERNS = [
  [/^Błąd (\d+)$/, 'Error $1'],
  [/^Zużycie RAM \(najnowsze na górze, najwięcej od startu: (\d+) MB\)$/, 'RAM use (newest first, peak since start: $1 MB)'],
];

function t(text) {
  if (!ENGLISH || typeof text !== 'string') return text;
  const key = text.trim();
  if (Object.prototype.hasOwnProperty.call(EN, key)) return text.replace(key, EN[key]);
  for (const [pattern, replacement] of EN_PATTERNS) if (pattern.test(key)) return key.replace(pattern, replacement);
  return text;
}

function translatePage() {
  if (!ENGLISH) return;
  const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  for (let node = walker.nextNode(); node; node = walker.nextNode()) node.nodeValue = t(node.nodeValue);
  for (const node of document.querySelectorAll('[placeholder],[alt],[data-confirm]')) {
    for (const name of ['placeholder', 'alt', 'data-confirm']) {
      if (node.hasAttribute(name)) node.setAttribute(name, t(node.getAttribute(name)));
    }
  }
  document.title = 'MD Home – panel';
}

const nativeConfirm = window.confirm.bind(window);
window.confirm = (message) => nativeConfirm(t(message));
// Wszystkie teksty z monitora i Home Assistanta wstawiamy przez textContent, nigdy jako HTML
const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];
const SECTIONS = { status: 'Stan', storage: 'Pamięć na pliki', memory: 'Pamięć RAM',
  app: 'Aplikacja i monitor', permissions: 'Zgody', screen: 'Ekran i pasek nawigacji' };
let config = null;
let entities = null;
let selection = {};
let planConfig = {};
let configured = true;
let open = false;
let timer = 0;

function element(tag, text, parent) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = t(text);
  if (parent) parent.appendChild(node);
  return node;
}

function say(text, error) {
  const box = $('#message');
  box.textContent = t(text);
  box.classList.toggle('error', !!error);
  box.hidden = !text;
  clearTimeout(timer);
  if (text && !error) timer = setTimeout(() => { box.hidden = true; }, 5000);
}

async function api(path, body) {
  const options = body === undefined ? {} : {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-MD-Home': '1' },
    body: JSON.stringify(body),
  };
  let response;
  try {
    response = await fetch('/api/' + path, options);
  } catch (error) {
    throw new Error('Monitor nie odpowiada');
  }
  const data = await response.json().catch(() => ({}));
  if (response.status === 401) showAuth(true);
  if (!response.ok) throw new Error(data.error || 'Błąd ' + response.status);
  return data;
}

// Błąd każdej czynności pokazujemy użytkownikowi
function safely(work) {
  return async (event) => {
    if (event) event.preventDefault();
    try { await work(event); } catch (error) { say(error.message, true); }
  };
}

function showAuth(isConfigured) {
  configured = isConfigured;
  $('#panel').hidden = true;
  $('#logout').hidden = true;
  $('#auth').hidden = false;
  $('#auth-title').textContent = t(configured ? 'Logowanie' : 'Ustaw hasło panelu');
  $('#auth-send').textContent = t(configured ? 'Zaloguj' : 'Ustaw hasło');
  $('#auth-repeat-row').hidden = configured;
  $('#auth-open').hidden = configured;
}

async function showPanel() {
  await loadConfig();
  $('#auth').hidden = true;
  $('#panel').hidden = false;
  showAccess();
  const active = $('nav button.active');
  openTab(active ? active.dataset.tab : 'connection');
}

// Panel z hasłem i bez hasła ma inne przyciski
function showAccess() {
  $('#logout').hidden = open;
  $('#old-row').hidden = open;
  $('#password-remove').hidden = open;
  $('#password-send').textContent = t(open ? 'Ustaw hasło' : 'Zmień hasło');
}

async function loadConfig() {
  config = await api('config');
  for (const sounds of $$('select[name$=ring_sound]')) {
    sounds.replaceChildren();
    for (const item of config.ring_sounds) element('option', item.title, sounds).value = item.key;
  }
  for (const input of $$('form.config [name]')) {
    const value = config[input.name];
    if (input.type === 'checkbox') input.checked = value;
    else if (input.type === 'password') {
      input.value = '';
      input.placeholder = t(config[input.name + '_set'] ? 'zapisane – puste zostawia bez zmian' : 'brak');
    } else input.value = value;
    if (input.type === 'range') input.parentNode.querySelector('output').textContent = value;
  }
  fillChoices('theme', config.themes);
  fillChoices('wallpaper_scene', config.scenes);
  fillChoices('wallpaper_mode', [{ key: 'scene', title: t('Scena') },
    ...(config.has_photo ? [{ key: 'photo', title: t('Własne zdjęcie') }] : [])]);
  for (const name of ['theme', 'wallpaper_mode', 'wallpaper_scene']) $(`[name=${name}]`).value = config[name];
  showPhoto();
  showPalette();
  planConfig = JSON.parse(JSON.stringify(config.plan_config));
  renderPlan();
  $('#pairing').value = config.pairing_token || t('Kodu jeszcze nie ma. Włącz głośnik, zapisz i poczekaj na połączenie.');
  $('#launcher').textContent = t(config.launcher ? 'Teraz: MD Home jest włączony jako ekran startowy.'
    : 'Teraz: MD Home nie jest ekranem startowym.');
  const group = $('#group');
  const current = group.value;
  group.replaceChildren();
  for (const item of config.groups) element('option', item.title, group).value = item.key;
  if (current) group.value = current;
  selection = JSON.parse(JSON.stringify(config.selection));
}

function fillChoices(name, items) {
  const select = $(`[name=${name}]`);
  select.replaceChildren();
  for (const item of items) element('option', item.title, select).value = item.key;
}

// Paleta akcentu: przyciski w kolorach, wybór trafia do ukrytego pola formularza
function showPalette() {
  const palette = $('#palette');
  const field = $('[name=accent]');
  palette.replaceChildren();
  for (const item of config.accents) {
    const button = element('button', undefined, palette);
    button.type = 'button';
    button.title = item.title;
    button.style.background = item.color;
    button.classList.toggle('selected', item.key === field.value);
    button.addEventListener('click', () => { field.value = item.key; showPalette(); });
  }
}

function showPhoto() {
  const image = $('#wallpaper-preview');
  image.hidden = !config.has_photo;
  $('#wallpaper-clear').hidden = !config.has_photo;
  if (config.has_photo) image.src = '/api/wallpaper?t=' + Date.now();
}

function openTab(name) {
  for (const button of $$('nav button')) button.classList.toggle('active', button.dataset.tab === name);
  for (const tab of $$('.tab')) tab.classList.toggle('active', tab.id === 'tab-' + name);
  if (name === 'diagnostics') safely(diagnostics)();
  if (name === 'entities') safely(loadEntities)();
  if (name === 'plan') safely(loadPlan)();
  if (name === 'camera') safely(startCamera)();
  else stopCamera();
}

// Podgląd z kamery: kolejne zdjęcia, następne po załadowaniu poprzedniego
let cameraTimer = 0;
let cameraRun = 0;

async function startCamera() {
  const data = await api('cameras');
  const select = $('#camera-select');
  const previous = select.value;
  select.replaceChildren();
  data.cameras.forEach((name, index) => { element('option', name, select).value = String(index); });
  if (previous && previous < data.cameras.length) select.value = previous;
  $('#camera-empty').hidden = data.cameras.length > 0;
  $('#camera-view').hidden = data.cameras.length === 0;
  if (!data.cameras.length) return;
  cameraRun += 1;
  nextCameraFrame(cameraRun);
}

function stopCamera() {
  cameraRun += 1;
  clearTimeout(cameraTimer);
}

function nextCameraFrame(run) {
  if (run !== cameraRun) return;
  const image = $('#camera-view');
  const again = () => { cameraTimer = setTimeout(() => nextCameraFrame(run), 700); };
  image.onload = again;
  image.onerror = () => { cameraTimer = setTimeout(() => nextCameraFrame(run), 2500); };
  image.src = '/api/camera/' + $('#camera-select').value + '?t=' + Date.now();
}

$('#camera-select').addEventListener('change', () => { cameraRun += 1; nextCameraFrame(cameraRun); });

async function loadEntities() {
  renderEntities();
  const data = await api('entities');
  if (data.error) throw new Error(data.error);
  entities = data.entities.sort((a, b) => a.name.localeCompare(b.name, 'pl'));
  renderEntities();
}

function renderEntities() {
  const group = config.groups.find((item) => item.key === $('#group').value);
  const chosen = selection[group.key] || (selection[group.key] = []);
  const names = new Map((entities || []).map((item) => [item.id, item.name]));
  const row = (list, id) => {
    const item = element('li', undefined, list);
    const label = element('span', names.get(id) || id, item);
    element('small', id, label);
    return item;
  };
  const button = (parent, text, title, work, disabled) => {
    const node = element('button', text, parent);
    node.type = 'button';
    node.title = t(title);
    node.disabled = !!disabled;
    node.addEventListener('click', () => { work(); renderEntities(); });
  };
  const move = (from, to) => chosen.splice(to, 0, chosen.splice(from, 1)[0]);

  $('#chosen').replaceChildren();
  chosen.forEach((id, index) => {
    const item = row($('#chosen'), id);
    button(item, '↑', 'Wyżej', () => move(index, index - 1), index === 0);
    button(item, '↓', 'Niżej', () => move(index, index + 1), index === chosen.length - 1);
    button(item, '✕', 'Usuń', () => chosen.splice(index, 1));
  });
  if (!chosen.length) element('li', 'Nic nie wybrano', $('#chosen'));

  const query = $('#search').value.trim().toLowerCase();
  const found = (entities || []).filter((item) => group.domains.includes(item.id.split('.')[0])
    && !chosen.includes(item.id)
    && (item.name + ' ' + item.id).toLowerCase().includes(query));
  $('#available').replaceChildren();
  for (const entity of found.slice(0, 100)) {
    button(row($('#available'), entity.id), 'Dodaj', 'Dodaj', () => chosen.push(entity.id));
  }
  if (!entities) element('li', 'Pobieram listę z Home Assistanta…', $('#available'));
  else if (found.length > 100) element('li', 'Jest więcej wyników – zawęź wyszukiwanie.', $('#available'));
}

const PLAN_LABELS = { light: 'Światła', temperature: 'Temperatura', humidity: 'Wilgotność',
  motion: 'Ruch lub obecność', window: 'Okna i drzwi', tv: 'TV: co jest na ekranie' };
// W tych polach może być kilka encji
const PLAN_LISTS = ['light', 'window'];

async function loadPlan() {
  if (!config.plan) return;
  await loadEntities();
  renderPlan($('#plan-mode').value);
}

function renderPlan(mode) {
  const plan = config.plan;
  $('#plan-info').textContent = plan ? plan.title : t('Nie ma jeszcze pliku.');
  $('#plan-setup').hidden = !plan;
  $('#plan-mode').value = mode || config.plan_mode;
  const box = $('#plan-rooms');
  const opened = new Set($$('#plan-rooms details[open]').map((item) => item.dataset.key));
  box.replaceChildren();
  if (!plan) return;
  const names = new Map((entities || []).map((item) => [item.id, item.name]));
  for (const [field, domains] of Object.entries(config.plan_fields)) {
    const options = element('datalist', undefined, box);
    options.id = 'plan-' + field;
    for (const item of entities || []) {
      if (domains.includes(item.id.split('.')[0])) element('option', item.name, options).value = item.id;
    }
  }
  for (const room of plan.rooms) {
    const details = element('details', undefined, box);
    details.dataset.key = room.key;
    details.open = opened.has(room.key);
    const summary = element('summary', undefined, details);
    summary.textContent = room.name;
    const fields = room.only === 'light' ? ['light']
      : Object.keys(config.plan_fields).filter((field) => field !== 'tv' || room.tv);
    const total = fields.reduce((sum, field) => sum + [].concat((planConfig[room.key] || {})[field] || []).length, 0);
    if (total) element('small', ' (' + total + ')', summary);
    for (const field of fields) renderPlanField(details, room.key, field, names);
  }
}

function renderPlanField(parent, key, field, names) {
  const many = PLAN_LISTS.includes(field);
  const current = [].concat((planConfig[key] || {})[field] || []);
  const store = (ids) => {
    const room = planConfig[key] || (planConfig[key] = {});
    if (ids.length) room[field] = many ? ids : ids[ids.length - 1];
    else delete room[field];
    if (!Object.keys(room).length) delete planConfig[key];
    renderPlan($('#plan-mode').value);
  };
  const label = element('label', PLAN_LABELS[field], parent);
  const input = element('input', undefined, label);
  input.setAttribute('list', 'plan-' + field);
  input.autocapitalize = 'off';
  input.placeholder = t('Wybierz encję z listy');
  input.addEventListener('change', () => {
    const id = input.value.trim();
    if (!(entities || []).some((item) => item.id === id && config.plan_fields[field].includes(id.split('.')[0]))) {
      if (id) say('Wybierz encję z listy', true);
      return;
    }
    say('');
    store(current.includes(id) ? current : [...current, id]);
  });
  const list = element('ul', undefined, parent);
  for (const id of current) {
    const row = element('li', undefined, list);
    const text = element('span', undefined, row);
    text.textContent = names.get(id) || id;
    element('small', undefined, text).textContent = id;
    const remove = element('button', '✕', row);
    remove.type = 'button';
    remove.title = t('Usuń');
    remove.addEventListener('click', () => store(current.filter((item) => item !== id)));
  }
}

async function diagnostics() {
  const data = await api('diagnostics');
  const report = $('#report');
  report.replaceChildren();
  for (const [key, title] of Object.entries(SECTIONS)) {
    element('h2', title, report);
    const table = element('table', undefined, report);
    for (const [name, value] of Object.entries(data[key])) {
      if (name === 'largest') continue;
      const line = element('tr', undefined, table);
      element('td', name, line);
      element('td', String(value), line);
    }
    if (key === 'storage') {
      element('h3', 'Największe pliki z danymi', report);
      element('pre', data.storage.largest.join('\n') || 'brak', report);
    }
  }
  element('h2', 'Zużycie RAM (najnowsze na górze, najwięcej od startu: ' + data.highest + ' MB)', report);
  element('pre', data.history.join('\n') || 'brak pomiarów', report);
  element('h2', 'Dziennik', report);
  element('pre', data.log || 'pusty', report);
  element('h2', 'Ostatnia awaria', report);
  element('pre', data.crash || 'brak', report);
}

$('#auth-form').addEventListener('submit', safely(async () => {
  const password = $('#auth-password').value;
  if (!configured && password !== $('#auth-repeat').value) throw new Error('Hasła się różnią');
  await api(configured ? 'login' : 'setup', { password });
  await enter(false);
}));

async function enter(withoutPassword) {
  open = withoutPassword;
  $('#auth-form').reset();
  say('');
  await showPanel();
}

$('#auth-open').addEventListener('click', safely(async () => {
  if (!confirm('Bez hasła każdy w sieci domowej może zmieniać ustawienia monitora. Kontynuować?')) return;
  await api('setup', { password: '' });
  await enter(true);
}));

$('#logout').addEventListener('click', safely(async () => {
  await api('logout', {});
  showAuth(true);
}));

for (const button of $$('nav button')) button.addEventListener('click', () => openTab(button.dataset.tab));

for (const form of $$('form.config')) {
  form.addEventListener('submit', safely(async () => {
    const changes = {};
    for (const input of form.querySelectorAll('[name]')) {
      if (input.type === 'checkbox') changes[input.name] = input.checked;
      else if (input.type === 'number' || input.type === 'range') changes[input.name] = Number(input.value);
      else if (input.type !== 'password' || input.value) changes[input.name] = input.value;
    }
    say((await api('config', changes)).message);
    // Niezapisany wybór elementów zostaje
    const keep = selection;
    const keepPlan = planConfig;
    const keepMode = $('#plan-mode').value;
    await loadConfig();
    selection = keep;
    planConfig = keepPlan;
    renderPlan(keepMode);
  }));
}

for (const input of $$('input[type=range]')) {
  input.addEventListener('input', () => { input.parentNode.querySelector('output').textContent = input.value; });
}

for (const button of $$('[data-action]')) {
  button.addEventListener('click', safely(async () => {
    if (button.dataset.confirm && !confirm(button.dataset.confirm)) return;
    say((await api('action', { name: button.dataset.action })).message);
    if (button.dataset.action.startsWith('launcher')) await loadConfig();
    if (button.dataset.action === 'clear_crash') await diagnostics();
  }));
}

for (const button of $$('.preview-ring')) {
  button.addEventListener('click', safely(async () => {
    const sound = $(`[name=${button.dataset.sound}]`).value;
    say((await api('action', { name: 'preview_ring_' + sound })).message);
  }));
}
$('#group').addEventListener('change', renderEntities);
$('#search').addEventListener('input', renderEntities);
$('#save-entities').addEventListener('click', safely(async () => {
  say((await api('config', { selection })).message);
}));
$('#refresh').addEventListener('click', safely(diagnostics));

// Zdjęcie zmniejszamy w przeglądarce, żeby monitor dostał lekki plik
async function shrinkPhoto(file) {
  let bitmap;
  try { bitmap = await createImageBitmap(file); } catch (error) { throw new Error('Nie można odczytać zdjęcia'); }
  const scale = Math.min(1, 1280 / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(bitmap.width * scale));
  canvas.height = Math.max(1, Math.round(bitmap.height * scale));
  canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  return new Promise((resolve, reject) => canvas.toBlob(
    (blob) => (blob ? resolve(blob) : reject(new Error('Nie można przygotować zdjęcia'))), 'image/jpeg', 0.85));
}

// Wysyła plik jako surowe dane i zwraca odpowiedź monitora
async function upload(path, type, body) {
  let response;
  try {
    response = await fetch('/api/' + path, {
      method: 'POST', headers: { 'Content-Type': type, 'X-MD-Home': '1' }, body });
  } catch (error) {
    throw new Error('Monitor nie odpowiada');
  }
  const data = await response.json().catch(() => ({}));
  if (response.status === 401) showAuth(true);
  if (!response.ok) throw new Error(data.error || 'Błąd ' + response.status);
  return data;
}

$('#plan-file').addEventListener('change', safely(async (event) => {
  const file = event.target.files[0];
  if (!file) return;
  try {
    if (file.size > 3 * 1024 * 1024) throw new Error('Plik jest za duży (najwięcej 3 MB)');
    const data = await upload('plan', 'text/javascript', file);
    const keep = planConfig;
    await loadConfig();
    planConfig = keep;
    await loadPlan();
    say(data.message);
  } finally {
    event.target.value = '';
  }
}));

$('#plan-clear').addEventListener('click', safely(async () => {
  if (!confirm('Usunąć plan z monitora? Przypisane encje zostaną.')) return;
  say((await api('action', { name: 'plan_clear' })).message);
  await loadConfig();
}));

$('#plan-save').addEventListener('click', safely(async () => {
  const data = await api('config', { plan_mode: $('#plan-mode').value, plan_config: planConfig });
  config.plan_mode = $('#plan-mode').value;
  config.plan_config = JSON.parse(JSON.stringify(planConfig));
  say(data.message);
}));

$('#wallpaper-file').addEventListener('change', safely(async (event) => {
  const file = event.target.files[0];
  if (!file) return;
  try {
    const blob = await shrinkPhoto(file);
    const data = await upload('wallpaper', 'image/jpeg', blob);
    await loadConfig();
    say(data.message);
  } finally {
    event.target.value = '';
  }
}));

$('#wallpaper-clear').addEventListener('click', safely(async () => {
  if (!confirm('Usunąć zdjęcie z monitora?')) return;
  say((await api('action', { name: 'wallpaper_clear' })).message);
  await loadConfig();
}));

const BACKUP = ['ha_url', 'door_name', 'door_host', 'door_user', 'door_number', 'ring_sound',
  'door2_name', 'door2_host', 'door2_user', 'door2_number', 'door2_ring_sound', 'player_name', 'ma_address',
  'ring_volume', 'mic_sensitivity', 'sub_stream', 'voice_mic', 'auto_talk', 'player_enabled', 'selection',
  'theme', 'accent', 'wallpaper_mode', 'wallpaper_scene', 'wallpaper_everywhere', 'plan_mode', 'plan_config'];

$('#export').addEventListener('click', safely(async () => {
  const current = await api('config');
  const copy = Object.fromEntries(BACKUP.map((key) => [key, current[key]]));
  const link = element('a');
  link.href = URL.createObjectURL(new Blob([JSON.stringify(copy, null, 2)], { type: 'application/json' }));
  link.download = 'md-home-ustawienia.json';
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 1000);
}));

$('#import').addEventListener('change', safely(async (event) => {
  const file = event.target.files[0];
  if (!file) return;
  try {
    let copy;
    try { copy = JSON.parse(await file.text()); } catch (error) { throw new Error('To nie jest plik kopii'); }
    const changes = Object.fromEntries(BACKUP.filter((key) => copy && key in copy).map((key) => [key, copy[key]]));
    if (!Object.keys(changes).length) throw new Error('W pliku nie ma ustawień');
    if (!confirm('Zastąpić ustawienia monitora danymi z pliku?')) return;
    await api('config', changes);
    await loadConfig();
    say('Wczytano kopię');
  } finally {
    event.target.value = '';
  }
}));

$('#password-form').addEventListener('submit', safely(async (event) => {
  const form = event.target;
  const { old, password, repeat } = Object.fromEntries(new FormData(form));
  if (!open && !old) throw new Error('Wpisz obecne hasło');
  if (password !== repeat) throw new Error('Nowe hasła się różnią');
  await api('password', { old, password });
  form.reset();
  open = false;
  showAccess();
  say('Hasło zapisane');
}));

$('#password-remove').addEventListener('click', safely(async () => {
  const form = $('#password-form');
  const old = form.elements.old.value;
  if (!old) throw new Error('Wpisz obecne hasło');
  if (!confirm('Usunąć hasło? Każdy w sieci domowej będzie mógł zmieniać ustawienia.')) return;
  await api('password', { old, password: '' });
  form.reset();
  open = true;
  showAccess();
  say('Hasło usunięte');
}));

translatePage();

safely(async () => {
  const state = await api('state');
  open = state.open;
  if (state.logged) await showPanel();
  else showAuth(state.configured);
})();
