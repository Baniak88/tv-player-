# OKTV Player Mi Box — wersja dla Xiaomi Mi Box S

Osobna wersja aplikacji przygotowana dla **Xiaomi Mi Box S** (model `MDZ-22-AB`, w ustawieniach widoczny jako **MIBOX4**, Android TV 9). Wersja: **0.9.6-mibox**, pakiet `pl.tvplayer.mibox`.

## Odseparowanie od pozostałych wersji

- Własny pakiet `pl.tvplayer.mibox`, własna ikona na liście aplikacji („OKTV Player Mi Box”) i własna numeracja wersji. Nie zastępuje aplikacji Fire TV / Android TV (`pl.tvplayer.television`) ani aplikacji telefonu — mogą być zainstalowane obok siebie.
- Osobne dane: źródło, ulubione, ustawienia i zaszyfrowana biblioteka. Po instalacji źródło trzeba dodać ponownie (najwygodniej **Opcje → Źródło → Dodaj przez telefon**).
- Osobny moduł Gradle `mibox/`, osobny instalator `scripts/install-mibox.sh`, paczka `OKTV-MiBox.zip` i osobny workflow **Mi Box S**. Wersje Fire TV, Samsung i telefon budują się i wydają tak jak dotąd.
- Ustawienia specyficzne dla Mi Boxa włącza wyłącznie ta paczka (profil w manifeście). Inne wersje zachowują dotychczasowe wartości.

## Co jest dostosowane do Mi Box S

| Obszar | Mi Box S | Pozostałe wersje TV |
|---|---|---|
| Odświeżanie HDMI | Automatyczne dopasowanie do materiału: 25/50 kl./s → **50 Hz**, 30/60 → 60 Hz, filmy 24p → 24 Hz. Rozdzielczość pozostaje bez zmian. Można wyłączyć: **Opcje odtwarzania → Odświeżanie obrazu (Hz)**. | Stała częstotliwość systemu |
| Bufor odtwarzacza | do 20 MB (32-bitowy system, 2 GB RAM) | do 32 MB |
| Okładki w pamięci | do 16 MB, 3 równoległe pobierania, 48 MB na dysku | do 32 MB, 4 pobierania, 80 MB |
| Wymagany system | Android TV 9+ (API 28) | Fire OS 6+ / Android TV 7.1+ |

Mi Box S domyślnie wysyła obraz w 60 Hz, a polskie kanały mają 25/50 kl./s, co daje regularne „szarpanie” przy przesuwającym się obrazie. Aplikacja odczytuje częstotliwość ze strumienia (albo mierzy ją z pierwszych klatek) i prosi system o pasujący tryb HDMI. Przy pierwszej zmianie częstotliwości telewizor może zgasnąć na 1–3 s; przełączanie między kanałami o tej samej częstotliwości nie powoduje kolejnych przerw. Po wyjściu z odtwarzacza system wraca do swojego trybu.

Brak dźwięku z kanałów AC3/E-AC3 przez amplituner lub TV: **Opcje odtwarzania → Zgodność dźwięku → Stereo PCM**.

## Instalacja

APK do pobrania bez logowania: https://github.com/Baniak88/tv-player-/releases/download/v0.9.6-mibox-preview/OKTV-Player-MiBox-0.9.6-mibox.apk

### Sposób 1: pendrive (najprostszy)

1. Skopiuj `OKTV-Player-MiBox.apk` z paczki na pendrive i podłącz go do portu USB Mi Boxa.
2. Zainstaluj z Google Play menedżer plików, np. **X-plore File Manager** lub **File Commander**.
3. Otwórz APK z pendrive’a. Przy pierwszej próbie zezwól menedżerowi na instalowanie nieznanych aplikacji (**Ustawienia → Aplikacje → Uprawnienia specjalne → Instalowanie nieznanych aplikacji**).
4. Uruchom **OKTV Player Mi Box** z listy aplikacji.

### Sposób 2: z komputera / Chromebooka przez sieć (ADB)

1. Na Mi Boxie: **Ustawienia → Preferencje urządzenia → Informacje → Kompilacja** — naciśnij OK siedem razy, aż pojawi się komunikat o trybie programisty.
2. **Ustawienia → Preferencje urządzenia → Opcje programisty → Debugowanie USB: Włącz.** Jeśli jest dostępna opcja debugowania przez sieć, również ją włącz.
3. Adres IP: **Ustawienia → Preferencje urządzenia → Informacje → Stan → Adres IP**, np. `192.168.1.60`.
4. Na komputerze z Linuksem (także Linux na Chromebooku):

```bash
sudo apt update && sudo apt install -y adb unzip
unzip -o OKTV-MiBox.zip -d oktv-mibox
bash oktv-mibox/install-mibox.sh 192.168.1.60
```

Na ekranie telewizora zaakceptuj **„Zezwolić na debugowanie USB?”**. Skrypt sprawdza sumę APK, wersję Androida (wymaga 9+), model (przy innym niż MIBOX* tylko ostrzega), instaluje przez `pm install -r` bez odinstalowywania czegokolwiek i uruchamia aplikację. Polecenia trafiają wyłącznie pod wskazany adres IP. Po instalacji możesz wyłączyć Debugowanie USB.

Bez skryptu (Windows/macOS z platform-tools):

```sh
adb connect 192.168.1.60:5555
adb -s 192.168.1.60:5555 install -r OKTV-Player-MiBox.apk
```

## Gdy coś nie działa

- **Obraz gaśnie przy każdej zmianie kanału** — kanały mają różne częstotliwości albo telewizor wolno synchronizuje HDMI. Wyłącz **Odświeżanie obrazu (Hz)** w opcjach odtwarzania.
- **Brak dźwięku** — włącz **Zgodność dźwięku → Stereo PCM**.
- **Connection refused / unauthorized** — sprawdź Debugowanie USB, adres IP, tę samą sieć (bez izolacji Wi-Fi gościnnego) i zgodę na ekranie TV.
- **Inny podpis / nowsza wersja** — skrypt niczego nie usuwa ani nie obniża wersji; komunikat wskazuje przyczynę.

## Status weryfikacji

Kompilacja, Android Lint, testy jednostkowe (w tym wyboru częstotliwości HDMI) i testy instalatora działają w CI. **Wersja nie była jeszcze uruchomiona na fizycznym Mi Box S** — dopasowanie trybu HDMI, kodeki i dźwięk zależą od telewizora, amplitunera i źródła. Program TV, grafiki i dostępność materiałów zależą od dostawcy.

## Dla osoby budującej

```sh
gradle :app:testDebugUnitTest :mibox:lintDebug :mibox:assembleDebug
python3 -m unittest discover -s scripts/tests -v
python3 scripts/package-mibox.py
```

APK: `mibox/build/outputs/apk/debug/mibox-debug.apk`, paczka: `dist/OKTV-MiBox.zip`. Workflow **Mi Box S** publikuje wydanie `v0.9.6-mibox-preview` przy ręcznym uruchomieniu oraz przy pushu na gałąź wersji Mi Box.
