# Changelog

All notable changes to the M3-Play project will be documented in this file.

---v3.2.1
# 🎉 Happy New Year 2027! — M3-Play v3.2.1
**The Evolution of Music Experience** (`v3.1.0 → v3.2.1`)

Wishing everyone a very **Happy New Year 2027!** 🎆✨ Start the year with a major evolution of M3-Play — bringing a completely refreshed visual experience, multi-platform playlist import, an ultra-fast Animated Canvas engine, deeper customisation, smoother animations, and powerful new features designed to make your music experience more personal than ever.

## ✨ Major Changes
- 📥 **Multi-Platform Playlist Import:** Import your playlists seamlessly from **Spotify, Apple Music, Deezer, Tidal, and Amazon Music**, complete with faster imports and clean monochrome platform badges in your Library.
- 🎨 **18 Custom App Icons:** Introducing 18 unique app icons, each with its own design, mood, and dedicated app launch animation.
- 💎 **Liquid Glass & Material 3 Expressive:** Super-smooth Liquid Glass and frosted-glass blur effects across the Home Screen, player controls, artwork backgrounds, and lyrics — aligned with official Material 3 Expressive color roles and expressive pull-to-refresh.
- 🎵 **Redesigned Music Player & 5 New Styles:** Brand-new Main Player experience featuring **Apple Music** (velvety mesh background, flat pill sliders, pause-shrink artwork, Bluetooth indicator, inline queue & lyrics), **Modern**, **Classic**, **Vintage**, and **Fullscreen Bleed** styles with spring Play/Prev/Next animations and SharedElement shrink-and-fly transitions.
- ⚡ **Ultra-Fast Multi-Source Animated Canvas:** Direct Spotify Protobuf Canvas API, pre-warmed WebPlayer session (`Client-Token`), 4-provider parallel race (Spotify, Tidal Video Covers, Apple Music, Monochrome), full-clip Media3 disk cache, and background queue prefetching.
- 🎬 **YouTube Music Video Canvas:** Official counterpart/OMV video resolution via the PoToken/cipher pipeline for both logged-in and guest users — with instant start, background 4×3s highlight clip muxing, LRU disk cache, and letterbox auto-zoom.

## 🌟 Notable New Features
- 📱 **Widgets Studio & 5 Widget Styles:** Full Android Home Screen Widget support with live 1:1 previews, per-widget custom color themes/swatches, a dedicated **Song Recognition widget**, and a **Quick Settings Tile**.
- 📡 **Google Cast & Android Auto:** Stream your music seamlessly to Chromecast and Google Cast-compatible devices (GMS build), plus Android Auto support for in-car listening.
- 🎤 **Lyrics Above Artwork & LyricsV2 Karaoke:** Inline Lyrics Above Artwork mode with word-by-word LyricsV2 karaoke rendering, synced animation styles, TTML/word-gap fixes, and automatic lyrics fetching.
- 🍎 **Apple Music Animated Covers & Artist Visuals:** Searches both IN and US storefronts for Apple Music animated covers, album editorial videos, and artist artwork.
- 🌈 **Personalisation & Dedicated Settings:** Custom Font support, new Theme Palette styles, Liquid player background, and clean dedicated settings pages for Player Styles, Artwork/Canvas, and Mini Player selection.
- 🔗 **Last.fm, Discord & Phonetic Packs:** Full Last.fm integration, persistent Discord OAuth token, and on-demand phonetic packs.

## 🛠️ Improvements & Fixes
- ♾️ Wired infinite Autoplay queue and persisted Lyrics/Queue state on Back navigation.
- 🖼️ Auto-promote Compact mode to Fullscreen Canvas when ready, added mini-thumbnail beside title, and cleaned up the Now Playing header.
- 💾 Upgraded Backup & Import screens to Material3SettingsGroup with ModalBottomSheet dialogs and crisp vector icons.
- 🚀 Applied R8 Full Mode optimization for a smaller, faster APK.
- 🧩 Fixed cold-start blank white widgets, Playlists widget RemoteViews crash, and live play/pause/like/progress sync.
- 🔧 Fixed AlbumScreen animated video bleed glitch, immersive navigation/status bar inset loop, Spotify Liked Songs categorization, and fullscreen Canvas horizontal cut lines.

**Your music. Your style. Your M3-Play.** 🎧

---v3.1.0
# Major changes
- Completely redesigned Search Page and improved Search Results interface (@JAY01-CYBER)
- Brand-new Library design, including redesigned Artist and Album pages (@JAY01-CYBER)
- Completely redesigned Settings interface with updated button styles (@JAY01-CYBER)
- Redesigned Moods & Genres section and added new content Cards in Discover (@JAY01-CYBER)

## Notable new features
- Integrated Paxsenix Lyrics engine (@JAY01-CYBER)
- Introduced basic Widgets support (@JAY01-CYBER)
- Added Mini Player Background styling (@JAY01-CYBER)
- Full-screen lyrics now provide a more immersive experience by hiding the status bar (@JAY01-CYBER)

## Other improvements
- Redesigned Home Screen Greeting Panel with an improved layout (@JAY01-CYBER)
- Updated Top Action Buttons and refreshed Quick Access Buttons (@JAY01-CYBER)
- New Mini Player design (@JAY01-CYBER)
- Removed Apple Music and Live Mesh player background styles (@JAY01-CYBER)
- Cleaner and more consistent UI across the app (@JAY01-CYBER)
- Performance optimizations and various UI refinements (@JAY01-CYBER)

---v3.0.9
# Major changes
- Integrated the lyrics view directly into the active screen instead of opening a separate screen (@JAY01-CYBER)

## Fixes
- Fixed rendering issues that caused playlists to appear empty (@JAY01-CYBER)
- Fixed rendering issues on the Album page (@JAY01-CYBER)
- Fixed rendering issues on the Artist page (@JAY01-CYBER)
- Fixed display issues with search results (@JAY01-CYBER)

---v3.0.8
> [!WARNING]
> **CRITICAL UPDATE NOTICE (CLEAN INSTALL REQUIRED)**
> Major architectural changes have been made to the Music Service file and database Entities. To prevent bugs, crashes, or glitches, please **uninstall the previous version and perform a completely fresh installation**. Do **NOT** restore old app backups for this version!

# Major changes
- Completely redesigned the Floating Navigation Bar for a premium feel (@JAY01-CYBER)
- Redesigned the Search Screen, inspired by Vivi Music (@JAY01-CYBER)
- Properly integrated the Canvas feature (@JAY01-CYBER)

## Notable new features
- Added YouLyPlus lyrics support (@JAY01-CYBER)
- Added on-screen visibility for the active Lyrics Provider name (@JAY01-CYBER)
- Added 'Add to Queue' and 'Play Next' options directly within the queue (@JAY01-CYBER)

## Other improvements
- Improved Home screen spacing and enhanced the thumbnail appearance for a proper layout (@JAY01-CYBER)
- UI improvements and visual refinements in the Settings screen (@JAY01-CYBER)

## Fixes
- Fixed the persistent queue issue (@JAY01-CYBER)
- Fixed blurry thumbnails across the application (@JAY01-CYBER)
- Fixed screen clipping/cutting issues occurring in multiple places (@JAY01-CYBER)
- Fixed a visual glitch in the Playlist screen (@JAY01-CYBER)

---v3.0.7
# Major changes
- Redesigned Mini Player for a cleaner look (@JAY01-CYBER)
- Home Screen redesign with the addition of Community & Speed Dial (@JAY01-CYBER)
- Optimized Music Service and improved overall screen performance (@JAY01-CYBER)

## Notable new features
- Added ViviMusic canvas (Spotify-style) - Special thanks to ViviMusic! (@JAY01-CYBER)
- Added new Home icon (@JAY01-CYBER)

## Other improvements
- Fixed playback errors and various crash issues (@JAY01-CYBER)

---v3.0.6
# Major changes
- Changelog is now fully offline with no API calls (@JAY01-CYBER)

## Other improvements
- Fixed updater network behavior (@JAY01-CYBER)
- GitHub API is now only used when update notifications are enabled (@JAY01-CYBER)
- Improved privacy & network control (@JAY01-CYBER)

---v3.0.5
# Major changes
- Removed GitHub calls on app startup for faster loading (@JAY01-CYBER)

## Other improvements
- Disabled Discord presence by default (@JAY01-CYBER)
- Updater now works only when enabled (@JAY01-CYBER)
- Improved privacy and network control (@JAY01-CYBER)

---v3.0.4
# Major changes
- Cleaner updater system and implemented a static changelog (@JAY01-CYBER)

## Other improvements
- Reduced GitHub update calls (@JAY01-CYBER)
- Added update source notice (@JAY01-CYBER)
- Improved UI consistency (@JAY01-CYBER)
- Removed commit history & nightly builds (@JAY01-CYBER)
- Improved About screen to prevent external image loading (@JAY01-CYBER)

---v3.0.3
# Major changes
- Security improvements (@JAY01-CYBER)
- Disabled cleartext traffic; all network requests now use HTTPS securely (@JAY01-CYBER)

## Other improvements
- Minor fixes and performance improvements (@JAY01-CYBER)

---v3.0.2
## Notable new features
- Added a new time-based greeting card 🌝 (@JAY01-CYBER)
- Added card chips for Like, Download, History, and Library 😼 (@JAY01-CYBER)

## Other improvements
- Fixed a known crash issue 👾 (@JAY01-CYBER)

---v3.0.1
# Major changes
- Fully rebuilt from v2.0.1 with a complete UI redesign and new experience (@JAY01-CYBER)
- Introduced new branding & identity (@JAY01-CYBER)

## Notable new features
- Redesigned About Screen featuring a Developer Profile (@JAY01-CYBER)
- Added Telegram & Discord integration (@JAY01-CYBER)
- Improved navigation & layout across the app (@JAY01-CYBER)

## Other improvements
- Implemented modern Material 3 design for a cleaner & premium interface (@JAY01-CYBER)
- Faster & smoother experience with optimized performance and better animations (@JAY01-CYBER)
- Fixed major issues and improved overall stability (@JAY01-CYBER)

---v3.0.0
# Major changes
- Complete rebuild and overhaul of the app from the previous version (@JAY01-CYBER)
- Complete redesign of UI and overall experience (@JAY01-CYBER)

## Other improvements
- Fixed all known issues from previous releases (@JAY01-CYBER)
- Optimized app performance for a smoother and faster experience (@JAY01-CYBER)

---v2.1.0
# Major changes
- UI & Haptic Update: Introduced a new clean & modern Home UI (@JAY01-CYBER)

## Notable new features
- Added ChipsRow for quick filtering (@JAY01-CYBER)
- Added haptic feedback to the Mini Player 🎧⚡ (@JAY01-CYBER)

## Other improvements
- Improved interaction feel, UI spacing, and layout cleanliness (@JAY01-CYBER)
- Enhanced and smoothed out animations (@JAY01-CYBER)
- Minor bugs fixed (@JAY01-CYBER)

---v2.0.1
# Major changes
- UI Revamp Update: Redesigned Home Screen for a cleaner layout, better spacing, and improved user experience (@JAY01-CYBER)

## Notable new features
- New Typography: Improved readability with a fresh modern font (@JAY01-CYBER)
- Hero Carousel: Added dynamic and auto-sliding featured content section (@JAY01-CYBER)
- Quick Picks: Redesigned compact cards with better spacing and smoother UI (@JAY01-CYBER)

## Other improvements
- Better visual consistency, spacing, and alignment across the app (@JAY01-CYBER)
- Minor UI fixes and optimizations (@JAY01-CYBER)

---v2.0.0
## Notable new features
- Added new time-based greeting 🐱☀️🌅🌃 (@JAY01-CYBER)

## Other improvements
- Major UI improvements 💥✨🎉 (@JAY01-CYBER)

---v1.0.1
## Other improvements
- General UI improvements (@JAY01-CYBER)
- Performance optimized (@JAY01-CYBER)
- Bug fixes (@JAY01-CYBER)

---v1.0
# Major changes
- First Official Release: Welcome to M3 Play — a smooth, modern, and powerful music experience 🔥 (@JAY01-CYBER)

## Notable new features
- Beautiful modern music player UI with clean, minimal & fast design (@JAY01-CYBER)
- Dynamic gradient & blur background 🎨 (@JAY01-CYBER)
- Custom player controls redesign with haptic feedback on player & settings ⚡ (@JAY01-CYBER)

## Other improvements
- Smooth and responsive playback with better stability (@JAY01-CYBER)
- Optimized UI rendering for faster loading & smoother animations (@JAY01-CYBER)
- Improved touch feedback system and enhanced user experience (@JAY01-CYBER)
