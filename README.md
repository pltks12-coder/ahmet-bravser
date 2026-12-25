# Ahmet bravser / 0.4
Android 8+ (telefon ve tablet). Java, Android WebView, Storage Access Framework.
- Sade arayüz: adres çubuğu, yalnızca simge alt menüsü, web videosu tam ekran oynatma.
- Web sayfasında görünür HTML5 videoya 2 saniye basılı tutarak video menüsü; sayfanın açıkladığı doğrudan kaynak/kalite seçeneklerini gösterir. Sitede açıkça 20 aynı kaliteli video bulunduysa bunları kuyruğa ekler; daha azı varsa mevcut sayıyı, bilinmeyen çözünürlükte orijinal dosyaları gösterir. Açılan sayfalardaki kaynakları bellekte tutar; gizli ağ isteklerini, DRM veya site korumalarını aşmaz.
- Çoklu sekme: sekme sayısına sabit sınır konmaz; bellek tasarrufu için aktif sekme dahil en fazla 6 WebView yaşatılır, diğerleri yeniden açılır. Sekmelerin URL'leri saklanır.
- Klasör seçme, isteğe bağlı yerel PIN, seçilen klasördeki videoları izleme.
- Aynı anda üç indirme; sunucu byte-range ve sabit doğrulayıcı sağladığında 4/8/16 parçalı indirme. Destek yoksa tek bağlantı. İnternet ve sunucu hızı belirleyicidir.
- Yalnızca kaydetmeye yetkili doğrudan video URL'leri; HLS/DASH, DRM ve oturum koruması aşılmaz. Cross-origin iframe video içeriği erişilebilir değilse algılanmayabilir.
- Uygulama işlemi açıkken kuyruk çalışır. İptal edilen indirme sıfırdan yeniden başlatılır; süreç kapandığında devam edeceği garanti edilmez. PIN uygulama arayüzünü kilitler, klasördeki dosyaları şifrelemez.
- APK oluşturma: GitHub Actions (Build APK). Debug imzalı; cihazda fiziksel test yapılmadı.
