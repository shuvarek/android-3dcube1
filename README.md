# android-3dcube1 — eksperyment: kula 3D ze zdjęciami (gałąź `kula`)

Prosta aplikacja Android renderująca kolorowy sześcian 3D za pomocą **OpenGL ES 1.x**
(`GLSurfaceView` + stały potok) — bez zewnętrznych zależności.

> **Eksperyment na gałęzi `kula`:** zamiast sześcianu renderowana jest kula, a zdjęcia
> ścian są rzutowane na nią tak, że każdy punkt kuli pokazuje to, co na sześcianie było
> w tym samym kierunku. Obrót dotykiem działa identycznie jak dla kostki.
> Kostka (klasy `Cube`/`CubeRenderer`) pozostaje w kodzie — gałąź `main` nadal używa
> sześcianu.

## Co robi aplikacja

- Wyświetla sześcian obracający się w osi X i Y.
- **Dotyk:** przeciągnięcie palcem obraca kostkę (poziomo i pionowo) — to jedyny
  sposób obracania; automatyczna rotacja została usunięta.
- **Trackball:** obrót zawsze odbywa się względem osi ekranu (świata), niezależnie
  od aktualnego ułożenia kostki — przeciągnięcie w prawo zawsze kręci kostkę
  w prawo, także po obróceniu jej o 180°.
- **Orientacja:** pole widzenia liczone z mniejszego wymiaru ekranu (min.
  szerokość/wysokość), więc kostka mieści się zarówno w portrait, jak i landscape.
- Każda ściana ma inny kolor (czerwony, zielony, niebieski, żółty, magenta, cyjan).
- **Zdjęcia na ścianach:** przycisk **„Dodaj zdjęcie na ścianę”** otwiera listę ścian,
  a następnie systemowy wybór zdjęcia z urządzenia. Zdjęcie jest rzutowane na kulę
  w pozycji odpowiadającej danej ścianie sześcianu; pozostałe kierunki zachowują kolory.
  Uwzględniana jest rotacja EXIF zdjęcia. Zdjęcia są zapisywane w pamięci
  prywatnej aplikacji, więc **przetrwają restart aplikacji** i są widoczne także
  w wygaszaczu.
- **Animacja:** przycisk **„Animacja”** włącza skoki — kula odbija się po parabolach
  w losowych kierunkach od ścian niewidzialnego sześcianu (±2.6; kamera jest
  odsunięta, by cała strefa skoków była widoczna). Sufit jest poza zasięgiem
  podskoku, więc odbicia są tylko od podłogi i ścian bocznych. Podczas skoków
  kula obraca się swobodnie. Ponowne kliknięcie („Zatrzymaj”) zatrzymuje skoki,
  a kula płynnie wraca do środka. Dotyk nadal obraca kulę w każdej chwili.
- **Wygaszacz ekranu (Daydream):** usługa `CubeDream` pokazuje skaczącą kulkę,
  gdy tablet jest bezczynny, na ładowarce lub w stacji. System sam wykrywa usługę
  po instalacji APK — wystarczy raz wybrać ją w *Ustawienia → Wyświetlacz →
  Wygaszacz ekranu*. Przycisk **„Wygaszacz”** w aplikacji otwiera ten ekran
  ustawień bezpośrednio. Animacja skoków startuje od razu, dotyk obraca kulę,
  a **dwuklik** kończy wygaszacz. Wygaszacz pokazuje te same zdjęcia co
  aplikacja.
- Renderowanie z testem głębi oraz cullingiem tylnych ścian, kamera w perspektywie (`glFrustumf` + `gluLookAt`).

### Ograniczenia

- Zdjęcia są trzymane w pamięci procesu — znikają po zamknięciu aplikacji (nie są
  zapisywane).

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

## Gotowy APK z GitHub Actions

Każdy push na `main` (a także ręcznie przez **Run workflow**) uruchamia workflow
**Build APK** ([Actions](../../actions)), który buduje debugowy APK i zapisuje go
jako artefakt `3dcube-debug-apk`.

Instalacja na tablecie:

1. Wejdź w zakładkę **Actions** → wybierz najnowszy przebieg **Build APK**.
2. W sekcji **Artifacts** pobierz `3dcube-debug-apk` i rozpakuj ZIP.
3. Prześlij `app-debug.apk` na tablet i zainstaluj (wymagane: zezwolenie na
   instalację z nieznanych źródeł). APK jest debugowy — podpisany kluczem
   debugowym, do testów.

## Parametry

| Parametr        | Wartość                    |
|-----------------|----------------------------|
| `minSdk`        | 21                         |
| `targetSdk`     | 36                         |
| `compileSdk`    | 36                         |
| Wersja OpenGL   | ES 1.0 (`0x00010000`)      |
| Język           | Java                       |
| Gradle / AGP    | 9.9.4 / 9.5.3              |
