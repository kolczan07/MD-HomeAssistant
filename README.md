# MD Home

Lekka aplikacja Home Assistant na monitor Hikvision DS-KH9510-WTE1(B) (Android 10).

## Etap 1: wideodomofon

Wymaga integracji [Hikvision Virtual Indoor Station](https://github.com/webysther/ha-hikvision-virtual-indoor-station)
w Home Assistant. Dzwonek, obraz, odbieranie, mówienie (przycisk) i otwieranie furtki.

## Etap 2: światła, przełączniki, CWU i ogrzewanie

Elementy wybiera się w aplikacji (Ustawienia → „Wybierz, co pokazywać” albo „Wybierz” na ekranie).
Przytrzymanie kafla światła ustawia jasność.

## Etap 3: muzyka

Sterowanie odtwarzaczami Music Assistant: odtwarzanie, głośność, playlisty i radio.

## Ekran startowy

Ustawienia → „Ustaw MD Home jako ekran startowy”. Fabryczny ekran monitora i inne aplikacje
są pod przyciskiem „Aplikacje”. Po trzech awariach w dwie minuty tryb wyłącza się sam.

## Instalacja

1. Pobierz `MD-Home.apk` z zakładki Releases.
2. Zainstaluj na monitorze (karta TF albo iVMS-4200).
3. Uruchom i w ustawieniach wybierz „Wpisz ustawienia z telefonu lub komputera”.
4. Token: profil użytkownika w HA → Bezpieczeństwo → Długoterminowe tokeny dostępu.
5. Użyj przycisków „Zezwól na mikrofon” i „Zezwól na wyskakujący ekran”, potem „Test: dzwonek za 10 s”.

## Aktualizacje

- **Wydanie:** utwórz tag `v0.4` (albo wydanie z takim tagiem na GitHubie). Workflow dołączy APK,
  a aplikacja sama zaproponuje aktualizację (sprawdza najwyżej co 6 godzin).
- **Debug:** Ustawienia → „Pobierz wersję debug” pobiera najnowszy build z `main`.

## Budowanie

Każdy push do `main` buduje APK w GitHub Actions i podmienia wydanie `debug`.
Podpis: sekrety repo `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
