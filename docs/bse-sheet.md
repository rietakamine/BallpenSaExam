# BSE sheet

![A 50-question BSE sheet: roll ID, 3 key versions, A-E](sheet-bse-50q-abcde.png)

BSE is BallpensaExam's own answer sheet. The ZipGrade and EvalBee sheets are fixed layouts. BSE is built from your exam's settings, so the sheet is only as big as the exam needs.

## Options

| Option | Values | Notes |
|---|---|---|
| Questions | 1–100 | Comes from the exam |
| Choices | 3, 4 or 5 | A–C, A–D or A–E |
| Roll ID digits | 0, 2, 3, 4, 5 | 0 prints no ID grid |
| Key versions | 0, or 2–5 | 0 hides the version strip |
| Rows per block | 5–10 | 10 matches ZipGrade-style counting |

## Layout

The sheet is a grid of panels: **Roll ID**, then **Key version** (if used), then blocks of questions (1–10, 11–20, ...). There are at most five panels per row, balanced so the sheet stays close to page shaped. A 10-question exam is two panels side by side.

Registration squares sit only in the empty lanes between panels, never on top of bubbles. Two extra squares sit inside each panel row, so every point on the sheet is close to a square. The scanner uses them to flatten a bent or crumpled sheet. The extra squares are placed asymmetrically, which lets the scanner tell an upside-down sheet from one that is the right way up.

## Roll ID

Any ID length is accepted. A student can fill fewer columns than the sheet has, and blank columns at the left or right end are fine ("12" on a 5-column grid reads "12").

## Printing

- The sheet is centred on A4 with a 28 pt margin.
- Scale is capped, so small exams print as small sheets rather than being enlarged.
- Print at **100% / Actual size**. Turn off "fit to page".
- Export the sheet from the exam screen so its settings always match the exam. A key can be printed in as shaded bubbles for a marking guide.

## Where it lives in the code

| File | Role |
|---|---|
| `omr/template/CustomSheetLayout.kt` | Builds panels, bubbles, labels and registration squares from the parameters |
| `omr/template/CustomSheetSettings.kt` | The options a person picks |
| `omr/template/CustomSheetRenderer.kt` | Draws the layout to a bitmap or an A4 PDF |
| `ui/common/CustomSheetOptions.kt` | The option pickers shown when creating an exam or generating a sheet |
| `ui/common/SheetNames.kt` | Shows the `CUSTOM` template as "BSE" |

The template is stored as `TemplateType.CUSTOM` in the database and shown as BSE in the UI.
