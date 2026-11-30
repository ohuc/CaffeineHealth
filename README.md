<p align="center">
  <img src="docs/assets/pulse_cup_animated.svg" width="110" alt="Caffeine Health logo — a coffee cup with a beating heartbeat line" />
</p>

<h1 align="center">Caffeine Health</h1>

<p align="center">
  <b>Track your caffeine. Protect your sleep.</b>
</p>

<p align="center">
  <a href="https://github.com/ohuc/CaffeineHealth/releases/latest">
    <img src="https://img.shields.io/github/v/release/ohuc/CaffeineHealth?logo=github&labelColor=1a1a1a" alt="GitHub release" />
  </a>
  <a href="https://f-droid.org/packages/com.uc.caffeine">
    <img src="https://img.shields.io/f-droid/v/com.uc.caffeine?logo=f-droid&labelColor=1a1a1a" alt="F-Droid" />
  </a>
  <a href="https://github.com/ohuc/CaffeineHealth/blob/master/LICENSE">
    <img src="https://img.shields.io/github/license/ohuc/CaffeineHealth?logo=gnu&color=blue&labelColor=1a1a1a" alt="License" />
  </a>
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white&labelColor=1a1a1a" alt="Platform" />
  <img src="https://img.shields.io/badge/Min%20SDK-31-brightgreen&labelColor=1a1a1a" alt="Min SDK" />
  <a href="https://github.com/sponsors/ohuc">
    <img src="https://img.shields.io/github/sponsors/ohuc?logo=githubsponsors&logoColor=ea4aaa&label=Sponsors&labelColor=1a1a1a" alt="GitHub Sponsors" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/ohuc/CaffeineHealth/releases/latest">
    <img src="https://raw.githubusercontent.com/rubenpgrady/get-it-on-github/refs/heads/main/get-it-on-github.png" alt="Get it on GitHub" width="200" />
  </a>
  <a href="https://f-droid.org/packages/com.uc.caffeine">
    <img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" width="200" />
  </a>
</p>

<p align="center">
  <a href="https://apt.izzysoft.de/packages/com.uc.caffeine">
    <img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroidButtonGreyBorder_nofont.png" alt="Get it on IzzyOnDroid" width="200" />
  </a>
</p>

<p align="center">
  <a href="https://hosted.weblate.org/engage/caffeine-health/">
    <img src="https://hosted.weblate.org/widget/caffeine-health/strings/287x66-grey.png" alt="Translation status" />
  </a>
</p>

---

Caffeine Health is a beautifully designed Android app that helps you understand how your caffeine intake affects your body throughout the day, and whether that late-afternoon espresso might cost you sleep tonight.

Log drinks from a curated catalog, watch your active caffeine level in real time on a 24-hour curve, and get a personalized sleep forecast based on your unique metabolism.

## 📱 Screenshots

<table align="center">
  <tr>
    <td align="center"><img src="screenshots/Welcome.png" width="220" alt="Set your baseline" /><br><sub>Welcome</sub></td>
    <td align="center"><img src="screenshots/Onboarding.png" width="220" alt="Profile Ready" /><br><sub>Onboarding</sub></td>
    <td align="center"><img src="screenshots/home.png" width="220" alt="Home Dashboard" /><br><sub>Dashboard</sub></td>
    <td align="center"><img src="screenshots/caffeine_sources.png" width="220" alt="Caffeine by Source" /><br><sub>Source Analytics</sub></td>
  </tr>
</table>

---

## ✨ Features

### 🏠 Dashboard
- **Live caffeine curve:** a smooth 24-hour chart showing your active caffeine level, updated in real time
- **Emoji markers:** each logged drink appears on the chart with its emoji for quick visual reference
- **Sleep forecast:** see how much caffeine will still be active at your bedtime and whether it crosses your safe threshold
- **Today's total:** at-a-glance milligram count for everything consumed today
- **Drink detail sheet:** tap any logged drink to see its contribution curve, peak level, current level, and total impact over time
- **Quick actions:** edit, duplicate, or delete entries directly from the detail sheet

### ☕ Drink Catalog
- **Curated drink database:** browse drinks across categories like coffee, tea, energy drinks, soda, and more
- **Search & filter:** Material 3 search bar with expressive category filter chips
- **One-tap logging:** log a drink with a single tap and get snackbar confirmation
- **Custom serving sizes:** adjust caffeine amount and timing before logging
- **Recent servings:** your latest servings as one-tap shortcuts (choose how many in Settings → Look & feel → Appearance)

### 🧬 Personalized Onboarding
- **Guided profiling flow:** set your age range, weight, bedtime, sleep sensitivity, lifestyle factors, and relevant medications
- **Pharmacokinetic modeling:** the app calculates a personalized caffeine half-life based on real-world factors (smoking, alcohol, CYP1A2 inhibitors and inducers)
- **Science-backed sources:** every lifestyle adjustment links to its pharmacological source
- **Skip-friendly:** sensible defaults if you prefer to get started immediately

### ⚙️ Settings
- **Half-life tuning:** fine-tune your caffeine metabolism rate
- **Bedtime configuration:** set your typical sleep time for accurate forecasts
- **Sleep threshold:** define the milligram level you consider safe before bed
- **Appearance:** theme and display preferences
- **Date & time format:** 12-hour / 24-hour clock, date format customization
- **My Data** has separate v1 and v2 backup sections. V2 includes available custom drink images and offers opt-in daily JSON backups. Choose a local folder or keep the default **Downloads/CaffeineHealth Backups**. The app keeps its seven newest automatic copies in the active folder. [Backup formats and limits](docs/model-backups.md)
- **Automation:** opt-in broadcast intent so Tasker, MacroDroid or an NFC tag can log drinks for you

### 🤖 Automation (Tasker, NFC tags)
Enable **Settings → Connections & data → Automation**, then send a broadcast:

| Field | Value |
|---|---|
| Action | `com.uc.caffeine.action.LOG_DRINK` |
| Package | `com.uc.caffeine` |
| Target | Broadcast receiver |

Extras (strings or numbers): `drink_name` (as shown in the app) or `drink_id`, plus optional `unit` (`shot`, `can`, `cup (large)`…), `quantity` (default 1), `caffeine_mg` (overrides the catalog amount; required for drinks not in the catalog), `timestamp` (epoch ms or s, default now) and `duration_minutes` (defaults to your *Time to finish* setting for that drink).

```sh
adb shell am broadcast -a com.uc.caffeine.action.LOG_DRINK -p com.uc.caffeine \
  --es drink_name Espresso --es quantity 2
```

---

## 🏗️ Architecture

```
com.uc.caffeine
├── MainActivity.kt          # Root scaffold, bottom nav, Navigation 3
├── MainNavigation.kt        # Navigation destinations
├── data/
│   ├── model/               # Room entities (DrinkPreset, ConsumptionEntry, DrinkUnit)
│   ├── dao/                 # Room DAOs
│   ├── CaffeineDatabase.kt  # Room database with JSON preset seeding
│   ├── SettingsRepository.kt # DataStore-backed user preferences
│   └── UserSettings.kt      # Settings data class
├── ui/
│   ├── screens/
│   │   ├── HomeScreen.kt     # Dashboard with chart, sleep forecast, log
│   │   ├── AddScreen.kt      # Drink catalog with search & filter
│   │   └── settings/         # Settings sub-screens (appearance, profile, etc.)
│   ├── components/           # Reusable UI: chart, scaffold, haptics, shimmer
│   ├── onboarding/           # Multi-step profiling flow
│   ├── theme/                # Material 3 color scheme, Montserrat typography
│   └── viewmodel/            # Shared CaffeineViewModel (MVVM)
└── util/
    ├── CaffeineCalculator.kt # One-compartment pharmacokinetic model
    ├── ChartDataGenerator.kt # 24-hour curve + contribution chart data
    └── CategoryUtils.kt     # Drink category helpers & icons
```

The app follows a **single-activity MVVM** pattern:

| Layer | Responsibility |
|---|---|
| **View** | Jetpack Compose screens + reusable components |
| **ViewModel** | `CaffeineViewModel` - shared state, actions, caffeine math orchestration |
| **Data** | Room database for drinks & entries, DataStore for user settings |
| **Util** | Pure calculation logic (pharmacokinetics, chart data generation) |

---

## 🧪 Tech Stack

| Component | Technology |
|---|---|
| Language | Kotlin |
| UI Framework | Jetpack Compose |
| Design System | Material 3 with Expressive motion |
| Navigation | Navigation 3 |
| Local Database | Room |
| Preferences | DataStore |
| Charts | Vico (Compose + M3 theming) |
| Image Loading | Coil 3 |
| Typography | Montserrat (Google Fonts) |
| Min SDK | 31 (Android 12) |
| Target SDK | 36 |

---

## 🔬 Caffeine Science

The app uses a **one-compartment oral pharmacokinetic model**:

- **Absorption and elimination:** a Bateman equation with gastric smoothing combines uptake and exponential decay; drinks are split into minute-sized doses over their consumption duration
- **Half-life setting:** your personal half-life controls the elimination rate
- **Half-life personalization:** computed from age, weight, smoking, alcohol, liver health, and CYP1A2-inhibiting medications during onboarding

This keeps the curve and sleep forecast grounded in real pharmacology while remaining practical for daily use.

---

## 🚀 Getting Started

### Prerequisites

- **Android Studio** Ladybug (2024.3) or newer
- **JDK 21** (used by the repository's CI; Java/Kotlin bytecode targets 11)
- **Android SDK 36** installed via SDK Manager

### Build & Run

```bash
# Clone the repository
git clone https://github.com/ohuc/CaffeineHealth.git
cd CaffeineHealth

# Open in Android Studio and sync Gradle, or build from CLI:
./gradlew :app:assembleFossDebug

# Install on a connected device / emulator:
./gradlew :app:installFossDebug
```

> **Note:** The app requires Android 12 (API 31) or higher. `compileSdk` targets API 36 - use an emulator with API 31+ to run it.

There are two editions built from the same source: `foss` (GitHub, F-Droid, IzzyOnDroid; every feature free, no proprietary SDKs) and `play` (Google Play). Check both before a release:

```bash
./gradlew :app:testFossDebugUnitTest :app:testPlayDebugUnitTest :app:verifyTranslations
```

### Release checklist

1. Pull the latest translation changes from Weblate into a clean working tree on `master`.
2. Bump `versionName` and increase `versionCode` in `app/build.gradle.kts`, and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, in one commit. All other release source must already be committed.
3. Tag that exact commit as `v<versionName>` (for example `v2.6.0`), push the commit and tag, and wait for **Verify release tag** to pass.
4. With HEAD at the tag and nothing modified, run **Build → Clean Project**, then **Build → Generate Signed App Bundle or APK** in Android Studio: an APK for the `fossRelease` variant, and an App Bundle for `playRelease`. Clean immediately before building; an incremental build is not reproducible.
5. Attach the FOSS APK to a **draft** GitHub release, renamed to `app-release.apk`. F-Droid and IzzyOnDroid download it by that name.
6. Run **Verify reproducible build** for that tag. It rebuilds the FOSS APK from source and publishes the draft only if it matches. Never replace a published APK or move a published tag; ship a new patch instead.
7. Upload the Play App Bundle to Google Play.

The unsigned `fossRelease` build is what F-Droid and IzzyOnDroid verify against. Both editions keep the application ID `com.uc.caffeine`; Android only updates an install in place when the new APK is signed with the same certificate.

### Project Structure

```
CaffeineHealth/
├── app/                    # Main application module
│   ├── src/main/
│   │   ├── assets/         # Drink preset JSON database
│   │   ├── java/           # Kotlin source code
│   │   └── res/            # Resources (drawables, fonts, values)
│   ├── src/foss/           # Free local-feature implementation, no billing SDK
│   ├── src/play/           # Plus UI, billing adapter and launcher aliases
│   ├── src/playDebug/      # Hidden developer controls for owner testing
│   ├── src/playRelease/    # Release counterpart without developer controls
│   └── build.gradle.kts    # App-level dependencies
├── build.gradle.kts        # Project-level config
├── settings.gradle.kts     # Module includes
└── gradle/                 # Gradle wrapper & version catalog
```

---

## 🎨 Design

Caffeine Health is built with **Material 3 Expressive** principles:

- **Dynamic Color:** adapts to your device wallpaper on Android 12+ with a curated espresso-toned fallback palette
- **Expressive Motion:** `MotionScheme.expressive()` for fluid, personality-rich transitions
- **Montserrat typography:** clean, modern font family throughout the entire app
- **Haptic feedback:** tactile responses on key interactions across dashboard, catalog, and settings
- **Dark mode:** full dark theme support with carefully tuned surface/container colors
- **Animated splash screen:** the Pulse Cup heartbeat traces itself in on cold start, then dissolves into the app — matching light or dark from the first frame
- **Themed icon:** dedicated monochrome launcher layer, so Android 13+ Material You tints the icon to your wallpaper

---

## 🤝 Contributing

Contributions are welcome! Here's how to get started:

1. **Fork** the repository
2. **Create** a feature branch: `git checkout -b feature/amazing-feature`
3. **Commit** your changes: `git commit -m 'Add amazing feature'`
4. **Push** to the branch: `git push origin feature/amazing-feature`
5. **Open** a Pull Request

### Guidelines

- Follow existing code style and architecture patterns
- Keep the shared ViewModel pattern - avoid per-screen ViewModels unless there's a strong reason
- Use Material 3 components and the app's existing design tokens
- Compile and run JVM unit tests for both flavors; device/UI validation belongs to the owner

---

## 🌍 Translation

This project is available on [Hosted Weblate](https://hosted.weblate.org/engage/caffeine-health/) for translation.

You can contribute to this project even if you are not a developer by helping in translating this project into languages you know.

<a href="https://hosted.weblate.org/engage/caffeine-health/"><img src="https://hosted.weblate.org/widget/caffeine-health/strings/287x66-grey.png" alt="Translation status"></a>

---

## 💖 Support Development

Caffeine Health is free, open source and has no ads. If it helps you, you can support its development through [GitHub Sponsors](https://github.com/sponsors/ohuc), monthly or as a one-time amount. Sponsorship is entirely voluntary and never unlocks app features: the app works the same whether you sponsor or not.

<a href="https://github.com/sponsors/ohuc">
  <img src="https://img.shields.io/badge/Sponsor%20on%20GitHub-ea4aaa?style=for-the-badge&logo=githubsponsors&logoColor=white" alt="Sponsor ohuc on GitHub" />
</a>

| Tier | Monthly | One-time |
|------|---------|----------|
| ☕ Espresso shot · $1 | Sponsor badge, name in release notes | Sponsor badge, name in the next release notes |
| ☕ Cappuccino · $5 | + avatar in release notes, prioritise 1 feature request | Name and avatar in the next release notes |
| ☕ Cold brew · $10 | + name and avatar in this README, prioritise 2 feature requests | + name in this README |
| ☕ Whole pot · $15 | + prioritise 4 feature requests | + name and avatar in this README |

You can also choose any custom amount.

### Sponsors

Thank you to everyone supporting Caffeine Health! Sponsors at the Cold brew tier and above are listed here.

<!-- sponsors --><!-- sponsors -->

Starring the repo, reporting bugs and [translating](https://hosted.weblate.org/engage/caffeine-health/) help just as much.

---

## ⭐ Star History

<a href="https://star-history.com/#ohuc/CaffeineHealth&Date">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=ohuc/CaffeineHealth&type=Date&theme=dark" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/svg?repos=ohuc/CaffeineHealth&type=Date" />
   <img alt="Star History Chart" src="https://api.star-history.com/svg?repos=ohuc/CaffeineHealth&type=Date" />
 </picture>
</a>

---

## 📄 License

This project is licensed under the GNU General Public License v3.0 - see the [LICENSE](LICENSE) file for details.

---

## 🙏 Acknowledgments

- [Vico](https://github.com/patrykandpatrick/vico) - beautiful charting library for Compose
- [Coil](https://coil-kt.github.io/coil/) - fast image loading for Kotlin
- [Material 3](https://m3.material.io/) - Google's latest design system
- [Montserrat](https://fonts.google.com/specimen/Montserrat) - typeface by Julieta Ulanovsky

---

<p align="center">
  Made with ☕ and Kotlin
</p>
