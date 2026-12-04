# BallpensaExam

**Grade multiple-choice exams with your phone camera.** BallpensaExam is an Android app that scans printed bubble answer sheets, grades them against your answer key, lets you review and fix the reads, and sends each student their result. It also generates the printable answer sheets, so you can run a whole exam without any other tool.

Everything runs on the device. No account, no server.

![Answer sheets BallpensaExam can generate and scan](docs/preview.png)

## Screens

<p align="center">
  <img src="docs/screens/home.png" width="22%" alt="Exam list with the answer sheet button in the top bar">
  <img src="docs/screens/new-exam.png" width="22%" alt="New exam form">
  <img src="docs/screens/exam.png" width="22%" alt="Exam screen with keys, scanning, review, email and export">
  <img src="docs/screens/make-sheet.png" width="22%" alt="Answer sheet generator with live preview">
</p>

*Illustrations of the app's screens: exam list, new exam, exam dashboard and the answer sheet generator.*

## Features

- **Answer sheet generator.** Export a print-ready A4 PDF in two layouts:
  - **Standard (ZipGrade)**: up to 50 questions, with a version strip.
  - **Compact (EvalBee)**: up to 60 questions on one page.
  - Both can use **A–C, A–D or A–E** choices, with a live preview before you export. The header area is left blank so you can add your own title, name and date fields or place the sheet inside your own template.
- **Camera scanning.** Detects the sheet, flattens the perspective, and reads the bubbles and the 5-digit student ID. Auto-capture fires once the sheet holds still.
- **Flexible answer keys.** Several keys per exam (matched to the sheet's version bubble), multiple accepted answers per question, and per-question points, including penalties for wrong answers and partial credit for attempting. Keys can be typed in many formats (`ABCDA...`, `1.A 2pts`, `A/B`) or scanned from a filled-in sheet.
- **Review screen.** See exactly what the scanner read, drawn over the sheet. Fix any answer by hand and the score updates.
- **Student roster.** Import students (and sections) from CSV, so scans are matched to names.
- **Results out.** Export a CSV for Excel or Sheets, or email every student their score, optionally with a breakdown and their marked sheet attached.

## Answer sheet options

| Sheet type | Questions | Choices | Extras |
|---|---|---|---|
| Standard (ZipGrade) | 1–50 | A–C, A–D, A–E | Version strip (A–E) for multi-key exams |
| Compact (EvalBee) | 1–60 | A–C, A–D, A–E | Fits more questions per page |

Both sheets include a 5-digit student ID grid. When you print, choose **100% / Actual size** and turn off any "fit to page" option, otherwise the scanner may not recognise the sheet.

Sheets with fewer choices simply leave the unused bubble positions unprinted, so one scanner layout handles all three variants.

## How to use it

1. **Make a sheet.** On the home screen tap the printer icon, pick the sheet type, choices and question count, then export the PDF and print it.
2. **Create an exam.** Tap **New exam**, choose the same sheet type and question count.
3. **Set the answer key.** Open the exam, then **Answer keys**. Type it, or scan a filled-in sheet.
4. **Scan.** Point the camera at each completed sheet.
5. **Review.** Check anything flagged (blank ID, double marks, unflattened sheet) and correct it.
6. **Share.** Export the CSV or email the results.

### Student CSV

Headers are case-insensitive. `Section` is optional.

```csv
StudentID,Name,Email,Section
10001,Ana Reyes,ana@example.com,Grade 10-A
10002,Ben Cruz,ben@example.com,Grade 10-A
```

`StudentID` may also be `RollID`, `RollNo` or `ID`. `Section` may also be `Class`, `ClassSection` or `Group`.

### Answer key formats

```
ABCDADADEDDAD          one letter per question
A B C D / A,B,C,D      one token per question; "AB" or "A/B" accepts either
1.A  2-B  3) C  4:D    numbered, any order
1.A 2pts  2.B 1.5 pts  numbered with points
```

### Email results

Results are sent over SMTP from your own mailbox (Gmail by default). With Gmail, use an **App Password**, not your account password. The password is stored encrypted with the Android Keystore.

## Build from source

Requirements: a recent Android Studio, the Android SDK, and a device or emulator with a camera for scanning.

```bash
git clone https://github.com/<your-username>/BallpensaExam.git
```

Open the folder in Android Studio, let Gradle sync, and run the `app` configuration. See `app/build.gradle.kts` for the exact SDK and dependency versions.

## Under the hood

- **Kotlin**, **Jetpack Compose** (Material 3), **Navigation Compose**
- **Room** for exams, keys, students and scans
- **CameraX** for capture and **OpenCV** for sheet detection, perspective correction, thin-plate-spline flattening and bubble reading
- **Android `PdfDocument`** draws the sheets as vector PDFs. The sheet layouts and the scanner read from the same template constants, so what prints is what gets scanned.
- **JavaMail** for SMTP email, **kotlin-csv** for CSV import

Project layout:

```
omr/         scanner: detection, flattening, bubble reading, template specs
sheet/       answer sheet layouts and PDF writer
domain/      scoring, answer keys, key parser
data/        Room database, repositories, CSV import/export, mail settings
mail/        email composition and sending
ui/          Compose screens (home, exam, keys, scanner, review, roster, sheet generator)
```

## Privacy

Exam data, student rosters and scan images stay on your device. The only network use is the email feature, which talks to the SMTP server you configure.

## Not affiliated

BallpensaExam is an independent project. It is **not affiliated with, endorsed by, or sponsored by ZipGrade or EvalBee**. Those names are used only to describe the answer sheet layouts the app is modelled on. All trademarks belong to their respective owners.

## License

Released under the [MIT License](LICENSE).
