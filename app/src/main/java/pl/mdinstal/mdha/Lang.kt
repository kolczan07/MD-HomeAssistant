package pl.mdinstal.mdha

/**
 * Język interfejsu. Polski jest podstawowy, a angielski dopisuje słownik [EN]:
 * kluczem jest polski tekst, więc kod i testy zostają bez zmian. Brak wpisu = polski tekst.
 * Teksty ze zmiennymi używają %s i %d, np. tr("Zły token %s", x).
 */
object Lang {
    @Volatile
    var code = "pl"

    val isEnglish get() = code == "en"

    fun tr(polish: String, vararg args: Any?): String {
        val text = if (isEnglish) EN[polish] ?: polish else polish
        return if (args.isEmpty()) text else text.format(*args)
    }

    internal val EN: Map<String, String> = mapOf(
        // Stany połączenia
        "połączono" to "connected", "łączenie" to "connecting", "brak połączenia" to "no connection",
        "zły token" to "bad token", "wyłączone" to "off",
        "Połączono" to "Connected", "Łączenie…" to "Connecting…", "Brak połączenia" to "No connection",
        "Zły token" to "Bad token",
        // Motywy, akcenty, sceny, grupy, dzwonki
        "Granat" to "Navy", "Jasny" to "Light", "Telefon" to "Phone", "Trzy tony" to "Three tones", "Mechaniczny" to "Mechanical",
        "Pomarańcz" to "Orange", "Żółć" to "Yellow", "Limonka" to "Lime", "Zieleń" to "Green", "Mięta" to "Mint",
        "Morski" to "Teal", "Cyjan" to "Cyan", "Błękit" to "Sky blue", "Indygo" to "Indigo", "Fiolet" to "Purple",
        "Magenta" to "Magenta", "Róż" to "Pink", "Czerwień" to "Red", "Koral" to "Coral", "Piasek" to "Sand",
        "Srebro" to "Silver",
        "Wzgórza" to "Hills", "Góry" to "Mountains", "Las" to "Forest", "Miasto" to "City", "Jezioro" to "Lake",
        "Własne zdjęcie" to "Own photo",
        "Światła" to "Lights", "Przełączniki" to "Switches", "CWU" to "Hot water", "Ogrzewanie" to "Heating",
        "Odtwarzacze" to "Players", "Kamery" to "Cameras", "Na dworze" to "Outside",
        // Tryby termostatu
        "Wyłączone" to "Off", "Włączone" to "On", "Grzanie" to "Heating", "Chłodzenie" to "Cooling",
        "Grzanie i chłodzenie" to "Heating and cooling", "Osuszanie" to "Dry", "Wentylator" to "Fan", "Eko" to "Eco",
        "Elektryczny" to "Electric", "Gaz" to "Gas", "Pompa ciepła" to "Heat pump", "Duże zużycie" to "High demand",
        "Wydajny" to "Performance", "Niedostępne" to "Unavailable", "niedostępne" to "unavailable",
        "Włączone · %d%%" to "On · %d%%",
        // Drzwi
        "Drzwi" to "Door", "Furtka" to "Gate", "Brama" to "Gate", "Otwórz drzwi" to "Open door", "Otwórz furtkę" to "Open gate",
        "Otwórz bramę" to "Open gate", "Otwórz: %s" to "Open: %s",
        // Ekrany
        "Światła i przełączniki" to "Lights and switches", "Światła (%d)" to "Lights (%d)",
        "Ciepła woda (CWU)" to "Hot water",
        "Tryb: %s" to "Mode: %s", "Brak połączenia z Home Assistant" to "No connection to Home Assistant",
        "Odtwarzacz niedostępny" to "Player unavailable", "Pobieram listę…" to "Loading the list…",
        "Pobieram listę z Home Assistanta…" to "Loading the list from Home Assistant…",
        "Nie można pobrać listy: %s" to "Could not load the list: %s",
        "Nie można otworzyć" to "Cannot open",
        // Plan domu
        "Plan domu" to "Floor plan",
        "Dom" to "Home",
        "Wczytuję plan…" to "Loading the plan…",
        "Nie ma pliku planu. Wgraj go w panelu WWW, zakładka „Plan domu”." to "There is no plan file. Upload it in the web panel, on the Floor plan tab.",
        "Na tym urządzeniu nie działa WebView, więc plan nie może się wyświetlić." to "WebView does not work on this device, so the plan cannot be shown.",
        "System zamknął plan, prawdopodobnie zabrakło pamięci. Spróbuj planu 2D." to "The system closed the plan, probably for lack of memory. Try a 2D plan.",
        "Nie można pokazać planu: %s" to "Could not show the plan: %s",
        "To nie jest plik planu" to "This is not a plan file",
        "Nie można zapisać planu" to "Could not save the plan",
        "Niepoprawny plan" to "Invalid plan",
        "Niedozwolona encja w planie" to "Entity not allowed on the plan",
        "Plan domu jest niedostępny" to "The floor plan is unavailable",
        "Nie wysłano pliku" to "No file was sent",
        "Plan zapisany" to "Plan saved",
        "Usunięto plan" to "Plan removed",
        // Domofon
        "Łączenie z kamerą…" to "Connecting to the camera…", "Błędny adres HA" to "Invalid HA address",
        "Rozmowa zakończona" to "Call ended", "Dzwoni: %s. Dotknij nazwy, aby przejść" to "%s is ringing. Tap the name to switch",
        "Nie udało się odebrać: %s" to "Could not answer: %s", "Nie udało się odrzucić: %s" to "Could not decline: %s",
        "Nie udało się rozłączyć: %s" to "Could not hang up: %s", "Brak połączenia z domofonem" to "No connection to the doorphone",
        "Brak dźwięku z wejścia: %s" to "No audio from the entrance: %s", "Możesz mówić" to "You can talk",
        "Mów teraz" to "Talk now", "Mikrofon nie działa" to "The microphone does not work",
        "Wejście nie przyjmuje dźwięku: %s" to "The entrance does not accept audio: %s",
        "Nie można odczytać encji z HA: %s" to "Could not read entities from HA: %s",
        "%s: odebrane na innym urządzeniu" to "%s: answered on another device",
        "Brak połączenia z HA" to "No connection to HA", "Podgląd kamery" to "Camera view", "Podgląd: %s" to "View: %s",
        "Połączenie zakończone: %s" to "Call ended: %s", "Włącz mikrofon" to "Turn on microphone",
        "Mówisz… (wycisz)" to "Talking… (mute)", "Słuchasz (wycisz)" to "Listening (mute)", "Mówisz…" to "Talking…",
        "Przytrzymaj i mów" to "Hold to talk", "Odrzuć" to "Decline", "Rozłącz" to "Hang up",
        "Nie można odczytać stanów: %s" to "Could not read states: %s",
        "Brak połączenia, nie ustawiono wartości" to "No connection, value not set",
        "Nie udało się: %s" to "Failed: %s", "Obraz jest za duży" to "The image is too large",
        "Nie można odczytać obrazu" to "Could not read the image", "Nie można zapisać zdjęcia" to "Could not save the photo",
        // Aktualizacje
        "Dostępna wersja %s" to "Version %s available", "Później" to "Later",
        "Zezwól tej aplikacji na instalowanie, wróć i naciśnij ponownie." to "Allow this app to install apps, come back and press again.",
        "Pobrano. Potwierdź instalację w oknie Androida." to "Downloaded. Confirm the installation in the Android window.",
        "Nie udało się: %s" to "Failed: %s", "brak sieci" to "no network",
        "Nie udało się sprawdzić: %s" to "Could not check: %s", "Nie ma wydania debug" to "There is no debug release",
        "Nie ma jeszcze żadnego wydania" to "There is no release yet", "Masz najnowszą wersję (%s)" to "You have the latest version (%s)",
        // Głośnik
        "wyłączony" to "off", "brak adresu Music Assistant" to "no Music Assistant address",
        "błąd: %s" to "error: %s", "połączony z %s" to "connected to %s", "ponawianie połączenia" to "reconnecting",
        "serwer odrzucił połączenie" to "the server rejected the connection",
        "nie udało się uruchomić na tym monitorze" to "could not start on this monitor",
        // Ustawienia
        "Zapisano, łączę z Home Assistant" to "Saved, connecting to Home Assistant",
        "Dzwonek za 10 s. Wróć teraz na ekran startowy monitora." to "Ringing in 10 s. Go back to the monitor's home screen now.",
        "Tapeta na pozostałych ekranach pojawi się po ich ponownym otwarciu" to "The wallpaper on the other screens appears when you reopen them",
        "Zdjęcie wgrasz w panelu WWW, w zakładce „Wygląd”" to "Upload the photo in the web panel, on the “Appearance” tab",
        "Własne zdjęcie jest wgrane." to "An own photo is uploaded.",
        "Własne zdjęcie wgrasz w panelu WWW, zakładka „Wygląd”: %s" to "Upload an own photo in the web panel, “Appearance” tab: %s",
        "Własne zdjęcie wgrasz w panelu WWW (wymaga sieci monitora)." to "Upload an own photo in the web panel (the monitor needs a network).",
        "Odsłuch po zakończeniu rozmowy" to "Preview plays after the call ends",
        "Kodu jeszcze nie ma. Włącz „Monitor jako głośnik”, naciśnij „Zapisz” i poczekaj, aż stan pokaże połączenie." to
            "There is no code yet. Turn on “Monitor as a speaker”, press “Save” and wait until the status shows a connection.",
        "2. Wklej kod. Skopiujesz go w panelu WWW, w zakładce „Muzyka”.\n\n%s" to "2. Paste the code. You can copy it in the web panel, on the “Music” tab.\n\n%s",
        "Przywrócono ekran startowy monitora" to "The monitor's home screen was restored",
        "Monitor będzie startował od razu w MD Home. Fabryczny ekran i inne aplikacje otworzysz przyciskiem „Aplikacje”. Wyłączysz to tutaj; po serii awarii wyłączy się samo." to
            "The monitor will start straight in MD Home. Open the factory screen and other apps with the “Apps” button. You can turn this off here; after a series of crashes it turns itself off.",
        "Włącz" to "Turn on", "Anuluj" to "Cancel", "Zapisz" to "Save",
        "Nie można uruchomić panelu. Sprawdź sieć monitora." to "Cannot start the panel. Check the monitor's network.",
        "Panel działa bez hasła." to "The panel works without a password.", "Zaloguj się swoim hasłem." to "Sign in with your password.",
        "Ustaw hasło albo wybierz pracę bez hasła, tutaj lub w przeglądarce." to "Set a password or choose to work without one, here or in the browser.",
        "Będąc w tej samej sieci, otwórz w przeglądarce:\n\n%s\n\n%s" to "On the same network, open in a browser:\n\n%s\n\n%s",
        "Zmień hasło" to "Change password", "Ustaw hasło" to "Set password", "Bez hasła" to "No password",
        "co najmniej %d znaków" to "at least %d characters", "Hasło panelu WWW" to "Web panel password",
        "Nie wpisano hasła, nic nie zmieniono" to "No password entered, nothing changed",
        "Panel działa bez hasła" to "The panel works without a password", "Hasło zapisane" to "Password saved",
        "Przywróć ekran startowy monitora" to "Restore the monitor's home screen",
        "Ustaw MD Home jako ekran startowy" to "Set MD Home as the home screen",
        "Stan połączenia: %s" to "Connection status: %s", "Więcej opcji w przeglądarce: %s" to "More options in the browser: %s",
        "Brak sieci" to "No network", "Głośnik: %s" to "Speaker: %s",
        "Wersja MD Home" to "MD Home version", "Procesor" to "CPU", "Monitor działa od" to "Monitor uptime", "Aplikacja działa od" to "App uptime", "Ekran startowy systemu" to "System home screen", "MD Home jako startowy" to "MD Home as home screen", "Aplikacja" to "App", "Dane (z cache)" to "Data (with cache)", "W tym cache" to "Of which cache", "Razem" to "Total", "Statystyki systemu" to "System statistics", "Plik APK" to "APK file", "Biblioteki natywne" to "Native libraries", "Pobrane aktualizacje" to "Downloaded updates", "Wolna pamięć RAM" to "Free RAM", "System zgłasza brak pamięci" to "System reports low memory", "Wyświetlanie nad innymi" to "Display over other apps", "Instalowanie aktualizacji" to "Installing updates", "Ekran" to "Screen", "Domofon" to "Doorphone", "Głośnik" to "Speaker", "Aktualizacja" to "Update", "Mikrofon" to "Microphone",
        "włączony" to "on", "wyłączony" to "off", "niedostępne: %s" to "unavailable: %s", "%s z %s" to "%s of %s", "tak" to "yes", "nie" to "no",
        "jest" to "granted", "brak" to "missing", "brak dostępu" to "no access", "sprawdzam…" to "checking…", "nie ma wydania" to "no release",
        "pobieranie %d%%" to "downloading %d%%", "instalator: %s" to "installer: %s",
        "== pamięć (najnowsze na górze) ==" to "== memory (newest first) ==", "== dziennik ==" to "== log ==",
        "Zapisano" to "Saved", "Brak obrazu" to "No picture", "Zamknij" to "Close", "Nie ma takiej strony" to "No such page", "Niepoprawne dane" to "Invalid data", "Nie ma takiego adresu" to "No such address", "Język" to "Language", "Wersja %s" to "Version %s", "Domofon: %s" to "Doorphone: %s",
        "Wersja %s · Android %s · %s" to "Version %s · Android %s · %s", "Procesor: %s" to "CPU: %s",
        "Home Assistant: %s" to "Home Assistant: %s", "Mikrofon: %s" to "Microphone: %s", "zgoda jest" to "granted",
        "brak zgody" to "not granted", "Wyświetlanie nad innymi: %s" to "Display over other apps: %s",
        "Ekran startowy systemu: %s" to "System home screen: %s",
        "Pamięć (najnowsze na górze, najwięcej od startu: %d MB):" to "Memory (newest first, peak since start: %d MB):",
        "Dziennik:" to "Log:", "Ostatnia awaria:" to "Last crash:", "Parowanie z Music Assistant" to "Pairing with Music Assistant",
        "1. W Music Assistant: Ustawienia → Odtwarzacze → %s → konfiguracja (parowanie).\n" to "1. In Music Assistant: Settings → Players → %s → configuration (pairing).\n",
        "MD Home jako ekran startowy" to "MD Home as the home screen", "Panel WWW" to "Web panel",
        "Szukam pliku debug…" to "Looking for the debug file…", "Sprawdzam…" to "Checking…", "Wersja debug" to "Debug version",
        "Monitor nie ma tego ekranu w ustawieniach" to "The monitor has no such screen in settings",
        "oczekiwanie" to "waiting", "zarejestrowane" to "registered", "stacja niezarejestrowana" to "station not registered", "uruchamianie" to "starting", "wymaga parowania w Music Assistant" to "needs pairing in Music Assistant",
        "niezgodna wersja Music Assistant" to "incompatible Music Assistant version", "Rozmiar: %d MB" to "Size: %d MB",
        "Pobierz i zainstaluj" to "Download and install", "Pobieranie… %d%%" to "Downloading… %d%%",
        "Pobieranie… 0%" to "Downloading… 0%", "Dotknij, aby zobaczyć" to "Tap to view", "Połączenie z HA" to "HA connection",
        "Zgoda jest" to "granted", "Tryb: %s" to "Mode: %s", "Polski" to "Polski", "English" to "English",
        // Panel WWW: komunikaty z aplikacji
        "Łączę ponownie" to "Reconnecting", "Trwa pobieranie aktualizacji, spróbuj później" to "An update is downloading, try later",
        "Usunięto zdjęcie" to "Photo removed", "Usunięto zapis ostatniej awarii" to "The last crash record was removed",
        "Włączono. Jeśli monitor zapyta, wybierz na nim MD Home." to "Turned on. If the monitor asks, choose MD Home on it.",
        "Restartuję aplikację. Odśwież stronę za chwilę." to "Restarting the app. Refresh the page in a moment.",
        "Wysłano na monitor" to "Sent to the monitor",
        "Wysłano, ale bez zgody „Wyświetlanie nad innymi” monitor może to zablokować" to "Sent, but without the “Display over other apps” permission the monitor may block it",
        "Nie udało się: %s" to "Failed: %s", "Aktualizacja już trwa: %s" to "An update is already in progress: %s",
        "masz najnowszą wersję (%s)" to "you have the latest version (%s)", "dostępna wersja %s" to "version %s available",
        "pobrano, potwierdź instalację na monitorze" to "downloaded, confirm the installation on the monitor",
        "pobrano, ale bez zgody „Wyświetlanie nad innymi” instalator może się nie otworzyć" to "downloaded, but without the “Display over other apps” permission the installer may not open",
        "błąd: %s" to "error: %s", "Rozpoczęto. Postęp widać w diagnostyce." to "Started. Progress is visible in diagnostics.",
        "Gram na monitorze: %s" to "Playing on the monitor: %s",
        "Ustawienia zapisane z przeglądarki" to "Settings saved from the browser",
        // Panel WWW: błędy serwera
        "Błąd aplikacji" to "Application error", "Otwórz panel po adresie IP monitora." to "Open the panel using the monitor's IP address.",
        "Odrzucone żądanie" to "Request rejected", "Zaloguj się" to "Sign in", "Nie ma zdjęcia" to "There is no photo",
        "Nie wysłano zdjęcia" to "No photo was sent", "Zdjęcie zapisane" to "Photo saved", "Nieznana czynność" to "Unknown action",
        "Tapeta ze zdjęcia jest niedostępna" to "Photo wallpaper is unavailable",
        "Wybór już zrobiono. Odśwież stronę." to "The choice was already made. Refresh the page.",
        "Najpierw ustaw hasło." to "Set a password first.", "Złe hasło." to "Wrong password.",
        "Złe obecne hasło." to "Wrong current password.", "Za dużo prób. Spróbuj za %d s." to "Too many attempts. Try again in %d s.",
        "Hasło musi mieć co najmniej %d znaków." to "The password must have at least %d characters.",
        "Hasło jest za długie." to "The password is too long.",
        "Pole %s musi być liczbą od %d do %d" to "Field %s must be a number from %d to %d",
        "Niepoprawny wybór encji" to "Invalid entity selection", "Niepoprawny wybór: %s" to "Invalid selection: %s",
        "Za dużo elementów w grupie %s" to "Too many items in group %s",
        "Panel działa bez hasła, więc przy zmianie adresu wpisz też ponownie: %s" to "The panel works without a password, so when you change the address also re-enter: %s",
        "token" to "token", "hasło stacji" to "station password",
    )
}
