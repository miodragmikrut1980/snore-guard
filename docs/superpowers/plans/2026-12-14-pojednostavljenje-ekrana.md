# Pojednostavljenje ekrana – plan implementacije

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Cilj:** Svaki ekran odgovara na jedno pitanje. Noć: „da li sam spreman za spavanje?“ Izveštaji: „kako sam spavao?“ Podešavanja: „kako da podesim app?“ Sve ostalo ide u detalje ili u napredni režim.

**Arhitektura:** Postojeći pogledi i njihova logika ostaju, ali se premeštaju i grupišu. Uvode se dve podstranice: Priprema (pod Noć) i Snimci (pod Izveštaji, već postoji). Izveštaji dobijaju prekidač Noć | Trendovi. Detalji jedne noći idu pod jedno dugme „Detalji noći“.

**Tehnologije:** Kotlin, Android View (XML + programski), JUnit 4, AndroidX Test (PremiumUiSmokeTest), GitHub Actions (android.yml, ui-smoke.yml).

**Specifikacija:** zahtev korisnika od 14.12.2026 („previše stvari i nasumičnih izveštaja… sve je nabacano i konfuzno“) i odeljak „Ciljna struktura“ ispod.

## Ciljna struktura

| Ekran | Ostaje vidljivo | Seli se ili se sakriva |
|---|---|---|
| **Noć** | pozdrav i datum · red spremnosti (dodir → Priprema) · Počni/Zaustavi · uživo kartica samo dok praćenje traje · kartica „Sinoć“: samo skor (polukrug) + dugme „Ceo izveštaj ›“ | tok noći, epizode, vreme do tišine, pauze, faktori i snimci sinoćne noći → Izveštaji. Testovi, provera pre spavanja i dijagnostika → Priprema. Uklanjaju se morningSummary, morningOverview, openMorningStats, setupStatus i setupGuideButton. |
| **Priprema** (nova podstranica, Noć ostaje označena) | „‹ Noć“ · dugme „Vodič za dozvole“ (postojeći showSetupGuide) · provera spremnosti (uvek otvorena) · testovi sata i mikrofona (uvek otvoreni) | dijagnostika samo u naprednom režimu |
| **Izveštaji** | prekidač **Noć \| Trendovi** | — |
| Izveštaji → Noć | navigacija ‹ datum › (dodir na datum otvara kalendar) · skor · tok noći · „Preslušaj snimke“ i „Izveštaj za lekara (PDF)“ · jedno dugme „Detalji noći +“ | Pod „Detalji noći“: epizode, vreme do tišine, pauze, faktori, faze sna, hrkanje po satima i pouzdanost. Uklanjaju se selectedNightSummary, pickNightButton i latestNightButton. statsDashboard ostaje samo u naprednom režimu. |
| Izveštaji → Trendovi | 7/30 dana · skor kroz noći · kalendar noći · šta menja hrkanje · koliko vibracija pomaže | samo u naprednom režimu: po danima u nedelji, noći × sati, reakcija na alarm, poređenje režima, adaptivni AI, hrkanje po danima, istorija sesija, comparisonDetails |
| **Snimci** | bez promene | — |
| **Podešavanja** | redom: Raspored · Sat i alarm (izbor sata, jačina vibracije, „Isprobaj na satu“, vibracija na telefonu) · Koliko da reaguje · Snimanje zvuka · Izgled · Rezervna kopija (ZIP) · Napredni režim | Napredni režim i dalje sakriva tehničke stavke (spinneri, prilagođeni alarm, pametni nastavak, JSON/CSV). |

## Globalna ograničenja

- Ceo tekst u app-u je na srpskom, latinicom. Bez reči „apneja“ i „dijagnoza“ (wellness formulacija).
- Ne briše se nijedna funkcija, samo se premešta. Svi postojeći `R.id` koji ostaju zadržavaju isto ime.
- minSdk 26, targetSdk 36. Nazad mora da radi i preko `onBackPressed` i preko `OnBackInvokedCallback` (Android 13+).
- Indeksi stranica: 0 Noć, 1 Izveštaji, 2 Snimci, 3 Podešavanja, 4 Priprema. Izabrana kartica u meniju: stranica 2 → Izveštaji, stranica 4 → Noć.
- Verzija posle plana: `1.0.0-rc.29`, versionCode 178. Postoji stavka u CHANGELOG-u.
- Svaki commit potpisuje Miodrag sa dodatkom `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Rad ide na granu `feature/jednostavniji-ekrani` sa `feature/bilo-koji-sat`.

## Fokus pregleda

1. **Ponovno kreiranje aktivnosti** (rotacija, promena teme): ostaje otvorena ista podstranica (Priprema ili Snimci) i isti prekidač Noć | Trendovi.
2. **Nazad iz Pripreme** vraća na Noć, a ne gasi app. Nazad sa Noć gasi app kao i ranije.
3. **Bez ijedne noći:** kartica „Sinoć“ je skrivena, a Izveštaji → Noć pokazuju „Nema završene noći“ umesto prazne površine.
4. **Uključivanje i isključivanje naprednog režima** dok je otvoren Trendovi ne ostavlja praznu karticu ni ivicu bez sadržaja.
5. **Tokom praćenja** dugmad za testove u Pripremi i dalje poštuju postojeće isEnabled stanje (MainActivity, oko linije 990).

---

### Task 1: Pravila navigacije za podstranice

**Fajlovi:**
- Novi: `app/src/main/java/rs/snoreguard/mvp/AppNavigation.kt`
- Novi test: `app/src/test/java/rs/snoreguard/mvp/AppNavigationTest.kt`
- Izmena: `app/src/main/java/rs/snoreguard/mvp/MainActivity.kt` (`selectTab`, `onBackPressed`, `updateClipsBackCallback` → `updateSubpageBackCallback`)

**Interfejsi:**
- Daje: `object AppNavigation { const val NIGHT=0; REPORTS=1; CLIPS=2; SETTINGS=3; SETUP=4; fun highlightedTab(page: Int): Int; fun backTarget(page: Int): Int? }`. `backTarget` vraća roditeljsku stranicu, ili null kad nazad treba da ugasi app.

- [ ] **Korak 1: Napiši test koji pada**

```kotlin
@Test fun subpagesHighlightParentAndGoBackToIt() {
    assertEquals(AppNavigation.REPORTS, AppNavigation.highlightedTab(AppNavigation.CLIPS))
    assertEquals(AppNavigation.NIGHT, AppNavigation.highlightedTab(AppNavigation.SETUP))
    assertEquals(AppNavigation.SETTINGS, AppNavigation.highlightedTab(AppNavigation.SETTINGS))
    assertEquals(AppNavigation.REPORTS, AppNavigation.backTarget(AppNavigation.CLIPS))
    assertEquals(AppNavigation.NIGHT, AppNavigation.backTarget(AppNavigation.SETUP))
    assertNull(AppNavigation.backTarget(AppNavigation.NIGHT))
    assertNull(AppNavigation.backTarget(AppNavigation.REPORTS))
}
```

- [ ] **Korak 2:** `./gradlew :app:testDebugUnitTest --tests '*AppNavigationTest*'`. Očekivano: FAIL, AppNavigation ne postoji.
- [ ] **Korak 3:** Napiši `AppNavigation`. U `selectTab` zameni `index == 2 && i == 1` sa `AppNavigation.highlightedTab(index) == i`. Proširi `pages` sa `R.id.pageSetup` (stranica se pravi u Task 2; do tada dodaj prazan `LinearLayout` sa tim id-jem u `activity_main.xml`). Nazad: `backTarget(currentTab)?.let { selectTab(it) } ?: super.onBackPressed()`; callback je registrovan dok `backTarget(currentTab) != null`. `coerceIn(0, 3)` za sačuvani tab postaje `coerceIn(0, 4)`, a `tabScroll` ima 5 mesta.
- [ ] **Korak 4:** Pokreni isti test. Očekivano: PASS. Pa `./gradlew :app:testDebugUnitTest`: sve PASS.
- [ ] **Korak 5:** Commit: „Add navigation rules for subpages“.

### Task 2: Noć – samo ono što treba pre spavanja, i nova Priprema

**Fajlovi:**
- Izmena: `app/src/main/res/layout/activity_main.xml` (pageMonitor, novi pageSetup)
- Izmena: `MainActivity.kt` (readyRow klik, `renderNightCard` za home, lista u `sections`, `applyViewMode`)
- Izmena test: `app/src/androidTest/java/rs/snoreguard/mvp/PremiumUiSmokeTest.kt`

**Interfejsi:**
- Koristi: `AppNavigation.SETUP`, `selectTab(Int)`.
- Daje: `private fun renderLastNightSummary(item: JSONObject?)`, koja puni samo `R.id.nightScore` i skriva `R.id.lastNightCard` kad je item null. Daje i id-jeve `pageSetup`, `setupBackButton`, `setupGuideOpenButton`, `lastNightCard` i `openLastNightButton`.

- [ ] **Korak 1: Promeni smoke test da traži novu strukturu (pada)**

U `tabsAndSectionsSurviveRecreation` zameni deo sa testsToggle ovim:

```kotlin
assertEquals(View.GONE, activity.findViewById<View>(R.id.pageSetup).visibility)
activity.findViewById<View>(R.id.readyRow).performClick()
assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.pageSetup).visibility)
assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.testsPanel).visibility)
assertTrue(activity.findViewById<Button>(R.id.tabMonitor).isSelected)
```

Posle `recreate()` proveri da je `pageSetup` i dalje VISIBLE, pa `setupBackButton.performClick()` vraća `pageMonitor`. Emulator nema noći, pa proveri i `assertEquals(View.GONE, activity.findViewById<View>(R.id.lastNightCard).visibility)` (fokus 3). Proveri i da `pageMonitor` više ne sadrži `R.id.nightFlow`: `assertNull(activity.findViewById<View>(R.id.pageMonitor).findViewById<View>(R.id.nightFlow))`.

- [ ] **Korak 2:** Pokreni `ui-smoke.yml` na grani (`gh workflow run ui-smoke.yml --ref feature/jednostavniji-ekrani`). Očekivano: test pada (pageSetup prazan ili nightFlow postoji).
- [ ] **Korak 3: Premesti poglede**
  - Iz pageMonitor u pageSetup premesti blokove `testsPanel`, `readinessPanel` i `diagnosticsToggle`/`diagnosticsPanel`. Na vrh stavi `setupBackButton` („‹ Noć“, isti stil kao `clipsBackButton`), naslov „Priprema i testovi“ i `setupGuideOpenButton` („Vodič za dozvole“ → `showSetupGuide()`).
  - Ukloni `testsToggle` i `readinessToggle` (paneli su uvek otvoreni) i izbaci ih iz liste `sections`. `diagnosticsToggle` ostaje i vidi se samo u naprednom režimu.
  - `nightCard` zameni sa `lastNightCard`: naslov „Sinoć“, `NightScoreView` sa id `nightScore` i dugme `openLastNightButton` „Ceo izveštaj ›“ → izabere poslednju noć i `selectTab(AppNavigation.REPORTS)`.
  - Ukloni `morningSummary`, `morningOverview`, `openMorningStats`, `setupStatus` i `setupGuideButton`, kao i sve `night*` detalje (nightFlow, nightEpisodes, nightReaction, nightPauses*, nightFactors, nightClipsButton). Ukloni i kod koji ih puni. Poziv `renderNightCard(R.id.nightCard, …)` zameni sa `renderLastNightSummary(latest)`.
  - `readyRow` klik → `selectTab(AppNavigation.SETUP)`. `showSetupGuide()` ostaje dostupan iz Pripreme.
  - Kod koji otvara testove sa drugih mesta (npr. red „Test vibracije sata“ u vodiču koji radi `selectTab(0)` + `testsToggle.performClick()`) prepravi na `selectTab(AppNavigation.SETUP)`.
- [ ] **Korak 4:** `./gradlew :app:assembleDebug :app:testDebugUnitTest` mora da prođe. Pokreni `ui-smoke.yml`: PASS. Na snimcima `light_monitor.png` i `dark_monitor.png` moraju da budu samo pozdrav, red spremnosti, dugme i kartica „Sinoć“.
- [ ] **Korak 5:** Commit: „Night screen: start button and last night score only; tests move to Priprema“.

### Task 3: Izveštaji – prekidač Noć | Trendovi i „Detalji noći“

**Fajlovi:**
- Izmena: `activity_main.xml` (pageStats)
- Izmena: `MainActivity.kt` (lista `sections`, `applyViewMode`, `onSaveInstanceState`/`onCreate`, klik na `nightTitleBox`)
- Izmena test: `PremiumUiSmokeTest.kt`

**Interfejsi:**
- Koristi: postojeći `renderNightCard(R.id.selectedNightCard, …)` (neizmenjen potpis).
- Daje: id-jeve `reportNightTab`, `reportTrendsTab`, `reportNightSection`, `reportTrendsSection`, `nightDetailsToggle`, `nightDetailsPanel` i `selectedNightPdfButton`. Daje i stanje `reportSegment: Int` (0 Noć, 1 Trendovi), koje se čuva u Bundle pod ključem `"reportSegment"`.

- [ ] **Korak 1: Smoke test koji pada**

```kotlin
activity.findViewById<Button>(R.id.tabStats).performClick()
assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.reportNightSection).visibility)
assertEquals(View.GONE, activity.findViewById<View>(R.id.reportTrendsSection).visibility)
assertEquals(View.GONE, activity.findViewById<View>(R.id.nightDetailsPanel).visibility)
activity.findViewById<Button>(R.id.reportTrendsTab).performClick()
assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.reportTrendsSection).visibility)
```

Fokus 4: uključi pa isključi `advancedModeSwitch` (u Podešavanjima), vrati se na Trendove i proveri `assertEquals(View.GONE, activity.findViewById<View>(R.id.weekdayTitle).visibility)`. Bez noći `nightTitle` prikazuje „Nema završene noći“ (fokus 3).

Posle `recreate()`: `reportTrendsSection` je i dalje VISIBLE (zamenjuje staru proveru `trendsPanel` + `trendsToggle`).

- [ ] **Korak 2:** Pokreni `ui-smoke.yml`. Očekivano: FAIL, id-jevi ne postoje.
- [ ] **Korak 3: Preuredi pageStats**
  - Ispod naslova „Tvoj san“ dodaj segmentirani red `reportNightTab` „Noć“ i `reportTrendsTab` „Trendovi“, u istom stilu kao `sensLow/sensNormal/sensHigh`.
  - `reportNightSection` sadrži: `nightNav` (dodir na `nightTitleBox` radi isto što i `pickNightButton`) i `selectedNightCard` sa skorom i tokom noći. Ispod je red sa dva dugmeta: `selectedNightClipsButton` i `selectedNightPdfButton` (logika postojećeg `doctorPdfButton`). Na kraju je `nightDetailsToggle` „Detalji noći“, a u `nightDetailsPanel` idu epizode, vreme do tišine, pauze, faktori, ceo `sleepPanel` sadržaj, `hourlyPanel` sadržaj i `reliabilityPanel` sadržaj.
  - Ukloni `selectedNightSummary`, `pickNightButton`, `latestNightButton`, `doctorPdfButton`, `sleepToggle`, `hourlyToggle`, `reliabilityToggle` i `trendsToggle`. U listi `sections` ostaju `nightDetailsToggle`, `historyToggle` i `clipToolsToggle`.
  - `reportTrendsSection` = dosadašnji `trendsPanel` sadržaj + `advancedTrendsCard` + `adaptiveTrendsCard` + istorija. `trendsPanel` je uvek vidljiv unutar sekcije, pa se ukida blok u `applyViewMode` koji ga otvara.
  - Samo u naprednom režimu (dodaj u listu u `applyViewMode`): `weekdayBars` sa naslovom, `nightHourHeatmap` sa naslovom, `historyToggle`, `comparisonDetails` i `statsDashboard`. Naslove tih grafikona daj id-jeve (`weekdayTitle`, `heatmapTitle`, `weekdayNote`) da bi mogli da se sakriju.
- [ ] **Korak 4:** `assembleDebug`, unit testovi i `ui-smoke.yml` moraju da prođu. Na snimku `light_stats.png` vide se prekidač, datum, skor i tok noći, a ispod njih ništa sem dva dugmeta i „Detalji noći +“.
- [ ] **Korak 5:** Commit: „Reports: Noć | Trendovi switch, one Detalji noći section“.

### Task 4: Podešavanja – grupe po redu važnosti

**Fajlovi:**
- Izmena: `activity_main.xml` (pageSettings)
- Izmena test: `PremiumUiSmokeTest.kt`

**Interfejsi:** bez novih funkcija. Pomeraju se samo postojeći id-jevi. Dodaje se naslov `watchSectionTitle` „Sat i alarm“.

- [ ] **Korak 1: Smoke test (pada)**

Proveri redosled: `top` od `watchChoiceButton` < `top` od `sensitivitySegments` < `top` od `saveClipsSwitch`, a sve tri provere idu posle `layout` prolaza na stranici Podešavanja.

- [ ] **Korak 2:** Pokreni `ui-smoke.yml`. Očekivano: FAIL (izbor sata je sada ispod osetljivosti).
- [ ] **Korak 3:** Preuredi kartice: Raspored praćenja · Sat i alarm (`watchChoiceButton`, `watchChoiceNote`, „Jačina vibracije na satu“ `alarmSegments` + `alarmHint` + `tryOnWatchButton`, `phoneVibrationSwitch` + napomena, pa napredne stavke alarma) · Koliko da reaguje (`sensitivitySegments`, `sensitivityHint`, pa napredne stavke osetljivosti) · Snimanje zvuka · Izgled (samo `appearanceButton`) · Rezervna kopija (ZIP dugmad + status, pa napredne JSON/CSV stavke) · na kraju posebna kartica „Napredni režim“ sa `advancedModeSwitch` i rečenicom „Prikazuje tehničke detalje i dodatne grafikone.“
- [ ] **Korak 4:** `assembleDebug` i `ui-smoke.yml` moraju da prođu. Na `light_settings.png` se vidi Raspored, a ispod njega počinje „Sat i alarm“.
- [ ] **Korak 5:** Commit: „Settings: order by importance, watch and alarm together“.

### Task 5: Verzija, provera i isporuka

**Fajlovi:** `app/build.gradle.kts`, `README.md`, `CHANGELOG.md`

- [ ] **Korak 1:** Postavi versionCode 178 i versionName `1.0.0-rc.29`. U CHANGELOG dodaj „Simpler screens“ sa po jednom rečenicom za Noć, Pripremu, Izveštaje i Podešavanja.
- [ ] **Korak 2:** Pokreni `android.yml` i `ui-smoke.yml` na grani: oba moraju da prođu, a log mora da sadrži „certificate SHA-256 digest: 63cd24c3…“.
- [ ] **Korak 3:** Pregledaj svih 8 snimaka ekrana (svetla i tamna tema × Noć, Izveštaji, Snimci, Podešavanja). Ne sme da bude prazne kartice, preklopljenog teksta ni duplog naslova.
- [ ] **Korak 4:** Commit, push i izvoz APK-a preko `apk-export`. Pošalji APK uz kratak opis na srpskom. Ne spajaj u main bez Miodragovog „da“.
