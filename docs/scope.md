# Findroid project scope

This document defines what Findroid is, what it will become, and — just as importantly — what it will never become.

It is the authoritative reference for:

- **Users**, to decide whether Findroid fits their setup.
- **Contributors**, to see what belongs in this project and what doesn't.
- **Issue triage**: feature requests that fall under "will not be added" are closed as out of scope, with a link to this document.

Findroid is developed in spare time. There are **no timelines or ETAs** — "will be added" below means intent, not a schedule.

## Guiding principles

1. **Simple, and it stays that way.** Findroid does a small number of things well. Every feature has to earn its complexity, and when in doubt the answer is no. For power users the escape hatch is configuration, not more features: the mpv backend can be tuned through the in-app `mpv.conf` and `input.conf` editors instead of Findroid growing a setting for every edge case.
2. **Movies and TV shows only.** Findroid browses and plays movies and series — streamed from the server or played back from Findroid's own downloads. No music, no photos, no books, no Live TV. This is not a "maybe someday"; it is the product.
3. **Official Jellyfin servers only.** Findroid talks to stock Jellyfin servers (version 12.0 or newer) using the official API. No other media servers, no plugin ecosystems, no third-party content providers.
4. **Native Android.** Real native interfaces on phone and TV, built with Jetpack Compose. No WebView wrappers, no web-app shells.

## Supported media types

Findroid is a video client. The item types below are in scope — everything else Jellyfin can serve is not, and libraries of unsupported types are not shown in Findroid at all.

| Media type | Status |
| --- | --- |
| Movies | Supported |
| Series, seasons, episodes | Supported |
| Box sets (collections) | Supported |
| Mixed libraries and generic folders | Supported, as containers for movies and series |
| Chapters, trickplay, media segments (intro/outro skip) | Supported |
| Multiple audio and subtitle tracks; external subtitles served by the Jellyfin server | Supported |
| Trailers | Open in an external app (e.g. YouTube); in-app trailer playback will not be added |
| Extras (behind the scenes, featurettes, …) | Not supported yet; in-app playback may be added |

Firmly out of scope as media types:

- **Music** — artists, albums, songs, music videos, playlists
- **Photos** — photo libraries and photo viewing of any kind
- **Home videos** — personal video libraries are not movies or series
- **Books**
- **Live TV** — channels, program guides, tuner and IPTV sources, recordings

## Where Findroid is today

- **Phone app (released).** Server discovery and login (including Quick Connect), multiple servers and users, a home screen (Next Up, Continue Watching, suggestions, latest media), libraries, favorites, search, collections, person pages and settings.
- **Playback.** Two interchangeable backends — ExoPlayer (default) and mpv — with chapters, trickplay, media-segment skipping, audio and subtitle track selection, playback speed and picture-in-picture. Direct play only today; transcoding is planned (below).
- **Downloads and offline.** Downloading movies and episodes into storage managed by Findroid (internal or removable, picked per download), an offline mode, and syncing watch state back to the server. Phone only for now.
- **Android TV app.** Built, not yet released.

## Features that will be added

- **Server-side transcoding.** Today Findroid only direct plays: if a device cannot decode a file, it will not play. Closing that gap is a committed goal — Findroid will send proper device profiles so the server can transcode or remux when direct play is not possible. It is in scope because it removes the biggest practical limitation of direct play, not because Findroid aims to grow playback knobs.
- **Android TV.** The TV app already exists in this repository but has not been released. Shipping and maintaining it is a committed goal. It stays focused: browsing and playback on TV, without phone-only conveniences such as downloads.
- **Syncplay.** Watch-together sessions with other Jellyfin clients, over the Jellyfin websocket API.
- **Chromecast.** Casting playback to Chromecast devices.
- **Completing downloads.** Downloads are core, and the current experience gets finished rather than replaced — starting with season downloads, whose button exists but does nothing today. Downloads stay managed by Findroid; they will not turn it into a general-purpose downloader.
- **Media version selection.** Choosing between multiple versions of a movie or episode worked before the Compose rewrite and regressed; restoring it is part of the plan (tracked in #165, #612 and other issues).

## Features that may be added

Everything below fits the principles and is genuinely considered — but nothing here is a promise. Demand, design cost and simplicity decide.

**Player and playback**

- In-app playback of extras (special features) attached to movies and episodes
- External audio files (#249)
- Audio and subtitle delay controls (#191, #739, #1104) — today only possible in mpv via `input.conf` bindings
- A default playback speed setting (#317)
- Sleep timer (#646)
- Better handling of multi-part movies (#764, #1066)

**Browsing and interface**

- Library filters: genres, years, watched state (#92, #511, #854)
- Adjustable grid density (#96, #932)
- Thumbnails in Continue Watching and Next Up rows (#599)
- Clearer specials (season 0) handling and fallbacks (#593, #829)

**Downloads and offline**

- Remembered default storage location for new downloads (#755)
- Multi-select management of downloads, e.g. batch delete (#711)
- Automatic switching to offline mode when the server is unreachable (#1204)
- Downloads accessible outside Findroid (#108) — undecided; downloads are managed by Findroid today

**Connection and login**

- Showing the underlying cause of connection failures (#903)
- Entering a Quick Connect code in Findroid to authorize another device (#696)

## Features that will not be added

**Other servers, plugins and extensions**

- **Other media servers.** Emby, Plex, or re-implementations of the Jellyfin API. Findroid speaks only to official Jellyfin servers.
- **A plugin or extension system inside Findroid.** No installable themes, scripts or add-ons.
- **Features for third-party server plugins.** Findroid stays compatible with stock Jellyfin servers and will not build client features around specific third-party server plugins.
- **Third-party content providers.** No OpenSubtitles or similar integrations; subtitles and metadata come from the Jellyfin server.

**Beyond a client**

- **Server administration and library management** — metadata editing, user management, dashboards. That is what the Jellyfin web client is for.
- **In-app trailer playback.** Trailers open in an external app and will stay that way.
- **Feature parity with the Jellyfin web client.** Findroid is deliberately not a re-implementation of the web UI. If the web client does it and this document doesn't mention it, assume it is not a goal.
- **Every niche as a setting.** The mpv `mpv.conf` and `input.conf` editors are the escape hatch; Findroid's own settings stay small.

**Media types.** See [Supported media types](#supported-media-types) above — that list is firm.

## Compatibility

- **Jellyfin server.** Official Jellyfin 12.0 or newer. Older versions are out of support.
- **Android.** The phone app requires Android 10 or newer. The Android TV app targets TV devices.
- **Devices and codecs.** Findroid implements no codecs of its own; decoding depends on the device through ExoPlayer (default) or mpv. See the README for supported codec lists. Planned transcoding support is how files a device cannot decode will still play.

## How this document is used

- Feature requests covered by "will not be added" are closed as out of scope, with a link here — please don't file issues for them.
- "Features that may be added" are open to discussion (issues, Discord), but they are not commitments, and repeated requests don't turn a *may* into a *will*.
- Bug fixes, accessibility, polish and restoring regressed functionality are always in scope, regardless of this document.
- This document changes through pull requests and discussions, but "will not be added" is sticky: moving something out of that section means arguing against the simplicity principle, and the bar is high.
