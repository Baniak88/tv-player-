# Fire Stick i jego port na Androida

Aktualne wersje to **Fire Stick 2.5.0** i **Android 2.4.0**. Port Androida zachowuje motywy, zasoby i styl ekranów Fire Sticka, z osobnymi wariantami Androida dostosowanymi do pionu i poziomu oraz poprawionym transportem HTTP. Nie uruchamia starego ekranu telefonu „Co oglądamy?”.

| Urządzenie | Odpowiedni plik | Pakiet |
| --- | --- | --- |
| Fire Stick / Android TV | [Najnowszy APK TV](https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-Player-TV.apk) | `pl.tvplayer.television` |
| Telefon / tablet z Androidem | [Port Android 2.4.0](https://github.com/Baniak88/tv-player-/releases/download/v2.4.0-android/OKTV-Player-Android-2.4.0.apk) | `pl.tvplayer.preview` |

Błędne wydanie Android 1.1.8 ze starym ekranem telefonu zostało wycofane. Nowy APK Androida ma `versionCode 66` oraz ten sam podpis preview, więc może je zaktualizować pomimo innej nazwy wersji. Instalacja nie wymaga usuwania poprzedniej aplikacji. Konta i biblioteki obu pakietów są lokalne; przy pierwszym uruchomieniu portu może być potrzebne dodanie źródła w Opcje → Źródło.

## Instalacja Fire Sticka z Chromebooka

Poniższy blok pobiera najnowszą paczkę Fire Stick i instaluje pakiet TV. Na Fire Sticku włącz debugowanie ADB, a w instalatorze wpisz jego IP.

```bash
(
set -e
sudo apt update
sudo apt install -y curl adb unzip
oktv_dir=$(mktemp -d)
curl -fL -o "$oktv_dir/OKTV-FireStick-Chromebook.zip" \
  https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-FireStick-Chromebook.zip
unzip -q "$oktv_dir/OKTV-FireStick-Chromebook.zip" -d "$oktv_dir/aplikacja"
bash "$oktv_dir/aplikacja/install-firestick.sh"
)
```

Instalacja przez `install -r` zachowuje dane przy zgodnym podpisie. Instalator wybiera pakiet TV; nie wybiera starszej aplikacji telefonu, jeżeli obie zostały zainstalowane na Fire Sticku. Wymagany Fire OS 6+ / Android TV 7.1+. Vega OS i Fire OS 5 nie są obsługiwane.

Instalator sprawdza sumę SHA-256 APK zapisaną w paczce.

## Instalacja portu na telefonie lub tablecie

1. Otwórz [wydanie Android 2.4.0](https://github.com/Baniak88/tv-player-/releases/tag/v2.4.0-android) i pobierz `OKTV-Player-Android-2.4.0.apk`.
2. Otwórz APK na urządzeniu i zatwierdź instalację lub aktualizację. Wymagany Android 8.0+.
3. Ekran obraca się automatycznie według czujnika telefonu, również przy systemowej blokadzie obrotu. Zachowuje ciemny interfejs Fire Sticka. W pionie przycisk **Bukiety TV / filmów / seriali** otwiera listę grup z wyszukiwaniem; wybrany bukiet pozostaje po obrocie i po powrocie z oglądania. Menu odtwarzacza jest przewijane i dopasowane do szerokości telefonu. Przyciski, plakaty i kanały wybierasz dotykiem. Strzałki ◀/▶ na pełnym ekranie TV chowają się razem z paskiem opcji po 5 sekundach. Dotknięcie obrazu pokazuje je ponownie. Te dodatki nie są kompilowane do wersji Fire Stick.

Suma APK znajduje się w `SHA256SUMS-Android.txt` w tym samym wydaniu. Filmy, seriale i kanały korzystają z danych dostawcy; brakujące obrazy mają miniatury zastępcze.

## Rozdzielenie kompilacji

- `:tv` to aplikacja Fire Stick 2.5.0.
- `:android` używa wspólnej bazy oraz własnego manifestu i wariantów ekranów/transportu dla telefonu. Zmiany są w module `android/`; oryginalne pliki TV pozostają niezmienione. Szczegóły: [android/README.md](android/README.md).
- `:app` pozostaje historycznym modułem telefonu; nie jest źródłem publikowanego portu.
- `bash scripts/verify-firestick-base.sh` sprawdza brak zmian w `tv/` i współdzielonych źródłach odtwarzacza względem commitu wydania Fire Stick zapisanego w skrypcie.

```bash
gradle :app:testDebugUnitTest :android:lintDebug :android:assembleDebug :android:assembleDebugAndroidTest
```

APK portu: `android/build/outputs/apk/debug/android-debug.apk`. Workflow Android APK sprawdza również uruchomienie oryginalnego launchera, instalację, ponowną instalację, odtwarzanie po awarii źródła i rzeczywistą obsługę dotykiem na emulatorze API 35. Testy emulatora nie potwierdzają działania prywatnego źródła na fizycznym urządzeniu użytkownika.
