# AppIndexBackup

Android app for backing up an inventory of installed applications.

## Scope

- Stores application metadata and icons only.
- Does not back up APK files.
- Uses package name as the unique application key.
- Supports importing and exporting LibChecker-compatible `.lcapps` archives.
- Includes periodic and on-open inventory scans.

## Build

The GitHub Actions workflow builds a debug APK when the project archive is present at the repository root.

Upload the supplied `AppIndexBackup-MVP.zip` file to the root of this repository using **Add file → Upload files**. Keep the filename unchanged. The workflow will then extract the project, build it with JDK 17 and Gradle 8.9, and publish the APK as an Actions artifact.

## Current status

This is an MVP preparation snapshot. It has not yet been verified by a successful Android Gradle build or device installation. The first GitHub Actions run is the next validation step.
