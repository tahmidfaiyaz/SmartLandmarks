# Explain the app in your viva

## 1. Overall flow
The app is a client, not a backend. Retrofit calls the instructor's PHP API. Room stores data on the phone. The activity observes Room Flows, so refreshing a landmark or completing a visit changes the UI without separate data copies. WorkManager processes visits even when the activity is closed (subject to Android scheduling/force-stop behavior).

## 2. File map
| File | Responsibility |
|---|---|
| `LandmarkApp.kt` | Application-wide database/repository and map cache configuration |
| `data/Models.kt` | API DTOs, JSON field annotations, database entities and request/response data classes |
| `data/LandmarkApi.kt` | Six Retrofit endpoint definitions, JSON converter, HTTP timeouts |
| `data/LocalDatabase.kt` | Room entities' DAO methods, Flow queries, database initialization |
| `data/LandmarkRepository.kt` | Cache refresh, mutations, key persistence, transactional database updates |
| `worker/VisitWorker.kt` | Durable visit submission, polling, retry/backoff, result storage |
| `ui/MainActivity.kt` | XML shell, tab views, permission/photo picker, user actions, status messages |
| `ui/Presentation.kt` | Sorting, filtering, score colors, coordinate and distance formatting |
| `res/layout/activity_main.xml` | Header, content container and bottom navigation |
| `AndroidManifest.xml` | App entry, permissions, application class, HTTPS-only |

## 3. Important questions
**What is Retrofit?** A type-safe HTTP client. `@GET` and `@POST` define endpoints. `@Query("key")` attaches the student key. Gson converts JSON into Kotlin DTOs. `@Body` is JSON, `@Multipart` uses named text/file parts and `@FormUrlEncoded` uses form fields. The action remains a URL query.

**Why Room?** It wraps SQLite with entities and DAOs. A Flow emits when rows change. `withTransaction` ensures the list cannot briefly become empty halfway through replacement. Failed API calls do not clear the database. The app uses three tables: active landmarks, trash IDs, visits (both history and queue).

**Explain a successful visit.** Tap Visit -> request permission and current GPS -> insert Visit row (`queued`) -> schedule unique constrained worker -> POST JSON -> persist job ID, mark `pending` -> GET status repeatedly -> when `done`, persist server distance and refresh server scores -> UI observes result. No score/distance algorithm is run locally. The timestamp is the original request time.

**Explain an offline visit.** The app still stores the request in Room; it does not make a network call until WorkManager's network constraint is met. The same worker handles both online and offline cases. The original coordinates are preserved even if the user moves before reconnection.

**Why not a Thread/timer?** A thread is tied to process lifetime. WorkManager persists scheduled work, applies constraints and backs off on transient failures. The short coroutine delay inside the worker is non-blocking, and polling returns retry after a bounded window. A saved job ID means later polls don't POST again under normal conditions.

**What is the limitation of exactly-once submission?** If server receives the POST but connection breaks before the response is received, there is no documented API idempotency token. A retry can submit another visit. We cannot prove exactly-once delivery without server cooperation.

**Why store trash?** get_landmarks returns only active landmarks. The local trash table remembers IDs/names deleted by this installation. Restoration can also be done by known ID. After a successful API refresh, active IDs are removed from the trash table.

**How does the map color work?** Compute min/max from the current list. Divide its score range into thirds (red, amber, green). Equal scores are amber. This only visualizes scores and does not change server calculation.

**How are images handled?** Photo Picker returns URI. Read the file on Dispatchers.IO, cap size, validate MIME and send a multipart image part. Server paths are resolved under the provided base URL. Glide caches downloaded originals. The map uses OpenStreetMap tiles and retains previously loaded tiles best-effort.

**Why no Firebase?** The exam supplies the only permitted backend. Room is on-device storage, not another server.

**What happens on invalid key?** Retrofit throws HttpException 403; the app shows an error. A worker treats it as terminal, not a network retry. To change the key, clear app data and enter the correct one; this resets local records.

**What are coroutines?** Retrofit suspend functions avoid blocking the UI; the activity uses lifecycleScope, the worker uses CoroutineWorker. `repeatOnLifecycle` collects Flows only when the screen is started.

**What is MVVM here?** This implementation is repository-based rather than full MVVM: it deliberately uses Activity lifecycle state instead of a separate ViewModel to limit complexity. Room is the source of truth, and the worker writes to the same database.

## 4. Demonstration order
1. Open map and click a marker. Explain color range and server score.
2. Open Landmarks. Sort both ways, set minimum score, view image/details.
3. Visit one landmark. Show Activity queued/pending/done and server distance.
4. Add a new test landmark using GPS and photo. Delete and restore that test item.
5. Switch off internet, leave GPS enabled; reopen and show cached landmarks.
6. Visit offline, reopen Activity, turn internet back on, observe synchronization.
7. Show Room entities, Retrofit interface, and WorkManager worker in Android Studio.
8. Explain limitations honestly, particularly offline tile/image cache and retry ambiguity.
