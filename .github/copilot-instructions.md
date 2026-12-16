# GitHub Copilot Çalışma ve Kodlama Kuralları

Bu repodaki tüm issue çözümleri ve Pull Request (PR) değişiklikleri aşağıdaki kurallara kesin olarak uymalıdır.

## 1. Proje Özeti ve Mimari (Repoya Özel)
- **Proje Amacı:** Özel fizik motoru ve OpenGL ES 3.0 3B çizimiyle yapay zekaya karşı, 2 oyunculu ve serbest antrenman modları sunan native Android 8-Top bilardo oyunu.
- **Teknoloji Yığını:** Kotlin 2.0.21 + Jetpack Compose (Material 3) + OpenGL ES 3.0 / GLSL ES 3.0 (`GLSurfaceView`) + Jetpack DataStore Preferences 1.1.1 + Gradle / AGP 8.7.3 (JUnit 4, Robolectric 4.13, `glslangValidator`).
- **Mimari Desen:** Tek `app` modüllü MVVM + oyun döngüsü kontrolcüsü (`GameViewModel` + `BilliardsWorldController` + `BilliardsRenderer` + ayrıştırılmış `physics`, `rules`, `audio`, `data`, `ui` paketleri).
- **Kritik Dizinler:**
  - `app/src/main/java/com/lyldz/cuha/` — Ana kaynak kodlar (`physics/`, `rules/`, `render/`, `audio/`, `data/`, `core/`, `ui/`)
  - `app/src/main/assets/shaders/` — OpenGL ES 3.0 vertex ve fragment shader dosyaları (`.vert`, `.frag`)
  - `app/src/test/java/com/lyldz/cuha/` — JUnit 4 ve Robolectric birim test dosyaları
  - `.github/workflows/` — GitHub Actions shader doğrulama, CI ve sürüm iş akışları

## 2. Issue Sözleşmesi ve Kapsam Kuralları
Bu repodaki issue'lar standart bir teknik reçete formatıyla açılır. Kodlamaya başlamadan önce issue'nun tamamını oku ve şu kurallara uy:
1. **Planı Takip Et:** Issue içindeki **"Uygulama Planı"** adımlarını belirtilen dosya yolları üzerinde sırayla uygula.
2. **Sınırları İhlal Etme:** **"Dokunulmaması Gereken Alanlar"** bölümünde listelenen dosya, modül ve davranışlara kesinlikle dokunma.
3. **Gereksiz Refactor Yasağı:** İlgili issue kapsamı dışındaki dosyalarda kod temizliği, yeniden adlandırma, import sıralama veya formatlama değişikliği yapma; `git diff` yalnızca istenen değişikliği içermelidir.
4. **Belirsizlik Durumu:** Issue'daki bir dosya yolu veya sembol mevcut kod tabanıyla uyuşmuyorsa tahmini bir çözüm uydurma; PR veya issue yorumunda uyumsuzluğu açıkça raporla.

## 3. Kod Stili ve Dil Kuralları
- **Kod Dili:** Değişken, fonksiyon, sınıf, dosya adları ve teknik kod içi yorumlar **İngilizce** yazılır.
- **Kullanıcı Arayüzü (UI) Dili:** Uygulama içi metinler, hata mesajları ve kullanıcıya görünen etiketler **Türkçe** yazılır (aksi issue'da belirtilmedikçe). Mevcut metin kaynakları (`strings.xml`, `i18n` vb.) varsa sabit metin (hardcoded string) yazmak yerine bunları kullan.
- **Mevcut Desene Uyum:** Yeni bir mimari yaklaşım getirmek yerine dosyanın ve projenin mevcut adlandırma, durum yönetimi (state management) ve stil alışkanlıklarını koru.
- **Hata ve Uç Durum Yönetimi:** Boş veri, `null`, ağ kopması ve geçersiz kullanıcı girdisi gibi uç durumları sessizce yutma; güvenli varsayılanlarla veya anlamlı hata yakalama ile yönet.
- **Ölü Kod Bırakma:** Kullanılmayan import, yorum satırına alınmış eski kod bloğu veya geçici debug logları bırakma.

## 4. Bağımlılık ve Güvenlik Kuralları
- **Yeni Paket Yasağı:** Issue metninde açıkça onaylanmadıkça yeni harici kütüphane, SDK veya bağımlılık ekleme.
- **Gizli Bilgi Koruması:** API anahtarı, token, şifre, sunucu IP'si veya `.env` içeriğini asla koda gömme ve repoya ekleme.
- **Derleme Çıktıları:** Build artifaktlarını (`.apk`, `dist/`, `node_modules/`, `__pycache__/`, `.gradle/` vb.) commit etme.

## 5. Derleme, Lint ve Test Komutları
PR açmadan önce ilgili komutları çalıştır ve hatasız tamamlandığını doğrula (issue içinde özel bir **"Doğrulama Komutları"** bölümü varsa öncelik onundur):

```bash
# GLSL ES 3.0 shader doğrulaması (shader değişikliği varsa):
for f in app/src/main/assets/shaders/*.vert app/src/main/assets/shaders/*.frag; do glslangValidator "$f"; done

# Android / Gradle:
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## 6. Pull Request ve Raporlama Kuralları
- Değişiklikleri doğrudan `main` dalına değil, yeni bir branch üzerinden Pull Request olarak gönder.
- PR açıklamasını **Türkçe** yaz ve aşağıdaki şablonu kullan:
  - **Özet:** Yapılan değişikliğin 2-3 maddelik net özeti ve ilgili issue bağlantısı (`Closes #ISSUE_NO`).
  - **Değişen Dosyalar:** Dokunulan her dosyanın ve yapılan işlemin tek satırlık listesi.
  - **Kabul Kriterleri Kontrolü:** Issue'daki her kabul kriterinin karşılandığına dair kısa teyit.
  - **Doğrulama Çıktısı:** Çalıştırılan build/lint/test komutları ve sonuçları (ortam kısıtı nedeniyle çalıştırılamayan komut varsa açıkça belirt).
