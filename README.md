<div align="center">
  <img src="logo.png" alt="MATUsos Logo" width="160" />

  # MATUsos

  **Nieoficjalny klient USOS dla Politechniki Rzeszowskiej (PRz) na telefon i zegarek Wear OS działający w trybie offline-first**

  [![Release](https://img.shields.io/github/v/release/MATMANOFFICIAL/MATUsos?color=D4A843&label=Pobierz%20APK&style=for-the-badge)](https://github.com/MATMANOFFICIAL/MATUsos/releases/latest)
  ![Platform](https://img.shields.io/badge/Android-8.0%2B%20%7C%20Wear%20OS%203%2B-0E1D3B?style=for-the-badge)
  ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1E4E8C?style=for-the-badge)

</div>

---

## Najważniejsze funkcje (Telefon `:app`)

- **Pełna kopia lokalna (SQLite)**: plan zajęć, oceny, sprawdziany z punktacją oraz grupy zajęciowe są zapisywane lokalnie w bazie danych — aplikacja działa natychmiast i bez dostępu do internetu.
- **Podświetlanie aktualnie trwających zajęć**: w planie zajęć oraz na widżecie trwające teraz zajęcia są wyróżnione ramką i kolorem akcentu na podstawie zegara systemu.
- **Widżet planu zajęć (Dark / Light Mode)**:
  - Korzysta wyłącznie z lokalnej bazy danych (działa offline).
  - Przewijanie o **dowolną liczbę dni w przód i w tył** (`‹` / `›` o 1 dzień, `«` / `»` o 7 dni, kliknięcie daty wraca na *Dziś*).
  - Przycisk `↻` odświeżający plan z sieci prosto z widżetu.
  - Domyślny rozmiar **3×3** z możliwością powiększenia do **5×5**, automatycznie podążający za motywem jasnym i ciemnym systemu.
- **Plan Ogólny PRz**:
  - Pełne wsparcie parsera FET HTML dla **WEiI** (*Grupy*, *Prowadzący*, *Sale* na `pei.prz.edu.pl`) oraz **WMiFS** (z lokalnym cache HTML i podziałem na tygodnie **A / B**).
  - Jedno kliknięcie **„Importuj semestr”** uzupełnia lokalny plan zajęć na bieżący semestr z uwzględnieniem aktualnego tygodnia (A lub B).
  - Eksperymentalne wsparcie dla pozostałych wydziałów PRz (**WZ**, **WBMiL**, **WCh**, **WMT**, **WBIŚiA** — listy PDF/DOCX/XLS/USOSweb + podgląd w aplikacji).
  - Przydatne w wypadku gdy serwery USOS nie działają albo nie chcemy się logować.
- **Kafelki usług USOS API („Więcej”)**:
  - Kalendarz akademicki, Płatności i czesne, Ankiety studenckie, Aktualności PRz, Katalog przedmiotów, Katalog osób, Budynki i sale, Programy studiów, Prace dyplomowe, Poczta USOS.
- **Dowolny układ aplikacji**:
  - W ustawieniach (**Konto → Dostosuj układ i kolejność**) możesz dla każdego modułu wybrać, czy ma być **Zakładką**, **Kafelkiem** w „Więcej” czy **Ukryty**, oraz dowolnie zmieniać ich kolejność.
- **Inteligentne powiadomienia i synchronizacja**:
  - Konfigurowalny interwał synchronizacji w tle (`Wyłączona`, `15 min`, `30 min`, `1 godz.`, `3 godz.`, `6 godz.`), opcja **Tylko Wi‑Fi** oraz osobne przełączniki co synchronizować (*Plan*, *Oceny*, *Sprawdziany*, *Grupy*).
  - Osobne powiadomienia o **nowych ocenach**, **nowych sprawdzianach**, **zmianach w planie na najbliższe 2 tygodnie**, a także opcjonalne jednorazowe alerty o **awarii (downtime)** i **powrocie działania (uptime)** serwerów USOS PRz.
- **Motywy kolorystyczne**:
  - **Systemowy / Jasny / Ciemny / AMOLED** (czysta czerń `#000000`) oraz **Własny** (niezależny wybór tła bazowego, paska górnego, koloru głównego i akcentu).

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
3. W zakładce **Konto** możesz połączyć się przez oficjalne **USOS API PRz** (`usosapps.prz.edu.pl`), wkleić link **iCal (`.ics`)** z USOSweb albo zaimportować plan swojej grupy z **Planu Ogólnego**.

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
