# SchedGuard: Offline Class Schedule Manager

A Java Swing desktop application that helps college students manage their weekly class schedules and automatically detects time conflicts between classes. The application runs completely offline: all data is stored locally on the user's computer, and no internet connection is required for any core feature.

This project was developed for the Data Structures and Algorithms course.

## Features

- **Account registration and login** – passwords are hashed with SHA-256 and never stored as plaintext; each account keeps its own schedule
- **Weekly time-grid calendar** – classes are drawn as colored blocks on a real time grid, and overlapping classes are displayed side by side
- **Add, edit, and delete classes** – with input validation (subject code format, end time after start time) and confirmation dialogs
- **Automatic conflict detection** – when a new or edited class overlaps an existing class on the same day, the application identifies the conflicting class and warns the user before saving
- **Search** – find classes by subject code, subject name, day, room, or instructor
- **Reports** – per-day class counts and distinct subject counts, shown as a bar chart
- **CSV export** – export the schedule for use in spreadsheets
- **Local persistence** – schedules are saved to files under `.student-scheduler` in the user's home folder; damaged records are skipped safely instead of crashing

## Requirements

- Java Development Kit (JDK) 8 or later
- A desktop environment (the application uses Swing and AWT)

## How to Compile and Run

From the root folder of this repository:

```bash
javac com/schedguard/SchedGuardApp.java
java com.schedguard.SchedGuardApp
