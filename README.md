# Galaxy Watch Health Tracker

[English](#english) | [Türkçe](#türkçe)

---

## English

A real-time health monitoring Android application that transfers health data from Samsung Galaxy Watch 6 to a Galaxy A54 phone using Google Health Services API.

### Features

- ✅ **Real-time Heart Rate Monitoring** - Uses Google Health Services API (no partnership required)
- ⚡ **Efficient Data Transfer** - Batch data transfer using Wearable Data Layer API
- 💾 **Local Data Storage** - Room database with historical data and statistics
- 🔄 **Bidirectional Communication** - Start/stop measurements from either device
- 📊 **Statistics Dashboard** - View average, min, max values over 24 hours
- 🎨 **Modern UI** - Jetpack Compose for phone, Wear Compose for watch

### Screenshots

<p align="center">
  <img src="screenshots/watch-app.jpg" width="300" alt="Galaxy Watch App"/>
  <img src="screenshots/phone-app.png" width="300" alt="Phone App"/>
</p>

### Architecture

Multi-module Gradle project:
- **`:common`** - Shared data models and communication protocols
- **`:wear`** - Galaxy Watch application (Wear OS 3.0+)
- **`:mobile`** - Phone application (Android 10+)

### Technology Stack

- **Language:** Kotlin 1.9.22
- **UI Framework:** Jetpack Compose / Wear Compose
- **Health API:** Google Health Services API 1.0.0-rc01
- **Communication:** Wearable Data Layer API (MessageClient, DataClient)
- **Database:** Room 2.6.1
- **Min SDK:** API 29 (Watch), API 29 (Phone)
- **Target SDK:** API 34

### Current Capabilities

| Sensor | Status | API Used |
|--------|--------|----------|
| Heart Rate | ✅ Working | Google Health Services |
| SpO2 | ⚠️ Requires Samsung SDK | Samsung Privileged Health SDK |
| Skin Temperature | ⚠️ Requires Samsung SDK | Samsung Privileged Health SDK |

### Prerequisites

- Android Studio Giraffe or newer
- JDK 17
- Samsung Galaxy Watch 6 (Wear OS 3.0+) or compatible emulator
- Samsung Galaxy A54 or any Android 10+ phone
- Paired devices via Bluetooth

### Setup & Installation

1. **Clone the repository**
   ```bash
   git clone https://github.com/can61cebi/galaxy-watch-health-tracker.git
   cd galaxy-watch-health-tracker
   ```

2. **Open in Android Studio**
   - File → Open → Select project folder
   - Sync Gradle

3. **Enable Developer Mode on Watch**
   - Settings → About → Software → Tap version 5 times
   - Settings → Developer Options → Enable ADB debugging
   - Settings → Developer Options → Enable Wireless debugging

4. **Build and Install**
   ```bash
   # Clean build
   ./gradlew clean

   # Build both APKs
   ./gradlew :wear:assembleDebug :mobile:assembleDebug

   # Install to devices
   ./gradlew :wear:installDebug
   ./gradlew :mobile:installDebug
   ```

5. **Grant Permissions**
   - Watch: Body sensors, Activity recognition
   - Phone: Bluetooth connect, Notifications (Android 13+)

### Usage

1. Launch both applications
2. Ensure devices are paired via Bluetooth
3. Wait for "Connected" status on both devices
4. Press **START** on either device to begin monitoring
5. Real-time heart rate data will appear on both screens
6. Press **STOP** to end measurement session

### Data Flow

```
Watch (Sensor) → Health Services API → MessageClient/DataClient →
Phone (Receiver) → Room Database → UI Display
```

- **Single readings:** MessageClient with path `/health_data`
- **Batch transfer (10+ items):** MessageClient with path `/health_data_batch`
- **Large data (>100KB):** DataClient with DataMap

### Project Structure

```
galaxy-watch-health-tracker/
├── common/                    # Shared models
│   └── src/main/java/
│       └── models/
│           └── HealthData.kt
├── wear/                      # Watch app
│   └── src/main/java/
│       ├── MainActivity.kt
│       └── services/
│           ├── HealthServicesManager.kt
│           └── DataCommunicationService.kt
├── mobile/                    # Phone app
│   └── src/main/java/
│       ├── MainActivity.kt
│       ├── services/
│       │   └── DataReceiverService.kt
│       └── data/
│           ├── HealthDatabase.kt
│           └── HealthDataRepository.kt
├── screenshots/
└── CLAUDE.md                  # Development guide
```

### Known Limitations

- SpO2 and skin temperature require Samsung Privileged Health SDK
- No cloud sync (local data only)
- No user authentication system
- Requires paired devices (no standalone mode)

### Contributing

Contributions are welcome! Please feel free to submit a Pull Request.

### License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

### Author

**Can Çebi** ([@can61cebi](https://github.com/can61cebi))

### Acknowledgments

- Built with Google Health Services API
- Developed with Claude Code
- Inspired by the need for open-source health monitoring solutions

---

## Türkçe

Samsung Galaxy Watch 6'dan Galaxy A54 telefonuna Google Health Services API kullanarak gerçek zamanlı sağlık verisi aktaran bir Android uygulaması.

### Özellikler

- ✅ **Gerçek Zamanlı Kalp Hızı İzleme** - Google Health Services API kullanır (ortaklık gerektirmez)
- ⚡ **Verimli Veri Aktarımı** - Wearable Data Layer API ile toplu veri transferi
- 💾 **Yerel Veri Saklama** - Geçmiş veriler ve istatistiklerle Room veritabanı
- 🔄 **Çift Yönlü İletişim** - Her iki cihazdan da ölçüm başlatma/durdurma
- 📊 **İstatistik Paneli** - 24 saatlik ortalama, min, max değerleri görüntüleme
- 🎨 **Modern UI** - Telefon için Jetpack Compose, saat için Wear Compose

### Ekran Görüntüleri

<p align="center">
  <img src="screenshots/watch-app.jpg" width="300" alt="Galaxy Watch Uygulaması"/>
  <img src="screenshots/phone-app.png" width="300" alt="Telefon Uygulaması"/>
</p>

### Mimari

Çok modüllü Gradle projesi:
- **`:common`** - Paylaşılan veri modelleri ve iletişim protokolleri
- **`:wear`** - Galaxy Watch uygulaması (Wear OS 3.0+)
- **`:mobile`** - Telefon uygulaması (Android 10+)

### Teknoloji Yığını

- **Dil:** Kotlin 1.9.22
- **UI Framework:** Jetpack Compose / Wear Compose
- **Sağlık API'si:** Google Health Services API 1.0.0-rc01
- **İletişim:** Wearable Data Layer API (MessageClient, DataClient)
- **Veritabanı:** Room 2.6.1
- **Min SDK:** API 29 (Saat), API 29 (Telefon)
- **Target SDK:** API 34

### Mevcut Yetenekler

| Sensör | Durum | Kullanılan API |
|--------|-------|----------------|
| Kalp Hızı | ✅ Çalışıyor | Google Health Services |
| SpO2 | ⚠️ Samsung SDK Gerekiyor | Samsung Privileged Health SDK |
| Cilt Sıcaklığı | ⚠️ Samsung SDK Gerekiyor | Samsung Privileged Health SDK |

### Gereksinimler

- Android Studio Giraffe veya daha yeni
- JDK 17
- Samsung Galaxy Watch 6 (Wear OS 3.0+) veya uyumlu emülatör
- Samsung Galaxy A54 veya herhangi bir Android 10+ telefon
- Bluetooth ile eşleştirilmiş cihazlar

### Kurulum

1. **Depoyu klonlayın**
   ```bash
   git clone https://github.com/can61cebi/galaxy-watch-health-tracker.git
   cd galaxy-watch-health-tracker
   ```

2. **Android Studio'da açın**
   - File → Open → Proje klasörünü seçin
   - Gradle'ı senkronize edin

3. **Saatte Geliştirici Modunu Etkinleştirin**
   - Ayarlar → Hakkında → Yazılım → Sürüme 5 kez dokunun
   - Ayarlar → Geliştirici Seçenekleri → ADB hata ayıklamayı etkinleştirin
   - Ayarlar → Geliştirici Seçenekleri → Kablosuz hata ayıklamayı etkinleştirin

4. **Derleyin ve Kurun**
   ```bash
   # Temiz derleme
   ./gradlew clean

   # Her iki APK'yı derle
   ./gradlew :wear:assembleDebug :mobile:assembleDebug

   # Cihazlara kur
   ./gradlew :wear:installDebug
   ./gradlew :mobile:installDebug
   ```

5. **İzinleri Verin**
   - Saat: Vücut sensörleri, Aktivite tanıma
   - Telefon: Bluetooth bağlantısı, Bildirimler (Android 13+)

### Kullanım

1. Her iki uygulamayı başlatın
2. Cihazların Bluetooth ile eşleştirildiğinden emin olun
3. Her iki cihazda "Bağlı" durumunu bekleyin
4. İzlemeye başlamak için her iki cihazdan **BAŞLAT** düğmesine basın
5. Gerçek zamanlı kalp hızı verisi her iki ekranda görünecek
6. Ölçüm oturumunu sonlandırmak için **DURDUR**'a basın

### Veri Akışı

```
Saat (Sensör) → Health Services API → MessageClient/DataClient →
Telefon (Alıcı) → Room Veritabanı → UI Gösterimi
```

- **Tekil okumalar:** `/health_data` yolu ile MessageClient
- **Toplu aktarım (10+ öğe):** `/health_data_batch` yolu ile MessageClient
- **Büyük veri (>100KB):** DataMap ile DataClient

### Bilinen Kısıtlamalar

- SpO2 ve cilt sıcaklığı Samsung Privileged Health SDK gerektiriyor
- Bulut senkronizasyonu yok (sadece yerel veri)
- Kullanıcı kimlik doğrulama sistemi yok
- Eşleştirilmiş cihazlar gerekiyor (bağımsız mod yok)

### Katkıda Bulunma

Katkılarınızı bekliyoruz! Lütfen Pull Request göndermekten çekinmeyin.

### Lisans

Bu proje MIT Lisansı altında lisanslanmıştır - detaylar için [LICENSE](LICENSE) dosyasına bakın.

### Yazar

**Can Çebi** ([@can61cebi](https://github.com/can61cebi))

### Teşekkürler

- Google Health Services API ile geliştirildi
- Claude Code ile kodlandı
- Açık kaynak sağlık izleme çözümlerine duyulan ihtiyaçtan ilham alınmıştır
