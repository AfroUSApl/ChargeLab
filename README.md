# ⚡ ChargeLab

**A charging and battery monitor for Samsung Galaxy phones and tablets, with extra detail on rooted devices.**

ChargeLab shows exactly what happens while your phone charges: live watts, amps, voltage, temperatures and the charging phase, plus a time-based graph. It records every charging session automatically and reports your battery's *real* health, not the 100% that many apps show.

<p align="center">
  <img src="images/tablet-live.jpg" width="360" alt="ChargeLab Live tab on a Galaxy Tab A9">
  <br><sub>Live tab on a Galaxy Tab A9 (SM-X110) · v2.9 · on battery, with live drain stats and status bar text at the top</sub>
</p>

## 📸 Screenshots

### Tablet – Galaxy Tab A9 (SM-X110, no root) · v2.9

| Live | History |
|:---:|:---:|
| <img src="images/tablet-live.jpg" width="380" alt="Live tab"> | <img src="images/tablet-history.jpg" width="380" alt="History tab"> |
| Discharge power, time left, on-battery stats (screen on / off), graph, health | Monthly cost, weekly report, charger comparison, every charge saved |
| **Status bar text** | **Settings** |
| <img src="images/tablet-statusbar.jpg" width="380" alt="Status bar text settings"> | <img src="images/tablet-settings.jpg" width="300" alt="Settings"> |
| Centre position (no camera), dark pill, preview on a light bar, Smart placement | Monitoring, charge control, alerts, cost, overlay, updates, backup |

The status bar text **"0.9W · 24°"** at the top of every tablet screenshot is ChargeLab itself.

### Phone – Galaxy Note 20 Ultra (SM-N9860, rooted) · v2.9

| On battery | Charging | History | Night |
|:---:|:---:|:---:|:---:|
| <img src="images/phone-battery.jpg" width="200" alt="Live tab on battery"> | <img src="images/phone-charging.jpg" width="200" alt="Live tab while charging"> | <img src="images/phone-history.jpg" width="200" alt="History tab"> | <img src="images/phone-night.jpg" width="200" alt="Night tab"> |
| Waiting for charger, drain since unplug, screen on / off | Auto-started session, CC phase, overnight slow mode | Every charge with Samsung's charging type (root) | Smart overnight charging: fast → slow → pause 85 % → full by 07:00 |

On the phone, the status bar text (**"3.6W · 30°"**, or **"7.1W · 30° · 35m"** while charging) turns amber on battery and green when charging.

| | |
|---|---|
| **Version** | 2.9 |
| **Package** | `com.afrousapl.chargelab` |
| **Size** | ~2.2 MB |
| **Made for** | Galaxy Note 20 Ultra – SM-N9860 (One UI 5.1, rooted) · Galaxy Tab A9 – SM-X110 (One UI 8 / Android 16, no root) |
| **Requires** | Android 10 – 16 (targets Android 16) · root (Magisk) optional |
| **Permissions** | Notifications, run at boot, foreground service, ignore battery optimisation, display over other apps (optional, for the overlay) |
| **Internet** | Only to check the update address **you** set (Settings → App updates). Nothing is collected or sent. |

---

## 🆕 What's new in 2.9
- **Centre position** for status bar text on devices without a centre camera (Camera = None).
- **Smart placement (optional):** an Accessibility service that reads **only the status bar's layout**, meaning where the clock, notification icons and system icons end. The text then sits in the free space and moves aside as icons appear. It reads nothing from other apps, and stores and sends nothing.

## What's new in 2.8
- **Background for status bar text:**
  - **colour pill** (green while charging, amber on battery, black text)
  - **dark pill**
  - **light pill** (dark text)
- **Auto colour (root):** ChargeLab checks every 2 seconds whether the app on screen has a light or dark status bar, and switches the text between **black** and **green/amber**.
- **Light status bar preview,** to compare how it looks in white apps.

## What's new in 2.7: friendlier updates
- **Update available screen:** the new version, its download size and **what's new**, before you download.
- **Progress bar while downloading:** MB downloaded and %, with **Cancel**, then "Checking file… ✓" and "Installing…". Automatic background updates show the same progress in a notification, and the overlay badge shows **⬆ 52%**.
- **Rooted phones reopen ChargeLab by themselves** after a silent update.
- **"What's new" after every update,** including all the versions you skipped. Also reachable from the "updated" notification and **Settings → App updates → Version history**.
- The full change list is in [`app/src/main/res/raw/changelog.md`](app/src/main/res/raw/changelog.md). It's bundled in the APK and used for each release's notes.

## What's new in 2.6
- **Easier settings:**
  - numbers (font size, levels, offsets, times…) now have **− / +** buttons that stop at the ends, with no more looping round;
  - text choices (colour, position, shape, theme, currency…) open a **dropdown list**.
- **Hide notifications:** Settings → Notifications has one-tap buttons to switch off "Waiting for charger" and/or "Live charging". Monitoring keeps running. There's also a guide and button for Android's own "ChargeLab is displaying over other apps" notice.
- **Camera setting for status bar text:** Auto-detect, Centre punch-hole or No camera. It's used both by the preview and by the "Centre" positions, so tablets without a cutout place the text correctly.

## What's new in 2.5: status bar text
**Settings → Overlay → Status bar text ›** puts live data straight into the status-bar row:
- **Position:**
  - left, after the clock
  - centre, right or left of the camera cutout
  - right, before the Wi-Fi, signal and battery icons
  - plus **fine-tune** (± dp) and an adjustable width for the right-hand icons, because icon widths differ between phones
- **Text:** font size 8–18 sp, colour (white, status green/amber, green, amber, black), bold, shadow, compact.
- **Show:** watts, battery %, temperature, amps, volts, time to full.
- **When:**
  - only while charging
  - **hide in full-screen apps** (videos, games)
  - hide in landscape
- **Preview:** a mock status bar shows roughly where the text will sit.
- **Alternative: watts as the notification icon.** It always matches the system style, but Android only allows it on the left, after other notification icons.

Android doesn't let apps add real status-bar icons, so ChargeLab draws a transparent, untouchable text window in the status-bar row. It needs the same "Appear on top" permission as the overlay, and it hides under the notification shade.

## What's new in 2.4: overlay customisation
**Settings → Overlay → Customise overlay ›** opens a dedicated page with a **live preview**:
- **Look:**
  - **Shape:** pill, rounded, circle or text only
  - **Size:** S, M, L or XL
  - **Background opacity**
  - **Colours:** status or white
  - **One-line layout**
- **Show** (watts are always shown): battery %, battery temperature, amps, volts, time to full or time left, CPU temperature, the ⏸ / 🌙 charge-control icon, and the update badge.
- **Behaviour:**
  - only while charging
  - hide when full
  - hide in landscape (videos and games)
  - lock position
  - tap opens ChargeLab, or touches **pass through** (when locked)
  - reset position

Changes apply to the floating bubble straight away.

## What's new in 2.3.1
- **"How is this time calculated?"** on the Night tab opens a popup explaining the resume time, worked through with **your real numbers for tonight**: ready-by time, pause level, measured capacity, slow-mode current and the resulting resume time.
- **More accurate overnight timing:** the learned "minutes per %" now counts only minutes when the battery was actually charging, and stops the moment it first reaches 100 %. Before, overnight pauses and time sitting at 100 % made it start the final top-up too early.

## What's new in 2.3: 🌙 Smart Overnight Charging
A new **Night** tab that plans each overnight charge (root needed):

1. **Plugged in really low** (below 30 %, adjustable)? It charges **fast or super-fast** first.
2. From the **slow-mode level** (e.g. 75 %) it switches fast charging off, so there's less heat and stress.
3. At the **pause level** (e.g. 85 %) charging stops while the charger stays connected.
4. It **resumes just in time** to reach **100 % by your next alarm** or a set time. The final top-up can be slow too. The start time is learned from your charges.

The tab shows tonight's phase, the full-by time and when the final top-up starts, plus a **plan bar** with your current % on it. It also has **Test slow mode** and **Test pause** buttons.
Slow mode uses Samsung's kernel switch `hv_disable`, or falls back to One UI's own fast-charging setting. Everything returns to normal when you unplug, turn it off, stop monitoring or reboot.

## What's new in 2.2
- **Custom charge limit (root):** stop charging at 50–95 %, and resume when the battery drops a set amount below the limit. Charging is paused through the kernel switch `batt_slate_mode`, so the charger stays connected. Use **Test charge control** to check it on your device.
- **Smart overnight charging (root):** hold at e.g. 80 % overnight, then finish to 100 % just before your **next alarm** (or a fixed "ready by" time). The time the last 20 % takes is learned from your previous charges.
- **Why is it slow?** The Live tab explains the current speed: battery too warm, normal taper above 80 %, phone busy, a slow charger, slower than usual for this charger, or paused by a limit.
- **Cable and charger alerts:** a notification when the connection keeps dropping (worn cable or port), or when a named charger is much slower than its own history. Brief unplugs of under 30 s no longer split a charge in two.
- **Weekly report:** a Sunday-evening summary (charges, energy, cost, temperatures, fastest charger, capacity). History → Weekly report shows it at any time.
- **Electricity cost:** energy from the wall (battery energy ÷ charger efficiency) and cost per charge and per month. Price, currency (£ € $ zł) and efficiency are set in Settings.
- **Update badge on the overlay:** "⬆ Update x.y" appears in the floating bubble when a new version is ready. Tap it to install.
- **Tablet side rail:** on tablets in landscape the tabs move to a side bar.

> **Safety:** charging is always re-enabled when you unplug, switch the feature off, stop monitoring or reboot. If a device's switch makes the charger look unplugged, ChargeLab detects it and disables charge control.

## What's new in 2.1
- **Overlay stays on screen:** its position is saved as a fraction of the screen and re-checked on every rotation, so a bubble placed in landscape can't end up off screen in portrait.
- **In-app updates** (Settings → App updates). ChargeLab checks an `update.json` at an address you choose:
  - **GitHub:** `https://github.com/AfroUSApl/ChargeLab/releases/latest/download/update.json` (the repository must be public)
  - **Your website:** e.g. `https://your-website.com/chargelab/update.json`, with `ChargeLab.apk` in the same folder
  - **Nextcloud read-only share:** `https://YOUR-CLOUD/public.php/dav/files/SHARE-TOKEN/update.json`

  It checks every 12 h, or on demand. Rooted phones can update silently; on other devices Android asks you to confirm. The download is checked with SHA-256, and Android only accepts an update signed with the same key.
- **Every GitHub build publishes `update.json` and `ChargeLab.apk`.** If the secrets `NC_WEBDAV_URL`, `NC_USER` and `NC_PASS` are set, the build also uploads them to Nextcloud automatically.

## What's new in 2.0
- **Floating overlay:** a live "10.5 W · 72 %" bubble over other apps. Drag it anywhere and tap to open ChargeLab. It can show only while charging.
- **Home-screen widget:** shows watts, % and "full in …" at a glance.
- **Quick Settings tile:** shows watts and %. Tap to start or stop monitoring; long-press to open the app.
- **Charger and cable comparison:** name the charger with the 🔌 chip while charging. History ranks your chargers by average W, peak W, minutes per 10 % and max temperature, and the fastest gets a 🏆. "Remember last charger" fills in the name automatically.
- **Battery drain tracking:** while unplugged, the Live tab shows time on battery, % and mAh used, average drain in mA (split into screen on and screen off) and an estimated **time left**. A summary appears when you plug in again.
- **Speed by % graph:** switch the graph between **by time** and **by %** to see where charging slows down. In % mode your previous charge is drawn as a dashed line for comparison. Each History session has a Time / % switch too.
- **Capacity trend:** the Health tab plots measured capacity per charge (or the daily fuel-gauge value when rooted) against the design capacity.
- **Backup and restore:** save all history and settings to one JSON file in `Download/ChargeLab`, and restore it on another device or after reinstalling.
- **Themes:** Follow system, Dark (AMOLED) or Light, plus optional **Material You** colours from your wallpaper (Android 12+).
- **Built for Android 16:** targets API 36, with a special-use foreground service (no time limit on Android 15+), edge-to-edge layout and the updated build tools.

## What's new in 1.2
- **Health you can trust without root:** the main health figure now comes from capacity **measured from real charging current**, combined across your charges (each ≥ 10 % gained, 30 % in total needed). Android's charge counter is shown only as a secondary "reported by system" value, and it's flagged ⚠ and ignored when it's unrealistic. For example, some Galaxy Tab A9 units report about half the real capacity.
- **Cleaner tiles:** tiles your device can't provide without root (charger temperature, CPU, charger max) are hidden instead of showing "—".

## What's new in 1.1
- **Tablet and landscape layout:** the app now rotates. On wide screens (tablets, or phones in landscape) the Live tab splits into two columns, with the ring, session and tiles on the left and a larger graph, health and quick settings on the right. History, Health and Settings use two columns too.
- **More data without root:**
  - **Charger max (W):** the charger's reported capability, used for the charger label and the third tile
  - **Cycle count:** from Android 14+ (One UI 6+)
  - **Battery health:** estimated from Android's charge counter compared with the design capacity
- **Design capacity setting:** Auto detects the Note 20 Ultra (4 500 mAh), Tab A9 (5 100 mAh) and Tab A9+ (7 040 mAh), or pick a value yourself
- **Current unit setting** (Auto / mA / µA): auto now detects µA-reporting devices such as tablets reliably

---

## ✨ Features

### Live screen
- **Big power reading:** live charging power in watts, inside a ring that shows battery %
- **Time to full**, charger type (*Fast 15 W / Super Fast 25 W / Super Fast 2.0 45 W / wireless / USB*)
- **Charging phase:** CC or CV, plus Samsung's direct-charging step
- **Live tiles:** voltage, current, DC input current, battery temperature, charger temperature, CPU temperature (amber when warm, red when hot)
- **Discharge mode:** when unplugged, shows the power the phone is using

### Session tracking
- **Auto-start:** a session starts automatically when you plug in and is saved when you unplug
- **Session stats:** duration, start %, % gained, **mAh added**, **Wh added**, peak and average watts

### Graph
- **Real time axis:** minutes since plug-in, not sample numbers
- **Series:** toggle **W**, **A**, **V**, **°C** and **%**, alone or overlaid; each series gets its own scale
- **Pinch** to zoom, **drag** to pan, **tap** to read exact values, **double-tap** to reset

### History
- **Saved sessions:** every charge over 1 minute is saved with its full graph
- **Per-session stats:** mAh, Wh, peak W, max temperature, and estimated battery capacity
- **CSV export** (one session or all) to `Download/ChargeLab/`
- **Delete** any session

### Battery health
- **Real health %** from Samsung's fuel gauge (`fg_asoc`)
- **Cycle count**, design capacity, estimated real capacity
- **Measured capacity:** calculated from your own charges (mAh added ÷ % gained, from sessions with ≥ 30 % gained)
- **Diagnostics:** a raw sysfs viewer with a copy button, useful for bug reports

### Alerts and controls
- **Alerts:** battery temperature (36–46 °C), target % (60–100 %), battery full
- **Protect battery:** toggles Samsung's 85 % charge limit (root)
- **Live notification:** e.g. `6.98 W · 1.62 A · 82%`, with a **Stop** button
- **Keep screen on** while the app is open
- **Refresh rate:** 0.5 s, 1 s, 2 s or 5 s
- **Fixes:** power smoothing and current-sign inversion
- **AMOLED black** theme

---

## 📥 Installation

### 1. Download
Go to **[Releases](../../releases/latest)** and download the latest `ChargeLab-v1.1-build….apk` on your phone or tablet.

### 2. Install
1. Open the downloaded APK.
2. If Android asks, allow **Install unknown apps** for your browser or file manager.
3. Tap **Install**. If Play Protect shows a warning, tap **More details → Install anyway**. The warning appears because the app isn't from the Play Store.

### 3. First launch
1. Open **ChargeLab** and allow **notifications**.
2. When **Magisk** asks, tap **Grant** for root access. The badge at the top right should show **ROOT ✓**.
3. Go to **Settings → Allow background running** and confirm. Without this, One UI may stop the background service and auto-start won't work.
4. Plug in a charger, and a session starts automatically.

### Updating
Download the newer APK and install it over the old one. All builds use the same signing key, so your history and settings are kept.

### Uninstalling
Uninstall it like any other app. Nothing is left behind except CSV files you exported to `Download/ChargeLab/`.

---

## 🔓 Root vs. no root

| Feature | With root | Without root |
|---|---|---|
| Power, voltage, current, % | ✅ precise (sysfs) | ✅ via Android API |
| Battery temperature | ✅ | ✅ |
| Charger / CPU temperature | ✅ | ⚠️ usually unavailable |
| DC input current, charging step | ✅ | ❌ |
| Charger type (15 / 25 / 45 W) | ✅ | ✅ from the charger's reported max W |
| Cycle count | ✅ | ✅ Android 14+ |
| Battery health | ✅ real (`fg_asoc`) | ⚠️ estimate (charge counter ÷ design capacity) |
| Protect battery toggle | ✅ | ❌ |
| Sessions, graph, history, alerts | ✅ | ✅ |

If you denied root by mistake, open Magisk → **Superuser** → enable ChargeLab, then use **Health → Retry root access**.

---

## 📖 How to use

| Tab | What it does |
|---|---|
| **⚡ Live** | Real-time readings, current session, graph, health summary, quick toggles. Use **Stop / Start** next to the status pill to control monitoring. |
| **☰ History** | Tap a session to open its graph, export it as CSV, or delete it. **Export all CSV** saves every session to one file. |
| **♥ Health** | Health %, cycles, capacities. **Show raw sysfs** lists every battery value the kernel reports. |
| **⚙ Settings** | Auto-start, refresh rate, alerts, protect battery, keep screen on, background permission. |

**CSV columns:** `session_start, time_s, percent, voltage_V, current_A, power_W, battery_temp_C, charger_temp_C`

---

## 🔬 Technical details

**Where the data comes from (root).** ChargeLab keeps one persistent `su` shell open and batch-reads these files in a single call per refresh:

`/sys/class/power_supply/battery/`

| Node | Used for | Unit |
|---|---|---|
| `voltage_now` | Voltage | µV |
| `batt_current_ua_now` / `current_now` | Current | µA / mA (auto-detected) |
| `capacity` | Battery % | % |
| `temp`, `chg_temp`, `usb_temp` | Temperatures | 0.1 °C |
| `direct_charging_iin` | DC input current | µA |
| `direct_charging_step` | Charging step | – |
| `time_to_full_now` | Time to full | s |
| `hv_charger_status` | Charger type | 1 = 15 W, 2 = 25 W, 3 = 45 W |
| `battery_cycle` | Cycle count | – |
| `fg_asoc` | Real health | % |
| `charge_full_design` | Design capacity | µAh |

**CPU temperature** is the highest value among the `cpu*` zones in `/sys/class/thermal/`.
**Protect battery** uses `settings put global protect_battery 0|1`.

**Why other apps show 100 % health:** on this kernel, `charge_full` and `charge_full_design` both report 4 500 000 µAh, so dividing them always gives 100 %. ChargeLab uses `fg_asoc` instead, and checks it against capacity measured from real charges.

**Formulas:**
- Power: `P = V × I` (battery side, i.e. the power going into the cell)
- mAh added: `Σ I × Δt`
- Wh added: `Σ P × Δt` (gaps over 60 s are ignored)
- Estimated capacity: `mAh added ÷ (% gained / 100)`

**Architecture:**
- **Language:** Kotlin, Android framework only. No third-party libraries; the graph and ring are custom Canvas views.
- **`MonitorService`:** a foreground service that samples, keeps the session, posts the notification and fires alerts. While unplugged it idles at a 10 s refresh.
- **`BootReceiver`:** restarts monitoring after a reboot or app update.
- **Storage:** history is JSON in the app's private storage (up to 4 000 points per session); settings are in SharedPreferences.

---

## 🛠 Building from source

Every push to `main` builds a signed APK with **GitHub Actions** and publishes it as a release (see `.github/workflows/build.yml`).

To build locally (JDK 17 and the Android SDK are required):

```bash
git clone https://github.com/AfroUSApl/ChargeLab.git
cd ChargeLab
./gradlew assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

The toolchain is AGP 8.10.1, Kotlin 2.1.20 and Gradle 8.11.1, with compileSdk 36, targetSdk 36 and minSdk 29.

> **Signing:** release APKs are signed in GitHub Actions with a private key stored in **GitHub Secrets** (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`). The key is not in this repository. Local builds and forks are signed with the standard debug key, so they can't install as an update over the official app.

---

## 📱 Galaxy Tab A9 (SM-X110) notes
- Works without root. The badge shows **NO ROOT**, which is normal.
- Charger and CPU temperatures aren't readable without root, so they show "—".
- If amps look 1000× too big or too small, set **Settings → Current unit** to mA or µA.
- Health is **measured from charging**: after about 30 % of total charging (for example, one 40 → 70 % charge), ChargeLab shows the real capacity compared with 5 100 mAh. The tablet's own charge counter under-reports by about 50 % on some units, so it's flagged ⚠ and not used.

## ⚠️ Known limitations

- Built and tuned for the **Note 20 Ultra (SM-N9860)**. Other Samsung models will probably work; non-Samsung phones work in basic mode.
- Charger-type labels come from `hv_charger_status` and may differ on some firmware.
- `fg_asoc` isn't available on every kernel. If it's missing, health shows "not reported", and the capacity measured from charging is still available.
- Battery-side power is lower than wall power, because of charger and conversion losses.
- One UI may still kill the service if background running isn't allowed.

## 🗺 Roadmap

- Per-app battery drain

## 🐞 Reporting a problem

Open an **Issue**. Include your phone model, firmware, a screenshot, and the output of **Health → Show raw sysfs → Copy**.

---

## ⚖️ Disclaimer

ChargeLab reads system files and can change one Samsung battery setting (Protect battery) using root. Use it at your own risk. The author isn't responsible for any damage to your device or battery. Not affiliated with or endorsed by Samsung.

## 📄 License

Released under the **MIT License**. See [LICENSE](LICENSE).

Made by **[AfroUSApl](https://github.com/AfroUSApl)**, built with help from Claude.
