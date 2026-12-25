# OpenList

Android 9 ve üzeri için Türkçe, çevrimdışı ajanda. Hesap gerekmez. Uygulama internet izni istemez.

**[APK indir](https://github.com/kaansavukduran/openlist/releases/latest/download/OpenList.apk)** · [Tüm sürümler](https://github.com/kaansavukduran/openlist/releases) · [SHA-256](https://github.com/kaansavukduran/openlist/releases/latest/download/OpenList.apk.sha256)

İndirdiğin APK'yı aç ve Android'in kurulum adımlarını izle. Güncellemeleri mevcut uygulamanın üzerine kur. Uygulamayı kaldırmak verilerini ve otomatik yedeklerini siler.

## İlk görev

**+** düğmesine bas. “Her çarşamba saat 19.00'da spor yap, 30 Haziran'a kadar” yaz. Tarih ve saati kontrol et, ardından **Ekle**'ye dokun. **Metni koru** seçeneği yazdığın cümleyi aynen saklar. Algılama kurallıdır. Anlaşılmayan tarihleri elle seçebilirsin.

- **Bugün** ekranında güne dokun. Başlığa dokunarak farklı bir tarih seçebilirsin.
- **Yaklaşan** ekranında ay görünümünü kullan. Gelecek tekrarlar önizlemedir, sıradaki tekrar tamamlandığında yenisi etkinleşir.
- **Gelen kutusu** tarihsiz görevleri tutar.
- **Göz at** ile projelere, filtrelere, şablonlara, geçmişe, istatistiklere ve ayarlara ulaş. Alt proje adı için örneğin `Eğitim/Anatomi` yaz.
- Bir görevi sağa kaydırarak tamamla, sola kaydırarak yarına ertele. Çoklu seçim için basılı tut. Üç nokta menüsünde görünümü ve sıralamayı değiştir. Elle sıralamada satır tutamacını sürükle.
- Tekrar ayarlarında birden çok gün, aralık, bitiş tarihi veya tekrar sayısı seç. Varsayılan olarak tek gecikme görünür. **Biriktir** seçimi kaçırılan tekrarları sırayla önüne getirir. **Atla** uygulama açıldığında geçmiş tekrarları ilerletir.
- Saat seçtikten sonra **Hatırlatıcı** bölümünden bildirim ekle. Android bildirim ve tam saat izinleri kapalıysa bildirimler gösterilemeyebilir veya gecikebilir. Telefonun güç ayarları da zamanlamayı etkileyebilir.
- Ana ekran widget'ını Android widget menüsünden ekle. Hızlı ekleme için uygulama simgesine basılı tut.

## Veriler

Görevler ve dosya ekleri uygulamanın özel alanında saklanır. Veri aktarımı için **Göz at → Ayarlar → Yedeği dışa aktar** yolunu kullan. ZIP yedeği ekleri ve geçmişi içerir. ZIP ve CSV dosyaları şifresizdir. Geri yükleme mevcut listeyi değiştirir. CSV yalnızca tablo çıktısıdır. Otomatik yedekleme açıksa cihazda son 7 günlük kopya tutulur. Kilit seçeneği cihazın ekran kilidini kullanır.

## Derleme ve doğrulama

JDK 21, Android SDK Platform 35 ve Build Tools 35.0.0 gerekir. SDK yolunu `ANDROID_HOME` ile belirle. İlk derleme Gradle, Android bağımlılıkları ve Robolectric test ortamını indirir.

```sh
./gradlew testDebugUnitTest assembleRelease
```

Android 9 ve Android 14 üzerinde Robolectric testleri Türkçe hızlı eklemeyi, takvimi, küçük ekranı, tamamlamayı ve ZIP geri yüklemeyi çalıştırır. Test ekran görüntüleri `app/build/screens/` altına yazılır. Fiziksel cihazda çevrimdışı kurulum, yeniden başlatma sonrası alarm, bildirim izinleri, widget, uygulama kilidi, TalkBack ve mevcut sürümün üzerine güncelleme ayrıca kontrol edilmelidir.

İmzalama için repodan ayrı bir PKCS12 anahtarı kullan. Anahtar diğer adı `openlist`, anahtar ve depo parolaları aynı olmalı. Güncellemeler aynı anahtarla imzalanmalı.

```sh
export OPENLIST_KEY=/path/to/openlist.p12
read -rs -p "İmza parolası " OPENLIST_PASS
export OPENLIST_PASS
scripts/sign.sh
unset OPENLIST_PASS
python3 scripts/pages.py 1.0.1
```

Çıktılar `build/OpenList.apk`, SHA-256 dosyası ve `build/OpenList-Pages.zip` olur. GitHub Actions için imzalama sırları `OPENLIST_KEY_B64` ve `OPENLIST_PASS` adlarıyla tanımlanır. Yeni sürümde `versionCode` ve `versionName` artırılır ve karşılık gelen v etiketi yayımlanır.

## Cloudflare Pages

[Hazır Pages paketini](https://github.com/kaansavukduran/openlist/releases/latest/download/OpenList-Pages.zip) Cloudflare Workers & Pages bölümünde doğrudan yükleyebilirsin. Paket statiktir. Sayfa kökte açılır, doğrudan indirme yolu `/OpenList.apk` olur. Gerçek alan adı Cloudflare tarafından atanır.

Otomatik yayın için GitHub Actions sırlarına `CLOUDFLARE_ACCOUNT_ID` ve Pages düzenleme yetkili `CLOUDFLARE_API_TOKEN` eklenir. `PAGES_PROJECT` değişkeni verilmezse `openlist-apk` kullanılır. Bu adı yalnızca OpenList için ayır. **Actions → Cloudflare Pages → Run workflow** en son GitHub sürümünü dağıtır ve iki indirmeyi bayt bayt karşılaştırır.
