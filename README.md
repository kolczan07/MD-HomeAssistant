<h1 align="center">MD Home</h1>

<p align="center">
  <b>A fast, good-looking Home Assistant dashboard and video doorphone for the Hikvision DS-KH9510-WTE1(B) indoor station.</b>
</p>

<p align="center">
  <img width="720" alt="MD Home running on a Hikvision DS-KH9510 indoor station" src="https://github.com/user-attachments/assets/b9337d95-278e-475b-93b5-13f98248a4e8" />
</p>

The stock Home Assistant app is sluggish on the DS-KH9510's modest hardware (Android 10, 2 GB RAM),
and Hikvision's firmware limits third-party apps. MD Home is a small native app built for exactly
this one device: instant start-up, a calm home screen, a real doorphone, lights, heating, music
and a web panel for configuring everything from your laptop.

> The interface comes in Polish (default) and English. Switch it under **Settings → Appearance → Language**;
> the web panel follows the same choice. Screen names in this README use the English labels.

## Highlights

- **Video doorphone**: ring, live picture, answer, talk (hands-free by voice), unlock. Two door
  stations supported (for example front door and garden gate).
- **Home screen** with a large clock over a day/night scene, outdoor / indoor / hot water readings
  and a mini music player.
- **Themes and wallpaper**: Navy, AMOLED or Light theme, a 16-colour accent palette, five built-in
  scenes or your own photo.
- **Lights, switches, heating and hot water** from the Home Assistant entities you pick.
- **Music** through Music Assistant, with big cover art, a blurred backdrop, a seekable progress
  bar, and the monitor itself as a speaker.
- **Web panel** on port 8765 for all settings, diagnostics, backups and updates.
- **Self-updating**: the app checks GitHub releases and offers new versions.

## Requirements

| What | Notes |
| --- | --- |
| Hikvision DS-KH9510-WTE1(B) | Android 10, 1024 x 600. Other Android devices may work but are not the target. |
| Home Assistant | With a long-lived access token. |
| [Hikvision Virtual Indoor Station](https://github.com/webysther/ha-hikvision-virtual-indoor-station) | Home Assistant integration that provides the doorphone. |
| [Music Assistant](https://music-assistant.io) | Optional, for the music screen and for using the monitor as a speaker. |

## Install

1. Download `MD-Home.apk` from the [Releases](https://github.com/kolczan07/MD-HomeAssistant/releases) page.
2. Install it on the monitor (TF card or iVMS-4200).
3. Start the app. In **Settings → Connection** choose **Web panel** and open the address it shows in a browser.
4. Create a long-lived token in Home Assistant (profile → Security → Long-lived access tokens) and
   paste it into the panel together with your Home Assistant URL.
5. In **System**, use *Allow microphone* and *Allow pop-up screen*, then in **Ringtone** run
   *Test: ring in 10 s*.

Later versions install over the top; the app also offers updates by itself.

## Home screen

A large clock over a landscape that follows `sun.sun` from Home Assistant (without it, night is
20:00 to 06:00): sun by day, moon by night. Below it are the *Outside*, *Inside* and *Water*
readings, taken from the entities you choose in the *Outside*, *Heating* and *Hot water* groups.
The bottom bar holds Doorphone, Lights, Heating, Music, Apps and Settings.

When something is playing or paused, a **mini player** with cover art and transport buttons sits
above the bar; tapping it opens the music screen.

## Look and feel

**Settings → Appearance** (or the *Appearance* tab of the web panel). Changes apply immediately.

- **Theme**: Navy (default), AMOLED (pure black) or Light. The doorphone screen always stays dark
  because it sits on the camera picture.
- **Accent colour**: pick from a 16-colour palette.
- **Wallpaper**: choose a built-in scene (Hills, Mountains, Forest, City, Lake; each with a day and
  a night version) or upload your own photo in the web panel. The browser shrinks the photo before
  sending it, and the monitor keeps a single copy (up to 1280 px).
- **Wallpaper on every screen**: optionally put a dimmed wallpaper under all other screens too.

## Video doorphone

Ring, picture, answer, talk and unlock. Answering turns the microphone on automatically and the
audio direction follows your voice (a door station does not carry both directions well at once); a
button on the call screen mutes the microphone, and you can switch back to push-to-talk in settings.

### Two entrances

By default the two door stations are called "Door" and "Gate". The existing station stays first,
along with its saved settings. To add the second one:

1. Add the Hikvision Virtual Indoor Station integration to Home Assistant once more, for the new station.
2. In the new station, set VoIP to your Home Assistant address, as for the first one.
3. In MD Home (Settings → Doorphone, or the web panel) enter its name, IP, user, password and lock
   number. Each entrance gets its own ringtone.

A ring shows the picture and name of the right entrance, and the unlock button opens that one. If
both ring, the first stays on screen and the other can be picked with the green button. A second
ring during a call chimes once without interrupting it.

### Cameras on the call screen

Settings → Items → *Choose what to show* → *Cameras*, then tick cameras from Home Assistant. Buttons
for the entrances and the chosen cameras appear on the picture. Switching changes only the picture;
the call continues. A new ring always shows the entrance that is ringing. Extra cameras are
fast-refreshing stills from Home Assistant, so they are less smooth than the station's own video.

### Ringtones

Ding-dong, Westminster, Three tones, Gong, Mechanical and Telephone, all synthesised by the app.
Tapping one selects and plays it, in the app and in the web panel.

## Lights, heating and hot water

Pick the entities under Settings → Items → *Choose what to show*. Long-press a light to set its brightness.

## Floor plan (optional)

MD Home can show your own floor plan with live lights and sensors. The app ships without any plan and the
feature is off until you add one:

1. In the web panel open *Floor plan* and upload your plan file (up to 3 MB). It is stored on the monitor
   only and is never part of backups.
2. Assign entities to the rooms.
3. Choose where it appears: as a separate button on the home screen, or instead of the *Lights* screen
   (the list stays one tap away).

A plan file is a Lovelace card script whose first line describes it:

```js
/*MD-PLAN {"tag":"my-floor-plan","title":"Ground floor","rooms":[{"key":"living","name":"Living room","tv":true},{"key":"led","name":"LED curtain","only":"light"}]}*/
```

`tag` is the custom element the script defines. The element gets the assigned entities through `setConfig`
(`{living: {light: [], temperature: "", humidity: "", motion: "", window: [], tv: ""}, fill: true}`) and a small
`hass` object with `states` and `callService`. The script runs without network access or your token, and it
can only switch the lights assigned to it. A room with `"tv":true` also takes a media player, image or
sensor; its picture (game cover, channel logo) reaches the script as a `data:` URL in `entity_picture`. The screen closes after 5 minutes without a touch to free memory.

## Music

Control Music Assistant players: play, pause, skip, seek, volume, playlists and radio. The music
screen shows large cover art on a blurred backdrop made from the same cover, the track, artist and
album, and a progress bar with elapsed and total time (seeking works when the player supports it).
Players, Playlists and Radio live in the top bar.

### Use the monitor as a speaker

1. Settings → Music → tick *Monitor as a Music Assistant speaker*. Leave the MA address empty if it
   runs as a Home Assistant add-on (ports 8095 and 8927 must be reachable on the network).
2. In Music Assistant, set up a new player called "Monitor" and paste the pairing code. You can copy
   the code from the *Music* tab of the web panel.
3. In MD Home: Settings → Items → *Choose what to show* → *Players* → tick "Monitor".

Volume and mute work in Music Assistant and Home Assistant like on any other speaker. The slider sets
the monitor's media volume (it has a dozen or so steps); mute silences only the music, never the
doorbell. Music pauses during a ring and a call.

The speaker uses [sendspin-kmp](https://github.com/music-assistant/mobile-app/tree/sendspin-v0.2.0/sendspin-kmp)
by the Music Assistant team (Apache 2.0), extended with volume control. See [sendspin](sendspin/README.md).

## Web panel

Open `http://MONITOR_IP:8765` on your local network for:

- every setting, plus the choice and order of entities,
- diagnostics: memory, log, crashes, screen details,
- settings backup and restore, updates, and switching the monitor's screens.

On first visit you choose once between a single password or no password (you can change it later).
Without a password anyone on your home network can change settings, and changing the Home Assistant
address or a station then asks for the token or station password again. Backups never contain the
token or any passwords. The connection is plain HTTP: do not expose the port outside your home network.

## Run it as the home screen

Settings → System → *Set MD Home as the home screen*. The factory screen and other apps are behind
the *Apps* button. After three crashes within two minutes the mode switches itself off (the speaker
mode does the same).

## Keeping the monitor healthy

Hikvision's firmware restricts third-party apps (release notes mention 500 MB of RAM and 30% CPU),
and the system may close an app that goes over. So:

- the doorphone screen closes itself after 2 minutes without a touch when there is no call,
- avoid leaving other heavy apps running in the background (for example the Home Assistant app),
- Settings → System → *Diagnostics* shows usage over the last hours, including before an app was
  closed; a photo of that list is usually enough to find the cause,
- if the station's picture uses too much, tick *Smaller video stream*.

## Build from source

```sh
./gradlew testDebugUnitTest :sendspin:testAndroidHostTest assembleDebug
```

The APK appears in `app/build/outputs/apk/debug/`. Release builds are signed with a keystore taken
from `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` (or `release.jks` in the
project root). Without a key, a release build is unsigned and will not update an installed app.

GitHub Actions builds a debug APK on every push to `main` (published as the *Debug build* pre-release)
and a signed release when a `v*` tag is pushed.

Requires JDK 17 and the Android SDK. The app targets `minSdk 28`.

## Project layout

| Path | What it holds |
| --- | --- |
| `app/` | The Android app (Kotlin): screens, Home Assistant client, doorphone, music, web panel. |
| `app/src/main/assets/panel/` | The web panel (plain HTML, CSS and JavaScript, no frameworks). |
| `sendspin/` | Music Assistant player library, with volume control added. |
| `.github/workflows/` | Debug and release builds. |
