============================================================
             CSE489 - SMART GEO-TAGGED LANDMARKS
                       LAB EXAM V5
============================================================
Student: Tahmid Faiyaz
Course: CSE489 - Mobile Application Development
Project: SmartLandmarks
Date: 4 December 2026

1. PROJECT OVERVIEW

SmartLandmarks is a native Android application for exploring, visiting
and managing geographical landmarks in Bangladesh. It uses the faculty-
provided REST API for landmark information, management and visit scores.
No custom backend or Firebase service is used.

2. FEATURES IMPLEMENTED

- Four bottom navigation tabs: Map, Landmarks, Activity and Add/View.
- Interactive Bangladesh-centered OpenStreetMap with score-based markers.
- Landmark details containing title, image, score, coordinates, visit
  count and average distance.
- Landmark list with ascending/descending sorting and minimum-score
  filtering, including negative scores.
- GPS location retrieval and automatic coordinate entry.
- Asynchronous visit submission and background job-status polling.
- Visit history with landmark name, timestamp, status and distance.
- Landmark creation with optional JPEG, PNG or WebP image (up to 2 MB).
- Soft deletion, local deleted-landmark list and restoration by ID.
- Offline landmark caching, persistent visit queue and automatic sync.
- Input validation, null-safe data handling and error messages.

3. TECHNOLOGIES USED

Kotlin, Android Studio, Android Views/XML, Material Components, Retrofit,
OkHttp, Gson, Room, WorkManager, Kotlin Coroutines, osmdroid/OpenStreetMap,
Glide, Fused Location Provider and Android Photo Picker.
Postman was used for direct API troubleshooting.

4. API USAGE

Endpoint: https://labs.anontech.info/cse489/exm3/api.php
Every request includes an action and the assigned student key as query
parameters. The key is entered in the app and stored locally in private
SharedPreferences. It is not hardcoded into the project.

GET  get_landmarks    : Fetch active landmarks and server-computed scores.
POST visit_landmark   : JSON containing landmark_id, user_lat, user_lon.
                        Returns a job_id and pending status.
GET  get_job_status   : Query job_id until done (distance in meters) or
                        failed. Pending jobs are not treated as completed.
POST create_landmark  : Multipart form-data: title, lat, lon, optional image.
POST delete_landmark  : Form URL-encoded id; hides the landmark.
POST restore_landmark : Form URL-encoded id; restores the landmark.

Relative image paths are resolved against the faculty server base URL.
Scores are calculated by the faculty backend, not by the Android app.

5. OFFLINE STRATEGY

Room stores active landmarks, visit records and locally recorded deletions.
A successful refresh replaces the landmark cache transactionally; a failed
refresh preserves it. The UI observes changes in Room through Kotlin Flow.
Glide caches downloaded images and osmdroid caches viewed map tiles.

Each visit is saved locally with its original GPS coordinates and timestamp
before a unique WorkManager job is scheduled. The worker requires network
connectivity, submits unsent visits and persists the returned job ID. It
polls existing jobs rather than resubmitting them, retries transient failures
with backoff, saves completed distances and refreshes landmark data.
Unfinished visits are rescheduled on normal app launch. The activity screen
reflects queued, pending, completed and failed states.

6. ARCHITECTURE USED

Repository-based layered architecture (not full MVVM):
- MainActivity.kt: navigation, UI, GPS, image selection and user actions.
- Presentation.kt: filtering, score bands, coordinate validation, formatting.
- LandmarkApp.kt: application initialization and map configuration.
- LandmarkApi.kt: Retrofit endpoint definitions and OkHttp client.
- LandmarkRepository.kt: API operations and local data coordination.
- Models.kt: API data models and Room entities.
- LocalDatabase.kt: Room database and DAO interfaces.
- VisitWorker.kt: persistent asynchronous visits and offline synchronization.

Room serves as the local source of truth for the UI.

7. CHALLENGES FACED AND SOLUTIONS

- Gradle 8.9 was incompatible with JVM 25; Gradle was configured to use
  JVM 21 in Android Studio.
- OpenStreetMap returned blocked tiles; the map tile source and meaningful
  User-Agent configuration were updated. Map loading was verified on a phone.
- Some API records had null titles; nullable DTO fields and safe fallback
  values were introduced without changing the Room entity schema.
- Android landmark creation returned HTTP 403. Postman successfully created
  landmarks with and without images. The Android multipart request was
  rebuilt using MultipartBody.Builder, after which creation with images
  worked on the physical device. HTTP error reporting was also improved.
- Intermittent connectivity was handled using cached data, error dialogs
  and persistent background work.

8. TESTING

Manual testing was performed using Android Studio, an emulator, a physical
Android device and Postman. The following were reported working during
final device testing:
- API synchronization, maps, marker details, landmark list and filters.
- GPS, online visits, job completion and visit history.
- Creation with images, soft deletion and restoration.
- Offline caching, queued visits, restart persistence and automatic sync.
- Empty title and invalid-coordinate validation.

The original generated project also included presentation-logic tests.
A complete automated Android test suite has not been run or verified.

9. KNOWN LIMITATIONS

- Live operations depend on faculty API availability. Creation, deletion
  and restoration require an internet connection.
- Uncached images and map tiles may not be available offline.
- The server does not expose a deleted-landmarks listing; the app tracks
  its own deletions and supports restoration by known ID.
- The API does not document idempotency keys. If a visit POST succeeds
  but its response is lost before the job ID is saved, a retry could
  create a duplicate server visit.
- Android force-stop may suspend scheduled work until the app is reopened.
- Landmark scores and source images are supplied by the backend.

10. HOW TO RUN

1. Open the project root (SmartLandmarks) in Android Studio.
2. Use Android SDK Platform 35 and a compatible Gradle JVM (JVM 21).
3. If Gradle wrapper files are missing, run setup.bat on Windows to
   generate them. Internet access is required for initial setup.
4. Complete Gradle sync and connect an Android API 26+ device or a
   Google APIs/Google Play emulator.
5. Run the app, enter the assigned student API key and grant location
   permission when required. Enable device location services.
6. Use Refresh to synchronize landmarks and the four tabs to test features.