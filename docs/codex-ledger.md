# Task for Codex: the ledger's pages drawn on the 3D book

Branch: start your own branch from `0.6.0-winter` (for example `0.6.0-ledger-pages`). Don't push, don't merge into
`main`. Claude works on other files in the meantime and leaves the ledger files alone.

Read `CLAUDE.md` first (project rules) and the ledger and tablet parts of `ARCHITECTURE.md`.

## What the owner wants

When the ledger's screen is open (26.2 and 26.3, hand animations on), everything on the spread is drawn **on the pages
of the 3D book in the hand**: text, headings, item icons, slots, the arrows, the page numbers, the tabs and the photos.
It should look like a real book held before the eyes. The pages follow the model's tilt and light. The world stays
visible round it. Clicks, hovers, scrolling and tooltips keep working: the mouse is traced onto the page that it
points at.

Today the book comes up to the eyes (`LedgerInHand`), but `LedgerBookScreen` then draws the whole spread
(`LedgerBookLift.paper`, the spread texture and every element) as a flat 2D picture over the model. That flat
overlay is what goes away.

## Where things are

- `src/client/java/com/vvvlg/fairtrade/client/ledger/LedgerBookScreen.java`: the screen. `extractRenderState` draws
  the spread in its own pixels (`left`, `top`, `scale`; `bookX`/`bookY` turn mouse coordinates into spread pixels).
  Tabs, arrows, the page elements (`LedgerPages.*`, each has `draw(screen, graphics, x, y, mouseX, mouseY)`), page
  numbers, `LedgerBookLift.leaf` (the page going over), villager photos (`drawVillager`, the game's entity preview in
  screen coordinates).
- `LedgerPages.java`: the elements. They draw through `GuiGraphicsExtractor`: `text`, `fill`, `item`,
  `itemDecorations`, `blit` from `LedgerBookScreen.TEXTURE` (slots, photo frame, arrows).
- `LedgerBookLift.java`: the dimming, the paper fading in over the model, the page turn. 1.21.1 has its own stub
  under `versions/1.21.1/src/client/java/com/vvvlg/fairtrade/client/ledger/`.
- `LedgerInHand.java`: the 3D book in the hand. Pages are `Page` records (`LEFT_PAGE`, `RIGHT_PAGE`) that implement
  `SheetInk.Surface`. It already draws the blueprint plan on them (`draw`, `drawPlan`, `drawNeeds`), so this is the
  place to draw the screen's spread too. `raised()` says how far the book is up for the screen.
- The tablet did the same thing already. Use it as the model:
  - `client/union/SheetInk` collects fills and letters and submits them onto a surface in 3D
    (`submit(poseStack, collector, surface, layer, light)`).
  - `client/union/PaperCanvas` is the small interface pages draw through: one implementation for a screen, one for
    `SheetInk`.
  - `UnionTabletScreen.inHand(Finger)` and `TabletInHand.finger` map the mouse onto the 3D sheet by intersecting the
    eye ray with the sheet's plane. `TabletInHand.onScreen` is the reverse, for tests.

## Suggested way

1. Give the ledger elements a canvas like `PaperCanvas` with what they need: `text`, `fill`, `item` (with
   decorations), and `sprite` (a part of the ledger texture). Keep one implementation that draws on the screen
   (1.21.1, `client.ledger_raised` off, third person) and add one that records for 3D.
2. Extend `SheetInk` (or add a ledger ink next to it) with items, drawn with the item model renderer on the surface,
   and textured quads for the sprites and the paper.
3. In `LedgerInHand.draw`, while the screen is open and raised, put the left and right page of the current spread on
   `LEFT_PAGE` and `RIGHT_PAGE` instead of the blueprint plan. Draw the tabs and the arrows on the book's edge.
4. Mouse: trace the ray onto each page's plane. Turn the hit into spread pixels and feed the existing hover and click
   code with them. Tooltips go at the real mouse position.
5. Villager photos are the hard part. Draw the villager in 3D on the page (the entity renderer with a pose on the
   page), or a still picture of it. Ask the owner if neither looks good.
6. The page turn (`LedgerBookLift.leaf`) becomes a 3D leaf going over, or the model's own page animation.

## Rules that matter here

- Check Minecraft class and method names against the decompiled sources of 26.2 and 26.3, not memory. They differ.
- 1.21.1 keeps the flat screen. Shared code must still port (`versions/1.21.1/port.java.replace`, stubs). Compile all
  three: `./gradlew :fabric-26.3:compileGametestJava :fabric-26.2:compileClientJava :fabric-1.21.1:compileClientJava`
  with JDK 25 (`JAVA_HOME="/c/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot"`).
- Numbers that a player might want to change go into `FairTradeConfig` with en_us and ru_ru labels.
- Tests: `LedgerBookTest` and `BlueprintsTest` (`.claude/skills/verify/verify.sh quick LedgerBookTest,BlueprintsTest`,
  then add `both` for 26.2). Screenshots are in `versions/26.3/fabric/build/run/clientGameTest/screenshots`. Add
  screenshots of the raised book with text on the pages, and a click on a tab and on an arrow through the 3D pages.
  `-Pfairtrade.showBook` holds BlueprintsTest on the book for a while to look at it.
- Small commits in English, with `Co-Authored-By` naming the model that did the work. Never commit `docs/handoff.md`
  or the two `VillagerPricesMixin.java` files (only line endings changed there).
- Known: the pages look greyish during the short rise and lowering (item lighting). Fix it if you meet it.
