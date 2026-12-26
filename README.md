# Humidity Reader Android App
This app uses the CameraX Jetpack library to capture the colour reading of a polyacrylamide glycol sensor containing super paramagnetic iron oxide nanoparticles (SPION). The sensor visibly changes colour based on the ambient relative humidity (RH) and this app is designed to quickly read the colour of the sensor. Renesh Babu.

It photographs the sensor, measures how much of it has turned dark, and reports **SAFE** or **UNSAFE**. All processing happens on the phone.

## Screenshots

| Camera | Safe | Unsafe | No sensor |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/after-camera.png" width="200" alt="Camera screen with the sensor guide, zoom options, shutter and torch buttons"> | <img src="docs/screenshots/after-safe.png" width="200" alt="Green SAFE result with a dark area of 25% of the guide"> | <img src="docs/screenshots/after-unsafe.png" width="200" alt="Red UNSAFE result with a dark area of 72% of the guide"> | <img src="docs/screenshots/after-no-sensor.png" width="200" alt="Yellow NO SENSOR result asking to centre the sensor in the box"> |

The camera screen shows an emulator's virtual scene, and the results use drawn test images rather than photos of a real sensor.

## Using the app

1. Line the sensor up with the outline, with the green end at the top and the red end at the bottom. Use the zoom and torch if you need them.
2. Tap the shutter button.
3. Read the result. A line marks the top of the dark area.
4. Tap **Scan again** to take another reading.

Photos are saved to `Pictures/CameraX-Image`. The button to the left of the shutter opens the last one.

## How it works

```mermaid
flowchart TD
    A[Line the sensor up with the guide] --> B[Take photo]
    B --> C[Rotate upright and scale to 1000 px]
    C --> D{Same 9:16 shape<br/>as the viewfinder?}
    D -- No --> E[Ask to try again]
    D -- Yes --> F[Scan the rows in a narrow strip<br/>down the centre of the guide]
    F --> G[Find the first and last dark rows]
    G --> H{Dark area height<br/>as % of guide height}
    H -- "None, or under 20%" --> I[NO SENSOR]
    H -- "20% to 40%" --> J[SAFE]
    H -- "Over 40%" --> K[UNSAFE]

    classDef safe fill:#6DD58C,stroke:#2E7D46,color:#1F1F1F
    classDef unsafe fill:#FF8A80,stroke:#B3261E,color:#1F1F1F
    classDef none fill:#FFD54F,stroke:#A67C00,color:#1F1F1F
    class J safe
    class K unsafe
    class I none
```

- **Framing:** the photo is cropped to exactly what the viewfinder shows, so the on-screen guide covers the same area in the photo.
- **White balance:** it is metered at the centre of the guide.
- **Dark rows:** a pixel is dark if its luminance (`0.299 R + 0.587 G + 0.114 B`) is below 60 out of 255. A row is dark if more than 10% of its pixels within the strip are dark.
- **Dark area height:** this is the distance from the first dark row to the last. Lighter rows in between still count.

The percentage shown is the height of the dark area, not the relative humidity.

### Code

The code is in [`app/src/main/java/com/example/humidityreader`](app/src/main/java/com/example/humidityreader).

| File | Purpose |
|---|---|
| `MainActivity.kt` | Camera, controls and result screen |
| `GuideOverlayView.kt` | Draws the sensor guide over the preview |
| `CapturedImage.kt` | Loads, rotates and scales the photo |
| `SensorAnalyzer.kt` | Guide geometry, dark area measurement and thresholds |
| `ZoomOptions.kt` | Picks the zoom steps that the camera supports |

## Building

You need JDK 17, the Android SDK (API 36), and a device or emulator running Android 10 (API 29) or later.

```sh
./gradlew installDebug              # build and install on a connected device
./gradlew test                      # unit tests
./gradlew connectedDebugAndroidTest # UI tests, needs a device or emulator
```