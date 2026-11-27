# sendspin

Kopia biblioteki [sendspin-kmp](https://github.com/music-assistant/mobile-app/tree/sendspin-v0.2.0/sendspin-kmp)
0.2.0 od twórców Music Assistant, na licencji Apache 2.0 (plik `LICENSE`).

## Zmiany względem oryginału

- tylko Android: usunięte źródła iOS i publikowanie paczki,
- obsługa komend `volume` i `mute` roli odtwarzacza: nowe `VolumeControl` w `SendspinDeps`,
  zgłaszanie komend i poziomu głośności serwerowi, testy z tym związane.

Testy: `./gradlew :sendspin:testAndroidHostTest`
