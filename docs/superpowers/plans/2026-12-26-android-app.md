# Coffee app for Android: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A native Android app that keeps coffees and bags on NFC tags, guides a pour-over with the Timemore Dot and the Deiss thermometer, and keeps a rated brew history. Fully usable without a server.

**Architecture:** All rules live in `core`, a plain Kotlin module without Android, so they are tested in seconds and against the recording of the real scale. `app` holds storage (Room), Bluetooth, NFC, notifications and the Compose screens. A running brew is one object owned by the process, kept alive by a foreground service and written to disk after every step, so it survives leaving the app and the app being closed.

**Tech stack:** Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.4, Compose BOM 2026.12.00, Room 2.8.5 (KSP 2.3.16), kotlinx-serialization 1.13.0, JUnit 4, Robolectric 4.18.1. JDK 21 and the SDK are in `/home/kris/Android`.

**Spec:** `docs/requirements.md` (6b wins where texts differ) and the mockup `docs/mockups/coffee-screens.html`, which fixes looks, sizes, colours and wording.

**Not in this plan:** the NAS server with AI and sync (own plan; the AI provider is undecided), light mode, Aeropress/French press/moka brew screens, own brewers and grinders. Commits are left out of the steps: the project isn't a repository and the user hasn't asked for one.

## Global constraints

- `minSdk 31` (no location permission for Bluetooth), `targetSdk 36`, `compileSdk 37.2`, application id `coffee.dial`.
- Readouts use Geist Mono, other text Geist (both OFL, bundled). Numbers never move sideways.
- Dark. No gradients, no pop-ups except the Split popup, no instruction sentences, unit always after the large number.
- Never tell how much to weigh or when to lift. Never call a bag empty without asking, except the first of two bags in one dose.
- Weights are stored in tenths of a gram as `Int`, times as epoch milliseconds, durations in the brew as seconds (`Double`).
- **Scale safety:** only these writes may ever leave the app: tare `0D 00 00`; timer `02` with `02` or `03`; mode `08` with `02 00`, `02 01`, `02 02`; dose `04` set (1.0 to 100.0 g) or clear. Reads have no payload. Everything else throws before it reaches Bluetooth. Never write to service `5833ff01…`.
- Every layout is checked at 360x640 and 412x800 with long names, many bags and many brews, and at font scale 1.3.

## Review focus

1. Scale drops out mid-pour and reconnects: time runs on, last weight stays, brew continues without a second start. (Task 3)
2. App process killed mid-brew: reopening shows the strip and the same step, grams and clock. (Task 6)
3. Dripper lifted to swirl at 0:35 and put back: the brew goes on, no extra pour is counted. (Task 3)
4. Same coffee bought twice, one bag frozen in part: each bag shows its own age. (Task 2)
5. A tag scanned that belongs to nothing, or while a brew runs: the brew never changes coffee or bag without a word. (Task 7)

## Files

```
android/
  settings.gradle.kts, build.gradle.kts, gradle.properties, gradlew
  core/src/main/kotlin/coffee/core/
    DotFrames.kt    frames, parsing, the allowlist
    Thermo.kt       Deiss commands and readings
    Units.kt        grams, clock and grind texts
    Profile.kt      pours, times, targets for a dose
    Water.kt        TWW strength and amounts
    Bags.kt         age, grams left, two bags in one dose
    StartValues.kt  what a new brew starts with, best grind
    PourTracker.kt  weight samples -> pours, lift, end
    BrewFlow.kt     steps of a brew as state + events
  app/src/main/kotlin/coffee/app/
    data/           Room entities, DAOs, Repo
    ble/            ScaleLink, ThermoLink (real), FakeLinks (debug)
    brew/           BrewHolder, BrewService, Reminder
    nfc/            TagReader
    ui/             Theme, Icons, Dial, Bag, Circles, and one file per screen
```

---

### Task 1: Project and scale protocol

**Files:** the Gradle files above; `core/DotFrames.kt`, `core/Thermo.kt`; tests `DotFramesTest.kt`, `ThermoTest.kt`.

**Produces:**
- `object Dot { fun frame(op:Int, cmd:Int, payload:ByteArray=byteArrayOf()):ByteArray; fun parse(b:ByteArray):List<DotFrame>; fun allowed(frame:ByteArray):Boolean; fun tare(); fun timerReset(); fun mode(stage:Int); fun dose(tenths:Int); fun clearDose(); fun read(cmd:Int) }`, each command returning `ByteArray`
- `data class DotFrame(val op:Int, val cmd:Int, val payload:ByteArray)`; `sealed interface DotEvent { Weight(tenths,flow,timer), Stage(stage,finalTenths?), Battery(percent) }`; `fun DotFrame.event():DotEvent?`
- `object Thermo { fun setup():List<ByteArray>; fun battery():ByteArray; fun temps(b:ByteArray):List<Int?>; fun batteryPercent(b:ByteArray):Int? }`

- [ ] Tests: `tare()` equals `a5 5a 03 0d 00 02 00 00 7b fc`; `read(5)` equals `a5 5a 02 05 00 00 5a 51`; two frames in one notification both parse; a cut-off frame is ignored; `a55a01010009000004ce00000000000000` gives weight 1230; `ff ff fb 32` gives -1230; `allowed` is false for power off `0B`, factory reset `19`, forget pairing `1A`, disconnect `1C`, rename `0C`, any OTA bytes, dose 0.9 g and 100.1 g, mode `02 04`. Thermometer: 12 bytes, `FFF6` is null.
- [ ] Implement, then `./gradlew :core:test` passes.

### Task 2: Units, profile, water, bags, starting values

**Files:** `core/Units.kt`, `Profile.kt`, `Water.kt`, `Bags.kt`, `StartValues.kt` and a test each.

**Produces:**
- `fun grams(t:Int):String` ("15.0"), `fun clock(s:Double):String` ("2:15"), `sealed interface GrindScale { fun text(i:Int):String; val range:IntRange }` with `Ode` (15 = "5.0", 16 = "5.1", 17 = "5.2", 18 = "6.0") and `C3Esp` (turn.number.tick)
- `data class Pour(val times:Double, val seconds:Int, val endsAt:Boolean)`, `data class Profile(val id:Long, val pours:List<Pour>)`, `val Profile.name`, `fun Profile.targets(doseTenths:Int):List<Int>` in whole grams, `fun Profile.ends(starts:List<Double>):List<Double>`
- `object Water { fun concentrate(totalG:Int, strength:Int):Double; fun total(needG:Int, concentrateG:Double, strength:Int):Int; fun strength(concentrateG:Double, totalG:Double):Int }`
- `data class BagInfo(id, coffeeId, startTenths, usedTenths, roasted:LocalDate?, frozen:LocalDate?, thawed:LocalDate?, emptied:Boolean, tag:String?)`, `fun BagInfo.ageDays(today):Int?`, `fun BagInfo.leftTenths:Int`, `data class Draw(bagId, tenths, finished:Boolean)`, `fun draws(parts:List<Pair<Long,Int>>, left:Map<Long,Int>):List<Draw>`
- `data class Start(brewer, grinder, profileId, grind, strength, target, grindFrom:String?)`, `fun startFor(coffeeId, brews, …):Start`, `fun bestGrinds(brews):Set<Int>`

- [ ] Tests: 280 g at 60 % needs 22.2 g; 19.4 g of concentrate at 60 % raises 235 g to 245 g; 15.0 g dose gives 45/90/225; a 35 s bloom then "lasts 30" ends at 1:05 and "ends at 1:00" at 1:00; roasted 16 Dec, frozen 20 Dec, out 24 Dec is 6 days old on 26 Dec; two bags of one coffee have different ages; the first of two bags is finished with 9 g left, not with 41 g; the next brew starts from the wanted 93 °C after a measured 90 °C; best grind is the one with most Great, ties give all, none gives nothing.
- [ ] Implement, tests pass.

### Task 3: Pour detection

**Files:** `core/PourTracker.kt`, test `PourTrackerTest.kt`, `RecordingTest.kt`; resource `core/src/test/resources/recording.jsonl` (copy, without the text notes and browser names).

**Produces:** `class PourTracker(profile, doseTenths) { fun weight(atMs:Long, tenths:Int); fun stage(atMs:Long, stage:Int, finalTenths:Int?); fun lost(atMs:Long); fun back(atMs:Long); fun tick(atMs:Long); fun finish(atMs:Long); val state:PourState; fun needsTare():Boolean }`, `data class PourState(started, seconds, tenths, pour:Int, pouring:Boolean, pours:List<Poured>, lifted:Boolean, ended:Ended?)`, `data class Poured(start, end, tenths)`, `data class Ended(seconds, tenths, atLeast:Boolean)`. The rules and numbers are those of `docs/mockups/live/live.js`, plus the lift rule from 6b.7.

- [ ] Tests with made-up samples: three pours give 46/90/226; a stop of 3 s and a top-up is one pour; a fourth pour after 6 s and 5 g is separate; a knock isn't a pour; lift at 0:35 and back after 8 s goes on; lift at 0:50 without return ends at 0:50 after 20 s; lost scale then `finish` gives `atLeast`; lost then back goes on.
- [ ] Test with the recording: every brew that the live page logged comes out with the same pours and end weight within 1 g.
- [ ] Implement, tests pass.

### Task 4: The brew as steps

**Files:** `core/BrewFlow.kt`, `BrewFlowTest.kt`.

**Produces:** `@Serializable data class Brew(...)` with `step: Step` (`Start, Beans, Purge, Concentrate, Distilled, Heat, Ground, Pour, Done`), every measured and wanted value, `parts` per bag; `sealed interface Do` (`Tare, Next, Back, Keep, Finish, SetGrind, SetStrength, SetTarget, SecondBag, …`); `fun Brew.on(d:Do, now:Long):Brew`; `fun Brew.reading(r:Reading):Brew`.

- [ ] Tests: whole run through all steps; purge is taken off the dose and both off the bag; back keeps the value until the next tare; changing the profile after weighing changes the water amount; Next while heating saves the temperature as not measured; same water takes the last mixed strength; JSON out and in gives an equal brew at every step.
- [ ] Implement, tests pass.

### Task 5: Storage

**Files:** `app/data/*`, test `RepoTest.kt` (Robolectric, in memory).

**Produces:** entities `Coffee, Bag, BrewRow, BrewDraw, ProfileRow, Setting`; `class Repo` with flows for coffees, one coffee, brews, archive, settings, and `save(brew)`, `takeOut`, `split`, `empty`/`undoEmpty`, `addCoffee`, `rate`, `deleteProfile`/`undo`. A brew keeps its own copy of the pours. Schema exported from version 1. Android's own backup is on.

- [ ] Tests: saving a brew takes the grams off the right bags; a coffee without bags is in the archive and comes back with a new bag; deleting a profile leaves old brews as they were; empty and undo restore the same bag; age and frozen are saved with the brew.

### Task 6: Bluetooth and the running brew

**Files:** `app/ble/*`, `app/brew/*`, tests `ScaleLinkTest.kt`, `BrewHolderTest.kt`.

**Produces:** `interface ScaleLink { val state:StateFlow<LinkState>; val events:Flow<DotEvent>; fun connect(); suspend fun send(frame:ByteArray):Boolean }`, the same for the thermometer; `BrewHolder` (one per process, restores from disk); `BrewService` (foreground, connected device); `Reminder` (alarm, Bad/OK/Great buttons).

- [ ] Tests: `send` refuses everything `Dot.allowed` refuses; tare waits for its reply and retries nothing twice; killed and restored mid-pour carries on with the same clock; the reminder button saves the rating.

### Task 7: Tags

**Files:** `app/nfc/TagReader.kt`, `TagRouterTest.kt`.

**Produces:** `fun route(tag:String, brew:Brew?, bags):TagAction` (`Open, ShowFrozen, SecondBag, Unknown, WrongCoffee`).

- [ ] Tests: open bag, frozen bag, unknown tag; during Beans a second open bag of the same coffee joins; any other tag during a brew opens nothing silently.

### Task 8: Look: theme, icons, dial, bag, circles

**Files:** `app/ui/Theme.kt`, `Icons.kt`, `Dial.kt`, `BagArt.kt`, `Circles.kt`; screenshot tests with Robolectric at both sizes.

- [ ] Port geometry and colours from the mockup (`dial()`, `steps()`, `small()`, `pouch()`), compare side by side with the mockup at both sizes.

### Task 9: Brew screens
Start with grind dial and choice pages, the eight steps, summary, strip, stop question, scale-lost and no-thermometer states.
- [ ] Walk through a whole brew with `FakeLinks` in a test at both sizes; compare each step with the mockup.

### Task 10: Coffees, coffee page, split, add and edit, archive
- [ ] Tests by taps: scan to brew, look at a frozen bag and leave, take out, split two bags, add by typing, empty and undo.

### Task 11: Brews, filters, one brew, settings, first start
- [ ] Tests by taps: filter by Great, rate from the timeline, edit a profile, connect state, empty app on first start, permissions refused.

### Task 12: Install file and check on the phone
- [ ] Signed release build, lint clean, all tests, font scale 1.3, then the user tries it with the real scale. First contact: connect and read only, then tare, before a whole brew.
