# Sade Müzik: plan

**Amaç:** Reklamsız, hızlı, sade ve güzel arayüzlü MP3 çalar. Arka planda ve Bluetooth ile çalar, yeni müzik eklenince bildirir.

**Teknoloji:** Kotlin, Jetpack Compose, Media3 (ExoPlayer + MediaSessionService), WorkManager. Android 10+. İnternet izni yok.

## Kararlar
- Çalma sırası ekranda değil `PlaybackService` içinde durur. Ekran kapansa da müzik sürer.
- Sıra, şarkı ve konum diske yazılır. Sistem uygulamayı kapatsa bile kaldığı yerden devam eder, kulaklık tuşu da çalışır.
- Bozuk dosya uygulamayı durdurmaz, sonraki şarkıya geçilir.
- Yeni müzik: MediaStore değişince WorkManager uyanır (uygulama kapalıyken de).
- Albüm sekmesi yok, çünkü dosyaların çoğunda albüm/sanatçı etiketi yok.

## Aşamalar
1. İskelet, veri katmanı ve birim testleri
2. Çalma servisi
3. Arayüz: Şarkılar, Listeler, Sanatçılar, arama, tam ekran çalar, sıra, uyku zamanlayıcısı
4. Yeni müzik bildirimi
5. Telefonda test: arka plan, ekran kapalı, kaydırıp kapatma, medya tuşları, bozuk dosya, bildirim
6. İmzalı APK
