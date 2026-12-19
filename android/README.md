# Dzióbek – APK (Android)

Aplikacja to okno (WebView) z hubem `https://kvbasawicki.github.io/dzi-bek-app/hub/` – Pracka, Abelo i Słowniczek w jednej aplikacji.
To aktualizacja dotychczasowego APK Pracki (ten sam pakiet), więc Pracka zostaje zalogowana. Zbuduj na tym samym komputerze co poprzednie APK – wtedy podpis się zgadza i telefon zainstaluje je jako aktualizację, bez usuwania danych.
**Aktualizacje idą przez `index.html` w repo** – po podmianie pliku na GitHubie aplikacja przy następnym uruchomieniu (z internetem) wczyta nową wersję. APK przebudowujesz tylko, gdy zmienia się coś w tym folderze (ikona, nazwa, zachowanie okna).

## Budowanie APK (Android Studio)
1. Android Studio → **Open** → wskaż folder `android` (ten).
2. Poczekaj na „Gradle sync” (za pierwszym razem pobiera Gradle i SDK; jeśli zaproponuje aktualizację wtyczki – można się zgodzić).
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
4. Gotowy plik: `app/build/outputs/apk/debug/app-debug.apk` – wyślij na telefon i zainstaluj (zgoda na instalację z nieznanych źródeł).

Wersja „release” z własnym podpisem: **Build → Generate Signed App Bundle / APK → APK**. Zachowaj plik klucza (.jks) – kolejne wersje APK muszą być podpisane tym samym kluczem, inaczej telefon nie pozwoli zaktualizować aplikacji bez odinstalowania (a odinstalowanie usuwa dane z telefonu – zsynchronizuj je wcześniej).

## Jak działa
- Z internetem: zawsze świeży `index.html` z repo. Bez internetu: ostatnia wczytana wersja z pamięci.
- Dane (localStorage) zostają w aplikacji; synchronizacja z repo jak w przeglądarce (hasło + token za pierwszym razem). Dane w APK są osobne od danych w przeglądarce telefonu – po instalacji połącz synchronizację.
- Linki zewnętrzne (Mapy, Gmail, mail, GitHub) otwierają się w aplikacjach telefonu.
- Przycisk Wstecz: zamyka okno/menu w otwartej zakładce → wraca do Pracki → zamyka aplikację.
- Abelo: podawane pod `…/dzi-bek-app/hub/abelo/` (pobierane z abelopracownia.github.io/abelo-app/, bez internetu ostatnia pobrana wersja albo ta z instalacji – `assets/abelo.html`). Natywny wybór zdjęć i zapis eksportu jak w APK Abelo (`AndroidBridge`).
- Wybór plików (`<input type=file>`) i zapis eksportu Słowniczka (`KDApp.saveFile`).
- Pasek statusu w kolorze otwartej zakładki (hub wywołuje `DziobekApp.setBar`).

Pakiet: `io.github.kvbasawicki.dziobek`, wersja 2.0 (versionCode 2), minSdk 24 (Android 7), targetSdk 34.
