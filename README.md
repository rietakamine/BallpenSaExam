# BallpensaExam

**Grade multiple-choice exams with your phone camera.** BallpensaExam is an Android app that scans printed bubble answer sheets, grades them against your answer key, lets you review and fix the reads, analyses how each question performed, and sends each student their result. It also generates the printable answer sheets, so you can run a whole exam without any other tool.

Exams, keys, rosters and scans live on the device. No account, no server of ours.

![Answer sheets BallpensaExam can generate and scan: ZipGrade, EvalBee and BSE](docs/preview.png)

## Screens

<p align="center">
  <img src="docs/screens/home.png" width="30%" alt="Subject list with sort, answer sheet, students and settings buttons">
  <img src="docs/screens/new-exam.png" width="30%" alt="New exam form with the BSE sheet options">
  <img src="docs/screens/exam.png" width="30%" alt="Exam screen with keys, scanning, review, email, item analysis and export">
</p>
<p align="center">
  <img src="docs/screens/make-sheet.png" width="30%" alt="Answer sheet generator with a live BSE preview">
  <img src="docs/screens/item-analysis.png" width="30%" alt="Item analysis with Mean Percentage Score, section filter and per-item table">
  <img src="docs/screens/roster.png" width="30%" alt="Student list with sections, Excel import, Google Sheet sync and export">
</p>

*Illustrations of the app's screens: subjects, new exam, exam dashboard, answer sheet generator, item analysis and the student list.*

## Features

- **Three answer sheet types.** Export a print-ready A4 PDF:
  - **BSE**: the app's own flexible sheet, sized to your exam (1–100 questions). See [BSE sheet](#bse-sheet).
  - **Standard (ZipGrade)**: up to 50 questions, with a version strip.
  - **Compact (EvalBee)**: up to 60 questions on one page.

  All can use **A–C, A–D or A–E** choices, with a live preview before you export. You can also export an exam's sheet with an answer key printed in, to check a key or hand out a marking guide.
- **Camera scanning.** Detects the sheet, flattens the perspective, and reads the bubbles and the student ID. Auto-capture fires once the sheet holds still. You can also import a photo from the gallery instead of using the camera.
- **Subjects.** Group exams under subjects, rename or delete a subject, and move an exam between subjects. Exams from a deleted subject are kept under Unsorted.
- **Flexible answer keys.** Several keys per exam (Set A/B, matched to the sheet's version bubble), multiple accepted answers per question, and per-question points, including penalties for wrong answers and partial credit for attempting. Keys can be typed in many formats (`ABCDA...`, `1.A 2pts`, `A/B`) or scanned from a filled-in sheet.
- **Review screen.** See exactly what the scanner read, drawn over the sheet. Fix any answer by hand and the score updates. Nothing is graded into your results until you verify it.
- **Item analysis.** Per-question counts for each choice (the key is highlighted), blanks, multiple marks, percent correct, a difficulty label and a discrimination index. It also reports the Mean Percentage Score with highest, lowest, median and standard deviation, plus MPS by section. Filter by one or more sections, and see each key set on its own. Export it all to CSV.
- **Student roster and sections.** Import students from **Excel (.xlsx)** or **CSV**, or sync them from a **Google Sheet**. A student can belong to several sections. Add, edit and delete students and sections by hand, and export the roster back out as CSV or as an Excel workbook with one tab per section.
- **Results out.** Export a CSV for Excel or Sheets, or email every student their score, optionally with a breakdown and their marked sheet attached.

## Answer sheet options

| Sheet type | Questions | Choices | Extras |
|---|---|---|---|
| BSE | 1–100 | A–C, A–D, A–E | Roll ID of 0 or 2–5 digits, optional key-version strip (2–5 sets), 5–10 rows per block |
| Standard (ZipGrade) | 1–50 | A–C, A–D, A–E | 5-digit ID, version strip (A–E) for multi-key exams |
| Compact (EvalBee) | 1–60 | A–C, A–D, A–E | 5-digit ID, fits more questions per page |

When you print, choose **100% / Actual size** and turn off any "fit to page" option, otherwise the scanner may not recognise the sheet.

Sheets with fewer choices simply leave the unused bubble positions unprinted, so one scanner layout handles all three variants.

## BSE sheet

BSE is the app's own sheet. Instead of a fixed page, it is built from your exam's settings, so a 20-question quiz prints as a small sheet and a 100-question exam fills the page. The same layout object drives both the printer and the scanner, so what prints is what gets scanned.

You can choose:

| Option | Values |
|---|---|
| Questions | 1–100 (set by the exam) |
| Choices per question | A–C, A–D, A–E |
| Roll ID digits | None, 2, 3, 4 or 5 |
| Key versions | None, or 2–5 sets (A, B, C...) |
| Questions per block | 5–10 rows per column |

Things worth knowing:

- Registration squares sit in the lanes between blocks, with extra squares inside each row, so the scanner can straighten a bent or crumpled sheet.
- The roll ID never has to be full length. A student can fill any number of columns, and blank columns at either end are fine.
- The sheet is scaled to fit A4 with a margin and is not stretched beyond a fixed maximum, so small exams print as small sheets. Print at **100%** and place the sheet where you like.
- Set the BSE options when you create the exam. The exam and the printed sheet must use the same values, so export the sheet from the exam screen to be sure they match.

![A 50-question BSE sheet with a 5-digit roll ID and 3 key versions](docs/sheet-bse-50q-abcde.png)

More detail in [docs/bse-sheet.md](docs/bse-sheet.md).

## How to use it

1. **Make a sheet.** On the home screen open the answer sheet generator, pick the sheet type, choices and question count, then export the PDF and print it. You can also export it later from an exam.
2. **Create a subject and an exam.** Add a subject, tap **New exam**, then choose the same sheet type and question count.
3. **Set the answer key.** Open the exam, then **Manage answer keys**. Type it, paste it, or scan a filled-in sheet.
4. **Add your students.** Import an Excel or CSV file, or sync a Google Sheet, so scans match names.
5. **Scan.** Point the camera at each completed sheet, or import photos.
6. **Review.** Check anything flagged (blank ID, double marks, unflattened sheet), correct it, and verify.
7. **Analyse and share.** Open **Item analysis**, export the CSV, or email the results.

### Student list

Headers are case-insensitive. `Section` is optional.

```csv
StudentID,Name,Email,Section
10001,Ana Reyes,ana@example.com,Grade 10-A
10002,Ben Cruz,ben@example.com,Grade 10-A
```

`StudentID` may also be `RollID`, `RollNo` or `ID`. `Section` may also be `Class`, `ClassSection` or `Group`.

A student in several sections lists them in one cell, separated by `;` or `|`, for example `Newton; Einstein`.

**Excel and Google Sheets workbooks can have several tabs.** Every visible tab that has the required headers is read:

- A tab with a `Section` column uses it.
- When the workbook has several usable tabs, a tab without a `Section` column counts as a section named after the tab, so tabs named "Newton" and "Einstein" just work. A single tab, or a default name like "Sheet1", gives no section.
- A student on several tabs gets all of those sections.
- Tabs without the required headers (notes, instructions) are skipped and reported.

### Sync from a Google Sheet

On the student list choose **Sync now** and paste a link to your sheet. The app downloads the whole spreadsheet (every tab) as an `.xlsx` and imports it. Normal share links and "Publish to web" links both work, and any tab (`gid`) in the link is ignored. The sheet must be viewable by anyone with the link. There is no Google sign-in. You can turn on **Sync automatically when this list opens**, and **Disconnect** removes the saved link.

### Answer key formats

```
ABCDADADEDDAD          one letter per question
A B C D / A,B,C,D      one token per question; "AB" or "A/B" accepts either
1.A  2-B  3) C  4:D    numbered, any order
1.A 2pts  2.B 1.5 pts  numbered with points
```

### Item analysis

Item analysis uses verified scans only. For each question it shows how many learners chose each option, how many left it blank or marked more than one, and how many were correct.

| Measure | How it is read |
|---|---|
| Difficulty | Easy at 75% correct or more, Moderate from 25%, otherwise Difficult |
| Discrimination | Correct in the top 27% of learners minus correct in the bottom 27%, from -1 to 1. Shown once there are at least 4 learners |
| Mean Percentage Score | The average of every learner's percentage score |

With alternate keys, each set is analysed on its own.

### Email results

Results are sent over SMTP from your own mailbox (Gmail by default). With Gmail, use an **App Password**, not your account password. Set it up under **Settings → Email setup** and use **Send test** to check it. The password is stored encrypted with the Android Keystore.

## Build from source

Requirements: a recent Android Studio, the Android SDK, and a device or emulator with a camera for scanning.

```bash
git clone https://github.com/rietakamine/BallpensaExam.git
```

Open the folder in Android Studio, let Gradle sync, and run the `app` configuration. See `app/build.gradle.kts` for the exact SDK and dependency versions.

## Under the hood

- **Kotlin**, **Jetpack Compose** (Material 3), **Navigation Compose**
- **Room** for subjects, exams, keys, students, sections and scans, with migrations between versions
- **DataStore** for the mail and Google Sheet sync settings
- **CameraX** for capture and **OpenCV** for sheet detection, perspective correction, thin-plate-spline flattening and bubble reading
- **Android `PdfDocument`** draws the sheets as vector PDFs. The sheet layouts and the scanner read from the same template constants, so what prints is what gets scanned.
- **JavaMail** for SMTP email, **kotlin-csv** for CSV, and a small built-in reader and writer for `.xlsx`

Project layout:

```
omr/         scanner: detection, flattening, bubble reading
omr/template/  sheet specs: ZipGrade, EvalBee and the flexible BSE layout
sheet/       answer sheet layouts and PDF writer
domain/      scoring, answer keys, key parser, item analysis
data/        Room database, repositories, import/export, xlsx, Sheets link, settings
mail/        email composition and sending
ui/          Compose screens (home, subject, exam, keys, scanner, review, analysis, roster, send, settings)
```

## Privacy

Exam data, student rosters and scan images stay on your device. The app uses the network in two places, and only when you use them:

- **Email results** talks to the SMTP server you configure.
- **Google Sheet sync** downloads the sheet whose link you paste. Nothing is uploaded.

## Not affiliated

BallpensaExam is an independent project. It is **not affiliated with, endorsed by, or sponsored by ZipGrade or EvalBee**. Those names are used only to describe the answer sheet layouts the app is modelled on. All trademarks belong to their respective owners.

## License

Released under the [MIT License](LICENSE).
