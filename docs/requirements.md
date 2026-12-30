# Coffee app: requirements (draft, 2026-12-24)

How to read this:

- No mark: agreed.
- **(open)**: needs a decision from you.

## 1. Purpose

Track how good or bad a coffee was when brewed a certain way, with as little effort as possible. If it's a hassle, it won't get used.

- A coffee library built on NFC tags.
- A brew history recorded from the Timemore Dot scale and the Deiss thermometer.
- The phone is the scale's screen during a brew.

## 2. Rules for every screen

- Native Android app.
- Function before looks. Few fields. No graphs for now.
- The app detects as much as it can from the readings, so there's little to tap.
- When weighing beans, it logs what's on the scale. It doesn't tell you how much to weigh or remove.
- Dark mode, with a switch to light.
- **Hard requirement:** readouts use a monospace font, so numbers never jump left or right as they change.
- Visual style: Dial, picked for now (25 Dec). Fill and Stack stay in `mockups/brew-screens.html` in case that changes. Direction: the Fellow Ode Gen 2 and the modue control station (matte black, one accent colour, lit dots, tick gauges), with polished bean, water and pouring icons.
- Accent colour: **(open)**, not necessarily orange.
- Labels next to a setting keep the same wording and place while you change it.
- (open, shown in the preview) Going past a target always looks the same: the text changes from "of 45 g" to "7 g over", and on the dial the part past the target is red. Small slips don't count: from 1 g for concentrate, 4 g for the water total and 3 g for a pour. Nothing is blocked and there's no alarm.
- Each value appears only once on a screen. If the picture shows a target's position, it doesn't repeat its number.
- Few words. No explaining texts such as "7 brews of this coffee" or "none yet" where a number, a name or an icon says enough.
- Brewers and grinders have icons, used wherever they're named. They look like the real thing, drawn after photos: V60, Deep 27, Aeropress, French press, moka pot, Ode Gen 2, C3 ESP (the plain one with a fixed crank, not the Pro).
- Things that belong together are clearly set apart from the rest. No screen is just a long list of similar lines (the problem with Beanconqueror).
- The large number always has its unit right after it, so it's clear what it shows.
- Text never clips, including when the phone's text size is set larger than normal.
- A rating is always shown as the circle from the dial: full orange for great, lower half filled for OK, empty and grey for bad. No cup icons for ratings.
- Flat buttons, no gradients. Numbers large, pictures smaller than the numbers.
- No screen may assume how many brewers, grinders, profiles, bags or brews there are, or that names are short. Every layout is tested with long names and long lists.
- The bean picture is always coffee brown, not the accent colour. In the water picture, concentrate is dark blue and distilled water is light blue.
- Numbers show the newest reading at once. The dials follow it softly, so they don't twitch from one reading to the next.

## 3. Coffees and bags

- A coffee has a source bag, which can be split into smaller bags for the freezer (usually about 50 g, but any weight).
- Every bag can have its own NFC tag, including the source bag. Small bags and their tags are reused. While the app is open it takes every tag, so Android's own page for an empty one doesn't come up (29 Dec, the user). Android can drop that request silently, so the app asks again whenever it comes to the front and when a page needs a tag.
  - The small bags are clear plastic (IKEA), so ordinary NTAG213 stickers do. Coffee bags often contain aluminum and need on-metal NTAG213 stickers. The tag only holds a short ID; everything else is in the app.
- A small bag taken out of the freezer is never refrozen. It's used straight away or over a couple of days.
- Coffees are created with the camera, from the roaster's website, or by typing (26 Dec).
  - The camera reads all the time while it's held at the bag. What it recognises lights up on the picture and is listed below. Tapping any text says what it is. (asked for by the user)
  - The website matters as much, since some roasters only have the data there: paste a link, share the page from the browser, or scan the code on the bag. The page opens in the app. Roast date and weight then come from the bag, unless the page gives them (27 Dec, after a page on kofio.co did). In Edit, a page's roast date is only taken if it isn't after the day the coffee was bought.
  - Websites are read by an LLM only (26 Dec, the user: "I'd remove the rules that scrape the web from that app completely"). The phone collects the page's text, the server asks the model. Without the server, or without a key on it, the page only opens and you type.
  - The model is Gemini 3 Flash to start with (26 Dec, the user). It's a setting on the server, which talks to it through the OpenAI-compatible API, so it can be another provider's or a local one (28 Dec, the user). The key stays on the server.
  - Facts are structured (26 Dec, the user: "I want this to be Structured more, so that we don't mix polish and English country, region names etc."). Everything is kept in English. Country, process and "roasted for" are one from a list, varieties are one or several from a list, altitude is a number in metres (two for a range), Q score is a number. Harvest is text, as exact as the source: "Oct 2025", "Fall 2025" or "2025" (27 Dec, the user). A roaster is picked from a list like the shop (29 Dec, the user: "i'd like the roaster list to behave similarly to the shop list so we dont end up with multiple entires"). (proposed) The model gets the roasters there are already, and uses the name from that list if it's the same one. (proposed) Region has a list per country, and one that's missing can be added. Tastes are translated by the model. Harvest is always written like "Oct–Dec 2025".
  - The website a coffee was read from is kept with the purchase (26 and 27 Dec, the user) and opens from the purchase's page. (proposed) Without tracking parts; it can be changed or removed there.
  - Picking from the lists (26 Dec, the user: "Country 3, region 1 verity 3"): countries, with flags, and varieties stand in boxes, one per part of the world, with the used ones first. Regions go from A to Z, with a letter bar when the list is long. (proposed) Process and "roasted for" use the same boxes. Mock-ups: docs/mockups/picking.
  - Flags are only on the page for picking a country, nowhere else (26 Dec, the user, after seeing docs/mockups/flags).
  - (proposed) For each fact the model also copies the words it goes by, and the app drops it if they aren't in the text. What the model said is written to the server's log, so the list of varieties can grow. The model gets the lists of countries, processes and varieties, but not the regions, which would make the prompt too long (26 Dec, the user). The server puts regions on their list afterwards.
  - The camera keeps its own word lists and patterns on the phone, since it lights up text live. (proposed) After Next, the model also reads the bag's text and fills in what's missing.
  - (proposed) What you typed or tapped always stays, and so do roast date and weight read from the bag.
  - You check the result before saving, and anything not found stays blank.
- (open, shown in the preview) Adding a coffee: any number of photos and a link, together or on their own, or typing. Photos and link are collected first and then read together. Going back to add another photo or the link keeps what was corrected by hand. The details fill in while they are read, and each can be tapped and changed. Roast date and bag weight are marked yellow while missing. Roast date opens the system date picker, with "No date on the bag" below it. Weight has its own page with common sizes and any other weight. If the bag and the website disagree, the bag counts. A coffee you've had before is recognised and then only asks for roast date and weight. Last step is the tag, or "No tag". Taste from the label is an optional detail.
- Roast date is recorded.
  - Needed: name, roast date and bag weight.
  - How a coffee was processed is in two parts (28 Dec, the user chose "A"). Process is what it is at heart, from a short list: washed, natural, honey and its kinds, pulped natural, semi-washed, wet hulled. Process details are everything else, as text in English: "Co-fermented with jasmine", "Anaerobic, 72 h", "Inoculated with Lactobacillus, 48 h". Producers keep coming up with new ways, so there's no list for these. Without a base the process stays empty, nothing is guessed. Cards have both: "Washed, co-fermented with jasmine, 14 days old".
  - One coffee processed in several ways, like the set of James Hoffmann's Fermentation Project, is several coffees (28 Dec, the user). If the name is there already with other process details, the new one's name says how: "The Fermentation Project, wild fermentation". (proposed) If both have something in common, it's asked.
  - Optional: taste, process, process details, variety, country, region, farm or station, altitude, harvest, roaster, roasted for (filter or espresso), Q score, and decaf, which only shows when it applies. Origin is split so coffees can later be filtered by country. Left out for now: lot number, the roaster's own recipe. No special handling for blends.
- The app works out days since roast, grams left, and how its brews were rated.
- Scanning a frozen bag never takes it out of the freezer by itself, because the scan is often just to see what it is before putting it back. It opens the coffee's page with that bag large and marked "Frozen", with no question first. "Take it out" (the name stays, 27 Dec, the user) stands where Brew usually is; leaving the page changes nothing. Tapping a frozen bag on the coffee's page shows it the same way (open, shown in the preview).
- Age stops counting while a bag is frozen and carries on once it's taken out. Each brew records the age and whether the beans had been frozen.
- Buying the same coffee again adds a purchase to it, so its brews and ratings stay together.
- **Beans and purchases** (27 Dec, the user; mockup: `mockups/purchases/`, "C"). What a coffee is, is kept apart from what's different every time it's bought:
  - The coffee: name, taste, process, origin, variety, altitude, roaster, roasted for, Q score, decaf.
  - Notes on a coffee are the user's own text (27 Dec, the user). They're written in Edit and shown in Details, if there are any. Nothing fills them in, and two coffees that become one keep both notes.
  - A purchase: bought on, roast date, bag weight, number of bags, price of one bag, shop, harvest, website. If two bags cost different amounts, the average is typed (the user).
  - A bag: what's left in it, frozen or not, its tag. Splitting makes more bags of the same purchase.
  - Another roast date or another size is another purchase, also in the same order. The purchase date is the day it was added unless it's changed, and the exchange rate follows it. It's left empty where nobody knows it.
  - The shop is never filled in from the website (27 Dec, the user: "I might have bought a coffee in a local shop and just used the url to fill in the data"). It's typed as a new one or picked from the shops on earlier purchases. (proposed) The website's shop is offered at the top of that page, to tap.
  - The number of bags can be corrected on the purchase's page (27 Dec, the user). (proposed) One more adds a closed bag. One less takes a closed one away, first one without a tag; a bag that's been used, split, frozen or emptied is never taken away.
  - Adding several equal bags asks for a tag for each. "No tag" is for one bag, "Skip the rest" for all that are left. Back goes one bag back.
  - A coffee that was there before is recognised, also from another shop (the user): the same page, or the same roaster and much the same name, and no other country, process or variety. The app asks and never decides. What the coffee says already stays, only what's missing is filled in.
  - Details is a page of its own: what the coffee is, then its purchases on one receipt, the newest first, with the price per kilogram (27 Dec, the user; mockup: `mockups/cards/`, "C"). A tap opens the purchase, where everything can be corrected; an arrow shows that (27 Dec, the user). A day is called "Purchase date" or "Roast date", the same everywhere.
  - Next to the taste words in Details is a small flavor wheel, with the groups the coffee's notes are in lit up (28 Dec, the user; mockup: `mockups/wheel/`, "3"). A tap opens the whole wheel, with every note and its group; a tap on either shows one group. The model says where each note belongs when it reads a page or bag. The main taste goes by those, unless one was picked by hand. A note typed by hand has no group.
  - (proposed 27 Dec, after the user asked "I'm starting to wonder wether the purchase page should even show the frozen bags and the splits like this") Purchases show nothing about what's open, frozen or used up. The coffee's card has that.
  - Two entries that are the same coffee can be made one (the user). (proposed) At the end of Edit: pick the other one, then which one's name and facts stay. All purchases, bags and brews are together afterwards. It can't be undone. Not while a brew is running.
  - Later: an order above the purchases, for what several coffees share, like the delivery.

**Splitting for the freezer**

1. Open the coffee and tap "Split for freezer".
2. Put an empty small bag on the scale, usually in a bowl or something else that holds it (decided 26 Dec). (proposed) What's put down first is tared by itself, whatever it weighs: it arrives in one jump, while coffee trickles in and is never tared away. The bowl can stay for the next bag. A quiet Tare button is there as well. Its weight shows until then (27 Dec, the user).
3. Fill it with any amount.
4. Tap its tag. The coffee, weight and freezing date are saved to that bag. The tag can also be tapped at the beginning, before filling.
5. Repeat with the next bag, then Finish. The result shows the new bags, the grams frozen, what's left in the big bag and the age when frozen.

- The big bag and the bags already filled stay visible at the bottom, and the big bag's grams go down while filling.
- (open, shown in the preview) If a tag belongs to a bag that still has coffee, the app shows which one and asks: "It's empty, use it again" or "Use another bag".
- A bag can also be saved without a tag.
- The app never decides that filling is over: a pause doesn't mean the bag is full. The tag can be scanned whenever there's coffee in the bag.
- More in the bag than the app worked out (rounding, or the roaster put in a few grams extra): the scale always counts.
  - Grams left in a bag are only calculated. They never block anything and never show as negative. Weights are kept to 0.1 g and only rounded for display, so rounding doesn't add up.
  - (open, shown in the preview) While splitting, the big bag shows "+3" once it's past zero, and the result says "More than expected 3 g".
  - The app never assumes that a bag is empty, except the first of two bags used for one dose (6a, 3). With less than about 5 g left on paper, or past zero, it asks "Is the big bag empty?".
  - (open) The same goes for brewing: the dose is what the scale says, even if it's more than what's left on paper.
- (agreed: consistent across the app) The step ring from brewing shows the step, with an icon and a word or two: "Empty bag", "Fill", "Scan tag", then "Saved". No instruction sentences. "Scan tag" comes up once the weight has been steady for a moment; pouring on goes back to "Fill". (A large animated bag was tried and rejected: too much.)
- There is always a way to stop: Cancel before the first bag is saved, Finish after that. (open) Finish with an unsaved bag on the scale saves it too, without a tag.

## 4. Brewing

Wanted: visual cues that make it clear whether you're weighing beans, weighing water or pouring.

Order: tag, coffee screen, start screen, beans, water, temperature and grind, pour, summary, rating.

**Step ring** (Dial design): the five steps are the outermost ring of the dial. The current step's icon and name follow the curve, always centered above the marker. Finished steps are colored icons on the left, later ones grey on the right, and all five stay visible. Next turns the ring one step. (A colored pill was tried and rejected: it jumped around and looked like a button.) The full names stay ("Heat and grind", "Ground coffee"). The water step is called "Concentrate", then "Distilled water"; that change doesn't turn the ring.

### 4.1 Coffee and start
Two separate screens.

One page per coffee: the one in section 6, also after a scan, with the scanned bag as the large one. Brew leads from there to the start screen. It's a starting point and still needs improvements (25 Dec). The description of the older coffee screen below is kept only for reference.

**Coffee screen**, right after a scan. It's for looking, with nothing to choose:
- Tapping a bag's tag opens the app on that coffee.
- Name, process and days since roast. No roaster, no harvest.
- Grams left: in this bag, and in total for the coffee (all its bags, frozen ones included). This bag's weight is the largest thing in the header, beside the coffee's name, but smaller than a scale reading, since nothing is weighed here. The total is small, and left out when this is the only bag.
- The past brews get most of the screen, clearly more than three at once on a normal phone. No dial, bean pile or other picture here.
- Past brews with any brewer and grinder. One roomy line each: rating and words, grind, date. Brewer and grinder are not repeated on every line, since most brews use the same combination.
- Brews are grouped under their brewer and grinder. The combination used last comes first, and brews are newest first within each group.
- Each group opens and closes by tapping its heading, which also shows how many brews it has. By default only the combination used last is open.
- Tapping a brew opens it on its own page: rating and words, brewer, grinder, profile, dose, grind, water strength, temperature, total time and the pours.
- On that page the taste words stand out right under the rating, each on its own. A typed note is separate below them, and the date is set apart from both.

**Start screen**, before weighing:
- Brewer, grinder and pour profile, filled in with the last ones used, so usually nothing needs changing. Tapping one opens a full page with all options. Tapping an option goes back to the start screen.
- (open, shown in the preview) All three are tiles with an icon and the name, both on the start screen and on the full page.
- Nothing pops up or folds out, no tapping through options one by one, no rows that scroll sideways, no saved "setups", and no choosing by way of a past brew.
- Brewer and grinder filter the past brews shown here, the grind map, and the starting and "best" grind later on. A setting says nothing about another brewer or grinder.
- The grind map groups past brews by grind and has to stay readable with many brews on one grind.
- Dial: brews are circles, empty for bad, half filled for OK, filled for great (liked). The small ones on the dial are only an overview. The brews of the grind under the pointer show below the dial as circles large enough to tap, newest first. Tapping one always picks exactly that one. The small circles always stay on the dial, also for the grind under the pointer. The row below changes with a short, plain fade: no circles flying around (tried, too fancy) and no hard jump (tried, too snappy).
- Dial: it moves exactly like the grind dial on the temperature and grind screen, whose feel is right. It sticks to the finger, over the whole range of the grinder, and clicks into the nearest setting when let go, whether that has brews or not. Tried and rejected: pulling itself to a grind with brews (felt like jumping), and resting between two settings. Tapping a grind turns the dial to it.
- Dial: on a setting without brews, the screen says "No brews" there. Nothing below the dial moves while it turns. If there are more brews than fit, "+6" leads to the full list on the coffee screen.
- Dial: turning it sets the grind for this brew. It can still be changed later, on the temperature and grind screen (decided 26 Dec).
- With no brews yet for that brewer and grinder, the screen says so.
- The app remembers the last profile used with each brewer.
- (open, shown in the preview) A "Weigh beans" button moves on. Nothing starts by itself.

### 4.2 Beans
- The beans go into a cup on the scale, so the scale has to be tared with the empty cup on it before weighing.
- A Tare button next to Next. Tare is the bright main button while the cup is still counted. After taring, Next is.
- (open, shown in the preview) The app doesn't try to recognise the cup.
- If the scale isn't connected, it says so here.
- Shows and logs the weight.
- Then a purge step, with a Skip button. Whatever you take out is logged as the purge, and the rest is the dose.
- Beans and purge are both taken off the bag's remaining weight.
- A tap on "Next" separates weighing from purging.

### 4.3 Water
- The same Tare button, for whatever the water is weighed in, also bright until the scale is tared. Not shown once distilled water is being added, because a tare there would lose the concentrate's weight.
- Third Wave Water concentrate: one 1-gallon packet in 500 g of distilled water, then diluted by weight.
- Full strength (100% of the TWW default) is 500 g of concentrate in 3,785 g of finished water, or 13.2%.
- Suggests the total: water for the recipe plus about 10 g for evaporation and what stays in the kettle. For a 270 g pour that's 280 g.
- The strength you want is adjustable on this screen, in steps of 5%. It starts at the last one used with this coffee, but the app never assumes that's what you want. The concentrate needed follows from it: for 280 g at 60%, that's 22.2 g.
- While you pour concentrate, it shows the weight to 0.1 g and the concentrate needed for your target strength. It doesn't say how much water that's enough for.
- A tap on Next ends the concentrate and starts the distilled water, since the scale can't tell the two apart.
- While you pour distilled water: the strength now and your target strength. If the target is reached before the full amount, the picture can mark that spot.
- Logs what you actually poured and its strength compared with the TWW default.
- A strength is always labelled with the concentrate's name ("60% TWW"), never as "60% water".
- With too much concentrate, the total to fill up to is raised from the start of the distilled water, so following the app always gives the chosen strength. Example: 19.4 g instead of 18.6 g at 60% makes it 245 g instead of 235 g. With too little concentrate the total stays, because the brew needs that much water.
- "Same water as last time" button for leftover water.

### 4.4 Temperature and grind
- The thermometer probe is in the kettle. The screen first shows the water heating up, then cooling. It switches by itself when the temperature starts to drop. The water is always brought to a boil first.
- The app alerts you when the water has cooled to the target.
- Target temperature: the last one used, adjustable here.
- While cooling, the part above the target is red, not white.
- (open, shown in the preview) If the water cools too far: up to 1° below the target still counts as ready. From 2° below it says how far, such as "3° under", and the gap up to the target shows as an empty band. If the kettle goes back on, it says heating, then ready at the target, without boiling again. Nothing stops me from pouring anyway.
- (open, shown in the preview) The brew saves the kettle temperature from the moment pouring starts, not the target.
- The probe is taken out of the kettle before pouring (27 Dec, the user). The app notices the quick drop, 3 °C within 10 seconds, and keeps the last temperature the water had, on the screen and for the saved brew.
- The thermometer may not be there, so the screen has to work without it. (open, shown in the preview) The large number is then the target, labelled "target, no thermometer", and a Next button moves on, because nothing can detect that the water is ready. The brew then saves the target set here as the kettle temperature.
- While a brew is running, the bar at the bottom of the other pages shows the current weight, the same number as on the brew screen (26 Dec). While heating it shows the kettle's temperature, and without a thermometer nothing.
- Lifting something off (26 Dec, the user picked 4b + 4d in docs/mockups/lift): the large number is always the scale's newest reading, below zero too, and grey while the cup is off. It must never lag, also when some beans are taken out, so nothing waits to see where a drop ends, and it never jumps back to an earlier weight. What was weighed stands below it with the step's icon, and as a dimmed band with a mark on the dial. Next still uses what was weighed. The same on every weighing step, during the pour, and when filling small bags.
- Dial: the grind dial turns by dragging it and stops on whole settings. The minus and plus buttons stay for single steps. The screen never moves on by itself: Next leads to weighing the ground coffee.
- Grind setting: starts at the last one used, adjustable here. The best grind for this coffee, brewer and grinder is shown next to it: the one with the most Great brews. A tie shows all of them. With no Great brews yet, nothing is shown.
- A setting that starts at the last value used doesn't also say "last ...". This applies to strength, temperature and grind.
- Several grinders, each with its own way of counting:
  - Fellow Ode Gen 2: 5.0, 5.1, 5.2, 6.0 and so on.
  - Timemore C3 ESP: turn.number.tick, such as 1.3.2. Photos of its dial show the numbers 0 to 9, and shops say 30 clicks a turn, so 3 clicks a number. Still to be checked on the real one.

### 4.5 Ground coffee
- Order: put the server and dripper on, tare, add the ground coffee, see its weight, tap Next. Only then does the pour screen come up. Nothing is tared or started on its own before that.
- The same Tare button as for beans. Before taring, the other button is Skip, for a brew without weighing the grounds.
- Shows the weight of the beans for comparison.
- The pour targets follow the ground coffee's weight. If it was skipped, they follow the beans (my addition).
- With a thermometer, the kettle stays visible here, because the water cools meanwhile (27 Dec, the user): a second ring on the dial like the one while heating, with the target as a mark, and below the weight the temperature, large, with "cooling", "ready" (blue) or "2° under". The word "target" isn't used here.
- Alerts while heating and on this page (27 Dec, the user): long beeps from 100 °C on, until Dismiss or until it no longer boils (28 Dec, the user; recorded: 7 to 18 seconds at 100 °C, with dips of up to 2 seconds, so it ends 3 seconds after the last 100). Next, Back and ending the brew stop it too, and at most 5 minutes (proposed). Dismiss is a red button with a shaking bell below the temperature (28 Dec, the user); on this page it takes the place of the word below it, and nothing else moves. Then two short ones one degree above the target on the way down, three at the target. All of them also vibrate. The readings jump by up to 11 °C while the kettle heats (recorded 27 Dec), so the water only counts as cooling after 8 seconds below its hottest.

### 4.6 Pour
- Next on the ground coffee screen tares and gets the scale ready. The timer starts with the first pour. There's no other Start button.
- The profile is on the pour page (29 Dec, the user: "My last brew I didn't spot that free pour was selected up until I started pouring"; "3"). Until the first water all profiles for this brewer are listed there, the chosen one bright. With the first water the list folds up into the chosen one's row at the bottom.
- A tap on that row opens the list again, also in the middle of a pour. Picking one, a tap beside the list or Back closes it. The grams stay visible and don't move. Opening and closing is a transition, unless animations are off.
- Switching in the middle of a brew: grams and time stay, and the water so far is read as if the new profile had been chosen from the start, so going there and back changes nothing. A target is left out if the water is already more than halfway from it to the next one (my addition). The brew is saved with the profile it ended with.
- With only one profile for the brewer there's nothing to pick and no row.
- While pouring: weight and its target, flow rate, total time.
- While waiting: seconds until the next pour, its target, total time.
- If you wait longer than planned, it doesn't show "+3 s". It shows how long the step has taken so far and keeps counting up, such as 33, 34, 35 s.
- Total time is always visible, but not the biggest value.
- Nice to have: some visual progress for the current step's grams and time. It doesn't have to be a bar.
- If a dial is used, it shows grams and time together for the whole pour, so it never jumps from one to the other.
- (open, shown in the preview) Pouring too much doesn't move the later targets, because they are running totals. The next pour just gets smaller.
- (open, not in the preview) If one pour already goes past the next target too, that target is skipped.
- No stage list and no stage names, only targets.
- Small deviations are fine, such as a 35 s bloom.
- While waiting, the time is bright and the grams are dim. The moment the next pour is due, the grams light up and the time dims, as the cue to pour.
- Dial: the gram ring is zoomed in while pouring, about 60 g to either side, a line every 2 g and a number every 20 g. The summary keeps the wider view.
- A short stop and a top-up belong to the same pour. The next pour begins after a real pause, or when this one is full and the next is due.
- Lifting the brewer ends the brew.
- (prototype) If the brewer is put on in several goes, each new weight that stands still is tared again until the pour starts.
- Never tell me when to lift. After the last pour, show only the total time and what was poured; I lift when it's done.

- Pours beyond the profile are detected and kept as separate pours, during the brew ("pour 4") and in the summary. A new pour counts after a pause of at least 6 s and at least 5 g that stay on the scale, so a swirl or a knock isn't a pour. An extra pour has no target. The same rule splits a free pour into its pours.

### 4.7 Summary
- Shows what happened in that brew, not what you were aiming for. No targets and no comparison with the plan.
- A simple table of the pours: time, grams poured as a running total (46, 90, 227), and average flow. Flow counts only the time spent pouring. The time follows the profile's setting for that pour (section 5): how long it took including the wait ("35 s"), or when it ended ("to 1:05").
- Total water and total time.
- The recipe (dose, grind, water strength, temperature) as separate labelled values, not as a single line of text under the table.

### 4.8 Rating
- A notification comes after the brew and opens the app. The delay is set in settings and starts at 10 minutes.
- Only the newest brew has one. Rating or deleting an older brew leaves it alone.
- The scale stays connected for a minute after a brew or a split bag, also with the summary still open. Connected by hand, it stays until the app is left.
- Three ratings, one tap: Bad, OK or Great.
- Preset words, so there's little typing: Sour, Bitter, Dry, Weak, Strong, Flat, each with a short hint.
- Adding your own words, and an optional typed note.

## 5. Pour profiles

- Targets are multiples of the dose, with a time for each.
- Your current one:

| Pour up to | 15 g dose | 18 g dose | Then |
|---|---|---|---|
| 3x | 45 g | 54 g | wait until 0:30 |
| 6x | 90 g | 108 g | wait until 1:00 |
| 15x | 225 g | 270 g | done by 2:00-2:15 |

- Each pour has one of two kinds of time, both including the wait before the next pour:
  - **Lasts** 30 s: counted from when that pour really started. After a 35 s bloom, a second pour that lasts 30 s ends at 1:05.
  - **Ends at** 1:00: a fixed time in the brew. After a 35 s bloom, the second pour still ends at 1:00.
- (open, shown in the preview) This is set per pour, on a page reached from the profile selection. All profiles start with "Lasts".
- The first version covers the V60 and the Cafec Deep 27.
- Brewer and profile are separate things. A profile is only the pour targets and times. Each brew records both.
- A profile works with any brewer of the same kind. A pour-over profile can be used on the V60 and the Deep 27, but not on an Aeropress or moka pot.
- Pours on the Deep 27 will need a different profile from the one above. Its targets and times aren't known yet, because you're still testing.
- "Free pour": no targets, the app only logs what you pour, and a good one can be saved as a new profile.

## 6. Other screens

- **History ("Brews"):** a page with all brews, and also a list on each coffee's page. (open, shown in the preview, `mockups/coffee-screens.html`)
  - By month, newest first. Brews of the same coffee in a row belong together under its name, without boxes. Within a day, brews are grouped by coffee, even when going back and forth between two.
  - A thin line connects these brews. The brewer sits on the line as an icon next to the coffee's name, and shows again, with its name, only where it changes.
  - Each brew: rating circle on the line, rating and words with the date small below them; at the right the grinder icon, the grind, and the water's temperature below it (30 Dec, the user: it matters more than the dose, which was there before). Nothing if it isn't known. (A date column on either side was tried and rejected.)
  - Swiping left and right on a brew's page goes through the brews of the list it was opened from, in the same order and with the same filter. Not while it's being edited. (30 Dec, the user)
  - **One coffee only:** the same timeline is on each coffee's page, below its bags, with the same three rating circles as filter. The coffee's name is left out there; the brewer's name takes its place. The page opens from Coffees (open, frozen and archived ones), by tapping a coffee's name in the timeline, and by tapping the name on a brew. Back returns to the same spot, also with the phone's own back. (open, shown in the preview)
  - **The part above the timeline** (mockup: `mockups/coffee/`, chosen 26 Dec as "1"; it replaces the card with the drawn bag): the same card as the large one on the first page, in the same colour, with everything in the same place: name, taste, process and age, the latest great brew (or the last one), grams and Brew. Below it Split and Details. Not chosen: the colour up to the edge, bags on a shelf, tiles, the whole page in colour, a short card that stays while scrolling.
    - The rows with the other open bags and the frozen ones are taller here, so each bag can be tapped.
    - The grams in all bags together are in Details ("In all").
    - Details opens a page of its own (27 Dec, before that it folded out): everything recorded, empty ones left out, and the purchases.
    - Brew starts a brew without scanning a tag. It shows whenever there's an open bag. If the coffee is only in the freezer, one frozen bag is shown large with "Take it out" in Brew's place; tapping another small bag shows that one instead (open, shown in the preview). Split only shows if there's an open bag that hasn't been frozen before.
    - Edit changes what the coffee is, and its roast date. What's typed counts at once. The rest of a purchase is corrected on the purchase's page.
    - Two buttons side by side at the end of Edit (27 Dec, the user, instead of two lines of underlined text): "Empty", with the bag and its grams, and "Merge". Since 0.9.28 Empty is on the bag's own page instead, and Merge has the whole row. With more than 10 g in the bag, Empty asks first, in the same popup as "Delete brew". (proposed) A bag marked as empty can be brought back with "Not empty": beside Merge, for as long as no other bag is open, otherwise only on the day it was marked.
    - Edit can read the bag or a website again, like when adding a coffee (26 Dec, the user). Only what's missing is filled in, what's there already stays. (proposed) "Scan bag" and "Website" are at the top until nothing is missing; Website opens the coffee's own page if it has one. A line says what was filled in, with Undo, which leaves alone what was changed by hand since. Roast date, price, harvest, shop and website go to the purchase its main bag is from; the name is never changed.
    - "This bag is empty" is at the very end of the edit page, since it's rare: normally the app notices and asks. Then the next bag takes its place, or only the frozen bags stay, or the coffee goes to the archive. The same place undoes it.
    - A tap on the brew in the card opens it.
    - **Several bags outside the freezer** (a second bag bought, or small ones taken out) must work everywhere. One is large, the others are a row of small bags above the frozen ones. The list and the coffee's page show exactly the same bags, none twice (a highlighted row with all of them was tried and rejected). Small bags get wider with the number of digits, so 250 or 1000 fits at the same text size.
      - Tapping a small bag makes it the large one; Brew and "empty" are about the large one. The edit page then names it: "The bag with 134 g is empty".
      - A frozen bag can be split too (29 Dec, the user: "it does not lose the frozen status then"): it stays in the freezer, and the small ones have been in there as long as it has. Split is there while that bag is shown large.
      - Splitting: bags that were taken out of the freezer can't be split. With one open bag, Split starts right away. With several, a small popup, "Split which bag?", shows all open bags with their total days outside the freezer (before freezing plus after taking out, the same age as everywhere else). The ones that came out of the freezer are grayed out with a snowflake on the bag. A tap starts splitting that bag, a tap outside (or the phone's Back) closes it. Afterwards the large bag is the same as before.
      - The large bag is the last one used, until another is tapped or its tag is scanned.
      - (proposed) When the chosen bag is empty or completely split up, the next one takes its place.
  - A brew without a rating shows a dashed circle and "Rate": yellow today and the day after, then gray (decided 26 Dec). A gray one can still be tapped and rated. The same goes for the circles on the grind dial.
  - The three rating circles at the top show only those ratings; the ones not picked fade, without a box around the picked one. The filter page has brewer, grinder and country, only what there are brews for, and says how many brews are left. Active filters show above the list and go away with a tap.
  - Tapping a brew opens it: rating, words, note, brewer, grinder, profile, numbers and pours. Edit changes everything about it that was not measured.
  - **Editing and deleting a brew** (26 Dec, mock-up in docs/mockups/brew). Edit is there for unrated brews too. Below rating, words and note: brewer, grinder and profile (the same full pages as on the start screen), grind, TWW and water temperature (27 Dec, the user: not "Kettle"; "temp" where it is short) with − and +; a kettle that wasn't measured can be added. Another grinder brings its own last setting. What the scale measured (beans, water, time, pours) can't be changed. Deleting asks in a popup (26 Dec, the user: no Undo afterwards), with the choice of putting the beans back into the bag or not; the row then folds away in the list. The popup looks like the one for splitting: same colour, corners and dimming. All popups are in the middle of the screen (27 Dec, the user: "I don't like pop-ups that are not centered"), not at the button they came from; the choice has the same words as stopping a brew. The delete button is wide and dark red with a bin, at the very end of the page (an underlined line of text was not liked). Someone who came to rate the brew leaves with one Back, without Done first.
  - For now (26 Dec, the user): beans, water, time and pours stay locked, and a brew can't be moved to another coffee.
  - A corrected brew counts for the next one: brewer, grinder, grind and profile, and "same water". The TWW and temperature a new brew starts with are still the ones that were wanted.
  - **The list of taste words** (26 Dec, the user) gets a page of its own, opened from the settings, because every word has a subtitle ("like lemon"). Word and subtitle can both be changed, own words can have a subtitle too. Picking words on a brew stays as it is.
  - On that page every word is a row with a handle to sort it (the order is the one on a brew). A tap anywhere else on the row folds it out: word, subtitle, Remove. What's typed counts at once; an empty name or one that's already there isn't used. "New word" is at the end. (26 Dec, the user chose variant A of docs/mockups/words.)
  - Brews keep a word's id, not its name (26 Dec, the user): a new name counts on all brews that have it, old ones too. Words can't be removed, only archived. An archived word stays on its brews and isn't offered on others; it's below the list and can be brought back. (proposed) Typing it as an own word on a brew brings it back too, and a name can't be the same as one in the archive.
- **First screen without a tag** (mockup: `mockups/home/`, chosen 26 Dec as "c1"; it replaces the cards with drawn bags):
  - The coffee brewed last is one large card: name, taste, process and age, then the latest great brew (or the last one if none was great) with rating, brewer, grinder, grind and date, then the grams left with a **Brew** button next to them. Brew starts that coffee without opening its page.
  - If the coffee brewed last is only in the freezer, the button says "Take one out" and opens its page. Nothing is taken out by that alone.
  - All other coffees are tiles in two columns below it, last used first: name, taste, process and age, grams. Two next to each other are equally tall. No small card goes over the full width, a last single one keeps its width.
  - The colour of a card is the coffee's main taste, a group of the SCA's Coffee Taster's Flavor Wheel (28 Dec: "They should follow the SCA I don't like maintaining our own rules"): the wheel's inner ring, with Fruity's four parts instead of Fruity. Picked on the coffee's form, or chosen by the model from all the tasting notes. None chosen: gray.
  - Frozen bags are a slim row at the bottom of the card, each with its grams; if they don't fit, how many there are and their grams together. Being that small they always show, there's no Freezer button any more.
  - (proposed) Other open bags of the same coffee are the same kind of row, above the frozen ones.
  - Coffees that are only in the freezer come after the open ones, under their own heading, as the same tiles.
  - A frozen coffee's age reads "15 days old", not "frozen at 15 days", since age stops counting in the freezer.
  - Without photos: bag pictures have different shapes, and cutting them out by hand is no option.
  - Tried and not chosen: one coffee at a time, a dial, bands, photos in several shapes, shelves, drawn bags, sizes by amount, all the same size, dark tiles, two large ones, slim full-width rows, three columns, the last three brews on the card, unopened ones apart.
- **Animations** (one switch in Settings under App, on by default; off means every page is there at once):
  - Things open out of what was tapped, and go back into it: a coffee out of its card, a brew out of its row, a pour profile and the archive out of theirs. The colour never fades on the way.
  - A brew closes back into its row in plain black: no gray, no outline (26 Dec). Its content fades while it shrinks, and nothing on it moves otherwise.
  - What both cards of a coffee say never disappears on the way: the weight, the name, the taste, and the process with the age move to their new place and size. If their lines break elsewhere, that changes where the card is small. What only the large card has (last brew, button) comes when there's room, and goes first.
  - The bar with the frozen bags (and the one with other open bags) has two sizes; it, its icon and every bag grow evenly from one to the other.
  - Brew, Split, New and the strip of a running brew: that page grows out of the button over the page before, which gets darker. The button's white is gone while it's still small, and the page comes in whole instead of being uncovered by a hard edge (26 Dec: that was too sharp). Leaving it is at once, since pages that hold on to the scale, a tag or the camera are never there twice.
  - Tabs slide sideways in their order, in about half the time of the others and fastest at the start (26 Dec: they were too slow). Edit, Filter and a coffee opened from a brew come in from the right over the page before, and leave the same way.
  - The lines in Settings fold out. The tabs and the strip above them slide in and out.
  - The page below stays as it was (also dimmed, with the popup of Split) until the new one covers it, and never shines through.
  - Tried and dropped: a small sideways move while fading (nobody sees it), ratings and icons flying on their own, every word flying on its own (they run through each other).
  - The numbers and dials of a brew are not part of this and never wait for an animation.
- **Purchases** (27 Dec, the user; mockup: `mockups/overview/`): everything that was ever bought, beside the coffees. The two titles at the top switch between them, and both pages have the same + at the top right. There's no such page for bags, they can be seen with the coffees.
  - At the top what was spent, how much coffee that was in how many bags, and the average per kilogram. The average only counts purchases with a price. A price that isn't converted yet is shown in its own currency and isn't added up.
  - By month, the newest first, with what was spent in it. In a month a receipt for each order (the same shop on the same day), with the shop and the day at the top and a torn edge at the bottom (27 Dec, the user; mockup: `mockups/cards/`, "A"). The total is only there with several coffees on it, and only if all their prices are known. Without a purchase date the roast date counts; with neither it's at the end, under "No date".
  - Each purchase: the coffee, the bags, what was paid for all of them, and that per kilogram. Nothing about what's left (the user).
  - A tap opens the purchase, with its coffee's name at the top. The name leads to the coffee.
  - A coffee added from here leads back here, one added from the coffees to the coffee's page.
- **Would I buy it again** (29 Dec, the user: "a rating system for the coffees themselves"; "B4", on one line): Yes, Maybe or No for a coffee, apart from the ratings of its brews, which say how well it was brewed. Nothing is worked out from the brews. Everyone in the household has their own.
  - A heart in the corner of the coffee's card: full, half, empty, or dashed while nobody said. A tap opens a popup with the three answers and, in one line, the latest rated brews that fit, so it can be seen whether the coffee had a fair chance. Tapping the answer it has takes it back.
  - When the last bag runs out on this phone, the app asks once, after the last brew was rated or put away. "Not now" leaves it open.
  - In the archive the heart is at the right of each coffee that has an answer.
- **Archive:** coffees that have run out, reached from the end of the coffees screen. There (29 Dec, the user, "4f"): one line with how much coffee is left in all, open and frozen, then "Finished" with the two finished last as quieter cards, and "All 12" to the archive if there are more. In the archive: name, process, when it was finished, and its latest ratings, by year, newest first. 
  - When a brew leaves less than about 5 g in a bag, the summary asks "Is this bag empty?". A bag can also be marked empty at any time, at the end of the coffee's edit page.
  - A coffee with no open or frozen bags left moves to the archive by itself. Buying it again brings it back with its brews and ratings.
- **Scale** (a tab of its own between Brews and Settings, 27 Dec; mockup: `mockups/scale/`, "C1"): plain weighing, and tea on the same page. Nothing of it is kept.
  - A dial, one large number, and one more reading below it: the kettle's temperature if the thermometer is connected. With the cup lifted, what it weighed stands there instead. Buttons: Tare and Tea.
  - Tea has three steps, shown at the top: Leaves, Water, Steep. A finished one shows what was weighed. Nothing moves up or down between them.
  - Tea tares by itself, once the scale is steady. Up to 30 g counts as leaves that are on it already and stays. Next remembers the leaves and tares.
  - The water starts the clock by itself, counted from when it began. Putting down or lifting a cup doesn't. Start does it by hand. While pouring, the time left stands below the weight; when the water stops, or the cup is lifted, the time is the large number.
  - Time: half-minute steps from 0:30 to 9:00, the last one used comes back. It can change while it runs, for that cup only.
  - When time is up it beeps like an alarm, also on silent, until Again (same leaves) or Finish, at most 5 minutes. Then it counts on ("+0:12").
  - Back goes one step back. The leaves stay known, and water already in the cup doesn't start the clock again.
  - With a thermometer there's a target for the water, a row above the time (28 Dec, the user: "I also want an alert and water temp target for tea"; "A"). 5 °C steps from 50 to 100, 85 at first, the last one used comes back. Below the temperature stands what the water does, in the words of a brew: heating, cooling, ready, 3° under. The row and the word are gone once the water is poured.
  - The alerts of a brew: long beeps at 100 °C until Dismiss or until it no longer boils, two beeps 1° above the target, three at the target. At a target of 100 °C the boil is the only one.
  - While tea waits for its water both devices stay connected, also on other pages and with the app away (28 Dec, the user). Water nobody pours for an hour ends the tea (proposed).
  - The dial keeps one scale per step: 0.2 g a line for leaves, 5 g otherwise, 10 seconds for the time. Zooming, two dials and the time on the rim were tried and dropped.
  - A notification stays from the first temperature until the tea is finished (28 Dec, the user: "simple no bells and whistles"): "91 °C" with "Water, target 85 °C", "Water is ready", or "Water is boiling" and Dismiss; then "3:46 left" with "Tea" and Finish; then "Tea is ready". It asks for Android's place at the top of the screen, which Samsung's Now Bar follows once "Live notifications for all apps" is on in the phone's developer options (28 Dec, the user has it on). Samsung's undocumented line that works without the option is not used: it showed the app as Gemini. On the other pages the strip above the tabs shows the time.
  - Coffee goes first: starting a brew or a split ends tea that hasn't got its water yet; a running clock goes on. During a brew the page shows the weight, and Tare asks "Stop this brew?".
  - A coffee brew keeps both devices from the Beans step on, also with nothing weighed yet (28 Dec, the user). If nothing is weighed for an hour, it's over (proposed). The start page, where only the setup is picked, doesn't keep them.
  - A coffee brew has the same notification while it waits for its water, on Heat and grind and on Ground coffee. Its other steps have an ordinary one, and don't go to the Now Bar for now (27 Dec, the user: "not yet let me work it for real a couple of times").
- **Decaf and cost** (27 Dec, the user; mockup: `mockups/cost/`, "B"):
  - Decaf is a checkbox, in line with the other fields.
  - The price is what was paid for one bag. Small bags split off it share it. It starts in the currency from the settings; a tap on the currency beside it picks another one for this purchase (27 Dec, the user).
  - The coffee's page shows it per kilogram, under Details ("288 zł/kg").
  - Each month in the list of brews has its cost at the right: the coffee drunk in it, so each brew's share of its bag, with the purge. Coffee without a price isn't counted. With a filter on, it's the cost of the brews that are shown.
  - No page of its own for costs, and no cost on a brew or a cup.
  - A price in another currency is kept as it was paid and converted at the rate of the day it was bought, so past months don't change. The server gets the rate (European Central Bank, through frankfurter.dev: free, no account). Until it's converted, the coffee's page shows the price in its own currency and the month leaves it out. Another currency in the settings converts everything again, each price at its own day's rate.
  - Websites are read for the price too. It's only used if the size on the page is the size of the bag.
- **Settings** (content agreed 25 Dec):
  - Gear: brewers and grinders (add, remove, reorder; grinders also show how they count), scale and thermometer (connected or not, battery percent, connect). The last battery level is remembered and shown with its day while they're off (26 Dec, the user).
  - Brewing: pour profiles (pours, targets, times, "Lasts" or "Ends at" for each pour), extra water (10 g), rating reminder (10 minutes, can be off), taste words (the presets plus your own, on a page of their own).
  - App: dark or light (later), the currency (a page with a list and a search, 27 Dec, the user; it finds the name, the code or the sign), the server's address and when it last synced.
  - Not in settings: strength, temperature, grind and dose. They start at the last value and are changed while brewing.
  - Profiles aren't named by hand: their name is their targets ("3x 6x 15x"). (proposed)
  - The main page: one box each for Gear, Brewing and App, with a line per setting: icon, name and current value (how many, 10 g, 10 min, Dark). A tap folds the setting out in place, one at a time, and scrolls it into view. Only a single pour profile has its own page. Scale and thermometer have a line each, with a dot and the battery percent. (Tiles, shelves, tabs, along the brew steps, a dial, separate cards, and pictures instead of counts were tried and not chosen.)
  - (open) Adding a brewer or grinder that isn't in the app's list, with its own way of counting.

## 6a. Gaps found in the review of the whole workflow (25 Dec)

The two mockups are joined into one (`mockups/coffee-screens.html`): bags, brews and settings are shared, from the scan to the rating. All of the following is (open, shown in the preview):

1. **Leaving a brew.** (open: the phone's own Back leaves the brew for now; the user wants to try it first) Back arrow at the top left: one step back, at any time, on every step (decided 26 Dec). What was weighed is kept: if the scale wasn't tared since, the step shows the same weight and more can be added; otherwise it offers "Keep 15.0 g" or a new tare. From a running pour, such as one that started by itself, it goes back to the ground coffee with everything weighed still there, and the pour starts over from 0:00. How the start of a pour is detected stays as it is (decided 26 Dec). From the summary too: that brew then leaves the history and its beans go back into the bag. Arrow down at the top right: leave, the brew goes on. A strip at the bottom of the other pages shows the step (with the time or temperature) and the coffee; a tap returns to it. The same strip is there after Android has closed the app. Its × asks "Stop this brew?" with "Put beans back" or "Beans used". Only one brew at a time.
2. **Scale lost while pouring.** Time runs on, the last weight stays, dimmed, with "scale lost, connecting". It carries on by itself once the scale is back. Without the scale the app can't notice the lifting, so there is a Finish button; the brew is then saved with "at least 84 g". From 15% battery the start screen says "Scale battery 8%".
3. **Finishing a bag.** The brew has no bags to choose from: the scan (or the coffee's page) has already settled which bag it is, and changing it during the brew could cause mistakes (decided). One dose can come from two bags. For simplicity that means the first one had a small leftover and is empty afterwards (decided): scanning a second open bag of the same coffee while weighing counts the rest from that one, and the first bag is finished without a question. Both are shown under the weight, the first faded with 0, not tappable. "The bag isn't empty, 9 g left" on the edit page undoes it. The rest of this item is (open, shown in the preview). If 20 g or more should still be in the first bag, it isn't a small leftover, so the bag stays with what's left. A frozen bag has to be taken out on the coffee's page first. With less than 5 g left, the summary asks "Is this bag empty?" Yes or No. The bag used last is the large one afterwards. A brew from two bags shows the age of the older one (decided 26 Dec).
4. **Rating later.** Done on the summary leads to the coffee's page. The strip there asks "How was it?" with the three circles, so it takes one tap; then "Taste" opens words and note, and goes away by itself after a few seconds. A brew that's rated on its own page isn't asked about there any more. The notification has Bad, OK and Great as buttons, so the app needn't be opened; tapping it opens the brew for words and a note. Brews never rated stay in the timeline as "Rate". There's one rating page (the brew's own page), no separate one after brewing.
5. **First brew of a coffee.** Grind, strength, temperature, brewer, grinder and profile start as in the last brew of any coffee. The start screen says "First brew of this coffee" and whose grind it is. With earlier brews, they start as in this coffee's last brew. The very first brew in the app: (open).

Also joined: the profile page in a brew leads to the same editing page as in settings; brewers, grinders, profiles, extra water and taste words come from settings.

Still to do:

Smaller screens and states:
6. A tag the app doesn't know, or an empty bag's tag. Adding, replacing or removing a tag later.
7. Taking a bag out of the freezer without scanning it.
8. First start: permissions, scale, brewers, grinders, server; empty Coffees and Brews.
9. Correcting a brew's recipe or grams; deleting a brew, bag or coffee; correcting grams left.
10. Saving a free pour as a profile.
11. AI or server not reachable, or a photo that can't be read.
12. Brewing without the scale.

Settings:
13. Sound and vibration (water ready, next pour).
14. Restoring everything on a new phone.
15. Own brewers and grinders.
16. Aeropress, French press and moka pot can be added in settings, but have no brew screens (section 8).

Whole app:
17. Light mode.

## 6b. Rules added after the review (26 Dec)

A fresh reviewer went through the whole mockup. These fix what it found; they are about what gets saved, not new screens. The mockup doesn't show them. Where they differ from the text above, these count.

1. **Bag or coffee.** A bag has: weight at the start, grams used, roast date, the dates it was frozen and taken out, tag. Everything else (name, taste, process, origin, roaster and so on) belongs to the coffee. Age is worked out per bag: days since roast, without the days in the freezer. A small bag takes the roast date of the bag it was filled from. The coffee's page shows the roast date and age of the large bag, and Edit changes that bag's date, with the system date picker.
2. **What a brew remembers.** Age of the beans and whether they had been frozen, shown on the brew's page (snowflake and days).
3. **Wanted and measured are saved separately,** for strength and for temperature. The next brew starts from the wanted values, so one late pour doesn't lower the target for good. A value that wasn't measured (no thermometer, or Next while still heating) is saved as not measured and isn't shown as if it were.
4. **Profiles have an identity of their own,** so two with the same targets stay apart. A brew keeps a copy of its pours and times, so editing or deleting a profile never changes old brews. The choice page shows each profile's end time beside its targets.
5. **Starting values,** in this order: this coffee's last brew; otherwise the last brew of any coffee. If the brewer or grinder is changed on the start screen, the grind follows the last brew with that grinder and brewer, this coffee first, and the profile follows the last one used with that brewer. (open)
6. **Leftover water.** "Same water" uses the strength of the water mixed last, whatever the coffee, and the button says it: "Same water, 80%". (open)
7. **Lifting early.** A lift before the last target isn't the end: the clock runs on, and the brew carries on when the weight is back. If it isn't back after 20 s, the brew ends by itself, with the moment of the lift as its end. Finish ends it at once. (open)
8. **Water follows the recipe.** If the dose or profile changes after weighing, the water amount is worked out again.
9. **One thing at a time on the scale.** While a brew runs, Split shows the "Stop this brew?" strip, and the bag in use can't be marked empty.
10. **Splitting without a scale** shows the same "Connect scale" state as Beans. If the scale drops out while filling, the last weight stays, dimmed, and can't be saved until the scale is back.
11. The screen stays on during a brew. The brew goes on when the phone is locked or another app is open.
12. "Latest great brew" shows only a Great one; without one the line is left out. After adding a coffee or splitting, the app goes to that coffee's page. Renaming to a name that exists says so. Deleting a profile can be undone for a few seconds.

Not changed: "Take it out" has no undo (asked on 25 Dec, fine for now).

## 6c. Several people

Agreed with the user on 27 Dec, mock-up in `docs/mockups/two`. Two for now, made for more.

- One phone belongs to one person, no login. With a server, a phone asks once "Whose phone is this?": the names there are, or a new one. The first name gets all brews from before. Settings, This phone changes it or corrects the name.
- Shared: coffees, bags, tags, purchases, prices, currency, brewers, grinders, profiles, taste words, extra water. Per person: brews, ratings, tastes, notes on a brew, starting values, animations, rating reminder, whose brews the month's cost counts. Per phone: the scale and thermometer it found.
- Brews shows only the own ones and doesn't change its looks. The last row on the filter page leads to the others': with one other person to their brews, with more to a list of names first. Their page is the same list, only to look at, without costs.
- Join is where Edit is on an own brew. It asks for the rating, taste words and a note; nothing happens before one of Bad, OK, Great and Done. Then it's among the own brews like any other. Its page says who made it, Edit only changes the own rating, and "Remove from my brews" is where Delete is.
- What others think of a brew is on its page, a line each, never on the list.
- Starting values come from brews made by the person. A joined one shows on the dial but doesn't count. For a coffee they never brewed, everyone's count.
- **Coffee to drink** (30 Dec, the user): the thermometer stays connected for 2 minutes after a brew. If it gets hot suddenly in that time (at least 5° up, to 40 °C or more), it was put into the coffee. The notification then shows the temperature, "72 °C" with "Coffee, target 60 °C", also at the top of the screen; before that it only says that the thermometer is on.
  - At the target it beeps three times like for the water, says "Coffee is ready", and lets go of the thermometer. The target is in the settings, "Drinking temperature", 40 to 80 °C, for this phone only.
  - Taken out of the coffee (4° down within 10 seconds) it isn't cooled down: there are 2 minutes again to put it back. It ends with Finish, with the next brew or tea water, after 2 minutes without a reading, and after an hour. Nothing is saved.
- Runs from Android 12 on (27 Dec, the user). The countdown at the top of the screen needs Android 16; before that it's an ordinary notification.
- The month's cost counts everyone's brews (the user: "all but make it a setting somewhere").

## 7. Server and backup

- A server you host on your NAS, run with Docker. Written in Go (28 Dec, the user). It knows nothing about coffee: it keeps the copies, passes questions on to the model, looks up exchange rates and has the newest app. The questions, and the checks of the answers, are in the app.
- The phone keeps a full copy and works fully without the server. It syncs when it can reach it.
- Away from home, the phone reaches it through your VPN, so nothing is opened to the internet.
- Built 26 Dec: the phone sends everything it keeps whenever something changed and the server can be reached, and again when the app is opened. The server holds the newest copy and earlier ones by date (the last 20, one a day for a month, one a month for good).
- If the phone and the server never had a copy in common and both have data, nothing is overwritten: Settings, Server asks which one to keep. An empty phone takes what the server has. What was on the phone before a choice is kept in a file.
- Until version 1.0 nothing is converted (26 Dec, the user): when what's stored changes, the app starts empty and older copies can't be read. The server's copy is never replaced without asking then.
- Several phones (27 Dec, the user: "One household shared coffee"). Each remembers the last copy it had in common with the server. If both have changed since, the phone puts the changes together, field by field; the later one wins when it's the same field. Grams taken from one bag on two phones both count. What's thrown away on one phone and brewed on the other stays. Not during a brew or a split. While the app is open it asks the server every 5 seconds whether there's something new.
- One shared secret for the whole household (27 Dec, the user). The server doesn't start without one and says nothing without it; the app asks for it once after the address. It comes as an image from ghcr.io, built by GitHub after all checks pass.
- The server also has the newest app (28 Dec, the user: "have the server create a pop up for an update"). It's part of the server's image, so updating the server also offers the app (28 Dec, the user). The phone asks in the middle of the screen, on the main pages and not while something runs: Later (asks again the next day, and stays in Settings) or Update. Android checks that it's signed with the same key. Before it installs, the phone puts everything it has in a file, and reads it back if the new version starts with an empty database, so an update never loses anything.
- Backup (29 Dec, the user: "add an export/import backup feature to the app"): Settings, Backup. Export saves everything to a file, wherever Android's own file page is told to: what the server gets as well, so all brews, their recordings and everyone's names and notes, but not the server's address or secret. Import shows what's in the file and what's on the phone, then replaces everything. With a server, it and the other phones get that too. Not during a brew. A file from a version that stored things differently can't be imported.
- The server asks the model to read websites and bags; camera and page text are collected on the phone.

## 8. Later

- A web page for viewing your history on a computer.
- Graphs.
- Reading order emails on the server, to add the delivery to the cost (27 Dec, the user's idea).
- Tracking the TWW concentrate (batches, amount left, age).
- Aeropress, French press and moka pot.
- Concentrates other than TWW. Must not add a step or a field to a normal brew.

Decided 26 Dec: a tag the app doesn't know offers "New coffee".

Decided 26 Dec after the design reviews:
- One size for all page titles, one look for all minus and plus buttons, and the same red button for deleting a brew or a profile.
- Every brew keeps a record of all weights and temperatures, and of steps, tares and lost connections with Android's reason (27 Dec, the user: for later graphs and for finding faults). Nothing shows it yet. It goes to the server with the rest, and it's deleted with its brew. Tea and splitting aren't recorded.
- The scale is asked for Bluetooth's fast connection, so the weight arrives a little sooner, for a bit more battery (27 Dec, the user). The thermometer isn't.
- **Deleting** (27 Dec, the user picked "at the end of its page"): the purchase's page ends with "Delete purchase", Edit with "Delete coffee", both like "Delete brew" and asking in the same popup. (proposed) Deleting a purchase says which bags go with it and asks whether its brews stay; those that stay have no cost any more. A brew from two purchases belongs to the one that gave more beans. If it's the coffee's only purchase, the button is "Delete coffee". A coffee takes all its purchases, bags and brews with it. It can't be undone, and not while a brew is running.
- Tags are given to bags on the bag's own page, opened from Edit (27 Dec, the user: "The tags should be assigned in edit I think"). They're called "tags", not "bag tags" (the user).
- (built in 0.9.28, mockup: `mockups/bag-coffee/`) **Bags and coffees apart** (27 Dec, the user: "We are mixing the 2 concepts quite often"). Only two pages change; first page, coffee page with its brews, purchase page and scanning stay as they are (the user: "The app looks good like it is. Only address the issues that I've raised"). (proposed) Edit is about the coffee: Roast date and Empty go, and at its end "Bags" shows every bag; a tap on one opens the bag's own page, not a popup (the user: "I don't like the pop-ups on the bags that's not a good way to edit them"): grams, age, whether it's frozen, its tag (Add, or New and Remove), its purchase, and Empty for an open bag. It is a card with the purchase's details below (the user picked "1 card"), not in the coffee's colour. An open bag isn't labelled "Open" (the user); the age is the heading, and a bag that is or was in the freezer says for how long: "Frozen for 6 days", "Frozen today", or "27 days in the freezer" once it's out (the user asked for it). Below the card (proposed): the dates Frozen and Taken out, only if there are any. No brews on a bag's page (the user: "Brews belong to a coffee, not bag"). The card has a slim lid in brown or blue (the user: "The thick lid is not nice but a lid is nice"). A frozen bag has "Take it out" where others have Empty (the user asked for it). The lid is flat, a strip along the top of the card (the user picked "A"). Inside, the user picked A1 with the age first ("Age first is actually better"): age, freezer line, then the grams with the button beside them, and the tag in a strip at the bottom. A sign under a bag shows it has a tag. Details no longer lists Roast date and Harvest among the coffee's facts; they are on the purchase. (proposed) Without a roast date the card starts with the freezer line or the grams. After Empty it's back to Edit, where "Not empty" brings the bag back and stays there. The bag a running brew is made with has no Empty. A tag that's still on another bag with coffee in it asks first, as when adding a bag. Without NFC in the phone there's nothing about tags.
- Farm or station and variety have a row of their own, in Edit and Details, since they can be long (29 Dec, the user). Details shows the coffee's website, from the last purchase that has one, and a tap opens it (29 Dec, the user).
- **The bag's page, changed** (29 Dec; the user picked "1 Two sides" of five, after three other mock-ups): age and freezer line on the left of the card, the grams on the right, the tag below them. Under the card two buttons side by side. Where this differs from the entry above, this counts.
  - "Freeze" puts the bag into the freezer today, and becomes "Take it out" while it's in there. Once it was taken out the button stays but is grayed out (the user), since a bag is never frozen twice.
  - "Empty" is there for a frozen bag too (the user).
  - The days Frozen and Taken out are tapped to change them (the user: "edit its freeze date (for older bags)"). (proposed) Clear on Frozen: it was never frozen. Clear on Taken out: it's still in there. It can't be frozen before it was roasted, or taken out before it was frozen.
  - The grams are tapped and typed over right there, for brews that weren't logged (the user). It asks first, in the same popup as the others: "that weight edit should show a confirmation dialog as it is quite a destructive action". (proposed) Back leaves it as it was, and a tap beside the number ends typing without pressing anything.
  - (proposed) While a brew is being made with the bag, all of this is grayed out or can't be tapped.
  - Not on the form for new bags, and no count of brews that weren't logged (the user).
- Dates are picked in Google's calendar (Material), the one Firefox uses. The phone's own dialog was drawn wrongly on the user's Samsung, and the user doesn't want one of our own (27 Dec).
- A coffee's facts have the same order everywhere: process, process details, country, region, farm, variety, altitude, harvest, roaster, roasted for, Q score.
- A year is only shown when it isn't this one.
- Tapping the chosen country (or another fact) again keeps it.
- The large number stays in its place when the pour starts.
- Bags that don't fit one by one are counted in words: "6 bags".
- Rows only get an arrow where it isn't obvious that they open something.
- Minus and plus on the brew screen stay single steps, also while held.
