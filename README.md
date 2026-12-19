# Dzióbek Pracka

Dziennik zajęć instruktora: kalendarz, obecność, placówki, pracki, podgrupy dzieci, mail z obecnością, serduszka. Działa w przeglądarce (PWA) i jako aplikacja Android (folder `android/`). Zbudowana na Edukido Dziennik v6.0 (build 61), z własnymi danymi i synchronizacją, niezależnymi od `edu-app`.

## Publikacja (GitHub Pages)
1. Wrzuć zawartość tego folderu do głównego katalogu repozytorium `dzi-bek-app` (gałąź `main`).
2. Settings → Pages → Source: *Deploy from a branch* → `main` / `/ (root)` → Save.
3. Po chwili aplikacja będzie pod adresem `https://kvbasawicki.github.io/dzi-bek-app/`.
4. Na telefonie: otwórz adres → Udostępnij / menu → „Dodaj do ekranu głównego”.

## Android (APK)
Projekt Android Studio w folderze `android/` – instrukcja w `android/README.md`. APK otwiera tę stronę, więc aktualizacje idą przez `index.html`; APK przebudowujesz tylko przy zmianie ikony/nazwy/okna.

## Synchronizacja
- Dane: `data/edukido-data.json` (szyfrowane AES-256 hasłem), klucz tokenu: `data/key.json` – oba w tym repo.
- Pierwsze połączenie: hasło + token GitHub z dostępem do `dzi-bek-app` (Contents: odczyt i zapis). Kolejne urządzenia – samo hasło.
- Dane w przeglądarce pod kluczami `edukido-alt-*`, żeby nie mieszały się z `edu-app` (ta sama domena `kvbasawicki.github.io`).

Developer Tools: menu → 3 szybkie stuknięcia w stopkę z wersją.

## Serduszka (push)
- Ustawienia w Developer Tools → „Serduszka 💜”, osobno na każdym telefonie (podpis, kanał drugiej osoby, mój kanał do subskrypcji w aplikacji ntfy).
- Wysyłka idzie przez GitHub: aplikacja zapisuje `data/ping.json` (skrót kanału, podpis, wiadomość), a workflow `.github/workflows/serduszko.yml` wysyła push do ntfy.sh (ok. 20–60 s).
- Sekret repo `NTFY_TOPICS` (Settings → Secrets and variables → Actions): oba kanały „Mój kanał”, oddzielone spacją. Po utworzeniu nowego kanału trzeba go tu dopisać.
- Gdy push nie dochodzi: zakładka Actions → przebieg „Serduszko”.

Numer wersji: stałe `VERSION` i `BUILD` w `index.html` (aktualnie v5.0 build 60). Historia zmian: `CHANGELOG.md`.


## Hub „Dzióbek” (folder `hub/`)
Pracka, Abelo i Słowniczek w jednej aplikacji: https://kvbasawicki.github.io/dzi-bek-app/hub/
- iPhone: otwórz adres w Safari → Udostępnij → Do ekranu początkowego.
- Android: APK z folderu `android/` (otwiera hub; to aktualizacja dawnego APK Pracki).
- Ekran startowy z losowym pytaniem, potem dolny pasek Pracka · Abelo · Słowniczek i serduszko.
- Pracka w hubie działa w trybie `?hub` (od build 71). Abelo i Słowniczek bez zmian, każda aplikacja aktualizuje się przez swoje repo.
