# android-3dcube1 — obracający się sześcian 3D na Androida

Prosta aplikacja Android renderująca kolorowy sześcian 3D za pomocą **OpenGL ES 1.x**
(`GLSurfaceView` + stały potok) — bez zewnętrznych zależności.

## Co robi aplikacja

- Wyświetla sześcian obracający się jednocześnie w osi X i Y.
- Każda ściana ma inny kolor (czerwony, zielony, niebieski, żółty, magenta, cyjan).
- Renderowanie z testem głębi oraz cullingiem tylnych ścian, kamera w perspektywie (`glFrustumf` + `gluLookAt`).

## Struktura projektu

```
app/src/main/java/com/shuvarek/cube3d/
├── MainActivity.java   – aktywność z GLSurfaceView (pauza/wznowienie renderowania)
├── CubeRenderer.java   – implementacja GLSurfaceView.Renderer (macierze, animacja)
└── Cube.java           – geometria sześcianu (wierzchołki, kolory, indeksy) i rysowanie
```

## Wymagania

- Android Studio (lub sam Android SDK)
- JDK 17
- Android SDK: compileSdk 34

## Budowanie i uruchamianie

W Android Studio: **File → Open**, wskaż katalog projektu, poczekaj na synchronizację Gradle,
następnie **Run** na urządzeniu lub emulatorze z API 21+.

Z linii poleceń:

```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Parametry

| Parametr        | Wartość                    |
|-----------------|----------------------------|
| `minSdk`        | 21                         |
| `targetSdk`     | 34                         |
| Wersja OpenGL   | ES 1.0 (`0x00010000`)      |
| Język           | Java                       |
