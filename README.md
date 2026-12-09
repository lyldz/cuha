<div align="center">

# 🎱 Çuha

**Kendi fizik motoru ve OpenGL ES 3.0 ile 3B çizilen, yukarıdan görünümlü native Android bilardo oyunu.**

[![Son sürüm](https://img.shields.io/github/v/release/lyldz/cuha?label=s%C3%BCr%C3%BCm)](https://github.com/lyldz/cuha/releases/latest)
[![CI](https://github.com/lyldz/cuha/actions/workflows/ci.yml/badge.svg)](https://github.com/lyldz/cuha/actions/workflows/ci.yml)
![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![OpenGL ES](https://img.shields.io/badge/OpenGL%20ES-3.0-5586A4?logo=opengl&logoColor=white)

</div>

## Genel Bakış

Çuha, telefonda falso, bant ve delik ağzı davranışını hissettiren bir 8-Top deneyimi isteyenler içindir. Yapay zekaya karşı, aynı telefonda iki kişi ya da tek başına antrenman olarak oynanır. Oyun yatay ekranda, tam ekran çalışır ve arayüzü Türkçedir.

Ağ bağlantısı yalnızca Ayarlar'dan güncelleme denetlerken ve güncelleme indirirken kullanılır.

### Ekran Görüntüleri

<!-- Ekran görüntüsü buraya eklenecek -->

## Özellikler

### Oyun modları

| Mod | Açıklama |
| --- | --- |
| **8-Top · Yapay Zekaya Karşı** | Kolay, Orta ve Zor seviyeleri |
| **8-Top · 2 Oyuncu** | Aynı telefonda sırayla oynama |
| **Serbest Antrenman & Fizik Laboratuvarı** | Topları sürükleyerek yerleştirme, geri alma (son 30 vuruş), son vuruşu tekrar izleme |

Antrenmandaki hazır dizilimler: Tam Açılış (15 top), Alt Falso (Draw), Üst Falso (Follow), Eğimli Kavis (Massé / Swerve) ve Bant Falsosu (English).

### 8-Top kuralları

- Açılışın geçerli olması için bir top cebe girmeli ya da en az dört hedef top banda değmelidir.
- Açılışta 8-Top beyaz top düşmeden cebe girerse masaya geri konur; faulle birlikte girerse oyun kaybedilir.
- Fauller: beyaz topun cebe düşmesi, hiçbir topa değmemek, yanlış topa ilk temas, top düşmeyen vuruşta temas sonrası banda değilmemesi.
- Faulde rakip beyaz topu elle yerleştirir; açılış faullerinde yerleştirme başlangıç çizgisinin gerisiyle sınırlıdır.
- Gruplar (düzler / çizgililer) açılıştan sonraki ilk geçerli sayıda belirlenir.
- 8-Top için delik seçimi (Call Pocket) vardır ve Ayarlar'dan kapatılabilir.

### Yapay zeka rakip

- Hayalet top yöntemiyle hedef ve delik seçer; yolu kapalı veya çok ince kesim isteyen atışları eler.
- Beyaz topun cebe düşme riskini hesaba katar; uygun delik atışı yoksa yasal temas atışına döner.
- Eldeki topu kendisi yerleştirir. Zorluk seviyesi nişan ve hız hatasının büyüklüğünü değiştirir.

### Fizik motoru

- Çuha üzerinde kayma, yuvarlanma ve dikey spin sönümlenmesi.
- Top–top çarpışmasında sürtünme kaynaklı sapma (throw), falsoya duyarlı bant sekmesi.
- Altı delik, delik boğazı duvarları ve silindirik delik çeneleri (jaw).
- Istaka vuruş noktası, ıstaka eğimi (en fazla 60°), squirt ve swerve.
- İki fizik profili:
  - **Simülasyon:** squirt, throw ve uç kayması (miscue) etkin.
  - **Rahat (Telafili):** squirt ve throw azaltılmış, vuruş noktası uç kaymayacak aralıkta sınırlanır.

### Kontroller ve arayüz

- Masaya dokunarak nişan alma ve **İnce** ayar tekerleği.
- İki vuruş biçimi: **İtiş** (geri çek, hızla ileri it) ve **Çek-Bırak**. Parmağı yana kaydırmak vuruşu iptal eder.
- Büyütülmüş vuruş noktası seçici ve uç kayması uyarısı.
- Banda yakın vuruşlarda ıstaka için en düşük eğim otomatik uygulanır.
- Üç nişan rehberi seviyesi: Tam, Klasik, Pro.
- Solak düzeni ve canlı açı / hız / falso telemetrisi.

### Görsel, ses ve dokunsal geri bildirim

- Üç masa teması: Klasik Yeşil & Maun, Turnuva Mavisi & Ceviz, Koyu Bordo & Abanoz.
- Üç masa ölçeği: 7 ft, 8 ft, 9 ft.
- Top, çuha ve ahşap dokuları ile ses efektleri çalışma anında kodla üretilir.
- Üç lambalı aydınlatma, gölgeler ve titreşim geri bildirimi.

## Teknoloji Yığını ve Mimari

| Alan | Kullanılan |
| --- | --- |
| Dil | Kotlin 2.0.21 (JVM hedefi 17) |
| Arayüz | Jetpack Compose (BOM 2024.06.00), Material 3 |
| 3B çizim | OpenGL ES 3.0, GLSL ES shader'ları, `GLSurfaceView` |
| Ayar saklama | Jetpack DataStore (Preferences) |
| Derleme | Gradle 8.14.3, Android Gradle Plugin 8.7.3 |
| Test | JUnit 4, Robolectric |
| CI/CD | GitHub Actions |

```mermaid
flowchart TD
    UI["Compose arayüzü<br/>GameScreen, menü ve ayarlar"] --> VM["GameViewModel"]
    UI --> GL["BilliardsGLView"]
    VM --> CTRL["BilliardsWorldController<br/>oyun döngüsü ve durum"]
    VM --> STORE["SettingsStore<br/>DataStore"]
    VM --> UPD["Updater"]
    UPD --> GH["GitHub Releases API"]
    GL -->|dokunma| CTRL
    GL --> REN["BilliardsRenderer<br/>OpenGL ES 3.0"]
    REN -->|kare adımı ve durum okuma| CTRL
    CTRL --> PHY["physics<br/>vuruş, çuha, çarpışma, yörünge"]
    CTRL --> RULES["rules<br/>8-Top, yapay zeka, antrenman"]
    CTRL --> FX["audio<br/>ses ve titreşim"]
```

```text
cuha/
├── app/
│   ├── build.gradle.kts          # Sürüm numarası, SDK ayarları, imzalama
│   └── src/
│       ├── main/
│       │   ├── assets/shaders/   # Top, masa, gölge ve katman shader'ları
│       │   ├── java/com/lyldz/cuha/
│       │   │   ├── audio/        # Ses sentezi ve titreşim
│       │   │   ├── core/         # Sürüm karşılaştırma
│       │   │   ├── data/         # Ayarlar ve güncelleyici
│       │   │   ├── physics/      # Fizik motoru
│       │   │   ├── render/       # 3B sahne, kamera, oyun döngüsü
│       │   │   ├── rules/        # Kurallar, yapay zeka, antrenman
│       │   │   └── ui/           # Compose ekranları ve kontroller
│       │   └── res/              # Metinler, ikon, tema
│       └── test/                 # Birim testleri
├── gradle/libs.versions.toml     # Bağımlılık sürümleri
└── .github/workflows/            # ci.yml, release.yml
```

## Kurulum

### Hazır APK ile

Gereken: Android 8.0 (API 26) veya üstü ve OpenGL ES 3.0 destekli bir cihaz.

1. [Son sürüm sayfasından](https://github.com/lyldz/cuha/releases/latest) `app-release.apk` dosyasını indirin.
2. İsterseniz `app-release.apk.sha256` dosyasını da aynı klasöre indirip bütünlüğü doğrulayın:

   ```bash
   sha256sum -c app-release.apk.sha256
   ```

3. APK'yı cihazda açın. Android isterse bu kaynaktan uygulama yüklemeye izin verin.

### Kaynaktan derleme

**Önkoşullar**

- JDK 17
- Android SDK, Platform 35 (SDK yolu `ANDROID_HOME` ya da `local.properties` ile)
- Gradle ayrıca kurulmaz; depodaki wrapper 8.14.3 sürümünü indirir.

Depoda yalnızca `gradlew` betiği vardır (`gradlew.bat` yoktur); aşağıdaki komutlar Linux ve macOS içindir.

```bash
git clone https://github.com/lyldz/cuha.git
cd cuha
./gradlew assembleDebug
```

APK `app/build/outputs/apk/debug/app-debug.apk` yolunda oluşur. USB hata ayıklaması açık bir cihaza doğrudan kurmak için:

```bash
./gradlew installDebug
```

### Test ve kalite denetimi

```bash
./gradlew testDebugUnitTest   # Birim testleri
./gradlew lintDebug           # Android lint

# Shader doğrulaması (glslang-tools gerekir)
for f in app/src/main/assets/shaders/*.{vert,frag}; do glslangValidator "$f"; done
```

Testler fizik davranışlarını (stun, draw, follow, swerve, bant falsosu, açılış), 8-Top kurallarını, yapay zekayı, kamera ve masa geometrisini ve sürüm karşılaştırmayı kapsar.

### İmzalı release derlemesi

```bash
./gradlew assembleRelease
```

Release derlemesinde kod küçültme ve kaynak ayıklama açıktır. İmzalama aşağıdaki ortam değişkenleriyle yapılır; `KEYSTORE_FILE` tanımlı değilse APK imzasız üretilir.

| Değişken | Zorunlu mu? | Açıklama | Örnek Değer |
| --- | --- | --- | --- |
| `KEYSTORE_FILE` | İmzalı derleme için | Anahtar deposu dosyasının yolu | `/path/to/release.jks` |
| `KEYSTORE_PASSWORD` | İmzalı derleme için | Anahtar deposu parolası | `your-keystore-password` |
| `KEY_ALIAS` | İmzalı derleme için | Anahtar takma adı | `your-key-alias` |
| `KEY_PASSWORD` | İmzalı derleme için | Anahtar parolası | `your-key-password` |

Anahtar dosyalarını ve parolaları depoya eklemeyin.

### Yayınlama (GitHub Actions)

- **CI:** `main` dalına push ve pull request'lerde shader doğrulaması, birim testleri, lint, debug ve release derlemesi çalışır.
- **Release:** `v*` biçimindeki bir etiket gönderildiğinde testler çalışır, release APK derlenir ve SHA-256 dosyasıyla birlikte GitHub Release'e yüklenir. İmzalama için `KEYSTORE_B64` (anahtar deposunun base64 hâli), `KEYSTORE_PASSWORD`, `KEY_ALIAS` ve `KEY_PASSWORD` depo sırları kullanılır.

Sürüm numarası tek yerden, `app/build.gradle.kts` içindeki `appVersion` değerinden yönetilir.

## Kullanım ve Yapılandırma

### Bir vuruş yapmak

1. Açılan menüden oyun modunu seçin.
2. Masaya dokunup sürükleyerek nişan alın; gerekirse **İnce** tekerleğiyle açıyı düzeltin.
3. Falso için beyaz top düğmesinden vuruş noktasını, **Eğim** kontrolünden ıstaka açısını ayarlayın.
4. Vuruş kanalını kullanın:
   - **İtiş:** aşağı çekin, ardından hızla yukarı itin. Vuruş hızını itiş hızınız belirler.
   - **Çek-Bırak:** aşağı çekip bırakın. Vuruş gücünü çekme mesafesi belirler.

Eldeki topta beyaz topu sürükleyip yerleştirin. 8-Top sırası geldiğinde (delik seçimi açıksa) vurmadan önce bir deliğe dokunun.

### Ayarlar

| Ayar | Seçenekler | Varsayılan |
| --- | --- | --- |
| Masa Teması | Klasik Yeşil, Turnuva Mavisi, Koyu Bordo | Klasik Yeşil |
| Masa Ölçeği | 7 ft, 8 ft, 9 ft | 7 ft |
| Fizik Profili | Simülasyon, Rahat | Simülasyon |
| Vuruş Kontrolü | İtiş, Çek-Bırak | İtiş |
| İtiş Hassasiyeti | Düşük, Orta, Yüksek | Orta |
| Nişan Rehberi | Tam, Klasik, Pro | Klasik |
| 8-Topta Delik Seçimi | Açık / Kapalı | Açık |
| Solak Düzeni | Açık / Kapalı | Kapalı |
| Canlı Telemetri | Açık / Kapalı | Açık |
| Ses Efektleri | Açık / Kapalı | Açık |
| Dokunsal Titreşim | Açık / Kapalı | Açık |

> **Not:** Masa ölçeğini değiştirmek süren oyunu sıfırlar.

### Uygulama içi güncelleme

**Ayarlar → Güncelleme Denetle**, GitHub'daki son sürümü kontrol eder. Yeni sürüm varsa **İndir ve Kur** APK'yı indirip Android kurulum ekranını açar.

### İzinler

| İzin | Amaç |
| --- | --- |
| `VIBRATE` | Dokunsal geri bildirim |
| `INTERNET` | Güncelleme denetimi ve indirme |
| `REQUEST_INSTALL_PACKAGES` | İndirilen güncellemeyi kurma |

## Lisans

Lisans belirtilmemiş. Depoda bir `LICENSE` dosyası bulunmuyor.
