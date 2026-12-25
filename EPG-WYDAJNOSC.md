# Wersja 2.0 — szybsze kanały i poprawki EPG (telefon, Android TV / Fire TV, Samsung)

Wersja 2.0 jest zbudowana na najnowszych wersjach: **Android 0.9.38** i **Fire TV 0.9.26** – wygląd jest bez zmian, zmienia się tylko działanie. Android: **2.0**, versionCode 56, pakiet `pl.tvplayer.preview`. Fire TV / Android TV: **2.0**, versionCode 28, pakiet `pl.tvplayer.television`. Ten sam podpis – instaluje się jako aktualizacja bez usuwania biblioteki.

## Szybsze ładowanie kanałów
- Xtream (telefon i TV): logowanie, listy bukietów oraz katalogi TV/filmów/seriali są pobierane równolegle zamiast 7 zapytań po kolei. W TV sprawdzenie konta i bukiety idą jednocześnie, a katalog startuje zaraz po zaakceptowaniu logowania.
- Samsung: konto, bukiety i katalog sekcji są pobierane jednocześnie; katalog jest używany dopiero po poprawnym logowaniu.
- M3U: adres listy jest analizowany raz, a nie przy każdej pozycji – szybszy import dużych list.

## EPG
- Android TV / Fire TV: podgląd na żywo prawie zawsze odtwarza kanał, a wcześniej wtedy pomijano XMLTV – lista kanałów nie miała programu. Teraz XMLTV jest pobierane także podczas odtwarzania; wstrzymuje je tylko opcja „słaby internet”.
- Rozpoczęcie odtwarzania nie przerywa już trwającego pobierania XMLTV.
- Ochrona płynności z 0.9.2 pozostaje dla plików, które mają już aktualny program: podczas odtwarzania nie są odświeżane w tle. Pobierany jest jednorazowo tylko plik, którego jeszcze nie ma w pamięci.
- Duże pliki XMLTV: limit całego pobrania zwiększony z 3 do 12 minut (limit braku danych nadal 30 s). Wcześniej duże pliki na Fire Stick przerywały się i EPG nie pojawiało się wcale.
- Pobieranie jednego pliku XMLTV nie blokuje pozostałych wierszy; po zapisaniu pliku widoczne kanały same odświeżają program.
- Lepsze dopasowanie kanałów: tvg-id z sufiksem kraju (np. `TVP1.pl`) i bez niego oraz kilka stacji o tej samej nazwie (np. „TVP 1” i „TVP 1 HD”) – wybierana jest ta, która ma program. Wcześniej taka niejednoznaczność dawała brak EPG.
- Klucz szyfrowania pamięci EPG jest odczytywany raz (każdy odczyt Keystore spowalniał każdy wiersz).
- Samsung: EPG dla list M3U z `get.php` korzysta z API panelu (jak w Androidzie). Odpowiedź zawierająca tylko minione audycje nie blokuje drugiego endpointu. Program jest pobierany bezpośrednio na stronie, do 4 naraz, bez uruchamiania osobnego wątku na każdy wiersz.
