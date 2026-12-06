import {
  TYPES, VALUE_RANGES, RANGES, rangeStart, normalizeBaseUrl, buildRecordsQuery, sessionNeedsRefresh,
  formatValue, formatTime, sourceLabel, summarize, isSafePhotoPath, fetchAllPages, CONTEXT_LABELS, contextLabel,
  validateManualRecord, buildManualRecordPayload,
} from './lib.js';
import { renderChart } from './chart.js';
import { initBatch, toLocalInput, fromLocalInput } from './batch.js';
import { toRows, toCsv, buildXlsx, exportFileName, EXPORT_HEADER } from './export.js';

const CONFIG_KEY = 'ht.config'; // { url, key }：只存在這個瀏覽器
const SESSION_KEY = 'ht.session'; // sessionStorage：關掉分頁就登出
const SVG_NS = 'http://www.w3.org/2000/svg';
const TYPE_ICONS = { WEIGHT: 'scale', BODY_FAT: 'percent', BLOOD_GLUCOSE: 'droplet', BLOOD_PRESSURE: 'heart-pulse' };

const $ = (id) => document.getElementById(id);
const show = (id, on) => { $(id).hidden = !on; };
const setMsg = (id, text, isErr = false) => {
  const el = $(id);
  el.textContent = text;
  el.classList.toggle('err', isErr);
};

function makeIcon(name, size = 15) {
  const svg = document.createElementNS(SVG_NS, 'svg');
  svg.setAttribute('class', 'ic');
  svg.setAttribute('width', String(size));
  svg.setAttribute('height', String(size));
  svg.setAttribute('aria-hidden', 'true');
  const use = document.createElementNS(SVG_NS, 'use');
  use.setAttribute('href', `#i-${name}`);
  svg.append(use);
  return svg;
}

const state = {
  type: 'WEIGHT',
  range: '90',
  ctx: null,
  photoUrl: null,
  loadSeq: 0,
  photoSeq: 0,
  editing: null,
  confirmDelete: false,
};
const MAX_EXPORT_PAGES = 50; // 5 萬筆；超過就明確告知並取消匯出

const loadConfig = () => {
  try { return JSON.parse(localStorage.getItem(CONFIG_KEY)); } catch { return null; }
};
const loadSession = () => {
  try { return JSON.parse(sessionStorage.getItem(SESSION_KEY)); } catch { return null; }
};
const saveSession = (s) => (s ? sessionStorage.setItem(SESSION_KEY, JSON.stringify(s)) : sessionStorage.removeItem(SESSION_KEY));

class ApiError extends Error {
  constructor(message, status) { super(message); this.status = status; }
}

function toSession(body) {
  return {
    accessToken: body.access_token,
    refreshToken: body.refresh_token,
    expiresAt: Date.now() + (body.expires_in ?? 3600) * 1000,
    email: body.user?.email ?? '',
  };
}

async function tokenRequest(grantType, payload) {
  const cfg = loadConfig();
  let resp;
  try {
    resp = await fetch(`${cfg.url}/auth/v1/token?grant_type=${grantType}`, {
      method: 'POST',
      headers: { apikey: cfg.key, 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
  } catch {
    throw new ApiError('無法連線，請檢查網路或連線設定', 0);
  }
  if (!resp.ok) {
    const expected = resp.status === 400 || resp.status === 401 || resp.status === 422;
    throw new ApiError(expected ? '帳號或密碼錯誤，或登入已失效' : `登入失敗（HTTP ${resp.status}）`, resp.status);
  }
  return toSession(await resp.json());
}

async function validSession() {
  let s = loadSession();
  if (!s) throw new ApiError('尚未登入', 401);
  if (sessionNeedsRefresh(s)) {
    try {
      s = await tokenRequest('refresh_token', { refresh_token: s.refreshToken });
      saveSession(s);
    } catch (e) {
      if (e.status === 400 || e.status === 401 || e.status === 422) saveSession(null);
      throw e;
    }
  }
  return s;
}

/** 帶登入憑證的請求；伺服器說過期（401）就續期後重試一次。 */
async function authed(path, init = {}, retried = false) {
  const cfg = loadConfig();
  const s = await validSession();
  let resp;
  try {
    resp = await fetch(`${cfg.url}${path}`, {
      ...init,
      headers: { apikey: cfg.key, Authorization: `Bearer ${s.accessToken}`, ...(init.headers ?? {}) },
    });
  } catch {
    throw new ApiError('無法連線到雲端，請檢查網路', 0);
  }
  if (resp.status === 401 && !retried) {
    saveSession({ ...s, expiresAt: 0 }); // 強制下一輪續期
    return authed(path, init, true);
  }
  if (resp.status === 401) { saveSession(null); throw new ApiError('登入已過期，請重新登入', 401); }
  if (resp.status === 403) throw new ApiError('沒有權限（請確認已執行 schema.sql 並用正確帳號登入）', 403);
  if (resp.status === 404) throw new ApiError('找不到資料表或照片（請確認已執行 schema.sql）', 404);
  if (!resp.ok) throw new ApiError(`伺服器錯誤（HTTP ${resp.status}）`, resp.status);
  return resp;
}

// ---------- 畫面切換 ----------
function route() {
  const cfg = loadConfig();
  const s = loadSession();
  show('setup', !cfg);
  show('login', !!cfg && !s);
  show('records', !!cfg && !!s);
  show('logout', !!s);
  if (cfg && s) loadRecords();
}

function buildTabs(containerId, items, current, onPick, iconMap = null) {
  const box = $(containerId);
  const buttons = items.map(([key, label]) => {
    const selected = key === current;
    const b = document.createElement('button');
    b.type = 'button';
    b.setAttribute('role', 'tab');
    b.setAttribute('aria-selected', String(selected));
    b.tabIndex = selected ? 0 : -1;
    if (iconMap?.[key]) b.append(makeIcon(iconMap[key], 15));
    const span = document.createElement('span');
    span.textContent = label;
    b.append(span);
    b.addEventListener('click', () => {
      b.scrollIntoView({ block: 'nearest', inline: 'nearest' });
      onPick(key);
    });
    b.addEventListener('keydown', (e) => {
      const idx = buttons.indexOf(b);
      let next = -1;
      if (e.key === 'ArrowRight') next = (idx + 1) % buttons.length;
      else if (e.key === 'ArrowLeft') next = (idx - 1 + buttons.length) % buttons.length;
      else if (e.key === 'Home') next = 0;
      else if (e.key === 'End') next = buttons.length - 1;
      if (next >= 0) {
        e.preventDefault();
        buttons[next].focus();
        buttons[next].scrollIntoView({ block: 'nearest', inline: 'nearest' });
      }
    });
    return b;
  });
  box.replaceChildren(...buttons);
}

function renderCtxTabs() {
  const box = $('ctx-tabs');
  box.hidden = state.type !== 'BLOOD_GLUCOSE';
  if (box.hidden) return;
  buildTabs('ctx-tabs', [[null, '全部情境'], ...Object.entries(CONTEXT_LABELS)], state.ctx, (k) => { state.ctx = k; renderCtxTabs(); loadRecords(); });
}

function renderTabs() {
  buildTabs(
    'type-tabs',
    Object.entries(TYPES).map(([k, v]) => [k, v.label]),
    state.type,
    (k) => { state.type = k; state.ctx = null; renderTabs(); loadRecords(); },
    TYPE_ICONS,
  );
  renderCtxTabs();
  buildTabs('range-tabs', RANGES.map((r) => [r.key, r.label]), state.range, (k) => { state.range = k; renderTabs(); loadRecords(); });
}

function renderSummary(records) {
  const box = $('summary');
  const s = summarize(records);
  if (!s) { box.replaceChildren(); return; }
  const t = TYPES[state.type];
  const cards = [];
  const item = (label, text, primary = false) => {
    const card = document.createElement('div');
    card.className = primary ? 'kpi-card kpi-primary' : 'kpi-card';
    const lbl = document.createElement('span');
    lbl.className = 'kpi-label';
    lbl.textContent = label;
    const val = document.createElement('b');
    val.className = 'kpi-val';
    val.textContent = text;
    card.append(lbl, val);
    cards.push(card);
  };
  item('最新', formatValue(s.latest), true);
  item('筆數', `${s.count} 筆`);
  if (state.type !== 'BLOOD_PRESSURE') {
    const f = (v) => `${v.toFixed(t.digits)} ${t.unit}`;
    item('平均', f(s.avg));
    item('最低', f(s.min));
    item('最高', f(s.max));
    if (s.count > 1) item('區間變化', `${s.change > 0 ? '+' : s.change < 0 ? '−' : ''}${Math.abs(s.change).toFixed(t.digits)} ${t.unit}`);
  } else if (s.diastolic) {
    // 血壓：收縮壓／舒張壓分別看平均與範圍（就醫時最常被問到）
    const sys = records.map((r) => r.value);
    const avgSys = sys.reduce((a, b) => a + b, 0) / sys.length;
    item('平均', `${Math.round(avgSys)}/${Math.round(s.diastolic.avg)} mmHg`);
    item('收縮壓範圍', `${Math.min(...sys)}–${Math.max(...sys)}`);
    item('舒張壓範圍', `${s.diastolic.min}–${s.diastolic.max}`);
  }
  box.replaceChildren(...cards);
}

function renderRows(records) {
  const tbody = $('rows');
  const rows = records.map((r) => {
    const tr = document.createElement('tr');
    const cell = (text, cls) => {
      const td = document.createElement('td');
      td.textContent = text;
      if (cls) td.className = cls;
      return td;
    };
    const badgeCell = (text, cls) => {
      const td = document.createElement('td');
      if (text) {
        const span = document.createElement('span');
        span.className = cls;
        span.textContent = text;
        td.append(span);
      }
      return td;
    };
    tr.append(
      cell(formatTime(r.measured_at)),
      cell(formatValue(r), 'val'),
      badgeCell(contextLabel(r.context), 'badge badge-ctx'),
      badgeCell(sourceLabel(r.source), 'badge'),
      cell(r.note ?? ''),
    );
    const photoTd = document.createElement('td');
    if (isSafePhotoPath(r.photo_object)) {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'btn-sm';
      b.append(makeIcon('camera', 14), document.createTextNode('查看'));
      b.addEventListener('click', () => openPhoto(r.photo_object));
      photoTd.append(b);
    }
    const actionTd = document.createElement('td');
    const editBtn = document.createElement('button');
    editBtn.type = 'button';
    editBtn.className = 'btn-sm';
    editBtn.append(makeIcon('pencil', 14), document.createTextNode('編輯'));
    editBtn.addEventListener('click', () => openRecordEditor(r));
    actionTd.append(editBtn);

    tr.append(photoTd, actionTd);
    return tr;
  });
  tbody.replaceChildren(...rows);
}

async function loadRecords() {
  const seq = ++state.loadSeq; // 快速切換分頁時，只採用最後一次請求的結果
  setMsg('list-msg', '載入中…');
  $('chart').classList.add('loading'); // 重新載入時保留上一張圖、降低透明度，不閃爍
  try {
    const q = buildRecordsQuery({ type: state.type, since: rangeStart(state.range) });
    const resp = await authed(`/rest/v1/health_records?${q}`);
    const all = await resp.json();
    if (seq !== state.loadSeq) return;
    const records = state.type === 'BLOOD_GLUCOSE' && state.ctx ? all.filter((r) => r.context === state.ctx) : all;
    renderSummary(records);
    renderRows(records);
    $('chart-title').textContent = records.length ? `${TYPES[state.type].label}趨勢（${TYPES[state.type].unit}）` : '';
    renderChart($('chart'), $('tooltip'), state.type, records);
    const who = loadSession()?.email;
    $('load-info').textContent = records.length
      ? `${who ? `帳號 ${who}　` : ''}已載入 ${records.length} 筆　更新於 ${new Date().toLocaleTimeString('zh-TW', { hour12: false })}`
      : '';
    setMsg('list-msg', records.length === 0 ? '這段期間沒有資料' : records.length >= PAGE ? `資料很多，只顯示最近 ${PAGE} 筆` : '');
  } catch (e) {
    if (seq !== state.loadSeq) return;
    // 離線（status 0）時保留畫面上原本的資料，只提示連不上；其他錯誤才清空，避免看到過期或錯誤的資料
    if (e.status !== 0) {
      renderSummary([]);
      renderRows([]);
      renderChart($('chart'), $('tooltip'), state.type, []);
    }
    // 憑證被清掉（續期失敗）或伺服器說未授權：回到登入畫面並說明原因
    if (e.status === 401 || !loadSession()) { route(); setMsg('login-msg', '登入已失效，請重新登入', true); return; }
    setMsg('list-msg', e.status === 0 ? `${e.message}（以下是上次載入的資料）` : e.message, true);
  } finally {
    if (seq === state.loadSeq) $('chart').classList.remove('loading');
  }
}

// ---------- 匯出 ----------
const PAGE = 1000;

/** 分頁抓完（Supabase 預設單次最多 1000 筆）。 */
function fetchAll(type, since) {
  return fetchAllPages(
    async (offset, limit) => {
      const q = buildRecordsQuery({ type, since, limit, offset });
      return (await authed(`/rest/v1/health_records?${q}`)).json();
    },
    { pageSize: PAGE, maxPages: MAX_EXPORT_PAGES },
  );
}

function download(bytesOrText, name, mime) {
  const url = URL.createObjectURL(new Blob([bytesOrText], { type: mime }));
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 10000);
}

async function doExport(format, scope) {
  setMsg('exp-msg', '匯出中…');
  try {
    const type = scope === 'all' ? null : state.type;
    const { rows: records, truncated } = await fetchAll(type, rangeStart(state.range));
    if (truncated) {
      // 寧可不給檔案，也不能給一份看起來完整、其實缺資料的檔案
      setMsg('exp-msg', `資料超過 ${MAX_EXPORT_PAGES * PAGE} 筆上限，為避免匯出不完整已取消。請縮小時間範圍或只匯出單一類型。`, true);
      return;
    }
    if (!records.length) { setMsg('exp-msg', '這段期間沒有資料可匯出'); return; }
    const rows = toRows(records);
    const label = `${scope === 'all' ? '全部' : TYPES[state.type].label}_${state.range === 'all' ? '全部期間' : `${state.range}天`}`;
    if (format === 'csv') download(toCsv(rows), exportFileName(label, 'csv'), 'text/csv;charset=utf-8');
    else download(buildXlsx([EXPORT_HEADER, ...rows]), exportFileName(label, 'xlsx'), 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet');
    setMsg('exp-msg', `已匯出 ${records.length} 筆`);
  } catch (e) {
    setMsg('exp-msg', e.message, true);
  }
}

// ---------- Dialog 共用 light-dismiss 備援 ----------
function enableLightDismissFallback(dialog) {
  if ('closedBy' in HTMLDialogElement.prototype) return;
  const outside = (e) => {
    const r = dialog.getBoundingClientRect();
    return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
  };
  let pressedOutside = false;
  dialog.addEventListener('pointerdown', (e) => { pressedOutside = outside(e); });
  dialog.addEventListener('pointerup', (e) => { if (pressedOutside && outside(e)) dialog.close(); });
}

// ---------- 照片 ----------
const photoModal = $('photo-modal');
enableLightDismissFallback(photoModal);

function cleanupPhoto() {
  state.photoSeq++; // 讓還在路上的照片請求失效
  if (state.photoUrl) URL.revokeObjectURL(state.photoUrl);
  state.photoUrl = null;
  $('photo-img').removeAttribute('src');
  show('photo-img', false);
  photoModal.returnValue = '';
}

function closePhoto() {
  if (photoModal.open) photoModal.close();
  else cleanupPhoto();
}

photoModal.addEventListener('close', cleanupPhoto);

async function openPhoto(path) {
  const seq = ++state.photoSeq;
  if (state.photoUrl) { URL.revokeObjectURL(state.photoUrl); state.photoUrl = null; }
  $('photo-img').removeAttribute('src');
  show('photo-img', false);
  if (!photoModal.open) photoModal.showModal();
  setMsg('photo-msg', '載入照片…');
  try {
    // 用登入憑證抓成 blob 再顯示：照片是私人 bucket，網址本身不含任何可分享的權限。
    const resp = await authed(`/storage/v1/object/authenticated/meter-photos/${path}`);
    const blob = await resp.blob();
    if (seq !== state.photoSeq || !photoModal.open) return; // 已關掉或已改開別張，丟掉這份結果
    state.photoUrl = URL.createObjectURL(blob);
    $('photo-img').src = state.photoUrl;
    show('photo-img', true);
    setMsg('photo-msg', '');
  } catch (e) {
    if (seq !== state.photoSeq) return;
    setMsg('photo-msg', e.status === 404 ? '照片不存在（可能只存在手機上，尚未上傳）' : e.message, true);
  }
}

// ---------- 手動新增／編輯／刪除紀錄 ----------
const recordModal = $('record-modal');
enableLightDismissFallback(recordModal);

function syncRecordFields() {
  const type = $('rec-type').value;
  const t = TYPES[type];
  const r = VALUE_RANGES[type];
  const isBP = type === 'BLOOD_PRESSURE';
  $('rec-val-label').textContent = isBP ? '收縮壓（mmHg）' : `數值（${t.unit}）`;
  const valInput = $('rec-val');
  valInput.min = String(r.min);
  valInput.max = String(r.max);
  valInput.step = String(r.step);
  valInput.inputMode = r.step < 1 ? 'decimal' : 'numeric';
  show('rec-val2-wrap', isBP);
  $('rec-val2').required = isBP;
  show('rec-ctx-wrap', type === 'BLOOD_GLUCOSE');
}

function resetDeleteConfirm() {
  state.confirmDelete = false;
  $('rec-delete').querySelector('span').textContent = '刪除';
}

function openRecordEditor(rec = null) {
  state.editing = rec;
  resetDeleteConfirm();
  $('record-modal-title').textContent = rec ? '編輯紀錄' : '新增紀錄';
  $('rec-type').value = rec ? rec.type : state.type;
  $('rec-type').disabled = !!rec;
  syncRecordFields();
  $('rec-val').value = rec ? String(rec.value) : '';
  $('rec-val2').value = rec?.value2 != null ? String(rec.value2) : '';
  $('rec-ctx').value = rec?.context ?? '';
  $('rec-time').value = toLocalInput(rec ? rec.measured_at : Date.now());
  $('rec-note').value = rec?.note ?? '';
  show('rec-delete', !!rec);
  setMsg('rec-msg', '');
  if (!recordModal.open) recordModal.showModal();
  $('rec-val').focus();
}

recordModal.addEventListener('close', () => {
  state.editing = null;
  resetDeleteConfirm();
  recordModal.returnValue = '';
});

$('rec-type').addEventListener('change', syncRecordFields);
$('rec-cancel').addEventListener('click', () => recordModal.close());
$('add-record').addEventListener('click', () => openRecordEditor(null));

$('record-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const type = $('rec-type').value;
  const value = $('rec-val').value === '' ? NaN : Number($('rec-val').value);
  const value2 = type === 'BLOOD_PRESSURE'
    ? ($('rec-val2').value === '' ? NaN : Number($('rec-val2').value))
    : null;
  const measuredAt = fromLocalInput($('rec-time').value);
  const context = type === 'BLOOD_GLUCOSE' ? ($('rec-ctx').value || null) : null;
  const note = $('rec-note').value;

  const err = validateManualRecord({ type, value, value2, measuredAt, context });
  if (err) { setMsg('rec-msg', err, true); return; }

  $('rec-save').disabled = true;
  $('rec-delete').disabled = true;
  setMsg('rec-msg', '儲存中…');
  try {
    const payload = buildManualRecordPayload({
      existing: state.editing,
      type,
      value,
      value2,
      measuredAt,
      context,
      note,
      id: state.editing ? state.editing.id : crypto.randomUUID(),
    });
    if (state.editing) {
      await authed(`/rest/v1/health_records?id=eq.${encodeURIComponent(state.editing.id)}`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json', Prefer: 'return=minimal' },
        body: JSON.stringify(payload),
      });
    } else {
      await authed('/rest/v1/health_records', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Prefer: 'return=minimal' },
        body: JSON.stringify(payload),
      });
      if (state.type !== type) { state.type = type; state.ctx = null; renderTabs(); }
    }
    recordModal.close();
    loadRecords();
  } catch (ex) {
    setMsg('rec-msg', ex.message, true);
  } finally {
    $('rec-save').disabled = false;
    $('rec-delete').disabled = false;
  }
});

$('rec-delete').addEventListener('click', async () => {
  if (!state.editing) return;
  if (!state.confirmDelete) {
    state.confirmDelete = true;
    $('rec-delete').querySelector('span').textContent = '確定刪除？';
    setMsg('rec-msg', '再按一次「確定刪除？」即可刪除這筆紀錄。', true);
    return;
  }
  $('rec-save').disabled = true;
  $('rec-delete').disabled = true;
  setMsg('rec-msg', '刪除中…');
  try {
    const now = Date.now();
    await authed(`/rest/v1/health_records?id=eq.${encodeURIComponent(state.editing.id)}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json', Prefer: 'return=minimal' },
      body: JSON.stringify({ deleted_at: now, updated_at: now }),
    });
    recordModal.close();
    loadRecords();
  } catch (ex) {
    resetDeleteConfirm();
    setMsg('rec-msg', ex.message, true);
  } finally {
    $('rec-save').disabled = false;
    $('rec-delete').disabled = false;
  }
});

// ---------- 事件 ----------
$('setup-form').addEventListener('submit', (e) => {
  e.preventDefault();
  try {
    const url = normalizeBaseUrl($('cfg-url').value, location.hostname);
    const key = $('cfg-key').value.trim();
    if (key.length < 20) throw new Error('金鑰看起來太短');
    if (key.split('.').length === 3) {
      // anon 與 service_role 都是 JWT；service_role 絕不能放在網頁，簡單檢查 payload 內的 role。
      try {
        const role = JSON.parse(atob(key.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))).role;
        if (role === 'service_role') throw new Error('這是 service_role 金鑰，絕對不能放在網頁，請改用 anon 金鑰');
      } catch (inner) {
        if (inner.message.includes('service_role')) throw inner;
      }
    }
    localStorage.setItem(CONFIG_KEY, JSON.stringify({ url, key }));
    $('cfg-key').value = '';
    setMsg('cfg-msg', '');
    route();
  } catch (err) {
    setMsg('cfg-msg', err.message, true);
  }
});

$('cfg-reset').addEventListener('click', () => {
  localStorage.removeItem(CONFIG_KEY);
  saveSession(null);
  route();
});

$('login-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  setMsg('login-msg', '登入中…');
  try {
    const s = await tokenRequest('password', { email: $('login-email').value.trim(), password: $('login-pass').value });
    saveSession(s);
    $('login-pass').value = '';
    setMsg('login-msg', '');
    route();
  } catch (err) {
    setMsg('login-msg', err.message, true);
  }
});

$('logout').addEventListener('click', () => {
  saveSession(null);
  closePhoto();
  if (recordModal.open) recordModal.close();
  route();
});
$('reload').addEventListener('click', loadRecords);
$('exp-csv').addEventListener('click', () => doExport('csv', 'current'));
$('exp-xlsx').addEventListener('click', () => doExport('xlsx', 'current'));
$('exp-all-csv').addEventListener('click', () => doExport('csv', 'all'));
$('exp-all-xlsx').addEventListener('click', () => doExport('xlsx', 'all'));

/** 登入憑證（JWT）裡的使用者 id；照片要放在 <user_id>/ 資料夾下。 */
async function currentUserId() {
  const s = await validSession();
  try {
    const payload = JSON.parse(atob(s.accessToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    if (typeof payload.sub === 'string') return payload.sub;
  } catch { /* 落到下面的錯誤 */ }
  throw new ApiError('無法取得使用者 id，請重新登入', 401);
}

initBatch({ authed, userId: currentUserId, onSaved: loadRecords });

renderTabs();
route();
