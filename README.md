# TV Player — Android


**Wersja 2.0** (Android i Fire TV): [szybsze kanały i poprawki EPG](EPG-WYDAJNOSC.md), ten sam wygląd co Android 0.9.38 i Fire TV 0.9.26.
**Fire Stick 2.5.0** i jego bezpośredni **port Android 2.4.0**. Android zachowuje styl Fire Sticka, dostosowując ekrany TV, filmów i seriali do pionu i poziomu. Strzałki kanałów chowają się po 5 sekundach i wracają po dotknięciu obrazu. [Instalacja na Fire Sticku i Androidzie](ANDROID-FIRESTICK.md). Błędne wydanie Android 1.1.8 ze starym ekranem telefonu zostało wycofane.

Aktualne wersje: Fire TV **2.5.0**, Samsung **2.18.1**, Android **2.4.0**. [Prosta instalacja z terminala Chromebooka na Fire Stick](CHROMEBOOK-FIRESTICK.md). [Xiaomi TV Box S 3. gen (Google TV, Android 14)](xiaomi/README.md). [Pozostałe sposoby instalacji na TV](TV-INSTALL.md).

[Nowy interfejs TV i powrót do bukietu 0.9.6](OKTV-TV-0.9.6.md). [Zmiany katalogu TV 0.9.5](OKTV-TV-0.9.5.md). [Raport testów 0.9.5](TEST-TV-0.9.5.md). [Poprzedni raport testów 0.9.4](TEST-TV-0.9.4.md).

Natywny odtwarzacz IPTV po polsku na telefony i tablety z Androidem 8.0 lub nowszym.

## Funkcje

- M3U/M3U8 z adresu HTTP/HTTPS lub pliku wybranego z telefonu.
- Xtream Codes: adres serwera (z portem, jeśli wymagany), login i hasło; import telewizji na żywo.
- Kategorie, wyszukiwanie, ulubione (przytrzymanie kanału).
- Odtwarzanie przez AndroidX Media3: HLS, DASH i MPEG-TS, z dodatkowymi dekoderami audio FFmpeg.
- Pełny ekran, zmiana orientacji i ponowienie po błędzie.
- Lokalna biblioteka szyfrowana AES-GCM z kluczem Android Keystore. Kopie zapasowe aplikacji wyłączone.

Dostępne są również filmy i seriale z miniaturami dostawcy, podgląd TV, EPG i archiwum. Dostępność transmisji, obrazów, EPG i archiwum zależy od źródła. Aplikacja nie zawiera kanałów ani abonamentu.

## Instalacja

- **Android (telefon, tablet):** pobierz [`OKTV-Player-Android-2.4.0.apk`](https://github.com/Baniak88/tv-player-/releases/download/v2.4.0-android/OKTV-Player-Android-2.4.0.apk), otwórz go na urządzeniu i zatwierdź instalację.
- **Fire Stick / Android TV:** [`OKTV-Player-TV.apk`](https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-Player-TV.apk) lub [paczka na Chromebooka](https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-FireStick-Chromebook.zip).
- **Samsung TV:** niepodpisany pakiet `.wgt` z [najnowszego wydania TV](https://github.com/Baniak88/tv-player-/releases/latest); wymaga własnego certyfikatu Samsung, zobacz [instrukcję TV](TV-INSTALL.md).

[Instrukcja dla Fire Sticka i Androida](ANDROID-FIRESTICK.md).

Paczki preview nie są wydaniami sklepowymi. Android używa pakietu `pl.tvplayer.preview` i zachowuje dotychczasowy klucz preview. Aktualizacja zgodnie podpisanej wersji zachowuje lokalną bibliotekę bez odinstalowywania. Wersja TV to osobny pakiet `pl.tvplayer.television`.

## Budowanie

Wymagane: JDK 17, Gradle 8.9, Android SDK 35, Build Tools 35.0.0. Otwórz projekt w Android Studio albo ustaw `ANDROID_HOME` i uruchom:

```sh
gradle :app:testDebugUnitTest :android:lintDebug :android:assembleDebug :android:assembleDebugAndroidTest
```

Wynik portu: `android/build/outputs/apk/debug/android-debug.apk`. Moduł `:android` zachowuje styl TV, z osobnym manifestem oraz wariantami ekranów i połączeń dla telefonu. Odtwarzanie obsługuje przekierowania HTTP/HTTPS i pokazuje konkretne kody błędów dostawcy. `bash scripts/verify-firestick-base.sh` potwierdza niezmieniony kod oryginalnego Fire Sticka. Historyczny moduł `:app` nie jest publikowany jako ten port.

## Prywatność i połączenia

Dane źródła trafiają bezpośrednio do wskazanego dostawcy. Aplikacja nie ma serwera pośredniczącego ani analityki. Hasła znajdują się w adresach Xtream wymaganych przez protokół, dlatego zapisana biblioteka jest szyfrowana. Preferuj HTTPS; HTTP jest dozwolone dla zgodności z dostawcami, lecz przesyła dane bez szyfrowania. Telefon i telewizor nie synchronizują automatycznie kont ani bibliotek.

## Walidacja

Workflow **Android APK** sprawdza niezmieniony kod Fire Sticka, testy JVM, lint, podpis APK, launcher TV, instalację, ponowną instalację, odtwarzanie po awarii źródła oraz rzeczywistą obsługę dotykiem na emulatorze API 35. Raport i zrzuty ekranów znajdują się w artefakcie `Android-FireStick-test-report`. Artefakty Actions są dostępne przez pięć dni; gotowe APK pozostają w Releases. Testy emulatora nie zastępują sprawdzenia prywatnego źródła na fizycznym urządzeniu.

## Wersja 0.1.1

Usunięto limit importu 30 MB. M3U (URL i pliki), kanały i kategorie Xtream oraz zaszyfrowana biblioteka są przetwarzane strumieniowo. Nie ma stałego limitu rozmiaru źródła; liczba kanałów pozostaje ograniczona dostępną pamięcią telefonu. Testy regresji generują źródła M3U i Xtream większe niż 30 MB. Pobieranie ma limit czasu 5 minut.
