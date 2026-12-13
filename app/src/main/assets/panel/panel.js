'use strict';
// Wszystkie teksty z monitora i Home Assistanta wstawiamy przez textContent, nigdy jako HTML
const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];
const SECTIONS = { status: 'Stan', storage: 'Pamięć na pliki', memory: 'Pamięć RAM',
  app: 'Aplikacja i monitor', permissions: 'Zgody', screen: 'Ekran i pasek nawigacji' };
let config = null;
let entities = null;
let selection = {};
let configured = true;
let open = false;
let timer = 0;

function element(tag, text, parent) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (parent) parent.appendChild(node);
  return node;
}

function say(text, error) {
  const box = $('#message');
  box.textContent = text;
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
  $('#auth-title').textContent = configured ? 'Logowanie' : 'Ustaw hasło panelu';
  $('#auth-send').textContent = configured ? 'Zaloguj' : 'Ustaw hasło';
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
  $('#password-send').textContent = open ? 'Ustaw hasło' : 'Zmień hasło';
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
      input.placeholder = config[input.name + '_set'] ? 'zapisane – puste zostawia bez zmian' : 'brak';
    } else input.value = value;
    if (input.type === 'range') input.parentNode.querySelector('output').textContent = value;
  }
  fillChoices('theme', config.themes);
  fillChoices('wallpaper_scene', config.scenes);
  fillChoices('wallpaper_mode', [{ key: 'scene', title: 'Scena' },
    ...(config.has_photo ? [{ key: 'photo', title: 'Własne zdjęcie' }] : [])]);
  for (const name of ['theme', 'wallpaper_mode', 'wallpaper_scene']) $(`[name=${name}]`).value = config[name];
  showPhoto();
  showPalette();
  $('#pairing').value = config.pairing_token || 'Kodu jeszcze nie ma. Włącz głośnik, zapisz i poczekaj na połączenie.';
  $('#launcher').textContent = config.launcher ? 'Teraz: MD Home jest włączony jako ekran startowy.'
    : 'Teraz: MD Home nie jest ekranem startowym.';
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
}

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
    node.title = title;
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
    await loadConfig();
    selection = keep;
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

$('#wallpaper-file').addEventListener('change', safely(async (event) => {
  const file = event.target.files[0];
  if (!file) return;
  try {
    const blob = await shrinkPhoto(file);
    let response;
    try {
      response = await fetch('/api/wallpaper', {
        method: 'POST', headers: { 'Content-Type': 'image/jpeg', 'X-MD-Home': '1' }, body: blob });
    } catch (error) {
      throw new Error('Monitor nie odpowiada');
    }
    const data = await response.json().catch(() => ({}));
    if (response.status === 401) showAuth(true);
    if (!response.ok) throw new Error(data.error || 'Błąd ' + response.status);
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
  'theme', 'accent', 'wallpaper_mode', 'wallpaper_scene', 'wallpaper_everywhere'];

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

safely(async () => {
  const state = await api('state');
  open = state.open;
  if (state.logged) await showPanel();
  else showAuth(state.configured);
})();
