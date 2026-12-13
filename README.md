<img width="4080" height="3060" alt="1000066228" src="https://github.com/user-attachments/assets/b9337d95-278e-475b-93b5-13f98248a4e8" />
# MD Home

Lekka aplikacja Home Assistant na monitor Hikvision DS-KH9510-WTE1(B) (Android 10).

## Ekran główny

Duży zegar na tle krajobrazu: w dzień ze słońcem, w nocy z księżycem (według encji `sun.sun` z HA,
a bez niej według zegara: noc od 20 do 6). Pod zegarem odczyty „Na dworze”, „W domu” i „Woda”.
Biorą się z encji wybranych w grupach „Na dworze” (czujnik temperatury, a bez niego pogoda),
„Ogrzewanie” i „CWU”.
Na dole pasek: Domofon, Światła, Ogrzewanie, Muzyka, Aplikacje, Ustawienia.

## Wygląd

Ustawienia → „Wygląd” (te same opcje są w panelu WWW, zakładka „Wygląd”). Zmiany działają od razu.

- Motyw: Granat (domyślny), AMOLED (czarne tło) i Jasny. Ekran domofonu zostaje ciemny, bo leży na
  obrazie z kamery.
- Kolor akcentu: pomarańcz, zieleń, błękit, fiolet i róż.
- Tapeta ekranu głównego: scena z aplikacji (Wzgórza, Góry, Las, Miasto, Jezioro; w dzień ze słońcem,
  w nocy z księżycem) albo własne zdjęcie. Zdjęcie wgrywa się w panelu WWW; przeglądarka zmniejsza je
  przed wysłaniem, a monitor trzyma jedną kopię (do 1280 px). Można je usunąć w ustawieniach lub w panelu.
- Opcja „Tapeta także na pozostałych ekranach” kładzie przyciemnioną tapetę pod resztą ekranów.

## Dzwonki

Ustawienia → „Dzwonek”: Ding-dong, Westminster, Trzy tony, Gong, Mechaniczny, Telefon. Dźwięki
generuje aplikacja. Dotknięcie wybiera i odtwarza dzwonek; to samo działa w panelu WWW.

## Etap 1: wideodomofon

Wymaga integracji [Hikvision Virtual Indoor Station](https://github.com/webysther/ha-hikvision-virtual-indoor-station)
w Home Assistant. Dzwonek, obraz, odbieranie, mówienie (przycisk) i otwieranie zamka.

## Dwa wejścia

Aplikacja obsługuje dwie stacje bramowe, domyślnie nazwane „Drzwi” i „Furtka”. Dotychczasowa
stacja zostaje pierwsza, razem z zapisanymi ustawieniami. Żeby dodać drugą:

1. W Home Assistant dodaj integrację Hikvision Virtual Indoor Station jeszcze raz, dla nowej stacji.
2. W nowej stacji ustaw VoIP na adres Home Assistanta, tak jak w pierwszej.
3. W MD Home (Ustawienia → Domofon albo panel WWW) wpisz nazwę, IP, użytkownika, hasło i numer
   zamka drugiego wejścia. Dzwonek każdego wejścia wybierzesz osobno.

Dzwonek pokazuje obraz i nazwę właściwego wejścia, a przycisk otwiera to wejście. Przyciski na
obrazie przełączają podgląd. Gdy dzwonią oba, na ekranie zostaje pierwsze, a drugie można wybrać
zielonym przyciskiem. Drugi dzwonek w trakcie rozmowy odzywa się raz i nie przerywa jej;
przejście do niego kończy trwającą rozmowę.

## Etap 2: światła, przełączniki, CWU i ogrzewanie

Elementy wybiera się w Ustawieniach → „Elementy” → „Wybierz, co pokazywać”.
Przytrzymanie światła ustawia jasność.

## Etap 3: muzyka

Sterowanie odtwarzaczami Music Assistant: odtwarzanie, głośność, playlisty i radio. Ekran muzyki
pokazuje dużą okładkę na rozmytym tle z tej samej okładki, tytuł, wykonawcę i album oraz pasek
postępu z czasem (przewijanie, gdy odtwarzacz je obsługuje). Odtwarzacze, Playlisty i Radio są w
górnym pasku. Na ekranie głównym, nad paskiem, jest mini-odtwarzacz z okładką i przyciskami;
pokazuje się, gdy coś gra albo jest wstrzymane, a dotknięcie otwiera ekran muzyki.

## Przełączanie kamer w domofonie

Ustawienia → „Elementy” → „Wybierz, co pokazywać” → „Kamery” i zaznacz kamery z Home Assistant. Na ekranie
domofonu na obrazie pojawią się przyciski: wejścia i wybrane kamery. Przełączanie zmienia tylko
obraz, rozmowa trwa dalej. Nowy dzwonek zawsze pokazuje dzwoniące wejście. Obraz z dodatkowych kamer to
szybko odświeżane zdjęcia z HA, więc jest mniej płynny niż ze stacji.

## Pamięć monitora

Firmware Hikvision ogranicza obce aplikacje (noty wydania: 500 MB RAM i 30% procesora), a po
przekroczeniu limitu system może je zamykać. Dlatego:

- ekran domofonu bez trwającego połączenia zamyka się po 2 minutach bez dotknięcia,
- nie zostawiaj w tle innych ciężkich aplikacji (np. aplikacji Home Assistant),
- w Ustawieniach, w sekcji „Diagnostyka”, widać zużycie z ostatnich godzin, także sprzed zamknięcia
  aplikacji. Zdjęcie tej listy wystarczy, żeby znaleźć przyczynę,
- gdyby obraz ze stacji zużywał za dużo, zaznacz w ustawieniach „Mniejszy strumień wideo”.

## Rozmowa bez przycisku

Po odebraniu mikrofon włącza się sam, a kierunek dźwięku przełącza się głosem (stacja
bramowa i tak nie przenosi dobrze obu stron naraz). Przycisk na ekranie rozmowy wycisza
mikrofon. W ustawieniach można zmienić czułość albo wrócić do „przytrzymaj i mów”.

## Monitor jako głośnik

1. Ustawienia → „Muzyka” → zaznacz „Monitor jako głośnik Music Assistant”. Adres MA zostaw pusty, jeśli
   działa jako dodatek w Home Assistant (porty 8095 i 8927 muszą być dostępne w sieci).
2. W Music Assistant skonfiguruj nowy odtwarzacz „Monitor” i wklej kod parowania. Kod
   skopiujesz w panelu WWW, w zakładce „Muzyka”.
3. W MD Home: Ustawienia → „Elementy” → „Wybierz, co pokazywać” → „Odtwarzacze” → zaznacz „Monitor”.

Głośność i wyciszenie odtwarzacza „Monitor” działają w Music Assistant i Home Assistant jak
przy innych głośnikach. Suwak ustawia głośność multimediów monitora (ma ona kilkanaście stopni);
wyciszenie ucisza tylko muzykę, dzwonek zostaje. W czasie dzwonka i rozmowy muzyka milknie.

Wykorzystywana jest biblioteka sendspin-kmp od twórców Music Assistant (Apache 2.0), z dodaną
obsługą głośności: katalog [sendspin](sendspin/README.md).

## Ekran startowy

Ustawienia → „System” → „Ustaw MD Home jako ekran startowy”. Fabryczny ekran monitora i inne aplikacje
są pod przyciskiem „Aplikacje”. Po trzech awariach w dwie minuty tryb wyłącza się sam (podobnie głośnik).

## Instalacja

1. Pobierz `MD-Home.apk` z zakładki Releases.
2. Zainstaluj na monitorze (karta TF albo iVMS-4200).
3. Uruchom, w ustawieniach („Połączenie”) wybierz „Panel WWW” i otwórz pokazany adres w przeglądarce.
4. Token: profil użytkownika w HA → Bezpieczeństwo → Długoterminowe tokeny dostępu.
5. W „System” użyj przycisków „Zezwól na mikrofon” i „Zezwól na wyskakujący ekran”, potem
   w „Dzwonek” wybierz „Test: dzwonek za 10 s”.

## Panel WWW

`http://IP_MONITORA:8765` w sieci lokalnej: wszystkie ustawienia, wybór i kolejność encji,
diagnostyka (pamięć, dziennik, awarie, parametry ekranu), kopia ustawień, aktualizacje
i przełączanie ekranów monitora. Na monitorze albo przy pierwszym wejściu wybiera się raz:
jedno hasło lub panel bez hasła; wybór można później zmienić. Bez hasła każdy w sieci domowej
może zmieniać ustawienia, a zmiana adresu HA lub stacji wymaga ponownego wpisania tokenu lub
hasła stacji. Kopia ustawień nie zawiera tokenu ani haseł. Połączenie jest zwykłym HTTP
(bez szyfrowania): nie wystawiaj portu poza sieć domową.
