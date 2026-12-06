// 純函式（不碰 DOM、不連網），方便用 node --test 測試。
export const TYPES = {
  WEIGHT: { label: '體重', unit: 'kg', digits: 1 },
  BODY_FAT: { label: '體脂率', unit: '%', digits: 1 },
  BLOOD_GLUCOSE: { label: '血糖', unit: 'mg/dL', digits: 0 },
  BLOOD_PRESSURE: { label: '血壓', unit: 'mmHg', digits: 0 },
};

export const VALUE_RANGES = {
  WEIGHT: { min: 20, max: 300, step: 0.1 },
  BODY_FAT: { min: 2, max: 70, step: 0.1 },
  BLOOD_GLUCOSE: { min: 20, max: 800, step: 1 },
  BLOOD_PRESSURE: { min: 50, max: 260, step: 1, min2: 30, max2: 160 },
};

export const SOURCE_LABELS = {
  MANUAL: '手動輸入',
  OCR: '拍照辨識',
  MIJIA: '米家畫面',
  IMPORT: '匯入',
  HEALTH_CONNECT: 'Health Connect',
};

export const CONTEXT_LABELS = { FASTING: '空腹', BEFORE_MEAL: '餐前', AFTER_MEAL: '餐後', BEDTIME: '睡前' };

export function contextLabel(code) {
  return CONTEXT_LABELS[code] ?? '';
}

export const RANGES = [
  { key: '30', label: '30 天', days: 30 },
  { key: '90', label: '90 天', days: 90 },
  { key: '365', label: '1 年', days: 365 },
  { key: 'all', label: '全部', days: null },
];

const DAY_MS = 86400000;

/** 起算時間（epoch 毫秒）；null 表示不限。 */
export function rangeStart(key, now = Date.now()) {
  const r = RANGES.find((x) => x.key === key);
  if (!r || r.days == null) return null;
  return now - r.days * DAY_MS;
}

/** 只接受 https://*.supabase.co（或在 localhost 開發時的 http://localhost）。回傳去掉結尾斜線的網址，不合法就丟錯。 */
export function normalizeBaseUrl(input, pageHost = '') {
  let u;
  try {
    u = new URL(String(input).trim());
  } catch {
    throw new Error('網址格式不對');
  }
  const isSupabase = u.protocol === 'https:' && /^[a-z0-9-]+\.supabase\.co$/i.test(u.hostname);
  const isLoopback = (h) => h === 'localhost' || h === '127.0.0.1';
  const isLocalDev = u.protocol === 'http:' && isLoopback(u.hostname) && isLoopback(pageHost);
  if (!isSupabase && !isLocalDev) throw new Error('只接受 https://<專案>.supabase.co 的網址');
  return u.origin;
}

/** 組 PostgREST 查詢字串。type 為 null 表示全部類型。 */
export function buildRecordsQuery({ type = null, since = null, limit = 1000, offset = 0 } = {}) {
  const p = new URLSearchParams();
  p.set('select', '*'); // 用 * 才不會在雲端還沒有 context 欄位時整個查詢失敗
  p.set('deleted_at', 'is.null');
  if (type) p.set('type', `eq.${type}`);
  if (since != null) p.set('measured_at', `gte.${Math.floor(since)}`);
  // 同一時間有多筆時再以 id 排序，offset 分頁才不會跨頁重複或漏筆
  p.set('order', 'measured_at.desc,id.desc');
  p.set('limit', String(limit));
  if (offset > 0) p.set('offset', String(offset));
  return p.toString();
}

export function sessionNeedsRefresh(session, now = Date.now(), marginMs = 60000) {
  return !session || session.expiresAt - marginMs <= now;
}

export function formatValue(r) {
  const t = TYPES[r.type];
  if (!t) return String(r.value);
  if (r.type === 'BLOOD_PRESSURE') return `${Math.round(r.value)}/${Math.round(r.value2 ?? 0)} ${t.unit}`;
  return `${Number(r.value).toFixed(t.digits)} ${t.unit}`;
}

const pad = (n) => String(n).padStart(2, '0');

/** 以台北時間顯示，不受瀏覽器所在時區影響。 */
export function formatTime(ms) {
  const d = new Date(ms + 8 * 3600000);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())} ${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())}`;
}

export function sourceLabel(source) {
  return SOURCE_LABELS[source] ?? source ?? '';
}

function diastolicStats(records) {
  const v = records.map((r) => r.value2).filter((x) => x != null);
  if (!v.length) return null;
  return { min: Math.min(...v), max: Math.max(...v), avg: v.reduce((a, b) => a + b, 0) / v.length };
}

/** 統計（單一數值類型）。沒有資料回傳 null。records 需為新到舊。 */
export function summarize(records) {
  if (!records.length) return null;
  const values = records.map((r) => r.value);
  const sum = values.reduce((a, b) => a + b, 0);
  return {
    count: records.length,
    latest: records[0],
    min: Math.min(...values),
    max: Math.max(...values),
    avg: sum / values.length,
    // 區間變化：最新一筆減最早一筆（records 新到舊）。只有一筆時為 0。
    change: records[0].value - records[records.length - 1].value,
    // 血壓：舒張壓（value2）的統計；沒有任何 value2 時為 null
    diastolic: diastolicStats(records),
  };
}

/** 照片物件路徑必須是「<uuid>/<uuid>.jpg」的形狀，避免被塞入奇怪路徑後拿去組網址。 */
/**
 * 分頁抓完所有資料。fetchPage(offset, limit) 回傳該頁的列。
 * 超過 maxPages 頁仍有資料就標示 truncated（呼叫端必須告知使用者，不能默默匯出不完整的檔案）。
 * 剛好滿 maxPages 頁且後面沒有資料時不算截斷（多探一筆確認）。
 */
export async function fetchAllPages(fetchPage, { pageSize = 1000, maxPages = 50 } = {}) {
  const rows = [];
  for (let page = 0; page < maxPages; page++) {
    const batch = await fetchPage(page * pageSize, pageSize);
    rows.push(...batch);
    if (batch.length < pageSize) return { rows, truncated: false };
  }
  const probe = await fetchPage(maxPages * pageSize, 1);
  return { rows, truncated: probe.length > 0 };
}

export function isSafePhotoPath(path) {
  return typeof path === 'string' && /^[0-9a-f-]{36}\/[0-9a-f-]{36}\.jpg$/i.test(path);
}

/** 檢查手動新增／編輯紀錄的欄位；回傳錯誤訊息或 null（與 schema.sql 限制一致）。 */
export function validateManualRecord({ type, value, value2 = null, measuredAt, context = null }, now = Date.now()) {
  const range = VALUE_RANGES[type];
  if (!range) return '不支援的量測類型';
  if (!Number.isFinite(value) || value < range.min || value > range.max) {
    return `${type === 'BLOOD_PRESSURE' ? '收縮壓' : '數值'}需在 ${range.min}–${range.max}`;
  }
  if (type === 'BLOOD_PRESSURE') {
    if (!Number.isFinite(value2) || value2 < range.min2 || value2 > range.max2) {
      return `舒張壓需在 ${range.min2}–${range.max2}`;
    }
    if (value2 >= value) return '舒張壓必須小於收縮壓';
  }
  if (!Number.isFinite(measuredAt)) return '測量時間不正確';
  if (measuredAt > now + 5 * 60000) return '測量時間不能在未來';
  if (type === 'BLOOD_GLUCOSE' && context && !Object.hasOwn(CONTEXT_LABELS, context)) {
    return '不支援的血糖情境';
  }
  return null;
}

/** 組裝手動新增（POST）或編輯（PATCH）送往 Supabase 的欄位物件。 */
export function buildManualRecordPayload({
  existing = null, type, value, value2 = null, measuredAt, context = null, note = '', id = '', now = Date.now(),
}) {
  const cleanNote = String(note ?? '').trim();
  const v2 = type === 'BLOOD_PRESSURE' ? value2 : null;
  if (existing) {
    const patch = { value, value2: v2, measured_at: measuredAt, note: cleanNote, updated_at: now };
    if (type === 'BLOOD_GLUCOSE' && (context || existing.context)) patch.context = context || null;
    return patch;
  }
  const rec = {
    id, type, value, value2: v2, measured_at: measuredAt, source: 'MANUAL', note: cleanNote, created_at: now, updated_at: now,
  };
  if (type === 'BLOOD_GLUCOSE' && context) rec.context = context;
  return rec;
}
