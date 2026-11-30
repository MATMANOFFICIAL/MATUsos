<div align="center">
  <img src="logo.png" alt="MATUsos Logo" width="160" />

  # MATUsos

  **Nieoficjalny klient USOS dla Politechniki Rzeszowskiej (PRz) działający w trybie offline-first**

  [![Release](https://img.shields.io/github/v/release/MATMANOFFICIAL/MATUsos?color=D4A843&label=Pobierz%20APK&style=for-the-badge)](https://github.com/MATMANOFFICIAL/MATUsos/releases/latest)
  ![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-0E1D3B?style=for-the-badge)
  ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1E4E8C?style=for-the-badge)

</div>

---

## Najważniejsze funkcje

- **Pełna kopia lokalna (SQLite)**: plan zajęć, oceny, sprawdziany z punktacją oraz grupy zajęciowe są zapisywane lokalnie w bazie danych — aplikacja działa natychmiast i bez dostępu do internetu.
- **Widżet planu zajęć (Dark / Light Mode)**:
  - Korzysta wyłącznie z lokalnej bazy danych (działa offline).
  - Przewijanie o **dowolną liczbę dni w przód i w tył** (`‹` / `›` o 1 dzień, `«` / `»` o 7 dni, kliknięcie daty wraca na *Dziś*).
  - Przycisk `↻` odświeżający plan z sieci prosto z widżetu.
  - Domyślny rozmiar **3×3** z możliwością powiększenia do **5×5**, automatycznie podążający za motywem jasnym i ciemnym systemu.
- **Plan Ogólny WEiI PRz (`pei.prz.edu.pl`)**:
  - Przeglądanie planu ogólnego dla wybranego semestru (`Zima` / `Lato`), grupy i tygodnia **A / B** z lokalnym cache HTML.
  - Jedno kliknięcie **„Importuj semestr”** uzupełnia lokalny plan zajęć na bieżący semestr z uwzględnieniem aktualnego tygodnia (A lub B).
  - Przydatne w wypadku gdy serwery USOS nie działają albo nie chcemy się logować
- **Kafelki usług USOS API („Więcej”)**:
  - Kalendarz akademicki, Płatności i czesne, Ankiety studenckie, Aktualności PRz, Katalog przedmiotów, Katalog osób, Budynki i sale, Programy studiów, Prace dyplomowe, Poczta USOS.
- **Dowolny układ aplikacji**:
  - W ustawieniach (**Konto → Dostosuj układ i kolejność**) możesz dla każdego modułu wybrać, czy ma być **Zakładką**, **Kafelkiem** w „Więcej” czy **Ukryty**, oraz dowolnie zmieniać ich kolejność.
- **Inteligentne powiadomienia i synchronizacja**:
  - Konfigurowalny interwał synchronizacji w tle (`Wyłączona`, `15 min`, `30 min`, `1 godz.`, `3 godz.`, `6 godz.`), opcja **Tylko Wi‑Fi** oraz osobne przełączniki co synchronizować (*Plan*, *Oceny*, *Sprawdziany*, *Grupy*).
  - Osobne powiadomienia o **nowych ocenach**, **nowych sprawdzianach**, **zmianach w planie na najbliższe 2 tygodnie**, a także opcjonalne jednorazowe alerty o **awarii (downtime)** i **powrocie działania (uptime)** serwerów USOS PRz.
- **Dark Mode w barwach logo**:
  - Motyw **Systemowy / Jasny / Ciemny** w palecie granatu i złota.

---

## Instalacja

1. Pobierz najnowszy plik **`MATUsos.apk`** z zakładki [**Releases**](https://github.com/MATMANOFFICIAL/MATUsos/releases/latest).
2. Zainstaluj na telefonie z Androidem 8.0+ (zezwól na instalację z nieznanych źródeł, jeśli system o to poprosi).
3. W zakładce **Konto** możesz:
   - połączyć się przez oficjalne **USOS API PRz** (`usosapps.prz.edu.pl`),
   - wkleić link **iCal (`.ics`)** z USOSweb,
   - albo zaimportować plan swojej grupy bezpośrednio z **Planu Ogólnego WEiI PRz**.

---

## Budowanie ze źródeł

```bash
git clone https://github.com/MATMANOFFICIAL/MATUsos.git
cd MATUsos
./gradlew test assembleDebug
```

Gotowy plik APK pojawi się w `app/build/outputs/apk/debug/app-debug.apk`.

---

## AI Disclaimer

Aplikacja została zrobiona w dużej części przez modele AI przede wszystkim dla osobistego użytku autora. Używaj wedle uznania.
