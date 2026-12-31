<p align="center"><img src="../branding/stormlight-logo.png" alt="StormLight" width="480"></p>

# StormLight: the full guide

New here? The [front page](../README.md) has the short version and how to get started.

**Contents**

- [What it does](#what-it-does)
- Installing: [Quest](#install-on-quest), [other standalone headsets](#other-standalone-headsets-early),
  [phones and tablets](#phones-and-tablets-early), [PC](#install-on-pc), [Linux](#install-on-linux), [updates](#updates)
- PC extras: [without a headset](#without-a-headset), [Steam and Virtual Desktop](#from-steam-or-virtual-desktop),
  [passthrough on Index](#passthrough-on-index)
- Using it: [controls](#controls), [your own files](#play-your-own-files), [photos](#photos),
  [more than one person](#more-than-one-person), [file history and incognito](#file-history-and-incognito), [show on Discord](#show-on-discord), [3D and VR file names](#3d-and-vr-file-names), [limits](#limits)
- [Watch together](#watch-together): [your avatar](#your-avatar), [hosting](#hosting), [inviting friends](#inviting-friends),
  [rooms from your other devices](#rooms-from-your-other-devices), [nginx and Cloudflare](#nginx-and-cloudflare), [talking](#talking)
- [Build it yourself](#build-it-yourself)
- [Other people's work](#other-peoples-work)

## About StormLight

Watch your Plex library in a virtual cinema. There are two versions with the same screens and features:

- **Quest**: runs on the headset by itself. Install it with SideQuest.
- **PC**: runs on Windows with SteamVR, for Valve Index and other PC headsets, and on [Linux](#install-on-linux)
  (early, and tested on Debian only).

With no headset there is still a way in: the PC version works with a mouse and keyboard, and **StormLight** for Android
phones and tablets has the same menus and plays the film full screen (see [Phones and tablets](#phones-and-tablets-early)).

This is an unofficial app and isn't connected with Plex.

StormLight is free software under the [AGPL-3.0](../LICENSE): if you run a changed StormLight for other people (a room server, say), offer them its source too.

## What it does

- Sign in with a code at plex.tv/link, then browse, search, resume and mark as watched.
- Watch as anyone in your Plex Home, managed users included. See [More than one person](#more-than-one-person).
- Thirteen cinemas. Sit in any seat, or any car at the drive-in, by pointing at it with the menu closed:
  - **Classic**: a modern hall with padded walls and soft lighting.
  - **Palace**: a gilded 1920s picture house with balconies and a chandelier.
  - **Giant screen**: steep stadium seating in front of a curved screen 26 metres wide.
  - **Lounge**: a private screening room with leather recliners.
  - **Drive-in**: the driver's or passenger's seat of any car under the stars, or a purple ute with a camp chair in the back.
  - **City rooftop**: loungers, beanbags, deckchairs and sofas on a terrace above the city, with the screen on tall steel legs.
    In a room, someone whose StormLight is too old to have it keeps the place they were in; the film still plays along.
  - **Living room**: an ordinary home in the evening, with a couch, armchairs and kitchen stools round a 100-inch TV.
    The TV is always 16:9, so wide films have black bars inside its frame. **Screen size** makes the whole TV bigger or
    smaller, and at 100% it is a true 100 inches; **Screen curve** makes it a curved TV. As with the rooftop, someone in a
    room whose StormLight is too old to have it keeps the place they were in.
  - **Music club**: a small, scruffy gig venue with a band's gear on the stage and the screen behind it. You stand here:
    at the barrier, on the floor, at the bar or by the mixing desk. Point at a spot on the floor to move there. You see it
    from standing height even on your sofa, and your friends stand too. The coloured stage lights dim for a film. As with
    the rooftop, someone in a room with you needs a version that has it: with an older one they stay in the place they had, and
    the film still plays in step.
  - **Premiere**: a new, dark cinema with folded felt walls, teal seats and a line of copper light.
  - **Colossus**: the largest screen, curved and 34 metres wide, between walls of layered timber.
  - **Moon**: a terrace among the craters, with a lander and a rover parked nearby and the Earth in the sky.
  - **Space station**: a glass dome in orbit, with the Earth behind the screen. As with the rooftop, someone in a room
    whose StormLight is too old for the Moon or the station keeps the place they were in.
  - **Deep sea**: a private room of glass on the sea floor, beside a glowing city. Fish, turtles, rays and jellyfish swim
    past, and now and then a whale goes by far off. The water dims while a film plays. Someone in a room whose StormLight
    is too old for it keeps the place they were in.
- **Starlight**: a screen on a hillside under the night sky.
- **Black void**, **Starry void** and **Passthrough**: just a plain floating screen, in darkness, among the stars or in your
  own room. Someone in a room whose StormLight is too old for Starry void keeps the place they were in.
- Watch together: friends sit in the same cinema, see and hear each other, throw things at each other, and the film
  plays at the same moment for everyone. See [Watch together](#watch-together).
- Tomatoes and popcorn beside your seat: grab them with the grip button and throw. Tomatoes splat on the screen and walls, popcorn bounces and settles. Can be turned off.
- **Items**, in the menu and on the player bar: pick something to hold, then throw it. There is a tomato, popcorn, a foam ball, a paper plane that glides, a beach ball, a rubber duck, a cushion, a cream pie, a water balloon, confetti, a glow stick, an empty cup, and with **Hide NSFW** off in Settings an NSFW section below them with a bra, panties and other adult things. Pies and balloons leave a mess that goes away by itself. The bra and panties are real cloth: they dangle from your hand, fold in the air and drape over what they land on. Hit what is in the air with your hand, or with what you hold, and it flies off again: a beach ball is good for that. You can catch things too, also what a friend threw. A new one comes after each throw, until you put it away or switch that off in the picker. It works in every place, the voids and your own room too, but not during a 180° or 360° film or with just the film on a monitor. In a room your friends see what you throw; someone with an older StormLight sees only the tomatoes and popcorn.
- The film lights the cinema in its own colours, spills onto the curtains and reflects in shiny surfaces. The house lights go down when it starts.
- Change the screen's size and curve.
- Type in the headset: **Search** and joining a room by its code show keys to point at under the page, on Quest and in PC VR.
- **StormAmp**, from the menu: your StormAmp music player and its visualisers on the big screen, with no second sign-in. StormLight finds every StormAmp on your home network (or type an address, such as a friend's https one), then asks once for each whether to connect as your Plex account. With several, the StormAmp item opens the one for the Plex server you have open, and lists the rest to switch to. Only after you say yes does it hand StormAmp your Plex sign-in, over https or on your home network only. StormAmp checks it as its own Plex sign-in does and keeps its own sign-in instead. **Back to StormLight**, B or Y, or Esc on PC comes back; the music keeps playing. **Disconnect** beside each StormAmp signs out of that one, and StormAmp's owner can sign it out under Services › StormLight. Its text boxes use the same keys. Needs a StormAmp from 24 December 2026 or later, with **Allow Sign-In From StormLight** turned on by its owner under Services › StormLight (it starts off).
- Choose which libraries show with **Settings › Libraries**: tick or untick each film, TV or photo library on the server. Hidden ones stay out of Home and Search too. Photo libraries start unticked and, once ticked, show their photos, albums and videos. Remembered for each server.
- Pick the menus' colour under **Menu colour** in the menu: ten swatches, or your own from a shade square, a hue bar or its #hex. Plex orange unless you pick another. Each device keeps its own.
- 3D films (side by side, over/under) and 180°/360° video, recognised from the file name.
- Audio tracks, subtitles, skip intro and credits, and next episode.
- **Files**, from the menu: play your own videos and look at your photos from this device, a network share or a media server, with no Plex
  account needed. See [Play your own files](#play-your-own-files).
- **Incognito** for your own files, and clearing what StormLight remembers of them. See
  [File history and incognito](#file-history-and-incognito).
- **Show on Discord**: your Discord profile can say what you play from Plex and StormAmp, never your own files. Headsets and phones
  show through StormLight on your PC. Off until you switch it on. See [Show on Discord](#show-on-discord).
- Volume boost for quiet films. On Quest, surround sound is mixed to stereo with clear voices.
- Plays the original file when it can. Otherwise your Plex server converts only what it must.

## Install on Quest

1. Turn on developer mode for the headset in the Meta Horizon phone app.
2. Install [SideQuest](https://sidequestvr.com/setup-howto) on your computer and connect the headset by USB. Put the
   headset on and allow USB debugging.
3. In SideQuest, choose **Install APK file from folder** and pick `StormLight-Quest-0.5.1.apk`.
4. On the headset, open the app library, filter by **Unknown sources**, and start **StormLight**.

### Other standalone headsets (early)

`StormLight-OpenXR-0.5.1.apk` is a second Android version that uses standard OpenXR instead of Meta's SDK, so it can run
on other standalone headsets with an OpenXR runtime, such as Pico or Android XR headsets. It draws the same cinemas as
the PC version and installs beside the Meta version as **StormLight (OpenXR)**. It's early: it plays films on a Quest 2 at full frame
rate, but hasn't been tried on another headset. On a Quest, use the Meta version. Bare hands work where the headset
offers them through OpenXR: pinch to select, pinch with the middle finger to show or hide the player bar (or go back in the menu), and pinch with both hands to
resize a floating screen, or the menu or player bar when the first pinch is on the bar under it. If a film's picture doesn't show, switch **Sharper picture** off under **Picture** on the player bar.

Your own controllers show in your hands when the headset gives apps their models, as the Quest does. Otherwise simple
ones do. The PC version does the same with SteamVR, which knows the Index, Vive, Steam Frame and Quest controllers.

### Phones and tablets (early)

`StormLight-Phone-0.5.1.apk` is for someone with no headset and no PC: an Android phone or tablet (Android 10 or newer).
It installs as **StormLight**, beside the headset versions. There is no cinema in it: the menus are the same ones, laid out
for a small screen, and a film fills the screen, turned sideways. Tap the film to show or hide the player bar, which has
seeking, skipping, quality, and the audio and subtitle choices; the back button stops the film. Sign in with the code
as on the headsets: **Open plex.tv/link** opens the page on the same phone.

**Watch together** works from a phone: host a room or join one, and talk. There's no cinema to sit in, so you watch
the film and hear the others, and they see you sitting still in a seat. They see [your avatar](#your-avatar) there too:
make it on the phone, under **Watch together** or **Settings**. Android asks for the microphone the first
time; say no and you can still listen. A phone that hosts runs the room only while the app is open. Leave the app as
a guest and your film closes; come back and it picks the room's film up again.

It's early. It has only been run on Android emulators against the stand-in Plex server (two of them watching
together), not on a real phone or a real Plex server, and nobody has yet heard a voice through it. StormAmp, the
cinemas, seats and snacks aren't in it, 3D files show both halves side by
side, and HDR films haven't been tried (if one looks wrong, switch **Convert HDR on the server** on under **Picture**).

## Updates

StormLight asks GitHub about once a day whether there is a newer version, and shows a strip along the bottom of the menu
when there is one, never during a film. **Settings > Updates** shows the version you have, looks when you ask, and
switches the daily look off. Nothing is downloaded or installed until you press **Update**. A download only comes from this
project's releases, over https, and is thrown away unless its size and SHA-256 are the ones GitHub gives for it. Nothing
about you or your Plex is sent. **Version 0.2.0 and older can't do this**: install a newer one by hand once.

**From 0.2.0 or older on a headset or phone:** a newer version installs as a separate app, beside the old one, and
doesn't take over its settings. Sign in again in the new one, then uninstall the old one. The PC setup moves the old
copy and its settings over by itself.

- **PC:** StormLight closes, updates and opens again. Your settings, shortcuts and Steam entry stay as they are. The copy
  unzipped from `StormLight-PC` updates the same way.
- **Linux:** a copy put in by apt or pacman is theirs to change, so **Update** opens the download page and tells you the
  command to run. The `.tar.gz` copy updates itself, as on Windows.
- **Quest, OpenXR and phone:** the first time, Android asks you to allow StormLight to install apps. After that, Android 12
  to 16 can update it without asking again, and other versions ask each time. StormLight closes to update, and Android doesn't let it
  open itself again, so open it from your apps. On phones with Google Play, Play Protect may also ask to scan the new version. This hasn't been tried on a headset yet: if yours doesn't allow it,
  install the new APK over the old one as you did the first time.

## Install on PC

1. Run `StormLight-Setup-0.5.1.exe`. It installs for your Windows user only, into
   `%LOCALAPPDATA%\Programs\StormLight` unless you choose somewhere else. Windows asks for an administrator once, only to let
   headsets, phones and friends in through its firewall; untick that, or say no, and the rest installs all the same. Windows may say it "protected your PC"
   because the setup isn't signed: choose **More info**, then **Run anyway**.
2. For the Index, start SteamVR and make it the active OpenXR runtime (SteamVR settings > OpenXR).
3. Open **StormLight** from the Start menu or the desktop.

StormLight lives by the clock: its icon's menu opens the cinema (so does double-clicking the icon, or starting
StormLight again), shows whether it's passing friends on to a room in the house, and has **Start with Windows**
and **Quit StormLight**. Messages go to `%APPDATA%\StormLight\log.txt` and `tray-log.txt`.

If the cinema is open on the monitor and SteamVR starts (a headset switched on or plugged in), the cinema moves
into the headset by itself, unless **Use a VR headset** is unticked. Leaving the headset from SteamVR's menu
doesn't pull it back in; F5 does. Headsets that stream through Virtual Desktop's VDXR or Meta's runtime without
SteamVR still need F5.

**Sound** in the menu picks the speaker or headphones (films and voices) and the microphone (talking in
Watch together). **Automatic** uses the headset's own while it's in use, recognised by its name (Index, Oculus,
Virtual Desktop, Vive and others), and otherwise Windows' default. A device you pick is used whenever it's
plugged in, and Automatic otherwise.

### Without a headset

StormLight works on a plain PC with a mouse and keyboard, in the same cinemas, and can join rooms like anyone
else: friends see you in your seat, hear you, and see what you throw. Without a headset the cinema opens in a
window. To stop it looking for one at all (which starts SteamVR on PCs that have it), untick **Use a VR headset**
in the tray icon's menu.

| | |
|---|---|
| Click | Menus, buttons, and the seat markers |
| Right-drag, W A S D, or the arrow keys | Look around |
| I | Open Items, to pick something to throw; click to throw it where you point, right-click to put it away |
| T or P | Pick up a tomato or popcorn; click to throw it where you point |
| Click something you threw | Knock it up in the air again; click its left side to send it right, and the other way round |
| Esc | Show or hide the player bar, or go up one page in the menu, as **Back** at the top of a page does |
| Left and right arrows, with the player bar open | Skip back or ahead 10 seconds, or a photo; A and D still look around |
| Space, J, L | Play or pause, skip back 10 seconds or ahead 30. With photos: slideshow, previous, next |
| Drag the bar under the menu or the player bar | Move it; Home puts it back |
| Hold that bar and turn the wheel | Make the menu or the player bar smaller (up) or bigger (down); Home undoes it |
| Middle-drag | Move the menu, the player bar or a floating screen; Home puts the menu and bar back |
| Wheel | Resize a floating screen (up for smaller, down for bigger), or scroll a menu |
| M | Mute or unmute your microphone in a room |
| F | Just the film, full screen, with no cinema around it; F again for the cinema |
| F11 or Alt+Enter | Full screen; Home looks straight ahead again |
| F5 | Look for a VR headset after all |
| F1 | Show or hide the controls card, which also appears the first time |

**Just the film.** To watch like in any video player, turn on **Settings > Just the film: full screen with no
cinema** before starting one, or during a film press **F**. The **Full screen** button on the player bar, and the
**Full screen** row in the main menu, open a little menu of three: full screen cinema, full screen with just the film,
and exit full screen. The film fills the monitor, with black bars where its shape
differs, and the window goes full screen if it wasn't. The player bar, seeking, subtitles and the audio and
subtitle choices work as before: click the film or right-click for the bar, right-click again or Esc to put it away.
F, the same button (now **Back to the cinema (F)**) or the Settings row brings the cinema back, and the choice is
remembered for the next film. The menus still
open in the cinema, 180° and 360° films stay as they are, and seats, snacks and moving the screen wait until the
cinema is back. In a room, friends still see you in your seat. This is for the monitor: while it is on, StormLight stays
on the monitor instead of going into a VR headset by itself (F5 still goes in), and switching it on from inside a
headset, with F or in Settings, brings the picture out to the monitor.

The microphone and speakers are Windows' default ones.

To remove it, use **Installed apps** in Windows Settings. Your Plex sign-in and settings stay in
`%APPDATA%\StormLight` in case you install it again. `StormLight-PC-0.5.1.zip` is the same app without an installer:
unzip it and run `StormLight.exe`.

### From Steam or Virtual Desktop

The setup can add StormLight to Steam for you, ticked by default when Steam is installed: in the library and
the VR library, with `--play` as its launch option and artwork of its own. Steam reads its library only as it
starts, so the setup offers to restart it. Uninstalling takes it out again.

Started with `--play`, StormLight.exe opens the cinema with the headset, even if **Use a VR headset** is unticked
in the tray, and keeps running until the cinema closes, so Steam shows it as playing. Once it's in Steam's
library, opening the cinema from the tray or a shortcut goes through Steam too, while Steam is running and the
headset is in use, so Steam always knows it's on. To add it by hand instead, use **Add a Non-Steam Game** on
`StormLight.exe` (in `%LOCALAPPDATA%\Programs\StormLight`), put `--play` in its **Launch Options** and tick
**Include in VR Library**.

A Quest works through Steam Link, Virtual Desktop or Quest Link. StormLight uses whichever OpenXR runtime Windows
has active: SteamVR, Virtual Desktop's own VDXR, or Meta's, so set the one you stream with as active.

### Passthrough on Index

SteamVR doesn't give apps passthrough on Index. A free add-on does:
[OpenXR SteamVR Passthrough](https://github.com/Rectus/openxr-steamvr-passthrough). It is made by someone else and is
still a beta, so read its notes first. With it installed, **Passthrough** appears in the list of places.

## Install on Linux

> **Please read first:** StormLight is developed for Windows first, and the Linux version has been tested on Debian only.
> Expect rough edges, more so on Arch and other systems. If something doesn't work,
> [report it](https://github.com/Link1565v2/StormLight-Public/issues): see [Reporting a Linux problem](#reporting-a-linux-problem).

That testing was on Debian 13, on a virtual screen without a graphics card. The Arch package has only had short automated checks: it installs,
opens, plays a film and uninstalls. **Nobody has yet tried a real headset, SteamVR for Linux, or a real desktop with it**: VR has
only met Monado's simulated headset. You need a 64-bit Intel or AMD PC, with OpenGL 4.5.

Install it with your system's own software installer (double-click the file) or with a command. Stay online: it fetches
libmpv, which plays the films.

**Debian 12 or newer, Ubuntu 22.04 or newer, and Mint 21 or newer** (only Debian 13 has been tested): download `StormLight-Linux-<version>.deb`, then

```sh
sudo apt install ./StormLight-Linux-*.deb
```

**Arch, Manjaro and their relatives** (not fully tested): download `StormLight-Linux-<version>.pkg.tar.zst`, then

```sh
sudo pacman -U StormLight-Linux-*.pkg.tar.zst
```

The release's `PKGBUILD` makes the same package with `makepkg -si`.

**Anything else, or without an administrator** (SteamOS keeps its system read-only, say): unpack `StormLight-Linux-<version>.tar.gz` and run
its `install.sh`, which puts it in your home folder and your menu. It says which system parts are missing. Films need libmpv,
which the first two bring by themselves and this one doesn't.

Then open **StormLight** from your applications menu, or a terminal:

| | |
|---|---|
| `stormlight` | Open it |
| `stormlight --window` | On the monitor this once, without looking for a headset |
| `stormlight --play` | With the headset, and wait until it closes (for Steam) |
| `stormlight --background` | Only the tray icon, passing friends on to your rooms |
| `stormlight --steam` | Put it in your Steam library, with its artwork |
| `stormlight --quit` | Close all of it |

It works as the [PC version](#install-on-pc) does, with these differences:

- **Headsets:** there is nothing to set for SteamVR. StormLight uses it whenever it's running, or when no other VR software
  is set as active, without changing what your other VR apps use. Otherwise it uses the active OpenXR runtime, such as Monado (or WiVRn,
  which is built on it). To choose for yourself, set `XR_RUNTIME_JSON`.
  It talks to VR software through X11, which on a Wayland desktop means XWayland. Nearly every desktop has it.
- **The tray icon:** GNOME shows none without an extension. The tray's two switches are therefore in **Settings** too: **Use a
  VR headset** and **Start when I sign in**.
- **Sound:** it plays through PulseAudio, or PipeWire standing in for it.
- **Rooms:** if you have a firewall, allow TCP port 8790 for rooms yourself. StormLight doesn't change it.
- **Where things are:** settings in `~/.config/stormlight`, messages in `~/.local/state/stormlight`, and what can be fetched
  again in `~/.cache/stormlight`, or wherever your `XDG_` variables say.
- **Your sign-ins** are encrypted with a key kept in a file only you can read (`~/.local/state/stormlight/settings.key`). That stops other
  users of the PC, and a copy of the settings file alone is useless. Unlike on Windows, it doesn't stop someone who has your
  whole home folder or the unencrypted disk.

To remove it: `sudo apt remove stormlight`, `sudo pacman -R stormlight`, or `~/.local/share/stormlight-app/uninstall.sh`. Your settings
stay until you delete the folders above. If you turned on **Start when I sign in**, turn it off first, or delete
`~/.config/autostart/stormlight.desktop`.

### Reporting a Linux problem

Open an [issue](https://github.com/Link1565v2/StormLight-Public/issues) and say:

- your Linux and its version, your desktop (GNOME, KDE...), and whether it runs on Wayland or X11
- your graphics card and driver, and your headset and VR software if it's about VR
- what `stormlight --version` says, which file you installed, what you did and what happened

Add `log.txt` and `tray-log.txt` from `~/.local/state/stormlight`. Issues are public, so look through them first and take out
anything private, such as names and addresses. Never attach `settings.key` or `settings.dat`: together they hold your sign-ins.

## Controls

These are the usual controller buttons. **Settings › Controller buttons** changes what each one does, for each hand.
The player bar hides by itself after 6 seconds; **Settings › Player bar** changes the time or keeps it up.

| Action | Quest and Index controllers | PC keyboard and mouse |
| --- | --- | --- |
| Select | Trigger. Bare hands: pinch, or in the main menu tap your thumb on the side of your index finger | Left click |
| Show the player bar | A or X (hand tracking: with a hand raised to where you are looking, a short pinch with the middle finger, the index finger clear of the thumb; again to hide it) | Right click or middle click (again to hide it) |
| Lock bare hands, so gestures do nothing | Raise a hand to where you are looking, keep it still, and hold a middle-finger pinch with the index finger clear of the thumb for 1 second, while a ring fills round a padlock, and for 2 seconds to unlock. Or Hand gestures in the settings. Nothing on the menus is pressed while locked; snacks can still be picked up and thrown | |
| Sit higher or lower | **Settings › Head height** (also under the player bar's cinema settings): Higher, Lower, or **Measure me again** once you sit the way you'll watch | |
| Watch lying down | **Settings › Lying down**: lie back and look where you want the screen. After 3 seconds it goes there. **Aim again** (under Head height), or Face the screen again, moves it to where you look now. Quest (Meta) version: only a floating screen goes overhead, as in Black void or Passthrough; cinema rooms stay level | |
| Put away what you hold from Items, hide the jump line, then the player bar, or go back | B or Y, or the × on the bar | Right click, Esc, or the × |
| Close the menu while nothing plays, to look round or pick a seat | **Close menu** in the menu, or B or Y on its first page (bare hands: a short middle-finger pinch). A, B, X or Y, or the pinch, opens it again | **Close menu**, right click, middle click, or Esc on its first page; the same opens it again |
| Open the menu while a film or a song carries on | **Menu** on the player bar; **Small player** in the menu goes back to the bar | The same |
| Stop the film or the song | **Stop** on the player bar | The same |
| Play or pause | Button on the player bar | Space |
| Back 10 s, forward 30 s | Buttons on the player bar | J, L |
| Back or forward 10 s, while the player bar is open | Stick left or right; hold it to keep going. Bare hands: swipe your thumb left or right along your index finger. (Photos: the one before or after) | Left and right arrows |
| Scroll menus | Point at them, stick up or down. While the main menu is open the sticks only scroll it, wherever you point, so they can't turn or move you. Bare hands: pinch the page and drag it, or swipe your thumb forward (up) or back (down) along your index finger | Wheel |
| Turn the view a little | With the player bar closed, stick left or right (10 degrees a push). Bare hands: swipe your thumb left or right along your index finger, or pinch at nothing and pull sideways, which works with the bar open too | W A S D, or the arrow keys |
| Look a little higher or lower | Left stick up or down: a floating screen tilts. On PC the whole cinema tilts too (the Quest can't tilt a cinema). Over a menu it scrolls instead | W S, or up and down |
| Sit a little higher or lower | Right stick up or down | - |
| Move the menu or the player bar | Point at the bar under it, hold the trigger or grip (bare hands: pinch) and point. Facing the screen again puts it back | Drag the bar under it; Home puts it back |
| Make the menu or the player bar bigger or smaller | While holding that bar, stick up (smaller) or down (bigger). Bare hands: hold the bar with a pinch and swipe your other thumb forward (smaller) or back (bigger) along its index finger; or pinch with the other hand too, and move your hands apart or together (with controllers, the other trigger does the same). Or **Settings › Menu and player bar size**. Each keeps its size; facing the screen again puts it back to the usual | Hold that bar and turn the wheel, up for smaller, down for bigger, or the same page in Settings; Home puts it back |
| Move the screen (Black void, Starry void, Passthrough) | Point at the bar under the screen, hold the grip (bare hands: pinch) and point | Drag with the middle button |
| Resize the screen (Black void, Starry void, Passthrough) | While holding the bar, stick up (smaller) or down (bigger). Bare hands: hold the bar with a pinch and swipe your other thumb forward (smaller) or back (bigger); or pinch with both hands and move them apart or together. Or "Screen size" on the player bar | The wheel, up for smaller and down for bigger, or "Screen size" on the player bar |
| Sit somewhere else (cinemas) | Point at a seat until it's marked, then trigger (the first pull brings the mark back when it has rested). Bare hands: pinch and hold, point, let go; or a quick pinch on a marked seat. Or Front, Middle, Back in the settings. Not while the main menu is open | Point and click |
| Watch with friends | **Watch together** in the menu | Same |
| Throw tomatoes or popcorn (cinemas) | Reach into the bowl or tub beside you, hold the grip (bare hands: pinch or make a fist), swing and let go. Look where you want it to land: throws are helped that way | T or P, then click where it should go |
| Get the last thing you threw again (bare hands) | Raise a hand to where you are looking, keep it still, and tap your thumb and little finger together with the other fingers clear. Not while your hands are locked | |
| Throw something else | **Items** in the menu or on the player bar: point at one and choose it, and it's in that hand. Take hold (grip; bare hands: pinch or make a fist), swing and let go. A bare hand can also just swing forwards. B or Y (bare hands: a short middle-finger pinch) puts it away | I, or **Items**, then click where it should go; right-click puts it away |
| Hit or catch something in the air | Swing a hand, open or closed, or what it holds, into it. To catch it, take hold as it comes (grip; bare hands: pinch or make a fist) | Click it |
| Face the screen again | Quest: hold the Meta button. PC: hold B or Y | F11 |
| Look around | Turn your head | Drag with the right button |

## Hidden extras

- **Motion emotes** set something off when you move a certain way in a headset, with controllers or bare hands: finger guns, a clap, an energy ball that grows over your raised hand until you throw it, and a whip crack. **Settings > Motion emotes** says how each is done and switches it on or off. Friends in a [room](#watch-together) see yours. They make no sound, and rest while you hold something to throw.
- In a headset, pump a controller up and down, quickly. With bare hands (Meta and OpenXR), make a fist and do the same. Somebody is counting. Then take a break. **Settings > Motion emotes** switches it on or off, and **Rep counter finale** there chooses how it ends. **Hide NSFW** in Settings is on to begin with, and hides the counting, the adult things in **Items**, and adult humour, until you switch it off. In a [room](#watch-together), anyone who has switched it off, on a PC without a headset too, also sees their friends' counts, and the popcorn and champagne finales. The others see nothing of it.

## Play your own files

**Files** in the menu plays videos and shows photos that aren't on a Plex server. It works without signing in to Plex: choose
**Play my own files, without Plex** on the sign-in screen.

| Where | What to know |
| --- | --- |
| This device | On PC, your Videos, Downloads and Desktop folders and every drive. On a headset or phone, its storage and USB drives that Android has opened. Android asks for permission first, and Files explains the two kinds. |
| Network share (SMB) | A shared folder on a Windows PC or NAS. Type its name or address, with a name and password or as a guest. SMB 2 and 3 only: the old SMB 1 isn't supported. |
| Media server (DLNA) | Finds the ones on your network, such as a NAS, router or Windows media sharing. |
| WebDAV | A web address, such as a NAS or Nextcloud. Servers that only accept Digest sign-in don't work. |
| FTP server | Plain FTP only. It sends your password unprotected, so use it only on your own network. |

- **Find on my network** looks for shares and media servers, and only when you press it. Servers you add are remembered.
- **The address bar** over a folder shows the way to it, such as `NAS › Films › Heat (1995)`. Press any part to go straight to
  that folder. When it doesn't all fit, the middle folds into **…**, which lists those folders. **Home** goes to the first page
  of Files, and **Back** to the folder you were just in, as do Esc, B or Y, and a phone's back button.
- **List**, **Medium** and **Large** change how a folder looks. Medium and Large show a small picture of each video and photo.
  They are made one at a time, never while a film plays, and are kept only until you close StormLight. For files on a network, that
  means reading part of each video and all of each photo you scroll to; **List** doesn't. A file whose picture can't be made keeps its icon, such as
  WMV on a headset or phone.
- **All**, **Videos** and **Photos** over a folder choose which files show. Every folder stays, whatever is in it, so you can still
  look through them: StormLight doesn't search them first, which would be slow on a network. A folder with nothing of the chosen kind says so.
- **Sort by** has **Name**, **Date** (last changed), **Type** (the file's ending) and **Size**. Press the lit one again to turn the order
  round. Folders come first, and names sort as people count (Episode 2 before Episode 10). Files whose server doesn't give a date or
  size come last. StormLight remembers what you chose here, also after a restart.
- **Next**, **Previous** and slideshows follow the order and category that showed when you opened the file. A video's next is a video,
  and a photo's a photo.
- A subtitle file beside the video with the same name (`Film.srt`, `Film.en.srt`) is loaded with it. Audio tracks and
  subtitles inside the file can be chosen too.
- 3D, 180° and 360° videos are recognised by [the same names](#3d-and-vr-file-names) as Plex films.
- StormLight remembers where you stopped, on that device only, and goes on to the next episode when the names show
  they belong to the same show (`S01E01`, `S01E02`).
- Your files are only ever read. StormLight never changes, moves or deletes them.
- MP4, MKV, MOV, AVI, WMV, 3GP and most other kinds of video play in every version. Nothing can convert these files, as a
  Plex server would: a headset or phone uses its own decoder where it can and mpv for the rest (WMV, MPG, DivX, Xvid, and sound such as DTS),
  which is harder work, so a very large file of those kinds may not play smoothly there.
- Passwords are kept the way the Plex sign-in is: encrypted for your Windows account on PC, and in the app's own
  private storage on a headset or phone. They are only sent to the server they belong to.
- In a [room](#watch-together), a file plays only for you. The others stay in the cinema, see that nothing is on, and
  aren't told what you are watching.

## Photos

Photos show on the cinema screen, from a Plex photo library or from [Files](#play-your-own-files).

- For Plex, tick the photo library in **Settings › Libraries** first. It opens on the newest photos, with **Albums** and
  **Videos** beside them.
- The player bar has **Previous**, **Next** and **Slideshow**. How long each photo stays is under **Picture**. Next and
  previous go through the album, library or folder the photo was opened from.
- JPEG, PNG, WebP, GIF, BMP, HEIC, AVIF and TIFF files are listed. Which of the last three open depends on the device. From
  Plex, the server converts the kinds that not every device can read. A moving GIF moves on PC; elsewhere it stays still.
- 3D, 180° and 360° photos are recognised by [the same names](#3d-and-vr-file-names) as films, or choose under **Picture**.
- Posters and other artwork kept beside films (`poster.jpg`, `Film-fanart.jpg`) are left out of Files.
- In a [room](#watch-together), photos show only for you.

## More than one person

The code at plex.tv/link signs StormLight in as the account that typed it. If that account has a **Plex Home** with more
than one person, StormLight then asks **Who's watching?** Pick yourself, or a managed user such as a child, and enter their PIN
if they have one: point at the keys, tap them, or type it on a PC.

- **To switch later:** **Settings › Switch user**, which also says who is watching now.
- **Always use this user** or **Always ask**, on that page and in **Settings**, is what happens the next times StormLight opens on
  that device: it carries on as the same person, without their PIN, or asks who's watching each time.
- Each person has their own libraries, age limits, Continue Watching and history, as Plex keeps them. Hidden libraries,
  incognito, saved file servers, places in their own files and friends' houses are kept apart on the device too.
- Switching closes the film or song, and leaves the room you are in.
- **StormAmp follows you.** Each StormAmp you have connected on this device signs out the last person and signs in as the one
  you pick, without asking again. For a managed user, share the music library with them in Plex first; without it, StormAmp says
  so on its page.
- A managed user can host a room and join one, and sees only what they are allowed. Plex doesn't let them see who the library
  is shared with, so they share the room's code instead of sending invites.

**Set a PIN on your own account** (Plex settings, under **Users & Sharing**) if a child uses the device. Without one, anybody can
switch to you. [Files](#play-your-own-files) isn't part of Plex, so Plex's limits don't cover what is stored on the
device itself.

## File history and incognito

StormLight remembers your place in [your own files](#play-your-own-files), and which you've watched. **Settings › File history
and incognito** is where you control that. It covers what you open under **Files**: this device, network shares and media servers.

- **Incognito for your own files**: while it's on, StormLight keeps no place in the files you play. Switch it with the
  **Incognito** button in **Files**, which lights up while it's on. The player bar says so while one of your files plays, and it stays on until
  you switch it off. A file opened with
  it on stays private until you close it. A network share or media server may keep its own record of what was opened.
  On a PC, the names of files and where they are kept are also left out of the messages in `log.txt` while it's on.
- **Clear file history**: forgets your place in your own files, and which are marked as watched, on this device.

**Plex and StormAmp aren't covered by incognito.** They are told what you play as usual, so watched marks, Continue Watching and
play counts keep working. Up to version 0.4.0 incognito covered them too; if you had it on, StormLight says once that this has changed.
[Show on Discord](#show-on-discord) works the same: with incognito on it still shows them, and never your own files either way.

## Show on Discord

On Windows and Linux, your Discord profile can say "Watching StormLight" or "Listening to StormLight", with the film, the show and
episode, or the song and artist, and how far through it is. Switch it on in **Settings › Show on Discord**. It starts off, and
each person in a Plex Home has their own switch. The row says whether Discord has been found.

- **Only what you play from Plex and StormAmp is shown.** Your own files never are, from this device, a network share or a media
  server: not their names, and not that you're playing something. Photos aren't either, nor the videos in a Plex photo library.
- **Incognito** changes nothing here: it's for your own files. To watch from Plex or StormAmp unseen, switch **Show on Discord** off;
  it comes off your profile at once.
- Discord is given the title, the year or the episode, the artist and album, and the times. It's never given an address, a sign-in or
  a poster: the picture is always StormLight's own.
- It comes off a few seconds after you pause or stop, because Discord can't show a stopped clock, and when you close StormLight.
- It needs the Discord app running on the same computer. Discord can be started before or after StormLight; the website isn't enough.

### From a headset or phone

A headset or phone has no Discord app beside it that StormLight can tell, so it tells StormLight on your PC, and your PC tells Discord.
Playing to a headset from the PC version needs none of this. To connect one, once:

1. On the PC, right-click StormLight's icon by the clock and choose **Connect a headset or phone**. It's in **Settings** too.
2. On the headset or phone, open **Settings** and switch on **Show on Discord**.
3. Both show the same six digits. Say yes on the PC, and press **Show on Discord** on the headset or phone. If they differ, say no.

- The PC must be on, on the same home network, with Discord and StormLight's icon by the clock running. The cinema needn't be open.
- The two talk over UDP port 8795, encrypted with a key only they have. The PC takes nothing from a device you haven't connected.
- If the headset goes to sleep or leaves the network, its status comes off within about 20 seconds.
- **Disconnect all**, in the PC's window for connecting, forgets every headset and phone.

## Watch together

One person hosts a room from their Quest or PC, and up to seven friends join it. Everyone sits in the host's
cinema and sees the others in their seats (or on their feet, in the music club). Voices come from where each person sits. Only the host controls
playback: they pick the film, pause and skip, and guests' player bars say so. In places without seats (Starlight,
Black void, Starry void, Passthrough) everyone stands in one row, the host in the middle, and everyone sees the same row. A
headset without passthrough shows a host's Passthrough as Black void. Small timing differences are fixed
by playing a touch faster or slower; bigger ones jump to the right place.

**Guests must be on the host's Plex server.** Each guest streams the film from it with their own Plex account, so
the host shares their library with each guest in Plex first (Plex settings > Manage Library Access), and guests
sign in to StormLight as themselves. The room checks this when someone joins: knowing the code isn't enough. The
guest's app hands the host's app its access token for that one server, the host's app asks its own Plex server
whether the token is good, and then forgets it. Anyone the server doesn't know is turned away.

### Your avatar

Everyone in a room is a small cartoon person, and you can make your own. Open **Watch together** and press **Make yours**,
or **Settings > Your avatar**. Choose the skin, face, eyes, nose and mouth, hair, glasses, hats, height, build and
clothes; every choice is open to everyone. Skin comes in ten natural tones and twelve that aren't, such as green, blue and silver. The figure turns by itself, or drag it. **Random** makes someone up and
**Undo** takes changes back. There is nothing to save: each choice is kept at once, and friends in a room see it a moment later.

- It's kept on that device, separately for each Plex person, so make it once on each headset, PC or phone you use.
- Until you make one, the room gives you a ready-made look, different for each person.
- Hands float beside the body, with no arms. In a headset they follow your own: tracked hands move finger by finger, and
  with controllers they point or close as you press. On a phone, or a PC without a headset, they rest.
- Eyes blink, and the mouth moves when you talk.

**With older versions:** everyone can still join. Somebody on an older version sees everyone as the plain figures from
before, and you see them with a ready-made look. If the *host* has an older version, avatars and finger movements aren't
passed on at all, so guests see each other with ready-made looks. Update the host first.

### Hosting

Open **Watch together** in the menu and choose **Start a room**. You get a six-letter code. The room runs on
port 8790 on that headset or PC for as long as it's open.

- **Same house:** guests type the address shown, such as `192.168.1.20:8790`, and the code.
- **From elsewhere, without opening ports (recommended):** put the room behind nginx and Cloudflare. Guests type
  your web address, such as `stormlight.example.com`, and the code.
- **From elsewhere, with a forwarded port:** forward TCP port 8790 on your router to the host, and guests type
  your internet address with the port, such as `203.0.113.5:8790`.

**Network adapter** (under Start a room) picks where the room listens. Auto, the default, listens on every
adapter. Pick one to keep the room off the others, for example a PC with Hyper-V or VPN adapters; nginx must then
send to that adapter's address. If the chosen adapter isn't connected when you host, Auto is used and you're told.

An address with a port connects directly. A name without a port connects securely on port 443, which is what
nginx and Cloudflare expect.

On PC, Windows Firewall has to let friends in: the setup offers it, and so does **Settings > Let other devices in**.

### Inviting friends

Nothing to read out or type, after a friend's first visit:

- **The first time**, a friend joins with your address and the room code. Their StormLight then remembers your
  house (up to five houses).
- **After that**, whenever their StormLight is open and not in a room, it quietly checks in with the houses it
  knows. Rooms open there show under **Open now** on their Watch together page, with a **Join** button.
- **To invite someone**, press their name under **Invite** on your Watch together page while hosting. The list is
  everyone your Plex library is shared with, straight from Plex. A banner pops up in their headset wherever they
  are, even mid-film: "Sam invited you to watch together · Join · Not now". **Join** is one press.

Only people your Plex server is shared with can check in or join; anyone else is turned away. plex.tv tells you
(the server's owner) each person's own token for your server, so when someone checks in or joins, your app knows
who they really are: they appear under the name Plex gives them, whatever their app says, and an invitation only
reaches the person it's for.

### Rooms from your other devices

A PC can stand in front of every room in the house, so nginx or your router only ever points at that PC:

- When a headset or phone hosts, it announces itself on your home network every couple of seconds
  (UDP broadcast on port 8791).
- **Connect the headset or phone to the PC once**, as under [Show on Discord](#from-a-headset-or-phone): that is how the PC knows
  it's yours. You can switch Show on Discord off again afterwards; the two stay connected. Until then the PC's icon says that a
  device is hosting but isn't connected. A room hosted on *another PC* can't be passed on: point nginx or the router at that PC.
- The PC hears it and passes friends who reach it on port 8790 on to that room, wherever it is. The headset's
  address can change freely.
- Only rooms that watch from the PC's own Plex server are passed on, so a visitor's headset hosting its own room
  can't take over. A room's announcement is only trusted to name an address when it comes from the PC itself.
- If nobody is hosting, friends are told "Nobody is hosting a room there right now."

This runs whenever StormLight is by the clock on the PC, even with the cinema closed; with **Start with Windows**
it's always there. Open the cinema once and sign in first, so it knows your Plex server. If the PC hosts a room
itself, the room uses port 8792 and the tray passes friends on to it.

**Windows Firewall** has to let StormLight's Java in, or the PC can't hear the headset and friends can't get in. The setup does
this with **Let headsets, phones and friends in through Windows Firewall**; say yes when Windows asks. To change it later, use
**Settings > Let other devices in** on the PC, which also undoes a "no" given to Windows earlier. It covers private networks
only, so check that Windows has your home network as private. If you run StormLight from the zip, use the row in Settings.
Uninstalling asks Windows once more, to take the exception away.

### nginx and Cloudflare

The room is a WebSocket at `/stormlight`, so it passes through nginx and Cloudflare like any web socket. In nginx,
point it at the PC that passes rooms on (or straight at the device that hosts):

```nginx
location /stormlight {
    proxy_pass http://192.168.1.20:8790;   # the PC that passes rooms on
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_read_timeout 1h;
}
```

Then either:

- **Cloudflare Tunnel** (no open ports at all): point a public hostname at nginx, or straight at
  `http://192.168.1.20:8790`.
- **Cloudflare proxied DNS**: leave WebSockets on (Network settings), and have Cloudflare reach nginx on 443.

Give that PC a fixed address in your router (a DHCP reservation) or in Windows.

### Talking

The microphone is on when you're in a room and can be switched off on the Watch together page. Nothing is sent
until you speak. The Quest asks for permission the first time. On PC, StormLight uses Windows' default microphone
and speakers; with SteamVR running that's usually the headset's own. Headphones stop others hearing the film
through your microphone.

## 3D and VR file names

The app looks for these words in the file name. You can also set the format under **Picture** while playing.

- `SBS` or `HSBS`: side by side
- `HOU`, `HTAB`, or `3D` with `OU` or `TAB`: over/under
- `VR180` or `VR360`: wraps around you

## Limits

- Quest: 4K films light the cinema with a steady glow instead of their own colours.
- 3D and 180°/360° on PC: picture-based subtitles (PGS, VobSub) don't show. Text subtitles do.
- Dolby Vision profile 5 is always converted by the server.

## Build it yourself

You need JDK 17 or newer, the Android SDK (platform 34) and NDK 27.0.12077973. Run everything below from the project's main folder.

```powershell
./gradlew :core:test :desktop:test
```

```powershell
./gradlew :quest:assembleRelease
```

```powershell
./tools/get-libmpv.ps1
```

```powershell
./gradlew :desktop:packageApp
```

```powershell
./gradlew :xr:assembleRelease
```

The phone and tablet version is `./gradlew :phone:assembleRelease`.

The APKs end up in `quest/build/outputs/apk/release`, `xr/build/outputs/apk/release` and
`phone/build/outputs/apk/release`, and the PC app in
`desktop/build/StormLight`. An update only installs over an
app signed with the same key, so StormLight's release key is kept outside this project: `.stormlight/signing.properties` in the home
folder names the key file beside it (`keyStore`), its `keyAlias` and its `password`. Without that file the build says so and signs with
your local debug key, which is fine for trying it out. To give your own build to other people, make your own key and app id.

| Folder | Contents |
| --- | --- |
| `core` | Plex, playback decisions, cinema shape, app behaviour. No headset code. |
| `ui` | Screens shared by every version |
| `scene` | The cinema drawing shared by the PC and OpenXR versions (OpenGL through a small shim) |
| `quest` | Quest app (Meta Spatial SDK, ExoPlayer) |
| `desktop` | PC app (OpenXR, OpenGL, libmpv) |
| `xr` | Android app for any OpenXR headset (OpenXR loader, OpenGL ES, ExoPlayer) |
| `phone` | Android app for phones and tablets: the menus and the film full screen, no cinema. Uses `xr`'s player files |
| `tools` | A stand-in Plex server and scripts for testing |

### StormLight Test

To try a change without touching the app you use, build StormLight Test. It has a blue icon, says TEST beside the logo, keeps its own
settings and sign-ins, and never looks for updates. Everything else is the release's code. It installs beside the real app:

- Android: `./gradlew :quest:assembleTrial :xr:assembleTrial :phone:assembleTrial`, then the APKs in each `build/outputs/apk/trial`.
- PC: `./gradlew :desktop:packageApp`, then `desktop\installer\make-setup.ps1 -Test`, for `dist\StormLight-Test-Setup-<version>.exe`.
  Its settings are in `%APPDATA%\StormLight Test`. The real app keeps the rooms' port and goes on passing friends on.

Don't publish these: they're for your own devices.

To test without a Plex account, run `python tools/fake_plex.py <folder for test films> 8799` (needs ffmpeg) and start
the PC app with `--account http://127.0.0.1:8799/api/v2 --data <settings folder>`. A test like this makes no sound; add `--sound on` to hear it.
Add `--home` after the port for a Plex Home of three people, one restricted and two with PINs (they are at the top of the file).

To try Show on Discord without Discord, start the stand-in, which prints what it is told, from the project's main folder:

```powershell
java -cp "desktop/build/classes/kotlin/test;desktop/build/StormLight/lib/*" app.stormlight.desktop.FakeDiscordKt test-discord-
```

Then add `--discord test-discord-` to the app's options (on Linux, a folder for both). A test never talks to the real Discord.

### The Discord application

Discord shows the name of an application from its developer portal after "Watching". StormLight's is one number, `DISCORD_APP_ID` at the
top of `desktop/src/main/kotlin/app/stormlight/desktop/Discord.kt`. It's public, not a secret. While it's empty nothing is sent, and
Settings says so. If you change StormLight for other people, make your own:

1. Sign in at https://discord.com/developers/applications and choose **New Application**. Name it `StormLight`: that is what people see.
2. Under **General Information**, set the **App Icon** to `branding/discord/app-icon-1024.png` and save.
3. Under **Rich Presence › Art Assets**, add `branding/discord/stormlight.png` and keep the name `stormlight`: the app asks for it by
   that name. A new picture can take a few minutes to show.
4. Copy the **Application ID** from **General Information** into `DISCORD_APP_ID`, and build. Nothing else is needed: no bot, and no
   client secret. (Where the portal asks for a cover image, 1024 by 576, use `branding/discord/cover-1024x576.png`. Nothing StormLight
   sends shows it. `branding/discord/banner-680x240.png` is only for a bot's profile, should there ever be one.)

`java tools/MakeBrand.java discord` draws these pictures again.

### The artwork

The logo is `branding/stormlight-mark.svg`: StormAmp's S and lightning bolt on a cinema screen. Every icon and the logo in the
menus are drawn from it by `java tools/MakeBrand.java`, run from the project's main folder with any Java 17 or newer on Windows (the name
is set in Impact, which comes with Windows). Change the SVG, run it again, and build.
Tiny icons (40 pixels and under, and the tray and window icon at any size) leave out the seats, the paths marked `class="seat"`.

### The version number

The version of every app is in `gradle.properties`: `stormlight.version`, and `stormlight.versionCode`, which Android compares.
Raise both for a release, and change the file names with a version number in this guide by hand (the front page has none). The update check needs the release's tag to be `v<version>` and its files to keep their names
(`StormLight-Setup-<version>.exe`, `StormLight-Quest-<version>.apk`, `-OpenXR-` and `-Phone-`), and every APK to be signed with the same key as
the last. To test updating without a release, run `python tools/fake_releases.py <folder of files> <version> 8798` and
start the PC app with `--updates http://127.0.0.1:8798`.

### The Windows setup

After `.\gradlew :desktop:packageApp`, run `desktop\installer\make-setup.ps1`. It builds `StormLight.exe` and
`dist\StormLight-Setup-0.5.1.exe` with the C# compiler that comes with Windows, so nothing else is needed.

### The Linux packages

On Windows or Linux, with Python 3 (the Java runtime is only fetched once):

```powershell
./tools/get-linux-java.ps1
```

```powershell
./gradlew :desktop:stageLinux
```

```powershell
python desktop/installer/make-linux.py
```

It puts `StormLight-Linux-<version>.deb`, `.pkg.tar.zst` and `.tar.gz` in `dist`, with a `PKGBUILD` for the last. Attach all four to the
release under those names: the update check and the `PKGBUILD` look for them. `--test` makes StormLight Test.

## Other people's work

The PC version plays video with [libmpv](https://mpv.io). The build used here includes GPL parts, so follow the GPL if
you pass the PC app on to others. The Linux version has none inside: it uses your system's own.

The PC version draws web pages with [Chromium](https://www.chromium.org) (BSD and others) through
[JCEF](https://github.com/chromiumembedded/java-cef) (BSD), packed by [jcefmaven](https://github.com/jcefmaven/jcefmaven) (Apache-2.0).
The Linux version brings its own Java, [Eclipse Temurin](https://adoptium.net) (GPL version 2 with the Classpath Exception; its
notices are in `runtime/legal`).

The headset and phone versions play what Android can't with [libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android),
which holds mpv and FFmpeg under the GPL, version 3 or later. Follow it if you pass those apps on.

The OpenXR version reads the colours of the Quest's controllers with
[Basis Universal](https://github.com/BinomialLLC/basis_universal) (Apache-2.0) and
[Zstandard](https://github.com/facebook/zstd) (BSD).

Network shares are read with [smbj](https://github.com/hierynomus/smbj) (Apache-2.0), which uses
[Bouncy Castle](https://www.bouncycastle.org) (MIT), [asn-one](https://github.com/hierynomus/asn-one) (Apache-2.0),
[MBassador](https://github.com/bennidi/mbassador) (MIT) and [SLF4J](https://www.slf4j.org) (MIT).
