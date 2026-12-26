# Sade Müzik: Reklamsız Çevrimdışı Müzik Oynatıcı

Telefondaki MP3 ve diğer ses dosyalarını çalan, reklamsız ve internet izni olmayan bir Android müzik oynatıcı.
Kotlin ve Jetpack Compose ile yazıldı. Çalma işi Media3 (ExoPlayer) tarafından arka planda yapılıyor.

**APK indir:** [Releases](https://github.com/melihyunus/MP_APK/releases/latest) (Android 10 ve üzeri)

> Bu proje daha önce React Native/Expo ile yazılmıştı. O sürüm kendi kendine kapanıyordu. Uygulama baştan, doğrudan Android'in kendi araçlarıyla yeniden yazıldı.

## Özellikler

- **Arka planda çalma:** Ekran kapalıyken ve uygulama son kullanılanlardan kaydırılıp kapatılsa bile müzik devam eder.
- **Kulaklık desteği:** Bluetooth ve kablolu kulaklık tuşlarıyla oynat, duraklat ve şarkı değiştir. Kulaklık bağlantısı kesilince müzik otomatik durur.
- **Kaldığı yerden devam:** Çalma sırası, şarkı ve saniye diske yazılır. Sistem uygulamayı kapatsa bile kulaklık tuşuna basınca aynı yerden devam eder.
- **Yeni müzik bildirimi:** Telefona yeni şarkı eklenince bildirim gelir. Uygulama kapalıyken de çalışır.
- **Kütüphane:** Şarkılar, son eklenenler, sanatçılar, çalma listeleri, favoriler. Sıralama, Türkçe karakterlere duyarlı arama, hızlı kaydırma çubuğu.
- **Etiket temizleme:** "y2mate", "Official Video", "_192kbps" gibi indirme kalıntılarını şarkı adından temizler. Bozuk ("???") etiketlerde dosya adını kullanır.
- **Çalma sırası:** Sıradaki olarak çal, sıraya ekle, sıradan çıkar, karıştır, tekrarla.
- **Uyku zamanlayıcısı:** Belirli bir süre sonra ya da şarkı bitince sesi yavaşça kısarak durdurur.
- **Hata kaydı:** Çökmeler, çalınamayan dosyalar ve sistemin uygulamayı beklenmedik şekilde kapatması bir günlüğe yazılır. Günlük uygulamanın içinden paylaşılabilir.
- **Sağlamlık:** Bozuk bir dosya uygulamayı durdurmaz, sonraki şarkıya geçilir.
- Açık ve koyu tema, Türkçe ve İngilizce arayüz.

## Teknolojiler

| Alan | Kullanılan |
|---|---|
| Dil | Kotlin |
| Arayüz | Jetpack Compose, Material 3 |
| Çalma | AndroidX Media3: ExoPlayer, MediaSessionService, MediaController |
| Arka plan işleri | WorkManager (MediaStore değişikliğini dinleyen içerik tetikleyicisi) |
| Veri | MediaStore, AtomicFile ile JSON kayıt, SharedPreferences |
| Hata takibi | Yakalanmamış hata yakalayıcı + ApplicationExitInfo |
| Test | JUnit birim testleri (etiket temizleme, arama, sıralama, karıştırma sırası, liste kaydı) |

## Proje yapısı

```
app/src/main/java/com/sademuzik/player/
├── data/       Kütüphane taraması, şarkı modeli, listeler, kayıt, kapak resimleri, hata günlüğü
├── playback/   Çalma servisi, kontrolcü, özel karıştırma sırası, uyku zamanlayıcısı
├── notify/     Yeni müzik bildirimi (WorkManager)
└── ui/         Compose ekranları: liste, oynatıcı, alt sayfalar, tema
```

## Derleme

Android SDK (platform 37) ve JDK 17 gerekir.

```bash
./gradlew assembleDebug          # hata ayıklama APK'sı
./gradlew testDebugUnitTest      # birim testleri
./gradlew assembleRelease        # küçültülmüş sürüm APK'sı
```

Sürüm APK'sını kendi anahtarınla imzalamak için proje köküne bir `keystore.properties` dosyası koy
(`storeFile`, `storePassword`, `keyAlias`). Dosya yoksa sürüm, hata ayıklama anahtarıyla imzalanır.

## İzinler

Sadece müzik dosyalarını okuma, bildirim gösterme ve arka planda çalma izinleri istenir. **İnternet izni yoktur**, uygulama hiçbir veri göndermez.
