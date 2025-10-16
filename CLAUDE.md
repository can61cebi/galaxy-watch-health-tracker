# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

This is a health tracking Android application that transfers real-time health data from a Samsung Galaxy Watch 6 to a Galaxy A54 phone. The project is a prototype that uses **Google Health Services API** (no partnership required) instead of Samsung SDK to collect sensor data.

**Key Characteristics:**
- Multi-module Gradle project with 3 modules: `wear`, `mobile`, and `common`
- Uses Wearable Data Layer API for watch-to-phone communication
- Real-time health monitoring with local data persistence
- Written entirely in Kotlin with Jetpack Compose UI

## Build Commands

### Build and Run
```bash
# Clean build
./gradlew clean

# Build all modules
./gradlew build

# Build specific module APKs
./gradlew :wear:assembleDebug    # Watch APK
./gradlew :mobile:assembleDebug  # Phone APK

# Install to connected devices
./gradlew :wear:installDebug
./gradlew :mobile:installDebug
```

### Development Commands
```bash
# Refresh dependencies
./gradlew --refresh-dependencies

# List all tasks
./gradlew tasks

# Check for dependency updates
./gradlew dependencyUpdates
```

### ADB Commands for Testing
```bash
# List connected devices
adb devices

# Connect to watch via Wi-Fi (after enabling wireless debugging)
adb connect <watch-ip>:5555

# View logs for specific component
adb logcat | grep HealthTracker
adb logcat | grep HealthServicesManager
adb logcat | grep DataCommService

# Install APK to specific device
adb -s <device-id> install <path-to-apk>
```

## Architecture

### Module Structure

**`:common` module:**
- Contains shared data models (`HealthData`, `HeartRateData`, `SpO2Data`, `SkinTemperatureData`)
- Message path constants (`MessagePaths`) for Wearable Data Layer communication
- JSON serialization/deserialization extension functions
- No Android dependencies, pure Kotlin models

**`:wear` module (Galaxy Watch app):**
- Entry point: `MainActivity.kt` with Wear Compose UI
- `HealthServicesManager.kt`: Core service that interfaces with Google Health Services API to collect sensor data (heart rate)
- `DataCommunicationService.kt`: Manages Wearable Data Layer communication with phone using MessageClient and DataClient
- Implements buffering strategy: collects 10+ health data points before batch sending for battery optimization

**`:mobile` module (Phone app):**
- Entry point: `MainActivity.kt` with Jetpack Compose UI
- `DataReceiverService.kt`: Receives messages from watch, exposes StateFlows for UI reactivity
- `HealthDatabase.kt`: Room database with DAO for local data persistence
- `HealthDataRepository.kt`: Repository pattern implementation for data access
- Supports queries for statistics (average, min, max values over time periods)

### Data Flow Architecture

1. **Data Collection (Watch):**
   - `HealthServicesManager` registers callbacks with Health Services API
   - Receives heart rate data from `DataType.HEART_RATE_BPM`
   - SpO2 and temperature are currently simulated (require Samsung SDK partnership)
   - Alternative: `SensorDataHelper` uses Android SensorManager for fallback

2. **Data Transmission (Watch → Phone):**
   - Single data points: MessageClient with path `/health_data`
   - Batch transfer (10+ items): MessageClient with path `/health_data_batch`
   - Large data (>100KB): DataClient with DataMap for efficiency
   - Buffer mechanism prevents data loss during connection interruptions

3. **Data Reception (Phone):**
   - `WearableMessageListenerService` (system-managed) receives messages
   - `DataReceiverService` processes incoming data and updates StateFlows
   - Data automatically saved to Room database via `HealthDataDao`

4. **Bidirectional Commands:**
   - Phone → Watch: START_MEASUREMENT, STOP_MEASUREMENT, REQUEST_STATUS
   - Watch → Phone: MEASUREMENT_STATUS, ERROR_MESSAGE

### Key APIs and Technologies

**Health Services API (Wear):**
- Used for heart rate monitoring without partnership
- `MeasureClient` with `DataType.HEART_RATE_BPM`
- Capability checking via `getCapabilitiesAsync()`
- Note: SpO2 and skin temperature typically require Samsung SDK partnership

**Wearable Data Layer API:**
- `MessageClient`: Small messages, immediate delivery (heart rate updates)
- `DataClient`: Large data, synchronized eventually (batch transfers)
- `CapabilityClient`: Device discovery and capability negotiation
- `NodeClient`: Connected device enumeration

**Room Database (Mobile):**
- Single entity: `HealthDataEntity` with timestamp, heart rate, SpO2, temperature
- Queries include time-range filtering and statistics (AVG, MIN, MAX)
- Database name: `health_database`, version 1

## Important Implementation Details

### Communication Protocol
- Both apps must have the same `applicationId`: `com.healthtracker.app`
- Capability name for discovery: `health_tracker_phone_app` (watch looks for this on phone)
- Message paths defined in `MessagePaths` object in `common` module
- Always use `.setUrgent()` on DataClient requests for time-sensitive data

### Permission Requirements
**Watch app permissions:**
- `BODY_SENSORS` - Required for heart rate sensor
- `ACTIVITY_RECOGNITION` - Required by Health Services
- `BLUETOOTH` and `BLUETOOTH_ADMIN` - For communication

**Phone app permissions:**
- `BLUETOOTH_CONNECT` - For pairing with watch
- `POST_NOTIFICATIONS` - For system notifications (API 33+)

### Battery Optimization Strategy
- Batch transfer after collecting 10 data points (configurable via `DATA_BUFFER_SIZE`)
- Health Services API native optimizations (passive monitoring)
- Avoid frequent UI updates on watch to conserve battery

### Known Limitations
- **SpO2 data**: Currently simulated with values 95-99%, requires Samsung Health SDK for real data
- **Skin temperature**: Simulated with values 32-37°C, requires specialized sensor API
- **Heart rate**: Real data from Health Services API, but accuracy depends on device capabilities
- No user authentication system (uses hardcoded `userId = "user_001"`)
- No cloud backup or synchronization

## Development Setup

### Prerequisites
- Android Studio Giraffe or newer
- JDK 17
- Galaxy Watch 6 with Wear OS 3.0+ (or emulator with limitations)
- Galaxy A54 with Android 10+ (or any compatible phone)

### Device Configuration
**Galaxy Watch Developer Mode:**
1. Settings → About → Software → Tap 5 times on version
2. Settings → Developer Options → Enable ADB debugging
3. Settings → Developer Options → Enable Wireless debugging

**Health Platform Developer Mode (on Watch):**
1. Open Samsung Health
2. Tap Settings → Tap "Health Platform" text 10 times rapidly
3. "[Dev mode]" text should appear

### Testing Workflow
1. Build and install both APKs
2. Ensure both devices are paired via Bluetooth
3. Launch watch app, grant permissions (body sensors, activity recognition)
4. Launch phone app, grant permissions (Bluetooth connect)
5. On watch: Press "BAŞLAT" (Start) button
6. On phone: Observe real-time data updates
7. Check logcat for connection status and data flow

### Debugging Tips
- Use `adb logcat | grep HealthTracker` to filter relevant logs
- Check connectivity: Look for "Watch node güncellendi" or "Telefon node güncellendi" logs
- Verify data transfer: Look for "Veri gönderildi" (data sent) and "Sağlık verisi alındı" (data received)
- Database inspection: Use Android Studio's Database Inspector on mobile app

## Common Patterns

### Adding New Sensor Data
1. Add data model to `common/HealthData.kt`
2. Update `HealthServicesManager.kt` to collect the sensor data
3. Add database column in `HealthDataEntity` (requires migration)
4. Update UI in both wear and mobile MainActivity files

### Modifying Communication Protocol
1. Add new message path constant in `MessagePaths` object
2. Implement sender in `DataCommunicationService.kt` (wear)
3. Implement receiver in `DataReceiverService.kt` (mobile)
4. Handle in `onMessageReceived()` callback

### Database Queries
- Always use suspend functions for database operations
- Use `Flow<>` for reactive UI updates
- Repository pattern is implemented but can be extended
- Statistics queries already support time ranges

## Version Information
- Kotlin: 1.9.22
- Compose: 1.5.4 (wear), BOM 2024.02.00 (mobile)
- Health Services: 1.0.0-rc01
- Wear OS minimum: API 30 (Wear OS 3.0)
- Mobile minimum: API 29 (Android 10)
- Target SDK: 34

## Language Note
The codebase includes Turkish comments and UI strings. Code structure and logic are standard Kotlin/Android patterns.
