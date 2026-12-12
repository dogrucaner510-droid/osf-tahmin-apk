#!/usr/bin/env bash
# Emülatörde uygulamayı açar, ekranlar arasında gezer ve ekran görüntüsü alır.
set -x
OUT=screenshots; mkdir -p $OUT
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; }
# Metni içeren ilk öğenin ortasına dokunur
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb pull /sdcard/ui.xml ui.xml >/dev/null
  python3 - "$1" <<'PY'
import re, sys, subprocess
t = sys.argv[1]; x = open('ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', x):
    n = m.group(0)
    if f'text="{t}"' in n or (t in n and 'text="' in n and re.search(r'text="[^"]*' + re.escape(t), n)):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            subprocess.run(['adb', 'shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2)])
            print('tapped', t); sys.exit(0)
print('not found', t); sys.exit(1)
PY
}
adb shell settings put system system_locales tr-TR || true
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am start -n com.osf.tahmin/.MainActivity
shot 1-ay-listesi 8
tap_text "Aralık 2026"
shot 2-ay-ozeti 6
adb shell input swipe 540 1700 540 600 400
shot 3-gunler 3
tap_text "11"
shot 4-gun-detay-toplam 4
tap_text "Toroslar"
shot 5-gun-detay-toroslar 3
adb shell input swipe 540 1700 540 700 400
shot 6-saatlik-tablo 3
adb shell input keyevent KEYCODE_BACK
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell input keyevent KEYCODE_BACK
sleep 1
adb shell am start -n com.osf.tahmin/.MainActivity
sleep 3
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb pull /sdcard/ui.xml ui.xml >/dev/null
python3 - <<'PY'
import re, subprocess
x = open('ui.xml', encoding='utf-8').read()
for n in re.findall(r'<node [^>]*>', x):
    if 'content-desc="Ayarlar"' in n:
        b = list(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()))
        subprocess.run(['adb','shell','input','tap',str((b[0]+b[2])//2),str((b[1]+b[3])//2)]); break
PY
shot 7-ayarlar 3
ls -la $OUT
