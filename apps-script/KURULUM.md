# Veri servisi kurulumu (yaklaşık 5 dakika)

Bu servis senin Google hesabında çalışır, Drive'daki
`OSF / 2026 / DAĞITIM TAHMİNLERİ` klasörünü okur ve telefondaki uygulamaya özet gönderir.

1. https://script.google.com adresine git, **Yeni proje**'ye tıkla. Adını `OSF Dağıtım Tahminleri` yap.
2. Soldaki **Proje Ayarları** (dişli) > **"appsscript.json" manifest dosyasını düzenleyicide göster** kutusunu işaretle.
3. **Düzenleyici**'ye dön:
   - `Code.gs` içeriğini tamamen sil, bu klasördeki `Code.gs` dosyasının içeriğini yapıştır.
   - `appsscript.json` içeriğini tamamen sil, bu klasördeki `appsscript.json` içeriğini yapıştır.
   - Kaydet (Ctrl+S).
4. **Proje Ayarları** > **Komut dosyası özellikleri** > **Komut dosyası özelliği ekle**:
   - Özellik: `API_KEY`, Değer: kendi belirleyeceğin bir şifre (ör. `osf-2026-xyz`). Uygulama bu şifreyi kullanacak.
5. Düzenleyicide üstteki fonksiyon listesinden `testLatestMonth` seç ve **Çalıştır**'a bas.
   Google izin isteyecek: hesabını seç > **Gelişmiş** > **güvenli olmayan sayfaya git** > **İzin ver**.
   (Uygulamayı Google doğrulamadığı için bu uyarı çıkar, kod senin hesabında çalışır.)
   Alttaki günlükte Bedaş, Ayedaş, Toroslar toplamlarını görmelisin.
6. Sağ üstte **Dağıt** > **Yeni dağıtım** > tür: **Web uygulaması**
   - Şu kullanıcı olarak yürüt: **Ben**
   - Erişimi olanlar: **Herkes**
   - **Dağıt**'a bas, çıkan **Web uygulaması URL'sini** kopyala (`https://script.google.com/macros/s/.../exec`).
7. Tarayıcıda dene: `<URL>?action=months&key=<şifren>` adresinde ay listesi JSON olarak görünmeli.

Bana **URL'yi** ve **şifreyi** gönder; uygulamaya gömeceğim.

Not: Yeni ayın dosyasını aynı klasör yapısına (`<NN>-<AY> <YIL>` klasörü içine
`Dağıtım Tahminleri <AY> <YIL>.xlsx` adıyla) koyduğunda uygulamada otomatik görünür.
Dosyayı güncellediğinde özet de yenilenir.
