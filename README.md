# OSF Tahmin

Drive'daki "Dağıtım Tahminleri" Excel dosyalarının özetini (Bedaş, Ayedaş, Toroslar
tahmin / gerçekleşen / fark) telefonda gösteren Android uygulaması.

- `apps-script/`: Google Apps Script veri servisi (kurulum: `apps-script/KURULUM.md`)
- `app/`: Android uygulaması (Kotlin, Jetpack Compose)

## APK
Her `main` push'unda GitHub Actions APK'yı derler ve **Releases** sayfasına koyar.
Telefonda Releases'tan son `OSF-Tahmin-*.apk` dosyasını indirip kurun
("bilinmeyen kaynaklardan yükleme" izni gerekir).

Servis adresi ve şifre uygulamanın **Ayarlar** ekranından girilir. İsteğe bağlı olarak
repo secret'ları `OSF_SERVICE_URL` ve `OSF_SERVICE_KEY` tanımlanırsa APK'ya gömülür.

Not: `app/osf-release.jks` imza anahtarıdır; güncellemelerin eski sürümün üstüne
kurulabilmesi için değiştirilmemelidir. Repo özel kalmalıdır.
