# Verification checklist

## Run on your machine
- [ ] Run setup.bat, open root in Android Studio and sync Gradle.
- [ ] `gradlew.bat :app:assembleDebug` succeeds.
- [ ] `gradlew.bat :app:testDebugUnitTest` succeeds.
- [ ] Install on a Google APIs emulator or phone with Google Play services.
- [ ] Enter your own faculty key; real active landmarks appear after refresh.
- [ ] Map is centered on Bangladesh. Markers match API coordinates and scores.
- [ ] Open a marker, verify title, image, score, and visit option.
- [ ] Sort descending/ascending and filter minimum score. Empty results safe.
- [ ] Grant location permission and simulate or obtain current coordinates.
- [ ] Visit online; see queued, pending and completed, with returned distance in meters/km.
- [ ] While pending, close/reopen normally. Verify job completes, no extra visit normally.
- [ ] Verify server score/visit count refresh after completion.
- [ ] Add landmark using GPS and JPEG/PNG/WebP <= 2 MB. Validate bad coordinate and large-image error.
- [ ] Soft delete only your test landmark; it disappears from map and list.
- [ ] Restore from local trash and confirm it reappears. Test restore by known deleted ID if needed.
- [ ] Fetch while online. Browse list/images, then disable internet but leave GPS enabled.
- [ ] Close/reopen; cached list remains. Previously downloaded images/tiles are best-effort.
- [ ] Submit offline visit. It stays queued. Reconnect and verify done/history/updated score.
- [ ] Deny location; error is shown and no invalid visit is created.
- [ ] Turn off internet and try refresh/create; error shown without losing local data.
- [ ] On a separate clean test installation, use invalid key; verify 403 handling.
- [ ] Check private Git repo, invite instructor, update Ai_usage.txt honestly, submit once.

Use your own key only. Do not repeatedly create/delete instructor-provided records.

## Delivery-side checks
See CHECK_RESULTS.txt. No Android SDK/Gradle distribution or live key was available
in the source-generation environment. Android integration and device tests remain
unverified until you run the checklist above.
