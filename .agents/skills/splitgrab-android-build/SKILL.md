---
name: splitgrab-android-build
description: >-
  Run JVM unit tests and build debug or signed arm64-v8a Release APKs for the
  SplitGrab Android project on this Mac using the local JBR 21 and Gradle 8.9
  toolchain. Use when compiling, running tests, verifying R8 shrinking, or
  generating an installable APK for SplitGrab.
---

# SplitGrab Android Build & Test Runbook

## Environment Constraints
- Default Android Studio JBR is JVM 25, which is **incompatible with Gradle 8.9** (max JVM 22). Always set:
  `JAVA_HOME=/Users/ferdian/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home`
- Gradle 8.9 binary path:
  `/Users/ferdian/.gradle/wrapper/dists/gradle-8.9-bin/90cnw93cvbtalezasaz0blq0a/gradle-8.9/bin/gradle`
- Gradle requires access to `~/.gradle` outside the workspace sandbox (`libnative-platform.dylib` fails when sandboxed). Retry with `BypassSandbox: true` using the identical `toolSummary` if the sandboxed run fails.
- Release signing reads gitignored `keystore.properties` pointing to `keystore/splitgrab-release.jks`. Never commit `keystore/` or `keystore.properties`.

## Steps

### 1. Run Unit Tests & Build Signed Release APK (Recommended for Phone Delivery)
```bash
JAVA_HOME=/Users/ferdian/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home \
  /Users/ferdian/.gradle/wrapper/dists/gradle-8.9-bin/90cnw93cvbtalezasaz0blq0a/gradle-8.9/bin/gradle \
  testDebugUnitTest assembleRelease --no-daemon
```
*(Use `assembleDebug` instead of `assembleRelease` only when debugging on an x86/x86_64 emulator.)*

### 2. Verify Test Results & APK Output (Sandboxed)
```bash
ls -lh app/build/outputs/apk/release/app-release.apk
grep -h "testsuite " app/build/test-results/testDebugUnitTest/TEST-*.xml
```
Confirm:
- Every testsuite reports `failures="0" errors="0"`.
- `app/build/outputs/apk/release/app-release.apk` is ~14–16 MB (`arm64-v8a`, single R8-shrunk `classes.dex`).

### 3. Optional USB Install to Connected Phone
```bash
~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/release/app-release.apk
```
