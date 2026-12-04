SMART GEO-TAGGED LANDMARKS
CSE489 — Mobile Application Development
Lab Exam v5

1. PROJECT OVERVIEW

Smart Landmarks is a native Android application developed using Kotlin. The application communicates with the faculty-provided REST API to display, visit, create, delete and restore geographical landmarks in Bangladesh.

2. FEATURES IMPLEMENTED

- Dynamic landmark fetching and display
- Interactive OpenStreetMap integration
- Score-based marker colors
- Clickable landmark details
- Sorting by ascending and descending scores
- Minimum-score filtering, including negative scores
- GPS location retrieval
- Asynchronous landmark visits
- Visit history with timestamps and distances
- Landmark creation with multipart image upload
- Soft deletion and restoration
- Offline landmark caching
- Persistent offline visit queue
- Automatic synchronization upon reconnection
- Input validation and error handling
- Four-tab bottom navigation

3. TECHNOLOGIES USED

- Kotlin
- Android Studio
- XML and Android Views
- Material Components
- Retrofit
- OkHttp
- Gson
- Room Database
- WorkManager
- Kotlin Coroutines
- OpenStreetMap / osmdroid
- Glide
- Fused Location Provider
- Android Photo Picker

4. API USAGE

Base URL:
https://labs.anontech.info/cse489/exm3/api.php

Endpoints:
- GET: get_landmarks
- POST: visit_landmark
- GET: get_job_status
- POST: create_landmark
- POST: delete_landmark
- POST: restore_landmark

The student API key is provided through the key query parameter in API requests. It is entered during initial application setup and stored locally using SharedPreferences.

The application uses the faculty-provided backend exclusively.

5. OFFLINE STRATEGY

Room Database stores landmarks, visit records and locally deleted landmark information.

When internet connectivity is unavailable, previously fetched landmarks remain accessible. Visit requests are stored locally with a queued status.

WorkManager uses network connectivity constraints to process queued visits when internet connectivity returns. After receiving a job ID, it polls the job status endpoint until the result is available. Completed results are stored in Room and reflected in the activity screen.

Glide caches previously loaded images.

6. ARCHITECTURE USED

The application uses a repository-based layered architecture.

-