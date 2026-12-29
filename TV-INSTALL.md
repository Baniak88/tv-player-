# OKTV Player TV 2.5.0 — instalacja

**Chromebook:** pobierz [`OKTV-FireStick-Chromebook.zip`](https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-FireStick-Chromebook.zip) i skorzystaj z [instrukcji terminala Linux](CHROMEBOOK-FIRESTICK.md). Paczka zawiera APK i instalator ADB sprawdzający adres urządzenia, sumę APK i wynik aktualizacji.

## Fire TV i Android TV / Google TV

Użyj pliku [**OKTV-Player-TV.apk**](https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-Player-TV.apk) z [najnowszego wydania](https://github.com/Baniak88/tv-player-/releases/latest) lub, na Fire TV, paczki Chromebooka. Obsługiwane są Fire OS 6+ i Android TV 7.1+, w tym pierwsza generacja Sticka 4K. APK nie działa na Vega OS / 4K Select.

1. Zainstaluj na TV aplikację **Downloader** i zezwól jej w ustawieniach systemu na instalowanie nieznanych aplikacji.
2. Wpisz w niej poniższy adres, a po pobraniu wybierz instalację. Repozytorium jest publiczne, więc logowanie do GitHuba nie jest potrzebne. Możesz też pobrać APK na innym urządzeniu i przesłać go na TV.

   ```text
   https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-Player-TV.apk
   ```

3. Uruchom OKTV Player i wybierz **Opcje → Źródło → Dodaj przez telefon**.
4. Podłącz telefon i TV do tej samej sieci domowej. Zeskanuj QR z TV albo przepisz wyświetlony adres do przeglądarki telefonu.
5. Wpisz sześciocyfrowy kod z TV i dane Xtream lub link M3U. Naciśnij **Połącz telewizor**. TV rozpocznie pobieranie kanałów.

Formularz telefonu nie wymaga instalowania dodatkowej aplikacji ani konta pośrednika. Działa przez lokalne HTTP, dlatego używaj zaufanej sieci. Zamyka się po odebraniu danych, zamknięciu okna na TV lub po 5 minutach. Pięć błędnych kodów blokuje bieżącą sesję; otwórz ją ponownie na TV. Sieć gościnna z izolacją urządzeń może uniemożliwić połączenie. Nadal można wpisać źródło pilotem.

Z komputera z Android platform-tools można użyć:

```sh
adb connect ADRES_IP_TV:5555
adb -s ADRES_IP_TV:5555 install -r OKTV-Player-TV.apk
```

`OKTV-Player-TV.apk` i `OKTV-Player-TV-2.5.0.apk` to ten sam plik. Suma SHA-256 wersji 2.5.0:

```text
f21992822166cbdbc86d23469460903246cd653ada71f8f07263a3a48474e37a
```

Pilot: strzałki i OK wybierają pozycję. Menu lub przytrzymanie OK otwiera opcje pozycji, w tym EPG i ulubione. Wstecz wraca. Odtwarzacz pozostaje poziomy i reaguje na przyciski multimedialne. TV pobiera się jako pierwsze; duże katalogi filmów i seriali dopiero po wybraniu sekcji. Wersja TV ma osobną, szyfrowaną bibliotekę, niezależną od aplikacji telefonu.

## Xiaomi TV Box S (3. generacja, Google TV / Android 14)

Ten sam APK co na Fire Sticku. Najprościej: skopiuj [OKTV-Player-TV.apk](https://github.com/Baniak88/tv-player-/releases/latest/download/OKTV-Player-TV.apk) na pendrive i zainstaluj menedżerem plików na boxie ([instrukcja Xiaomi](xiaomi/README.md), punkt 3). Paczka `OKTV-Xiaomi-TV-Box.zip` z instalatorem dla terminala nie jest teraz publikowana w wydaniach; można ją zbudować ze źródeł.

## Samsung Tizen — w tym telewizory z 2024 r.

Samsung Tizen nie instaluje APK. Osobna aplikacja jest w katalogu `samsung/`. Korzysta z Samsung AVPlay i pilota. Obsługuje Xtream/M3U, TV, filmy, seriale i odcinki, bukiety dostawcy, sortowanie, wyszukiwanie, ulubione oraz EPG z API konta. Na liście TV pierwsze OK włącza podgląd kanału, drugie pełny ekran; podgląd można wyłączyć w ustawieniach. Podczas oglądania kanału strzałka w lewo otwiera bukiety i kanały z programem, strzałka w prawo program TV kanału, a kanał zmieniają przyciski CH +/−. Panele znikają same po kilku sekundach. Lista przewija się płynnie, a Kanał +/− przeskakuje o ekran. Dla list M3U z panelu (`get.php`) kanały, filmy i seriale pochodzą z panelu; plik jest używany, gdy panel nie odpowiada. Menu z sekcjami, „Moją listą” i ustawieniami jest po lewej stronie. Strona główna zaczyna się od nowych filmów albo od telewizji (**Ustawienia → Strona główna zaczyna się od**) i pokazuje trwające programy, kontynuowanie oglądania oraz ostatnio dodane filmy i seriale; zdjęcia programów pochodzą z własnego linku XMLTV, jeśli je zawiera. **Szukaj** otwiera klawiaturę na ekranie i od razu pokazuje wyniki z filmów, seriali i kanałów. W Filmach i Serialach **Sortuj** zmienia kolejność tytułów, **Język** zostawia tylko wybrany kraj, a przy sortowaniu A–Z litery po prawej przenoszą do tytułu. Przytrzymana strzałka przyspiesza przewijanie, Kanał +/− zmienia stronę. Picony kanałów są dopasowywane po nazwie: polskie z listy serwisu epg.ovh, brytyjskie i amerykańskie z publicznej bazy iptv-org (listę odświeża `node scripts/update-samsung-picons.cjs`; **Ustawienia → Picony kanałów** pozwala zostać przy obrazkach dostawcy). **Ustawienia → Diagnostyka i logi** zbiera logi bez loginu, hasła i adresu serwera, pokazuje je na TV i przekazuje do telefonu kodem QR; sprawdza też połączenie ze źródłem. Docelowy rocznik to 2024; minimalna wersja pakietu to Tizen 4.0.

**TV-Player-Samsung-2.18.1-unsigned.wgt jest niepodpisanym pakietem deweloperskim. Nie jest jeszcze gotowy do instalacji na TV.** Potrzebny jest profil certyfikatu Samsung z certyfikatem autora i dystrybutora dopuszczającym konkretny telewizor. W czasie przygotowania nie były dostępne certyfikaty ani DUID użytkownika. Nie należy zmieniać nazwy APK lub źródłowego ZIP na WGT.

### Dodawanie listy z telefonu i ustawienia (od 2.3.3)

Na ekranie głównym lub w Ustawieniach wybierz **Dodaj listę z telefonu**. TV pokaże kod QR, adres i sześciocyfrowy kod. Zeskanuj QR telefonem w tej samej sieci, wpisz kod oraz link M3U albo dane Xtream. Formularz udostępnia mała usługa w tle działająca na telewizorze (`phone-service.js`) tylko do odebrania danych, zamknięcia okna lub upływu 5 minut. Pięć błędnych kodów blokuje sesję. Usługa nie wydaje zapisanych danych konta.

**Ustawienia** obejmują źródło, konto, tryb słabszego internetu, format obrazu, własny link XMLTV (także `.gz` na modelach z obsługą `DecompressionStream`), kolejność bukietów i tytułów, widok filmów i seriali oraz usunięcie biblioteki. Podczas oglądania przycisk **Opcje** lub Info otwiera opcje odtwarzania, a Kanał +/− zmienia kanał. Audycje oznaczone ↶ w programie TV można odtworzyć z archiwum dostawcy. Filmy i odcinki wznawiają się od ostatniego miejsca.

Uruchamianie usługi i archiwum sprawdzono tylko testami z atrapą API Samsunga — wymagają potwierdzenia na telewizorze.

### Podpisanie i instalacja z komputera

1. Zainstaluj Tizen Studio, Samsung TV Extension i Samsung Certificate Extension.
2. Na TV otwórz Apps, wpisz **12345**, włącz Developer Mode, wpisz adres IP komputera i uruchom TV ponownie zgodnie z komunikatem Samsunga.
3. Połącz TV w Device Manager. W Certificate Manager utwórz profil **Samsung TV**, zaloguj się na własne konto Samsung i dodaj DUID telewizora. W Device Manager zezwól urządzeniu na instalowanie aplikacji.
4. Pobierz kod tego wydania na komputer. Połącz TV poleceniem `sdb connect ADRES_IP_TV:26101`; `sdb devices` pokaże urządzenie.
5. W katalogu repozytorium uruchom:

```sh
bash scripts/install-samsung.sh NAZWA_PROFILU_SAMSUNG NAZWA_URZADZENIA
```

Skrypt buduje projekt, podpisuje go lokalnym profilem, sprawdza obecność obu podpisów i uruchamia instalację przez Tizen CLI. Kopia podpisanego pakietu trafia do `dist/TV-Player-Samsung-2.18.1-signed.wgt`. Certyfikaty i ich hasła pozostają na komputerze użytkownika. Skrypt nie publikuje aplikacji w sklepie Samsunga.

Alternatywnie zaimportuj katalog `samsung` w Tizen Studio, wybierz profil certyfikatu Samsung i uruchom projekt jako Tizen Web Application na podłączonym TV.

Dokumentacja Samsunga: [połączenie z TV](https://developer.samsung.com/smarttv/develop/getting-started/using-sdk/tv-device.html), [certyfikaty i DUID](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/creating-certificates.html), [Tizen CLI](https://developer.samsung.com/smarttv/develop/getting-started/using-sdk/command-line-interface.html).

### Co sprawdzono i co wymaga fizycznego TV

- Testy przeglądarkowe sprawdzają pilot, biblioteki, dopasowanie EPG i wywołania AVPlay przez atrapę API. Nie potwierdzają dekodowania obrazu na Samsungu.
- Import dużej listy i przetwarzanie JSON działają w workerach; interfejs wyświetla małą liczbę pozycji na stronie. Test obejmuje M3U ponad 30 MiB i 60 000 pozycji.
- Zapamiętane konto, katalogi i ulubione są szyfrowane AES-GCM w IndexedDB, z nieeksportowalnym kluczem WebCrypto. Jeśli model nie udostępnia tej pamięci, źródło działa w bieżącej sesji, a aplikacja informuje o problemie zapisu.
- Samsung pobiera EPG z API dostawcy. Nie deklarujemy odczytu DVB EIT z bajtów wewnątrz AVPlay. Obserwator EIT z Android/Fire TV nie jest dostępny w tej wersji Tizen.
- Podpisanie, instalacja i rzeczywiste kodeki wymagają sprawdzenia na TV z właściwym certyfikatem. Nie zostały jeszcze potwierdzone na urządzeniu użytkownika.
- Aplikacja nie zawiera kanałów ani list. Odtwarzanie i EPG zależą od własnego źródła oraz urządzenia.

## Sprawdzanie projektu

```sh
gradle :app:testDebugUnitTest :tv:lintDebug :tv:assembleDebug :tv:assembleDebugAndroidTest
node samsung/tests/core.test.cjs
node samsung/tests/phone.test.cjs
node samsung/tests/browser.cjs
python3 scripts/package-samsung.py
```

Test przeglądarkowy wymaga Playwright i Chromium. Workflow TV sprawdza podpis APK, instalację i pilot na emulatorze Android API 25. Testy fizycznego Fire TV i Samsunga wymagają dostępu do urządzeń.
