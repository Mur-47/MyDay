#!/usr/bin/env bash
# Herkese açık sürümü derler ve indir/ klasörünü hazırlar. Kullanım: araclar/yayinla.sh "Yenilik 1" "Yenilik 2"
# Önce app/build.gradle.kts içindeki versionCode ve versionName artırılmalı. main'e gönderilince
# telefonlardaki uygulamalar yeni sürümü görür.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -f keystore.properties ] || { echo "İmza anahtarı (keystore.properties) gerekli: başka imzalı APK güncelleme olarak kurulamaz." >&2; exit 1; }
rm -f app/build/outputs/apk/release/*.apk
./gradlew --console=plain -Pgenel :core:test :app:testDebugUnitTest :app:assembleRelease
python3 - "$@" <<'PY'
import hashlib, json, pathlib, re, shutil, sys, zipfile
out = pathlib.Path("app/build/outputs/apk/release")
meta = json.loads((out / "output-metadata.json").read_text())["elements"][0]
apk = out / meta["outputFile"]
assert not [n for n in zipfile.ZipFile(apk).namelist() if "baslangic_programi" in n], "APK kişisel program içeriyor"
folder = pathlib.Path("indir"); folder.mkdir(exist_ok=True)
for old in folder.glob("*.apk"): old.unlink()
name = f"MyDay-{meta['versionName']}.apk"
shutil.copy(apk, folder / name)
(folder / "surum.json").write_text(json.dumps({
    "surumKodu": meta["versionCode"], "surum": meta["versionName"], "dosya": name,
    "sha256": hashlib.sha256(apk.read_bytes()).hexdigest(), "yenilikler": sys.argv[1:],
}, ensure_ascii=False, indent=2) + "\n")
readme = pathlib.Path("README.md"); text = readme.read_text()
text = re.sub(r"\[MyDay [^\]]*'?ı? ?indir \(APK\)\]\([^)]*\)", f"[MyDay {meta['versionName']} APK'sını indir](https://github.com/Mur-47/MyDay/raw/main/indir/{name})", text)
text = re.sub(r"\[MyDay \S+ APK'sını indir\]\([^)]*\)", f"[MyDay {meta['versionName']} APK'sını indir](https://github.com/Mur-47/MyDay/raw/main/indir/{name})", text)
assert name in text, "README'de indirme bağlantısı bulunamadı"
readme.write_text(text)
print("Hazır:", name)
PY
