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

The tab has four sections under its chips: All, Guides, Articles and Practice.
Practice holds the flashcard games described below. Guides and articles share one
reader. What has been read is kept by `learn/LearnStore.kt` and synced with the
rest of the user's progress.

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
| A tag `introduction`, `chemistry`, `physics`, `mathematics` or `biology` | The subject it is listed under (chemistry if none, Introduction if it is one of several) |
| A tag `beginner`, `intermediate` or `advanced` | The level it is listed under on its subject's and topic's pages. Without one it goes under More guides, after the levels |
| Any other tag, such as `Atoms` | The topic it is listed under, named as the tag is. A topic appears on the tab once a guide uses it, and the first four are shown |

Images, lists, links and tables work as they do in an article.

### Subjects, topics and levels

The Guides section shows a card for each subject, with Introduction as a wide one
above the rest. Once every introduction guide has been read its card leaves the
section, and it stays first under View all, which lists every subject. A new
introduction guide brings the card back. A subject that should appear only under
View all is added to `SUBJECTS` in `fragments/LearnFragment.kt` with
`onGuides = false`.

Tapping a subject on the Guides section, or a topic on All, opens a page of its
guides in groups: Beginner, Intermediate, Advanced, and then any without a level.
Back returns to the section it was opened from. A level with no guides is left out. Within a level the oldest post comes first, so a series
reads in the order it was published; changing a post's date moves it.

## Flashcards

Decks are organised into levels and category rows. Some decks unlock as rewards
for progress rather than being available immediately. The deck catalogue lives in
`utils/FlashcardCatalog.kt`.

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
