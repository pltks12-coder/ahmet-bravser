# Ahmet bravser / 0.3
Android 8+ (telefon ve tablet). Java, Android WebView, Storage Access Framework.
- İnternet tarayıcısı, normal web video oynatma, görünür HTML5 video adreslerini algılama.
- Kullanıcının kaydetmeye yetkili olduğu doğrudan video URL'leri için indirme; HLS/DASH, DRM ve oturum koruması aşılmaz.
- Klasör seçme, isteğe bağlı yerel PIN, seçilen klasördeki videoları izleme.
- Aynı anda üç indirme; sunucu byte-range ve sabit bir doğrulayıcı sağladığında 4/8/16 parçalı indirme. Destek yoksa tek bağlantı. İnternet ve sunucu hızı belirleyicidir.
- Uygulama işlemi açıkken kuyruk çalışır. İptal edilen indirme sıfırdan yeniden başlatılır; süreç kapandığında devam edeceği garanti edilmez.
- PIN uygulama arayüzünü kilitler, seçilen klasördeki dosyaları şifrelemez.
- APK oluşturma: GitHub Actions (Build APK). Debug imzası; Play Store yayını değildir.
