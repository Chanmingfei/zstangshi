<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/school-logo-dark.png" />
  <img src="docs/assets/school-logo.png" width="104" alt="Tangshan Normal University emblem" />
</picture>

# 掌上唐师 · ZSTangshi

**Campus companion for Tangshan Normal University — timetable, grades, live bus**

<p>
  <a href="https://github.com/Chanmingfei/zstangshi/releases/latest">
    <img src="https://img.shields.io/github/v/release/Chanmingfei/zstangshi?label=Release&color=006874&logo=github&style=flat" alt="Release" />
  </a>
  <a href="https://developer.android.com">
    <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android" />
  </a>
  <a href="harmony-android">
    <img src="https://img.shields.io/badge/HarmonyOS-Live%20View-CF0A2C?style=flat&logo=harmonyos&logoColor=white" alt="HarmonyOS" />
  </a>
  <a href="https://kotlinlang.org">
    <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin" />
  </a>
  <a href="android/build.sh">
    <img src="https://img.shields.io/badge/Runtime%20deps-0-3DA639?style=flat" alt="Runtime dependencies" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-GPL%203.0-E91E63?style=flat" alt="License" />
  </a>
</p>

<p>
  <a href="README.md">简体中文</a> · <a href="README.en.md"><b>English</b></a>
</p>

</div>

---

> An academic-systems client, a student-affairs entrance and a real-time bus tracker,
> packed into a **5.9 MB** APK (R8-compressed). Since v5 the UI is built with **COUI-Kit (Jetpack Compose)**
> and `android/` uses a Gradle build chain; the old View pages moved to [`old/`](old/) and are no longer maintained.
>
> **Current**: Standard **v5.0.5** (134) · HarmonyOS **v5.0.5-harmony** (79).
> v5 rewrites Home / Timetable / Grades / GPA / Calendar / Campus card / Live bus / Profile / Course selection / Class timetable / Timetable settings in **COUI (Compose)**: collapsing top app bar, grouped cards, capsule glass dock, pull-to-refresh, blurred-glass dialogs and bottom sheets.
> New: **Course selection** (chosen / all courses tabs, enroll and drop against the Zhengfang jwglxt endpoints), **Class timetable** (year-term + grade/department/major/class cascade wheel pickers → class list → weekly grid, overwrite/merge import into my timetable), standalone **GPA** and **timetable settings** pages; v5.0.5 adds **launcher long-press shortcuts** (timetable / grades / live bus / campus card / GPA), a **2×2 compact home-screen widget**, **settings search** and a **wallpaper-derived theme colour**; the seven preset palettes and light/dark/system theme switch are kept.
> This is a **non-commercial learning project**; third-party components and icons (COUI-Kit, ColorOS-style icons, Lucide) are credited in [`docs/legal/用户协议.md`](docs/legal/用户协议.md) §5.4.
>
> **Unofficial notice**: This is a personal, open-source campus helper. It is **not affiliated with, authorized by, or connected to** Tangshan Normal University, Wanmei Campus (完美校园) or its operator, Alipay, ICBC, or any other third party, and is **not an official Wanmei Campus product**. The project runs **no server** and does not collect, transmit or store user data on any overseas server (GitHub / Gitee host only the source code, not user data). Campus-card features query and display, on your own device and with your own login session, only the information visible to you; **passwords and SMS codes are never saved**, and the app is free with no paid upsell. If the university or any platform objects to a feature or wording, it will be removed promptly.

---

## 📸 Screenshots

| Home | Timetable | Grades | Profile |
| :---: | :---: | :---: | :---: |
| <img src="docs/shots/01-home.png" width="220" alt="Home" /><br/>Home | <img src="docs/shots/02-timetable.png" width="220" alt="Timetable" /><br/>Timetable | <img src="docs/shots/03-grades.png" width="220" alt="Grades" /><br/>Grades | <img src="docs/shots/04-mine.png" width="220" alt="Profile" /><br/>Profile |
| <img src="docs/shots/05-bus.png" width="220" alt="Live bus" /><br/>Live bus | <img src="docs/shots/06-bus-line.png" width="220" alt="Line detail" /><br/>Line detail | <img src="docs/shots/18-gpa.png" width="220" alt="GPA" /><br/>GPA | <img src="docs/shots/19-calendar.png" width="220" alt="Calendar" /><br/>Calendar |
| <img src="docs/shots/20-campuscard.png" width="220" alt="Campus card" /><br/>Campus card | <img src="docs/shots/21-mine-palette.png" width="220" alt="Theme palette" /><br/>Theme palette | <img src="docs/shots/10-recommend-filter.png" width="220" alt="Class timetable filter" /><br/>Class timetable · filter | <img src="docs/shots/11-recommend-year.png" width="220" alt="Recommend · year" /><br/>Recommend · year |
| <img src="docs/shots/12-recommend-list.png" width="220" alt="Recommend classes" /><br/>Recommend · classes | <img src="docs/shots/13-recommend-kb.png" width="220" alt="Import timetable" /><br/>Import to my timetable | <img src="docs/shots/07-focus.png" width="220" alt="Live update settings" /><br/>Live update settings | <img src="docs/shots/08-live.png" width="220" alt="Live update" /><br/>Live update (ColorOS) |

> Screenshots are captured on a real device running v5.0.2 with a **fictional demo account ("林知夏 / 2024\*\*\*\*0812")** and fictional timetable, grades, GPA, campus-card balance and class-timetable sample data (for UI illustration only); live bus, line details and the ColorOS live-update card are real public data / system effects.

---

## 📥 Download

Pick the package that matches your OS.

| Your device | Download | How to verify |
| --- | --- | --- |
| **HarmonyOS** (Huawei / HONOR, recent models) | **[⬇ HarmonyOS build](https://github.com/Chanmingfei/zstangshi/releases/tag/harmony-v5.0.5)**<br>`zstangshi-harmony-5.0.5.apk` | Launcher name **掌上唐师·鸿蒙版**<br>About page shows a "版本类型" row |
| **Any Android phone** (Xiaomi / OPPO / vivo / Samsung / OnePlus) | **[⬇ Standard build](https://github.com/Chanmingfei/zstangshi/releases/tag/v5.0.5)**<br>`zstangshi-v5.0.5.apk` | Launcher name **掌上唐师**<br>No "版本类型" row |

The latest builds are always at <https://github.com/Chanmingfei/zstangshi/releases/latest>.

Check **Settings → About phone**: a "HarmonyOS version" entry means the HarmonyOS build,
an "Android version" (or MIUI / ColorOS / OriginOS / One UI) means the standard build.

### What differs

One v5 codebase, two build flavors. Both builds ship from `android/` via the `standard` / `harmony`
product flavors (separate signing key, version numbers and update channels). HarmonyOS-specific code
(Live View adaptation, global crash guard, compatibility fallbacks) lives in the `harmony` flavor and
`HarmonyLive` / `CrashGuard`; the standard build does not install the global crash handler.

| | Standard | HarmonyOS |
| --- | --- | --- |
| Features | all | all |
| Version | 5.0.5 (134) | 5.0.5-harmony (79) |
| Launcher name | 掌上唐师 | **掌上唐师·鸿蒙版** |
| Package | `com.tstc.zstangshi` | `com.tstc.zstangshi` (identical on purpose, keeps login & timetable) |
| Live Updates | Android 16 protocol | **Live View protocol + persistent-countdown fallback** |
| HarmonyOS compat | best-effort guards | **global crash guard + Live View two-tier fallback** |
| Source | [`android/`](android/) (`standard` flavor) | [`android/`](android/) (`harmony` flavor); `harmony-android/` archives the v4 build chain |
| Size | 5.9 MiB (R8-compressed COUI/Compose) | 5.9 MiB (same COUI/Compose) |
| Auto-update | only `vX.Y.Z` releases | only `harmony-vX.Y.Z` releases (harmony APK asset) |

> **⚠️ The two builds share a package name but not a signature**, so they cannot overwrite each other.
> Uninstall the standard build first — that also clears the local timetable and login state.
> Users on the HarmonyOS v4 build (`harmony-v4.1.16`) can install v5.0.5 over it directly (same key).

> **Downloads from mainland China often time out on GitHub attachments — use the Gitee mirror:**
> [gitee.com/mingfei123/zstangshi/releases](https://gitee.com/mingfei123/zstangshi/releases)
> — release contents are identical in both repos, and the in-app update checker prefers Gitee.

Verify the download (optional):

```bash
sha256sum zstangshi-v5.0.5.apk zstangshi-harmony-5.0.5.apk   # macOS / Linux
certutil -hashfile zstangshi-v5.0.5.apk SHA256          # Windows (standard)
certutil -hashfile zstangshi-harmony-5.0.5.apk SHA256  # Windows (HarmonyOS)
```

| Package | Size | SHA-256 |
| --- | --- | --- |
| `zstangshi-v5.0.5.apk` | 6,151,626 B | `07a1eb8b…7cb87c646` |
| `zstangshi-harmony-5.0.5.apk` | 6,151,670 B | `1590838a…f2491fba3f` |

---

## 📖 What it is

The academic web portal needs landscape mode, pinch-zoom and three levels of menus to show one timetable.
Room numbers get forgotten. "Do I have class tomorrow" turns into counting teaching weeks by hand.
And the bus at the gate means opening a map app and searching the stop again.

This app flattens all of that onto the first screen: unlock and you see today's third class in room 3-518;
on the way out, 21路 is 3 stops and 7 minutes away.

No splash ads, no feed, no permissions beyond what the features need.

---

## ✨ Features

### Home
- Greeting, today's teaching week, and a timeline of today's classes — the ongoing one highlighted with a countdown.
- Eight quick actions: timetable, grades, GPA, academic calendar, course selection, recommended schedule, live bus, more.
- Two equal-width pickup-code shortcuts on the first row — Tuxi (兔喜超市驿站, opens Alipay's "兔喜生活+" pickup-code page) and Pinduoduo (菜鸟驿站, jumps straight into the app's pickup page) — with the full-width student-affairs row (leave requests · surveys) underneath; one-tap entrance to the academic system stays on the "more" tile.
- Bottom tabs: Home / Timetable / Grades / Profile; the grid's timetable/grades tiles switch tabs directly.

### Timetable
- Eight-colour course blocks, odd/even weeks, overlapping courses side by side, tap to edit.
- Swipe between weeks, one tap back to the current week; period times shown alongside.
- Manual courses, cancellations and moved classes are kept when you pick **Merge import**; **Overwrite import** clears the current timetable first.
- The "..." button opens **Timetable Manager**: multiple local timetables, switch/create/copy/rename/delete, JSON import/export and custom period durations/breaks (school defaults preloaded).
- A live time pointer moves down today's column.
- A **gradient frosted-glass header** (status bar included) tops every long page, revealing the content blurred as you scroll; the bottom dock is **liquid glass** — pressing or switching inflates the selected pill into a water-drop lens, while the idle look stays unchanged.

### Grades & GPA
- Filter by term; each course shows score, credits, course type and grade point.
- Component breakdown (coursework / final) with weights, plus the data source and fetch time.
- A separate GPA page aggregates by term.

### Themes & appearance
- Six preset accent colours under **Profile → Appearance & widgets → Theme colour**: Sky Blue (default), Tangshan Red, Dusk Purple, Sakura Pink, Sunset Orange, Forest Green, plus an **Apple-style** theme with colorful icons and **Follow wallpaper** (derives the accent from the system wallpaper).
- Light/dark and accent-colour switches recolour every page, dock, sheet and refresh control in place — no page reload, no jump.

### Academic calendar
- Month view with teaching weeks, public holidays and make-up days, sourced from the university calendar.

### Campus card & bathhouse
- Wanmei Campus card: SMS login, balance, monthly transaction history, Alipay campus code, ICBC recharge guide.
- Bathhouse booking: live room availability, reservations, persistent verification-code notification, time/amount limits; unbind from Profile.

### Live bus
- **Nearby stops** with per-stop arrival predictions, including multi-platform stops.
- **Line detail**: vertical stop line, your boarding stop, vehicles in transit, "closest to me"; reverse direction supported.
- **Predictions**: large countdown plus "N stops / N km", consistent wording between home and detail.
- **First-stop timetable**: next departure, today's predicted slots, yesterday's actual runs.
- **Search & favourites**: pinyin and Chinese fuzzy match; favourites grouped by stop.
- **Ride QR entry** as a floating button that collapses with scrolling.
- Polls every 20 seconds; refreshes on entry.

### Course Live Updates ⭐
- Pushes the current/next class onto the system capsule N minutes before it starts — ColorOS Fluid Cloud (Super Island),
  Xiaomi Focus Notification, HarmonyOS Live View, Android 16 Live Updates.
- Collapsed state shows "course · room"; during class it switches to a second-level countdown; breaks count separately.
- State transitions are driven by exact boundary alarms, no foreground service, no battery drain.
- Swiping the notification away silences that period only; it re-arms at the end of the lesson.
- Lead time, permission status and a live preview all live under **Profile → Course Live Updates**.

Implementation notes (reflection, field placement, permissions, HarmonyOS fallback) are in the
Chinese README section **「课程实况窗的实现」** — the code is language-neutral and applies as-is.

### Academic & student affairs
- Zhengfang (正方) login with RSA-encrypted password; timetable sync, grades, GPA, course selection, recommended schedule.
- Optional auto-login and password saving. On returning devices the app opens immediately and auto-login runs in the background; the login screen appears only when an academic feature is actually opened (and is skipped if background login already succeeded).
- Switching accounts replaces everything; manual sync writes into the selected timetable with an overwrite/merge choice.
- Student-affairs pages open in an in-app WebView; nothing is parsed or stored. Optional remembered password is supported in Student Affairs settings.

### Legal & privacy
- First launch requires accepting the User Agreement and Privacy Policy, bundled for offline reading in-app; asked once, then never again. Two side-by-side reader entries sit at the bottom of **Profile → About**.

### Updates
- **Checked once per launch, in the background** — 2.6 s after the first screen, on a low-priority thread,
  so it never competes with rendering or auto-login. No network, no check; a failed check stays silent.
- **Prompt only when there is a newer build** — date, size and a few lines of notes, with
  “Update now / Later / **Skip this version**”. Skipping records the version number, not a global switch:
  checks keep running and the next higher version is announced again.
- **Works from mainland China** — release metadata is fetched from Gitee, GitHub and gh-proxy in parallel,
  and the download URL is picked by a quick latency probe. The manual entry
  (Profile → About → Check for updates) is always available and reports the failure reason.

---

## 🏗️ Project layout

```text
.
├── android/           ★ Standard Android build (mainline, Kotlin + framework only)
│   ├── app/src/main/kotlin/com/tstc/zstangshi/
│   │   ├── MainActivity.kt …   Activity shell & lifecycle
│   │   ├── jw/                 Zhengfang: login / timetable / grades / GPA / selection
│   │   ├── bus/                Live bus: Chelaile + Mygolbs protocols
│   │   ├── data/               Timetable model / calendar / periods / weeks / merge / storage
│   │   ├── notif/              Course Live Updates: plan / notification / scheduler / receiver
│   │   ├── pages/              Four main pages and editors
│   │   ├── ui/                 Hand-drawn widgets + theme system (colors / runtime / recolor)
│   │   ├── update/             Update check, multi-source download, auto check
│   │   ├── wanxiao/            Wanmei Campus card & bathhouse
│   │   └── widget/             Home-screen widget
│   ├── build.sh                aapt2 + kotlinc + d8 + apksigner → APK
│   ├── typecheck.sh            Type check only
│   ├── version.properties      standard version (harmony: harmony-version.properties)
│   └── README.md               build, layout and implementation notes
│
├── harmony-android/   archived v4 build chain (v5+ HarmonyOS build comes from android/ harmony flavor)
├── docs/              Screenshots, policy docs, release process and release-notes archive
├── tools/             Maintenance scripts (Gitee release sync, legal asset builder)
└── old/               Archived legacy v2 (H5 frontend + WebView shell, old tooling & docs)
```

Conventions:

- Pages are stateless: state lives in `data/` stores, pages only read and draw.
- All navigation animation goes through one `PageDeck`; sub-pages use the rounded-card transition.
- One notification protocol for every vendor — never one implementation per ROM.
- The two builds may diverge on platform capability, but stay in sync on business logic.

---

## 🛠️ Tech stack

| Layer | Choice | Why |
| --- | --- | --- |
| Language | Kotlin 2.4.20 | Null safety, extensions, `when` — ~30% less boilerplate than Java |
| UI | **COUI-Kit (Jetpack Compose)** | v5 rebuilds the UI on COUI; old View pages archived to `old/v5-legacy-ui/` |
| Async | `Thread` + `runOnUiThread` | No coroutine framework (except inside `bus/`) |
| Network | `HttpURLConnection` | Only needs cookie-aware GET/POST with 302 handling |
| Storage | `SharedPreferences` | No Room/SQLite needed |
| Crypto | `javax.crypto` | RSA for the password, AES for bus payloads, MD5 signatures |
| Build | `aapt2` + `kotlinc` + `d8` + `apksigner` | No Gradle, no `maven.google.com` |
| Notifications | Notification API + reflection | compileSdk 34, API 36 probed at runtime |

**Zero third-party runtime dependencies** on Android. Nothing beyond the Kotlin standard library.

```text
84 Kotlin files · 34,849 lines
jw/ 4 · bus/ 7 · data/ 16 · notif/ 6 · pages/ 6 · ui/ 26 · update/ 2 · wanxiao/ 3 · widget/ 3 · root 11
```

Not using AndroidX or Gradle is not a stunt: the build machine cannot reach `maven.google.com`,
so Gradle cannot resolve AGP or AndroidX. Everything was rewritten against the framework.

Upside: **~5.4 MiB APK** (comparable apps ship 8–15 MiB), **tens-of-seconds builds**, no dependency conflicts.
Downside: every widget is hand-drawn — hence those 6,664 lines in `ui/` (theme system included).

---

## 🚀 Build

Requires **JDK 25**, **Android SDK** (`compileSdk 37` / `minSdk 31`) and **Kotlin 2.4.20** (Gradle 9.6 downloads it).

```bash
# Standard + HarmonyOS builds (v5 Gradle chain, one codebase, two flavors)
bash android/typecheck.sh                      # Kotlin compile check (both flavors)
bash android/build.sh                         # both APKs
bash android/build.sh standard                # → android/app/build/outputs/apk/standard/debug/app-standard-debug.apk
bash android/build.sh harmony                 # → android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk
bash android/build.sh all --release           # release builds (R8 + resource shrinking, ~5.9 MiB) → apk/*/release/
bash android/build.sh all --check             # Kotlin compile check only (a few seconds)

# HarmonyOS v4 legacy chain (archived)
cd harmony-android
bash native/build.sh
```

Version numbers live in `android/version.properties` (standard) and `android/harmony-version.properties` (HarmonyOS).

Legacy v2 (archived under `old/`) still runs:

```bash
cd old
node server.js                # local preview at http://127.0.0.1:5173
npm run verify                # v2 tests + rule guards
```

> **⚠️ The project path must not contain non-ASCII characters** — `aapt2` fails with `failed to open directory`.

---

## 🔌 Protocol notes

Useful if you build a similar campus app. Constants live at the top of
`jw/JwClient.kt`, `bus/ChelaileClient.kt` and `bus/MygolbsClient.kt`.

| System | Key facts |
| --- | --- |
| Zhengfang (正方) | host `jwxt.tstc.edu.cn`; login `/xtgl/login_slogin.html`; RSA/ECB/PKCS1 on the raw password; success = `/xtgl/index_cxMenuList.html` contains `gnmkdm`; `JSESSIONID` ≈ 10 min |
| Chelaile (车来了) | `POST https://web.chelaile.net.cn/api`; signature = MD5 of ordered `"k"="v"` pairs + salt `qwihrnbtmj`; response wrapped in `**YGKJ{...}`, AES-256/ECB payload |
| Mygolbs (掌上公交) | `POST https://h5.mygolbs.com/ApiData.do` with `Origin`/`Referer`; CMD 101/103/104/105/106 |

---

## 🌱 Porting to another university

1. `jw/JwClient.kt` → `HOST` for your academic system.
2. `res/values/strings.xml` → app name and university name.
3. `android/version.properties` (and `android/harmony-version.properties`), launcher icon, login-page crest.
4. `data/AcademicCalendar.kt` → term start, exam weeks, holidays.

If your school also runs Zhengfang, the field names (`kcmc`, `xqj`, `jcor`, `zcd`) and login flow apply unchanged.
For other systems (Qingguo, Qiangzhi, URP, Jinzhi), rewrite the login in `jw/` and the parser in
`data/JwglxtFetcher.kt`; timetable model, week maths, periods and storage stay as they are.

Bus data is nationwide — only `DEFAULT_CITY_ID` in `bus/ChelaileClient.kt` needs changing.
City ids are listed at `https://web.chelaile.net.cn/wwd/ncitylist`.

---

## 🔐 Privacy

- The password is RSA-encrypted before it reaches the academic system. Saving it locally is optional
  (`SharedPreferences`), and it is never sent to a third-party server. All academic traffic goes to the school domain only.
- On first launch you must read and accept the [User Agreement](docs/legal/用户协议.md) and [Privacy Policy](docs/legal/隐私政策.md) (bundled in-app for offline reading; asked once, never again after you agree); declining exits the app.
- **Outbound requests go only to the third parties a feature needs**: the school's academic / student-affairs systems, Wanmei Campus (including bathhouse booking, queried directly by your device only after you bind), live-bus data providers (车来了 / 掌上公交), and GitHub / Gitee for update checks. **The developer runs no business server and receives, stores or sells no user data.** The bus query sends only coordinates to look up nearby stops — no name, no student ID (location can be denied; manual search still works);
  the update check only reads release metadata and package URLs, and uploads nothing.
- This is a personal, open-source campus helper with **no official affiliation, authorization or partnership** with Tangshan Normal University, Wanmei Campus or any vendor mentioned above; if a platform objects or changes its rules, the related feature will be removed promptly.
- APKs are signed with a local debug key and are not distributed through any app store. Download only from this repo's Releases.
- Arrival times are provider predictions — treat them as estimates.

> This project is not affiliated with Tangshan Normal University or any vendor mentioned above.

---

## 📄 License

[GNU General Public License v3.0](LICENSE). Derivative works must stay open under the same license.

---

## 🔗 Links

- [中文 README](README.md)
- [docs/legal/用户协议.md](docs/legal/用户协议.md) — User Agreement (Chinese; also readable offline in-app under 我的 → 关于 → 协议)
- [docs/legal/隐私政策.md](docs/legal/隐私政策.md) — Privacy Policy (Chinese)
- [CHANGELOG.md](CHANGELOG.md) — full per-version history
- [android/README.md](android/README.md) — standard build internals, hand-drawn widgets and theme system
- [harmony-android/README.md](harmony-android/README.md) — HarmonyOS v4 legacy build chain (v5+ ships from `android/` harmony flavor)
- [docs/release-notes/](docs/release-notes/) — archived release notes
- [docs/RELEASE.md](docs/RELEASE.md) — release flow: auto-sync to Gitee after GitHub release
- [docs/remote-api-map.md](docs/remote-api-map.md) — measured academic-system API notes
- [old/](old/) — archived legacy v2 (H5 + WebView shell) source and old docs
- [Releases](https://github.com/Chanmingfei/zstangshi/releases) — packages and release notes

<div align="center">

Developed by 陈铭霏 · Not an official university release

</div>
