<img src="docs/simge.png" width="96" alt="MyDay logosu">

# MyDay

Haftalık programını günlük görevlere çeviren, erteleyince günün kalanını senin yerine kaydıran, tamamen çevrimdışı Android uygulaması.

**Geliştiren: Murat ([@Mur-47](https://github.com/Mur-47))**

<p>
  <img src="docs/bugun.png" width="240" alt="Bugün ekranı">
  <img src="docs/ertele.png" width="240" alt="Erteleme önizlemesi">
  <img src="docs/performans.png" width="240" alt="Performans haritası">
</p>

Görüntülerdeki görevler örnektir.

## Özellikler

- **Bugün:** ilerleme halkası, büyük görev kartları; Yapıldı, Ertelendi, Pass. Her seçim geri alınabilir.
- **Erteleme:** aynı günde sonraki görevler aynı süre kadar kayar; başka günde çakışanlar 5 dakika arayla ilerler. 23:00'ü aşan görev için yeni saat sorulur. Onaydan önce eski ve yeni saatler gösterilir, hepsi tek dokunuşla geri alınır.
- **Program:** her hafta tekrar eden, günde en fazla 2 görevlik program.
- **Bildirimler:** görevden 5 dakika önce hatırlatma, bitince "Yaptın mı?" sorusu.
- **Performans:** 12 aylık renk haritası, tamamlama yüzdeleri, seri, türe göre süreler.
- **Yedek:** tek JSON dosyasına yedekleme ve geri yükleme.

## Gizlilik

Hesap, sunucu ve internet izni yoktur. Takvim izni isteğe bağlıdır ve yalnızca okuma içindir; uygulama takvime yazamaz.

## Derleme

JDK 17 veya üstü ve Android SDK 36 gerekir. SDK yolunu `local.properties` dosyasına yaz (`sdk.dir=...`) ya da projeyi Android Studio ile aç.

```bash
./gradlew :core:test :app:testDebugUnitTest   # testler
./gradlew :app:assembleDebug                  # deneme APK'sı
./gradlew :app:assembleRelease                # keystore.properties varsa imzalı APK
```

`keystore.properties`: `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

Uygulama boş programla başlar. Kendi başlangıç programınla derlemek için `ozel/baslangic_programi.json` oluştur (`ozel/` klasörü git'e girmez):

```json
{"program": [{"gun": 1, "tur": "DGS", "ad": "Konu tekrarı", "baslangic": "09:00", "bitis": "10:30"}]}
```

`gun`: 1 pazartesi … 7 pazar. `tur`: `DGS`, `INGILIZCE`, `PROJE`, `GITAR`.

## Yapı

- `core`: erteleme, kaydırma, geri alma, istatistik ve alarm planı (saf Kotlin, birim testli)
- `app`: Jetpack Compose arayüzü, Room, AlarmManager
