---
title: Learning games
parent: User Guide
nav_order: 5
---

# Learning games

**Classes:** `fragments/LearnFragment.kt` (the Learn tab),
`fragments/FlashcardFragment.kt` (its Practice section),
`activities/GuideActivity.kt` (the guide and article reader),
`activities/tools/FlashCardActivity.kt` (deck browser),
`activities/tools/LearningGamesActivity.kt` (the quiz runner)

A quiz and flashcard system built on top of the element data, with a lives, XP
and streak layer to structure repeated practice.

## The Learn tab

The tab has four sections under its chips: All, Flashcards, Guides and Articles.
Flashcards holds the flashcard games described below. Guides and articles share one
reader. What has been read is kept by `learn/LearnStore.kt` and synced with the
rest of the user's progress.

It is laid out as the website's Learn page and the Windows app's. All opens with a
band that has the subject to go on with on top, two tiles wide, and the next four
subjects under it. Show all subjects brings in the rest and a tile for every guide. It is followed by the
flashcards, Today and Your guides (with the flashcards on the right where there is room
for two columns), a shelf of covers from one subject, the topics, and the five
newest articles. Guides has the band with every subject and all their covers by level, and Articles
the articles' covers. How many covers, tiles and cards
are beside each other follows the width (`views/TileGrid.kt`): two covers on a phone,
up to five on the widest screens.

On All, the Your guides card shows how far through the guides the user is, counting
part-read ones; articles are not included. Show breakdown splits that by subject and
by level, and a subject's line opens its page.

The search box above All, Guides and Articles looks through every guide and
article, and matches subjects and topics as well as titles. Choosing another
section clears it.

### Where the content comes from

Guides and articles are all the [homepage's posts](https://jlindemann.se/homepage/?rest_route=/wp/v2/posts),
read by `learn/WordPressPosts.kt` and saved on the device, so they open offline and
refresh when the tab is opened or returned to, at most every five minutes. None ship
with the app, so a first launch without a
network has nothing to show until it can reach the site.

| On the post | What it does |
|:--|:--|
| Category or tag `Guides`, or tag `guide` | The post is a guide |
| Tag `article` | The post is an article |
| Neither | The post stays on the website |

Adding or removing the tag is all it takes; no app update is needed.

### Writing a guide as a post

Put the post in a category called `Guides`, and write it with these:

| In the editor | In the app |
|:--|:--|
| A **Heading 2** | Starts a new section, with the heading as its title and on the Next button |
| Text before the first Heading 2 | An opening section, titled with the post's title |
| Heading 3 and smaller | A heading inside the section |
| A paragraph `Q: How many electrons fit in 3d?`, followed by a paragraph `A: Ten.` | A quick check card |
| Paragraphs numbered `1.`, `2.`, each followed by a list of `A)`, `B)`, `C)`, then a **Details** block holding `1. B · 2. C` | One multiple choice card per question, whose options are tapped and then checked. Without the Details block they stay as plain lists |
| A paragraph `[orbitals] O \| Oxygen \| 1s2 2s2 2p4 \| two unpaired electrons` | An orbital diagram; the last part is optional |
| A tag `introduction`, `chemistry`, `physics`, `mathematics`, `biology` or `water` | The subject it is listed under (chemistry if none, Introduction if it is one of several) |
| A tag `beginner`, `intermediate` or `advanced` | The level it is listed under on its subject's and topic's pages. Without one it goes under More guides, after the levels |
| Any other tag, such as `Atoms` | The topic it is listed under, named as the tag is. A topic appears on the tab once a guide uses it, and the first twelve are shown |

Images, lists, links and tables work as they do in an article.

### Subjects, topics and levels

The headline of the band on All moves on with the share of guides read: at the first one,
a quarter, half, three quarters and all of them (`GuideProgress.journey`).

The band has a tile for each subject in `SUBJECTS` in `fragments/LearnFragment.kt`,
and the page shown is marked in it. On All it starts at the subject of the shelf below, under
Continue learning or, when none of its guides has been opened, Up next, and goes on in the order
of `SUBJECTS` (`LearnContent.bandOrder`). The shelf on
All shows only the subject of the guide being read, or of the one read last, starting
with what is not read yet. Once all of it is read, the next subject in `SUBJECTS` that
is not takes its place (`LearnContent.currentSubject`). Today suggests the next guide
of the same subject.

Guides has a row for each subject, as many covers as fit and never more than five. They
are from the easiest level with something left to read, what is not read yet first
(`LearnContent.currentLevel`).

Tapping a subject in the band, See all on its row, or a topic on All, opens a page
of its guides in groups: Beginner, Intermediate, Advanced, and then any without a level.
Back returns to the section it was opened from. A level with no guides is left out. Within a level the oldest post comes first, so a series
reads in the order it was published; changing a post's date moves it. Guides published
at the same time go by the number they give themselves ("Guide 4 of 20").

### The reader's header

A guide opens with a band in its subject's colour, with the title and the illustration
from its cover. `learn/CoverPanel.kt` finds the illustration by its white panel, in
the same way as the website and the Windows app. An article shows its whole image.

## Flashcards

Decks are organised into levels and category rows. Some decks unlock as rewards
for progress rather than being available immediately. The deck catalogue lives in
`utils/FlashcardCatalog.kt`.

Levels 10, 15, 20, 30 and 40 each add 5% to the XP a game gives, for PRO+. Their
boxes have a badge saying so: a gift, or a check once the bonus counts
(`utils/LevelRewardBadge.kt`). A level reached during a game counts from the next
game. The rule is in `utils/BonusTrack.kt` and is the same on Windows and the website.

## The quiz

`LearningGamesActivity` runs the quiz itself. Questions are generated
procedurally from the element dataset rather than being a fixed hand-written
bank, which means the question pool is effectively unbounded and questions stay
consistent with the data.

### Question types

Generators live in the `quiz/` package, each implementing `QuestionGenerator`
against a shared `GeneratorContext`:

| Generator | Question shape |
|:--|:--|
| `PositionGenerator` | Which group / period / block is this element in? |
| `ClassificationGenerator` | Which series does this element belong to? |
| `OddOneOutGenerator` | Which of these four does not belong? |
| `SuperlativeGenerator` | Which of these has the highest / lowest *property*? |
| `MolarMassGenerator` | What is the molar mass of this compound? |
| `IsotopeNeutronGenerator` | How many neutrons does this isotope have? |
| `IsotopeStabilityGenerator` | Is this isotope stable? |
| `IsotopeHalfLifeGenerator` | Which isotope has the longer half-life? |
| `IsotopeDecayGenerator` | What decay mode does this isotope undergo? |

`QuestionGenerators.kt` is the facade that assembles them.

## Progression systems

**Lives** (`utils/LivesManager.kt`) — a wrong answer costs a life. Running out
ends the session. Lives regenerate over time, and the current count is shown in
the top bar across the app.

**XP and levels** (`utils/XpManager.kt`) — correct answers award XP, which
accumulates into levels.

**Streaks** (`utils/StreakManager.kt`) — consecutive days on which you played.
A local notification can remind you before the streak lapses, delivered by
`activities/tools/StreakReminderReceiver`.

**Achievements** (`model/Achievement.kt`, `adapter/AchievementAdapter.kt`) —
milestone badges, shown on the [profile page](account-sync) and surfaced as a
toast when earned.

**Statistics** (`model/Statistics.kt`) — per-category counters tracking what you
have practised.

**Exam mode** (`utils/ExamManager.kt`) — a fixed-length assessment run rather
than open-ended practice, specified by `FlashcardCatalog.ExamSpec`.

## Feedback

Correct and incorrect answers are animated by `views/AnimatedEffectView.kt`. On
finishing a run, results are handed back to the Learn tab through
`MainActivity.onNewIntent` with a `show_flashcard_results` extra.

## Syncing progress

If you are signed in, XP, level, achievements, statistics and streak all sync to
the cloud — see [Account and sync](account-sync). The merge is
take-the-highest per field, so playing on two devices never loses progress.
