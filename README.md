<img src="docs/simge.png" width="96" alt="MyDay logosu">

# MyDay

Gününü planla, hatırlatıcılarını kur, ne kadarını yaptığını gör. İşin, dersin, sporun, alışverişin tek yerde; çevrimdışı çalışan, ücretsiz Android uygulaması.

<p>
  <img src="docs/bugun.png" width="230" alt="Bugün ekranı">
  <img src="docs/yeni-gorev.png" width="230" alt="Görev ekleme">
  <img src="docs/ertele.png" width="230" alt="Erteleme önizlemesi">
  <img src="docs/performans.png" width="230" alt="Performans haritası">
</p>

## Neler yapabilirsin?

- **Haftalık program kur.** Mesai, ders, spor gibi tekrar eden işleri bir kez ekle, istediğin günlere uygula. Günlük görev sınırı yok.
- **Tek seferlik görev ve hatırlatıcı ekle.** "Pazara git, 10:00" ya da "Faturayı öde, 18:30". Ne kadar önce haber vereceğini sen seç.
- **Kendi kategorilerini oluştur.** Adını ve neon rengini sen belirle.
- **Erteleyince planın kendini düzeltsin.** Sonraki görevler kayar, saati sabit olanlar (mesai gibi) yerinde kalır. Onaydan önce eski ve yeni saatleri görürsün, tek dokunuşla geri alırsın.
- **Bildirimden cevapla.** Görev bitince "Yaptın mı?" diye sorar: Yapıldı, Ertelendi, Pass.
- **Gelişimini izle.** 12 aylık renk haritası, haftalık ve aylık yüzdeler, seri, kategoriye göre süreler.
- **Önemli bir tarihe geri say.** Sınav, tatil, teslim tarihi.
- **Tek dokunuşla güncelle.** Yeni sürüm çıkınca uygulamada "Güncelle" düğmesi belirir.
- **Yedekle.** Tüm verin tek bir JSON dosyasında; istediğin zaman geri yükle.

## Kurulum

Android 8.0 veya üstü gerekir.

1. **[MyDay 2.1 APK'sını indir](https://github.com/Mur-47/MyDay/raw/main/indir/MyDay-2.1.apk)** bağlantısına telefonundan dokun.
2. Dosyaya dokun, sorulursa bu kaynaktan yüklemeye izin ver.
3. Uygulamayı aç, bildirim ve tam zamanlı alarm izinlerini ver.

## Gizlilik

Hesap yok, sunucu yok, verilerin telefonundan çıkmaz. İnternet yalnızca GitHub'daki yeni sürüme bakmak ve onu indirmek için kullanılır; hiçbir verin gönderilmez, uygulama internetsiz de çalışır. Takvim izni isteğe bağlıdır ve yalnızca okuma içindir; görevinle çakışan etkinlik varsa uyarır, takvimine asla yazmaz.

## Bilmen gerekenler

- Arayüz Türkçedir, saatler Türkiye saatine göredir.
- Gece yarısını aşan bir işi iki ayrı görev olarak ekle.

## Geliştirme

Kotlin, Jetpack Compose, Room, AlarmManager. JDK 17+ ve Android SDK 36 gerekir. Projeyi Android Studio ile aç ya da SDK yolunu `local.properties` dosyasına yaz (`sdk.dir=...`).

```bash
./gradlew :core:test :app:testDebugUnitTest   # testler
./gradlew :app:assembleDebug                  # APK
```

- `core`: erteleme, kaydırma, geri alma, istatistik ve alarm planı (saf Kotlin)
- `app`: arayüz, veritabanı, bildirimler

---

Geliştiren: [Mur-47](https://github.com/Mur-47)
