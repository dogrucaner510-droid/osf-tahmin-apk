/**
 * OSF Dağıtım Tahminleri - veri servisi (Google Apps Script web uygulaması)
 *
 * Drive'daki "DAĞITIM TAHMİNLERİ" klasöründe bulunan
 * "Dağıtım Tahminleri <AY> <YIL>.xlsx" dosyalarını okur ve
 * Android uygulamasının kullandığı JSON özetlerini döner.
 *
 * Uç noktalar (GET):
 *   ?action=months&key=...            -> ay listesi
 *   ?action=month&id=<fileId>&key=... -> bir ayın özeti (günlük + saatlik)
 *
 * Ayarlar (Proje Ayarları > Komut dosyası özellikleri):
 *   API_KEY   : Uygulamanın göndereceği şifre. Boşsa şifre istenmez.
 *   FOLDER_ID : DAĞITIM TAHMİNLERİ klasörünün kimliği (varsayılan aşağıda).
 */

var DEFAULT_FOLDER_ID = '1Pc95bOtyLojhjP6VxaF8ukDIynflKBNX';
var CACHE_SECONDS = 6 * 60 * 60;

var MONTHS = ['OCAK', 'ŞUBAT', 'MART', 'NİSAN', 'MAYIS', 'HAZİRAN',
  'TEMMUZ', 'AĞUSTOS', 'EYLÜL', 'EKİM', 'KASIM', 'ARALIK'];

// Ana sayfadaki sütunlar (0 tabanlı): A=0 Saat, B=1 Gün
var COL = {
  hour: 0, day: 1,
  bedasT: 2, bedasG: 3,
  ayedasT: 5, ayedasG: 6,
  torosT: 8, torosG: 9,
  lot: 19,          // T: GENEL TOPLAM (Lot)
  totalT: 20,       // U: Tahmini Tüketim (kWh)
  totalG: 21        // V: Gerçekleşen Tüketim (kWh)
};

function doGet(e) {
  var p = (e && e.parameter) || {};
  try {
    checkKey_(p.key);
    var data;
    if (p.action === 'months') {
      data = listMonths_();
    } else if (p.action === 'month' && p.id) {
      data = getMonth_(p.id, p.refresh === '1');
    } else {
      throw new Error('Geçersiz istek. action=months veya action=month&id=... kullanın.');
    }
    return json_({ ok: true, data: data });
  } catch (err) {
    return json_({ ok: false, error: String(err && err.message || err) });
  }
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function checkKey_(key) {
  var expected = PropertiesService.getScriptProperties().getProperty('API_KEY');
  if (expected && key !== expected) throw new Error('Yetkisiz: şifre hatalı.');
}

function folderId_() {
  return PropertiesService.getScriptProperties().getProperty('FOLDER_ID') || DEFAULT_FOLDER_ID;
}

/** Türkçe büyük harfe çevirir (i -> İ). */
function trUpper_(s) {
  return String(s).replace(/i/g, 'İ').replace(/ı/g, 'I').toUpperCase();
}

/** "Dağıtım Tahminleri ARALIK 2026.xlsx" -> {month: 12, year: 2026, label: "Aralık 2026"} */
function parseTitle_(name) {
  var m = /Da[ğg][ıi]t[ıi]m\s+Tahminleri\s+(\S+)\s+(\d{4})/i.exec(name);
  if (!m) return null;
  var idx = MONTHS.indexOf(trUpper_(m[1]));
  if (idx < 0) return null;
  var label = MONTHS[idx].charAt(0) + MONTHS[idx].slice(1).toLocaleLowerCase('tr') ;
  label = label.replace(/İ/g, 'i').replace(/I/g, 'ı');
  return { month: idx + 1, year: Number(m[2]), label: label + ' ' + m[2] };
}

/** Klasör ağacındaki tüm "Dağıtım Tahminleri" Excel dosyalarını bulur. */
function listMonths_() {
  var out = [];
  var stack = [DriveApp.getFolderById(folderId_())];
  while (stack.length) {
    var folder = stack.pop();
    var files = folder.getFiles();
    while (files.hasNext()) {
      var f = files.next();
      var info = parseTitle_(f.getName());
      if (!info) continue;
      out.push({
        id: f.getId(),
        name: f.getName(),
        label: info.label,
        year: info.year,
        month: info.month,
        updated: f.getLastUpdated().toISOString()
      });
    }
    var subs = folder.getFolders();
    while (subs.hasNext()) stack.push(subs.next());
  }
  out.sort(function (a, b) { return (b.year * 100 + b.month) - (a.year * 100 + a.month); });
  return out;
}

/** Bir ayın özetini döner; sonuç dosya değişene kadar önbellekte tutulur. */
function getMonth_(fileId, refresh) {
  var file = DriveApp.getFileById(fileId);
  var info = parseTitle_(file.getName());
  if (!info) throw new Error('Bu dosya bir Dağıtım Tahminleri dosyası değil.');
  var updated = file.getLastUpdated().getTime();
  var cacheKey = 'm_' + fileId + '_' + updated;
  var cache = CacheService.getScriptCache();
  if (!refresh) {
    var hit = cache.get(cacheKey);
    if (hit) return JSON.parse(hit);
  }
  var values = readValues_(file);
  var result = summarize(values);
  result.fileId = fileId;
  result.label = info.label;
  result.year = info.year;
  result.month = info.month;
  result.updated = new Date(updated).toISOString();
  var text = JSON.stringify(result);
  if (text.length < 95000) cache.put(cacheKey, text, CACHE_SECONDS);
  return result;
}

/**
 * Excel dosyasını geçici bir Google E-Tablosuna çevirir (formüller böylece
 * hesaplanır), ana sayfanın değerlerini okur ve geçici dosyayı siler.
 */
function readValues_(file) {
  var tmp = Drive.Files.create(
    { name: 'tmp-osf-' + file.getId(), mimeType: MimeType.GOOGLE_SHEETS },
    file.getBlob()
  );
  try {
    var ss = SpreadsheetApp.openById(tmp.id);
    SpreadsheetApp.flush();
    var sheet = findMainSheet_(ss);
    if (!sheet) throw new Error('"Tahmini Tüketim" sütunu olan sayfa bulunamadı.');
    return sheet.getRange(1, 1, sheet.getLastRow(), 23).getValues();
  } finally {
    DriveApp.getFileById(tmp.id).setTrashed(true);
  }
}

function findMainSheet_(ss) {
  var sheets = ss.getSheets();
  for (var i = 0; i < sheets.length; i++) {
    var sh = sheets[i];
    var lastCol = Math.min(sh.getLastColumn(), 40);
    if (lastCol < 22) continue;
    var header = sh.getRange(1, 1, 1, lastCol).getValues()[0].join('|');
    if (/Tahmini\s+Tüketim/i.test(header) && /^Saat/.test(String(sh.getRange(1, 1).getValue()))) {
      return sh;
    }
  }
  return null;
}

function num_(v) {
  if (v === '' || v === null || v === undefined) return 0;
  var n = typeof v === 'number' ? v : Number(String(v).replace(',', '.'));
  return isFinite(n) ? n : 0;
}

function r1_(n) { return Math.round(n * 10) / 10; }

/**
 * Ana sayfanın değer dizisinden (getValues çıktısı) özet üretir.
 * Saf fonksiyon: Drive'a erişmez, test edilebilir.
 */
function summarize(values) {
  var byDay = {};
  for (var i = 1; i < values.length; i++) {
    var row = values[i];
    var hour = String(row[COL.hour] || '').trim();
    var day = Number(row[COL.day]);
    if (!/^\d{2}-\d{2}$/.test(hour) || !(day >= 1 && day <= 31)) continue;
    var h = {
      hour: hour,
      f: [num_(row[COL.bedasT]), num_(row[COL.ayedasT]), num_(row[COL.torosT])],
      a: [num_(row[COL.bedasG]), num_(row[COL.ayedasG]), num_(row[COL.torosG])],
      ft: num_(row[COL.totalT]),
      at: num_(row[COL.totalG]),
      lot: num_(row[COL.lot])
    };
    (byDay[day] = byDay[day] || []).push(h);
  }

  var companies = ['Bedaş', 'Ayedaş', 'Toroslar'];
  var days = [];
  var sum = {
    forecastAll: 0, lotAll: 0,
    f: [0, 0, 0], a: [0, 0, 0], ft: 0, at: 0, comparableDays: 0
  };

  Object.keys(byDay).map(Number).sort(function (x, y) { return x - y; }).forEach(function (d) {
    var hours = byDay[d];
    var f = [0, 0, 0], a = [0, 0, 0], ft = 0, at = 0, lot = 0;
    hours.forEach(function (h) {
      for (var c = 0; c < 3; c++) { f[c] += h.f[c]; a[c] += h.a[c]; }
      ft += h.ft; at += h.at; lot += h.lot;
    });
    if (ft === 0) return; // tahmini girilmemiş gün
    var hasActual = at > 0;
    sum.forecastAll += ft;
    sum.lotAll += lot;
    if (hasActual) {
      sum.comparableDays++;
      for (var c = 0; c < 3; c++) { sum.f[c] += f[c]; sum.a[c] += a[c]; }
      sum.ft += ft; sum.at += at;
    }
    days.push({
      day: d,
      forecast: { bedas: r1_(f[0]), ayedas: r1_(f[1]), toroslar: r1_(f[2]), total: r1_(ft) },
      actual: hasActual ? { bedas: r1_(a[0]), ayedas: r1_(a[1]), toroslar: r1_(a[2]), total: r1_(at) } : null,
      diff: hasActual ? r1_(ft - at) : null,
      diffPct: hasActual ? r1_((ft - at) / at * 100) : null,
      lot: Math.round(lot),
      hours: hours.map(function (h) {
        return [h.hour, r1_(h.f[0]), r1_(h.a[0]), r1_(h.f[1]), r1_(h.a[1]), r1_(h.f[2]), r1_(h.a[2]), r1_(h.ft), r1_(h.at)];
      })
    });
  });

  function comp(i) {
    var f = sum.f[i], a = sum.a[i];
    return { name: companies[i], forecast: r1_(f), actual: r1_(a), diff: r1_(f - a), diffPct: a ? r1_((f - a) / a * 100) : null };
  }

  return {
    hourColumns: ['saat', 'bedasT', 'bedasG', 'ayedasT', 'ayedasG', 'torosT', 'torosG', 'toplamT', 'toplamG'],
    summary: {
      forecastAllDays: r1_(sum.forecastAll),
      lotAllDays: Math.round(sum.lotAll),
      forecastDays: days.length,
      comparableDays: sum.comparableDays,
      companies: [comp(0), comp(1), comp(2)],
      total: {
        forecast: r1_(sum.ft), actual: r1_(sum.at), diff: r1_(sum.ft - sum.at),
        diffPct: sum.at ? r1_((sum.ft - sum.at) / sum.at * 100) : null
      }
    },
    days: days
  };
}

/** Editörden elle çalıştırıp ilk izinleri vermek ve test etmek için. */
function testListMonths() {
  Logger.log(JSON.stringify(listMonths_(), null, 2));
}

function testLatestMonth() {
  var months = listMonths_();
  if (!months.length) throw new Error('Dosya bulunamadı.');
  var m = getMonth_(months[0].id, true);
  Logger.log(JSON.stringify(m.summary, null, 2));
}
