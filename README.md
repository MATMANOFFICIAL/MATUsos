<div align="center">
  <img src="logo.png" alt="MATUsos Logo" width="160" />

  # MATUsos

  **Nieoficjalny klient USOS dla Politechniki Rzeszowskiej (PRz) na telefon i zegarek Wear OS działający w trybie offline-first**

  [![Release](https://img.shields.io/github/v/release/MATMANOFFICIAL/MATUsos?color=D4A843&label=Pobierz%20APK&style=for-the-badge)](https://github.com/MATMANOFFICIAL/MATUsos/releases/latest)
  ![Platform](https://img.shields.io/badge/Android-8.0%2B%20%7C%20Wear%20OS%203%2B-0E1D3B?style=for-the-badge)
  ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1E4E8C?style=for-the-badge)

</div>

---

## Nowości w 1.7.0

- **Powiadomienia o sprawdzianach**: nowa opcja w Ustawieniach **„Tylko z wpisaną oceną lub punktami”** (domyślnie włączona), dzięki której puste rubryki dodane przez prowadzących nie wysyłają powiadomień.
- **Przełącznik „Ukryj bez ocen”**: dostępny bezpośrednio w zakładce **Sprawdziany**, pozwala w dowolnym momencie pokazać również nieocenione pozycje i przedmioty.
- **Kropki nowości i oznaczanie jako przeczytane**: nowe lub zaktualizowane oceny i sprawdziany dostają dyskretną kropkę (stan jest zapisywany osobno i nie psuje się przy synchronizacji), przyciski szybkiego oznaczania jako przeczytane (`✓` i zbiorczy przycisk) oraz przełącznik w **Ustawieniach**, który pozwala całkowicie wyłączyć tę funkcję razem z przyciskami.

## Nowości w 1.6.0

- **Plan zajęć**: synchronizacja obejmuje wcześniejsze dni semestru i nie usuwa z lokalnej kopii dni poza aktualizowanym zakresem.
- **Programy studiów i sylabusy KRK**: dokładniejsze dopasowanie kart przedmiotów, responsywny podgląd treści i tabel w aplikacji oraz lista dostępnych opcji przedmiotów wybieralnych.
- **Widżet**: motyw zgodny z ustawieniem aplikacji (systemowy, jasny, ciemny, AMOLED lub własny); nawigacja tylko o dzień, z większymi, kwadratowymi strzałkami.

## Najważniejsze funkcje (Telefon `:app`)

- **Pełna kopia lokalna (SQLite + cache HTML/JSON)**: plan zajęć, oceny (w tym ECTS, średnia i rozkład ocen), sprawdziany z punktacją, grupy zajęciowe, kalendarz akademicki, siatki KRK/sylabusy oraz Plan Ogólny są zapisywane lokalnie — aplikacja działa natychmiast i bez dostępu do internetu, a nieudane odświeżenie offline nie usuwa zapisanych danych.
- **Sprawdziany i punkty (`crstests`)**:
  - Obsługa drzewiastej struktury sprawdzianów i punktacji z USOS API PRz.
  - Podział na semestry i sortowanie od najnowszych do najstarszych, przełącznik **„Ukryj bez ocen”** w samej zakładce oraz podgląd ocen dopiero po kliknięciu wybranego przedmiotu.
  - Oznaczanie nowych/zaktualizowanych ocen i sprawdzianów kropką oraz przyciski oznaczania jako przeczytane (z opcją całkowitego wyłączenia w **Ustawieniach**).
- **Podświetlanie aktualnie trwających zajęć**: w planie zajęć oraz na widżecie trwające teraz zajęcia są wyróżnione ramką i kolorem akcentu na podstawie zegara systemu.
- **Odświeżanie przeciągnięciem (Pull-to-refresh)**: przeciągnięcie w dół/górę na dowolnym ekranie pobierającym dane odświeża wyłącznie bieżący widok.
- **Widżet planu zajęć (motyw aplikacji)**:
  - Korzysta wyłącznie z lokalnej bazy danych (działa offline), a kliknięcie widżetu otwiera bezpośrednio zakładkę **Plan** w aplikacji.
  - Większe, kwadratowe strzałki (`‹` / `›`) przesuwają plan o jeden dzień; kliknięcie daty wraca na *Dziś*.
  - Przycisk `↻` odświeżający plan z sieci prosto z widżetu.
  - Domyślny rozmiar **3×3** z możliwością powiększenia do **5×5**; kolorystyka podąża za trybem systemowym lub wybranym w aplikacji: jasnym, ciemnym, AMOLED albo własnym.
- **Plan Ogólny PRz**:
  - Pełne wsparcie parsera FET HTML dla **WEiI** (*Grupy*, *Prowadzący*, *Sale* na `pei.prz.edu.pl`) oraz **WMiFS** (z lokalnym cache HTML i podziałem na tygodnie **A / B**).
  - Jedno kliknięcie **„Importuj semestr”** uzupełnia lokalny plan zajęć na bieżący semestr z uwzględnieniem aktualnego tygodnia (A lub B).
  - Eksperymentalne wsparcie dla pozostałych wydziałów PRz (**WZ**, **WBMiL**, **WCh**, **WMT**, **WBIŚiA** — listy PDF/DOCX/XLS/USOSweb + podgląd w aplikacji).
  - Przydatne w wypadku gdy serwery USOS nie działają albo nie chcemy się logować.
- **Kafelki usług USOS API i stron PRz („Więcej”)**:
  - **Kalendarz akademicki PRz**: kolorowy kalendarz miesięczny z oznaczonymi tygodniami **A / B**, przerwami świątecznymi, dniami ustawowo wolnymi i sesjami egzaminacyjnymi, zasilany oficjalnymi harmonogramami z `w.prz.edu.pl`.
  - **Programy studiów i sylabusy KRK**: Twoje kierunki z USOS z bezpośrednim przejściem do siatki przedmiotów i sylabusów KRK wydziałów PRz (m.in. `weii.prz.edu.pl`, `wbmil.prz.edu.pl`), z grupowaniem specjalności według toku studiów (stacjonarne/niestacjonarne, I/II stopień) i klikalnymi kartami przedmiotów.
  - **Prace dyplomowe**: wyszukiwanie i podgląd szczegółów pracy (typ, tytuły PL/EN, język, wydział) oraz klikalne wizytówki autorów i promotorów.
  - **Budynki i mapa kampusu PRz**: interaktywna mapa (widok **Mapa Google / Satelita**) z pinezkami budynków PRz, filtrowaniem po kampusach, przyciskiem **Wyznacz trasę** oraz listą sal w każdym budynku.
  - **Katalog osób i wizytówki PRz**: profile pracowników i studentów wzbogacone o dane z wizytówek PRz (numer pokoju, telefon, terminy konsultacji i opis).
  - **Katalog przedmiotów** (wraz z opisami z sylabusów KRK), **Płatności i czesne**, **Ankiety studenckie**, **Aktualności PRz**, **Poczta USOS**.
- **Dowolny układ aplikacji**:
  - W ustawieniach (**Ustawienia → Dostosuj układ i kolejność**) możesz dla każdego modułu wybrać, czy ma być **Zakładką**, **Kafelkiem** w „Więcej” czy **Ukryty**, oraz dowolnie zmieniać ich kolejność.
- **Inteligentne powiadomienia i synchronizacja**:
  - Konfigurowalny interwał synchronizacji w tle (`Wyłączona`, `15 min`, `30 min`, `1 godz.`, `3 godz.`, `6 godz.`), opcja **Tylko Wi‑Fi** oraz osobne przełączniki co synchronizować (*Plan*, *Oceny*, *Sprawdziany*, *Grupy*).
  - Osobne powiadomienia o **nowych ocenach**, **nowych sprawdzianach** (z opcją ograniczenia tylko do pozycji z wpisaną oceną lub punktami), **zmianach w planie na najbliższe 2 tygodnie**, a także opcjonalne jednorazowe alerty o **awarii (downtime)** i **powrocie działania (uptime)** serwerów USOS PRz.
- **Motywy kolorystyczne**:
  - **Systemowy / Jasny / Ciemny / AMOLED** (czysta czerń `#000000`) oraz **Własny** (rozszerzona paleta kolorów do wyboru osobno dla tła bazowego, paska górnego, koloru głównego i akcentu).

- **Autoaktualizacja z GitHub Releases**: aplikacja automatycznie sprawdza nowe wydania na GitHubie (lub ręcznie w zakładce **Ustawienia**), pobiera `MATUsos.apk` z paskiem postępu i uruchamia instalator.
- **Android Auto**:
  - Wyświetlanie planu zajęć bezpośrednio w samochodzie z przełączaniem dni i wyróżnieniem aktualnie trwających zajęć (wymaga instalacji z parametrem źródła `com.android.vending`, np. przez KingInstaller lub `adb install -i "com.android.vending" -r MATUsos.apk`).

---

## Aplikacja na zegarek Wear OS (`:wear`)

- **Automatyczna synchronizacja Telefon ↔ Zegarek (Wearable Data Layer)**:
  - Każda zmiana planu, ocen lub motywu na telefonie automatycznie aktualizuje kopię lokalną na zegarku.
  - Zegarek przechowuje wyłącznie aktualne okno zajęć (od `-2` do `+21` dni) i sprawdza zmiany po hashu **SHA-256**, dzięki czemu nie marnuje pamięci ani baterii na zbędne transfery.
- **Kafelek Wear OS (Tile)**:
  - Wyświetla plan zajęć z pamięci lokalnej zegarka i podąża za motywem ustawionym na telefonie.
  - Strzałki `‹` / `›` zmieniają dni, a `▲` / `▼` przewijają zajęcia danego dnia; aktualnie trwające zajęcia są wyśrodkowane i podświetlone.
- **Aplikacja na zegarek**:
  - 3 kafelki na ekranie głównym: **Plan zajęć** (z obsługą **obrotowej tarczy**, np. w Galaxy Watch 6 Classic, do zmiany dni), **Ostatnie oceny** oraz **Odśwież dane** (wymusza sprawdzenie zmian na telefonie).

---

## Instalacja

### Telefon
1. Pobierz **`MATUsos.apk`** z zakładki [**Releases**](https://github.com/MATMANOFFICIAL/MATUsos/releases/latest).
2. Zainstaluj na telefonie z Androidem 8.0+ (zezwól na instalację z nieznanych źródeł, jeśli system o to poprosi).
3. W zakładce **Ustawienia** możesz połączyć się przez oficjalne **USOS API PRz** (`usosapps.prz.edu.pl`), wkleić link **iCal (`.ics`)** z USOSweb albo zaimportować plan swojej grupy z **Planu Ogólnego**.

### Zegarek Wear OS
1. Pobierz **`MATUsos-wear.apk`** z zakładki [**Releases**](https://github.com/MATMANOFFICIAL/MATUsos/releases/latest).
2. Zainstaluj na zegarku z Wear OS 3+ (np. przez `adb install MATUsos-wear.apk` lub aplikację typu *Wear Installer*).

---

## Budowanie ze źródeł

```bash
git clone https://github.com/MATMANOFFICIAL/MATUsos.git
cd MATUsos
./gradlew :app:test :app:assembleDebug :wear:assembleRelease
```

Gotowe pliki APK pojawią się w:
- `app/build/outputs/apk/debug/app-debug.apk`
- `wear/build/outputs/apk/release/wear-release.apk`

---

## AI Disclaimer

Aplikacja została zrobiona w dużej części przez modele AI przede wszystkim dla osobistego użytku autora. Używaj wedle uznania.
