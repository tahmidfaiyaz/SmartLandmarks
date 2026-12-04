
package com.example.smartlandmarks.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.example.smartlandmarks.LandmarkApp
import com.example.smartlandmarks.R
import com.example.smartlandmarks.data.*
import com.example.smartlandmarks.worker.VisitWorker
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.collect
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.ByteArrayOutputStream
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val repo by lazy {
        (application as LandmarkApp).repository
    }

    private lateinit var host: FrameLayout
    private lateinit var nav: BottomNavigationView
    private lateinit var status: TextView
    private lateinit var refreshButton: MaterialButton

    private var activeTab = R.id.nav_map
    private var landmarks = emptyList<Landmark>()
    private var visits = emptyList<Visit>()
    private var trash = emptyList<DeletedLandmark>()

    private var map: MapView? = null
    private var listBody: LinearLayout? = null
    private var historyBody: LinearLayout? = null
    private var manageBody: LinearLayout? = null
    private var mapCount: TextView? = null

    private var minScoreText = ""
    private var descending = true

    private var draftTitle = ""
    private var draftLat = ""
    private var draftLon = ""

    private var selectedImage: Uri? = null
    private var preview: ImageView? = null
    private var imageLabel: TextView? = null
    private var latInput: EditText? = null
    private var lonInput: EditText? = null
    private var titleInput: EditText? = null

    private var requestingLocation = false
    private var locationAction: ((Double, Double) -> Unit)? = null
    private var activityLoaded = false

    private val prefetchedImages = mutableSetOf<String>()

    private var refreshJob: Job? = null
    private var mutationInProgress = false

    private val ink = Color.rgb(24, 59, 53)
    private val muted = Color.rgb(77, 100, 94)
    private val teal = Color.rgb(23, 107, 98)

    private val colors = intArrayOf(
        Color.rgb(191, 66, 61),
        Color.rgb(191, 122, 30),
        Color.rgb(34, 137, 83)
    )

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasLocation()) {
            fetchLocation()
        } else {
            requestingLocation = false
            locationAction = null

            showError(
                "Location permission is required to use GPS. " +
                        "You can enable it in Settings."
            )
        }
    }

    private val picker = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->

        if (uri != null) {
            selectedImage = uri

            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }

            renderImage()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        host = findViewById(R.id.content)
        nav = findViewById(R.id.bottom_nav)
        status = findViewById(R.id.status_text)
        refreshButton = findViewById(R.id.refresh_button)

        activeTab = savedInstanceState
            ?.getInt("tab", R.id.nav_map) ?: R.id.nav_map

        draftTitle = savedInstanceState
            ?.getString("title").orEmpty()

        draftLat = savedInstanceState
            ?.getString("lat").orEmpty()

        draftLon = savedInstanceState
            ?.getString("lon").orEmpty()

        selectedImage = savedInstanceState
            ?.getString("image")?.let(Uri::parse)

        minScoreText = savedInstanceState
            ?.getString("filter").orEmpty()

        descending = savedInstanceState
            ?.getBoolean("descending", true) ?: true

        nav.selectedItemId = activeTab

        nav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }

        refreshButton.setOnClickListener {
            if (repo.key.isBlank()) {
                askKey()
            } else {
                refresh()
            }
        }

        showTab(activeTab)

        lifecycleScope.launch {

            repeatOnLifecycle(Lifecycle.State.STARTED) {

                launch {
                    repo.landmarks.collect {
                        landmarks = it

                        updateMap()
                        renderList()
                        renderManage()
                        prefetchImages()
                    }
                }

                launch {
                    repo.trash.collect {
                        trash = it
                        renderManage()
                    }
                }

                launch {
                    repo.visits.collect { new ->

                        if (activityLoaded) {

                            val old = visits.associateBy {
                                it.localId
                            }

                            new.forEach { v ->

                                if (
                                    old[v.localId]?.status in
                                    listOf("queued", "pending") &&
                                    v.status == "done"
                                ) {
                                    message(
                                        "Visit complete: ${v.landmarkName} · " +
                                                "${v.distance?.let(Presentation::distance) ?: "—"}"
                                    )
                                }

                                if (
                                    old[v.localId]?.status in
                                    listOf("queued", "pending") &&
                                    v.status == "failed"
                                ) {
                                    message(
                                        "Visit failed: ${v.error ?: v.landmarkName}"
                                    )
                                }
                            }
                        }

                        visits = new
                        activityLoaded = true
                        renderHistory()
                    }
                }
            }
        }

        if (repo.key.isBlank()) {
            askKey()
        } else {
            startWithKey()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {

        outState.putInt("tab", activeTab)
        outState.putString("title", draftTitle)
        outState.putString("lat", draftLat)
        outState.putString("lon", draftLon)
        outState.putString("image", selectedImage?.toString())
        outState.putString("filter", minScoreText)
        outState.putBoolean("descending", descending)

        super.onSaveInstanceState(outState)
    }

    private fun startWithKey() {

        lifecycleScope.launch {
            repo.db.visits().unfinished().forEach {
                VisitWorker.schedule(this@MainActivity, it)
            }
        }

        refresh()
    }

    // API KEY MANAGEMENT

    private fun askKey() {

        if (!repo.key.isBlank()) return

        val input = edit(
            "Student API key",
            "",
            InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD
        )

        val body = column().apply {
            setPadding(dp(20), dp(8), dp(20), dp(8))
            addView(input)
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Connect your account")
            .setMessage(
                "Enter the unique key issued by your instructor. " +
                        "It is stored on this device only."
            )
            .setView(body)
            .setNegativeButton("Later", null)
            .setPositiveButton("Connect", null)
            .create()

        dialog.setOnShowListener {

            dialog.getButton(
                android.app.AlertDialog.BUTTON_POSITIVE
            ).setOnClickListener {

                val key = input.text.toString().trim()

                if (key.isBlank()) {
                    input.error = "Required"
                    return@setOnClickListener
                }

                try {

                    repo.saveKey(key)
                    dialog.dismiss()
                    startWithKey()

                } catch (e: Exception) {
                    input.error = errorMessage(e)
                }
            }
        }

        dialog.show()
    }

    // REFRESH LANDMARKS

    private fun refresh() {

        if (
            refreshJob?.isActive == true ||
            repo.key.isBlank()
        ) return

        refreshJob = lifecycleScope.launch {

            status.text = "Syncing landmarks…"
            refreshButton.isEnabled = false

            try {

                repo.refresh()
                status.text = "Landmarks synchronized"
                prefetchImages(force = true)

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {

                status.text =
                    if (
                        e is retrofit2.HttpException &&
                        e.code() == 403
                    ) {
                        "Invalid API key"
                    } else {
                        "Using cached data • refresh to retry"
                    }

                showError(errorMessage(e))

            } finally {
                refreshButton.isEnabled = true
            }
        }
    }

    // BOTTOM NAVIGATION

    private fun showTab(tab: Int) {

        disposeMap()

        host.removeAllViews()

        listBody = null
        historyBody = null
        manageBody = null

        preview = null
        imageLabel = null
        latInput = null
        lonInput = null
        titleInput = null

        activeTab = tab

        when (tab) {

            R.id.nav_map -> buildMap()

            R.id.nav_landmarks -> buildList()

            R.id.nav_activity -> buildHistory()

            R.id.nav_add -> buildAdd()
        }
    }

    // REUSABLE UI COMPONENTS

    private fun dp(n: Int) =
        (n * resources.displayMetrics.density).toInt()

    private fun column() =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

    private fun row() =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun rounded(
        fill: Int,
        radius: Int = 14
    ) = GradientDrawable().apply {

        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }

    private fun text(
        value: String,
        size: Int = 14,
        bold: Boolean = false,
        color: Int = ink
    ) = TextView(this).apply {

        this.text = value
        textSize = size.toFloat()

        setTextColor(color)

        if (bold) {
            setTypeface(
                typeface,
                android.graphics.Typeface.BOLD
            )
        }
    }

    private fun button(
        label: String,
        action: () -> Unit
    ) = MaterialButton(this).apply {

        text = label
        isAllCaps = false

        setOnClickListener {
            action()
        }
    }

    private fun edit(
        hint: String,
        value: String,
        kind: Int = InputType.TYPE_CLASS_TEXT
    ) = EditText(this).apply {

        this.hint = hint
        inputType = kind

        setText(value)
        setSingleLine(true)

        textSize = 15f
    }

    private fun card() = column().apply {

        background = rounded(Color.WHITE)

        setPadding(
            dp(14),
            dp(12),
            dp(14),
            dp(12)
        )

        layoutParams =
            LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(10)
            }
    }

    private fun gap(
        parent: LinearLayout,
        size: Int = 8
    ) {
        parent.addView(
            View(this),
            LinearLayout.LayoutParams(1, dp(size))
        )
    }

    private fun scrollPage(): LinearLayout {

        val page = column().apply {
            setPadding(
                dp(16),
                dp(10),
                dp(16),
                dp(18)
            )
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        }

        host.addView(
            scroll,
            FrameLayout.LayoutParams(-1, -1)
        )

        return page
    }

    private fun message(s: String) {

        Snackbar.make(
            host,
            s,
            Snackbar.LENGTH_LONG
        ).show()
    }

    private fun showError(s: String) {

        if (!isFinishing && !isDestroyed) {

            MaterialAlertDialogBuilder(this)
                .setTitle("Unable to complete action")
                .setMessage(s)
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun fmt(score: Double) =
        String.format(Locale.US, "%.2f", score)

    // IMAGE LOADING AND CACHING

    private fun imageUrl(path: String) =
        if (path.startsWith("https://")) {
            path
        } else {
            BASE_URL + path.trimStart('/')
        }

    private fun prefetchImages(
        force: Boolean = false
    ) {

        if (force) {
            prefetchedImages.clear()
        }

        landmarks
            .map { it.image }
            .filter { it.isNotBlank() }
            .distinct()
            .forEach { path ->

                if (prefetchedImages.add(path)) {

                    Glide.with(this)
                        .downloadOnly()
                        .load(imageUrl(path))
                        .preload()
                }
            }
    }

    private fun imageView(
        path: String,
        height: Int = 100
    ): ImageView = ImageView(this).apply {

        layoutParams = LinearLayout.LayoutParams(
            -1,
            dp(height)
        )

        scaleType = ImageView.ScaleType.CENTER_CROP

        background = rounded(
            Color.rgb(224, 235, 231)
        )

        contentDescription = "Landmark image"

        if (path.isNotBlank()) {

            Glide.with(this@MainActivity)
                .load(imageUrl(path))
                .diskCacheStrategy(DiskCacheStrategy.DATA)
                .placeholder(R.drawable.ic_pin)
                .error(R.drawable.ic_pin)
                .into(this)

        } else {
            setImageResource(R.drawable.ic_pin)
        }
    }

    // MAP SCREEN
    // UPDATED OPENSTREETMAP TILE CONFIGURATION

    private fun buildMap() {

        val page = column().apply {
            setPadding(dp(12), dp(6), dp(12), dp(8))
        }

        page.addView(
            text("Explore Bangladesh", 20, true)
        )

        mapCount = text(
            "${landmarks.size} landmarks",
            13,
            color = muted
        ).also {
            page.addView(it)
        }

        val legend = row()

        listOf(
            "● Low",
            "● Medium",
            "● High"
        ).forEachIndexed { i, value ->

            legend.addView(
                text(value, 13, true, colors[i]),
                LinearLayout.LayoutParams(
                    0,
                    dp(30),
                    1f
                )
            )
        }

        page.addView(legend)

        val m = MapView(this).apply {

            setTileSource(
                XYTileSource(
                    "OSM",
                    0,
                    19,
                    256,
                    ".png",
                    arrayOf(
                        "https://tile.openstreetmap.org/"
                    ),
                    "© OpenStreetMap contributors",
                    TileSourcePolicy(
                        2,
                        TileSourcePolicy.FLAG_NO_BULK or
                                TileSourcePolicy.FLAG_NO_PREVENTIVE or
                                TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
                    )
                )
            )

            setMultiTouchControls(true)

            controller.setZoom(7.0)

            controller.setCenter(
                GeoPoint(23.6850, 90.3563)
            )
        }

        map = m

        page.addView(
            m,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        page.addView(
            text(
                "Tap a marker for details and GPS visit. " +
                        "© OpenStreetMap contributors",
                11,
                color = muted
            )
        )

        host.addView(
            page,
            FrameLayout.LayoutParams(-1, -1)
        )

        if (
            lifecycle.currentState.isAtLeast(
                Lifecycle.State.RESUMED
            )
        ) {
            m.onResume()
        }

        updateMap()
    }

    private fun updateMap() {

        val m = map ?: return

        m.overlays.clear()

        val min = landmarks.minOfOrNull {
            it.score
        } ?: 0.0

        val max = landmarks.maxOfOrNull {
            it.score
        } ?: 0.0

        landmarks.filter {
            Presentation.validCoordinates(it.lat, it.lon)
        }.forEach { item ->

            val marker = Marker(m)

            marker.position = GeoPoint(
                item.lat,
                item.lon
            )

            marker.title = item.title

            marker.snippet = "Score: ${fmt(item.score)}"

            marker.setAnchor(
                Marker.ANCHOR_CENTER,
                Marker.ANCHOR_BOTTOM
            )

            marker.icon = ContextCompat.getDrawable(
                this,
                R.drawable.ic_pin
            )?.mutate()?.apply {

                setTint(
                    colors[
                        Presentation.scoreBand(
                            item.score,
                            min,
                            max
                        )
                    ]
                )
            }

            marker.setOnMarkerClickListener { _, _ ->

                details(item)

                true
            }

            m.overlays.add(marker)
        }

        mapCount?.text =
            "${landmarks.size} active landmarks • colors relative to scores"

        m.invalidate()
    }

    private fun disposeMap() {

        map?.onPause()
        map?.onDetach()

        map = null
        mapCount = null
    }

    override fun onResume() {

        super.onResume()
        map?.onResume()
    }

    override fun onPause() {

        map?.onPause()
        super.onPause()
    }

    override fun onDestroy() {

        disposeMap()
        super.onDestroy()
    }

    // LANDMARK LIST SCREEN

    private fun buildList() {

        val page = scrollPage()

        page.addView(
            text("Landmarks", 22, true)
        )

        page.addView(
            text(
                "Filter by minimum score or sort by score.",
                13,
                color = muted
            )
        )

        val filters = card()

        gap(page)

        val min = edit(
            "Minimum score (optional)",
            minScoreText,
            InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    InputType.TYPE_NUMBER_FLAG_SIGNED
        )

        min.doAfterTextChanged {

            minScoreText = it.toString()

            min.error =
                if (
                    minScoreText.isNotBlank() &&
                    minScoreText.toDoubleOrNull()?.isFinite() != true
                ) {
                    "Enter a number"
                } else {
                    null
                }

            renderList()
        }

        filters.addView(min)

        val spinner = Spinner(this).apply {

            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "Score: highest first",
                    "Score: lowest first"
                )
            )

            setSelection(
                if (descending) 0 else 1
            )

            onItemSelectedListener =
                object : AdapterView.OnItemSelectedListener {

                    override fun onNothingSelected(
                        parent: AdapterView<*>?
                    ) {
                    }

                    override fun onItemSelected(
                        parent: AdapterView<*>?,
                        view: View?,
                        position: Int,
                        id: Long
                    ) {

                        descending = position == 0
                        renderList()
                    }
                }
        }

        filters.addView(spinner)

        page.addView(filters)

        listBody = column().also {
            page.addView(it)
        }

        renderList()
    }

    private fun renderList() {

        val body = listBody ?: return

        body.removeAllViews()

        val items = Presentation.filter(
            landmarks,
            minScoreText.toDoubleOrNull()?.takeIf {
                it.isFinite()
            },
            descending
        )

        body.addView(
            text(
                "${items.size} results",
                13,
                color = muted
            )
        )

        gap(body)

        if (items.isEmpty()) {

            body.addView(
                text(
                    "No matching landmarks. Refresh when online " +
                            "or change the filter.",
                    14,
                    color = muted
                )
            )
        }

        items.forEach { item ->

            val c = card()
            val r = row()

            val img = imageView(
                item.image,
                84
            )

            img.layoutParams =
                LinearLayout.LayoutParams(
                    dp(96),
                    dp(84)
                ).apply {
                    marginEnd = dp(12)
                }

            r.addView(img)

            val info = column()

            info.addView(
                text(item.title, 16, true)
            )

            info.addView(
                text(
                    "Score ${fmt(item.score)}",
                    15,
                    true,
                    teal
                )
            )

            info.addView(
                text(
                    "${item.visitCount} visits",
                    12,
                    color = muted
                )
            )

            r.addView(
                info,
                LinearLayout.LayoutParams(
                    0,
                    -2,
                    1f
                )
            )

            c.addView(r)

            c.addView(
                button("View / visit") {
                    details(item)
                }
            )

            body.addView(c)
        }
    }

    // LANDMARK DETAILS

    private fun details(item: Landmark) {

        val current = landmarks.find {
            it.id == item.id
        } ?: run {

            message("Landmark no longer available.")

            return
        }

        val body = column().apply {

            setPadding(
                dp(20),
                dp(4),
                dp(20),
                dp(10)
            )

            addView(
                imageView(current.image, 160)
            )

            gap(this)

            addView(
                text(
                    "Score: ${fmt(current.score)} • " +
                            "Visits: ${current.visitCount}",
                    16,
                    true
                )
            )

            addView(
                text(
                    "GPS: ${current.lat}, ${current.lon}",
                    13,
                    color = muted
                )
            )

            addView(
                text(
                    "Average distance: " +
                            "${current.avgDistance?.let(Presentation::distance) ?: "—"}",
                    13,
                    color = muted
                )
            )
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(current.title)
            .setView(body)
            .setNegativeButton("Close", null)
            .setPositiveButton("Visit") { _, _ ->

                visit(current)
            }
            .show()
    }

    // VISIT LANDMARK

    private fun visit(item: Landmark) {

        if (repo.key.isBlank()) {

            askKey()

            return
        }

        useLocation { lat, lon ->

            lifecycleScope.launch {

                try {

                    val id = repo.enqueue(
                        item,
                        lat,
                        lon
                    )

                    VisitWorker.schedule(
                        this@MainActivity,
                        id
                    )

                    message(
                        "Visit saved. WorkManager will process it when connected."
                    )

                    nav.selectedItemId =
                        R.id.nav_activity

                } catch (e: CancellationException) {
                    throw e

                } catch (e: Exception) {
                    showError(errorMessage(e))
                }
            }
        }
    }

    // GPS LOCATION

    private fun hasLocation() =

        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||

                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

    private fun useLocation(
        action: (Double, Double) -> Unit
    ) {

        if (requestingLocation) {

            message("Location request already running.")

            return
        }

        requestingLocation = true
        locationAction = action

        if (hasLocation()) {

            fetchLocation()

        } else {

            permissions.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchLocation() {

        lifecycleScope.launch {

            val token = CancellationTokenSource()

            try {

                message("Getting current location…")

                val priority =

                    if (
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {

                        Priority.PRIORITY_HIGH_ACCURACY

                    } else {

                        Priority.PRIORITY_BALANCED_POWER_ACCURACY
                    }

                val loc = withTimeoutOrNull(25_000) {

                    LocationServices
                        .getFusedLocationProviderClient(
                            this@MainActivity
                        )
                        .getCurrentLocation(
                            priority,
                            token.token
                        )
                        .await()
                }

                if (loc == null) {

                    showError(
                        "No current location available. " +
                                "Turn on location services and try again."
                    )

                } else {

                    locationAction?.invoke(
                        loc.latitude,
                        loc.longitude
                    )
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                showError(errorMessage(e))

            } finally {

                token.cancel()

                requestingLocation = false
                locationAction = null
            }
        }
    }

    // ACTIVITY / VISIT HISTORY SCREEN

    private fun buildHistory() {

        val page = scrollPage()

        page.addView(
            text("Visit activity", 22, true)
        )

        page.addView(
            text(
                "Local history • updates automatically as jobs complete.",
                13,
                color = muted
            )
        )

        gap(page)

        historyBody = column().also {
            page.addView(it)
        }

        renderHistory()
    }

    private fun renderHistory() {

        val body = historyBody ?: return

        body.removeAllViews()

        val pending = visits.count {
            it.status in listOf("queued", "pending")
        }

        body.addView(

            card().apply {

                addView(
                    text(
                        "${visits.count { it.status == "done" }} " +
                                "completed · $pending waiting",
                        16,
                        true,
                        teal
                    )
                )

                addView(
                    text(
                        "Queued visits sync when internet is available.",
                        13,
                        color = muted
                    )
                )
            }
        )

        if (visits.isEmpty()) {

            body.addView(
                text(
                    "No visits yet. Tap a landmark and choose Visit.",
                    14,
                    color = muted
                )
            )
        }

        visits.forEach { v ->

            val c = card()

            c.addView(
                text(v.landmarkName, 17, true)
            )

            c.addView(
                text(
                    DateFormat.getDateTimeInstance()
                        .format(Date(v.time)),
                    13,
                    color = muted
                )
            )

            val label = when (v.status) {

                "queued" ->
                    "Queued — waiting to send"

                "pending" ->
                    "Processing · job #${v.jobId}"

                "done" ->
                    "Completed · " +
                            "${v.distance?.let(Presentation::distance) ?: "—"}"

                else ->
                    "Failed · ${v.error ?: "Unknown error"}"
            }

            c.addView(
                text(
                    label,
                    14,
                    true,
                    when (v.status) {

                        "done" -> teal

                        "failed" -> colors[0]

                        else -> colors[1]
                    }
                )
            )

            body.addView(c)
        }
    }

    // ADD / VIEW SCREEN

    private fun buildAdd() {

        val page = scrollPage()

        page.addView(
            text("Add / manage", 22, true)
        )

        gap(page)

        val form = card()

        form.addView(
            text("New landmark", 18, true)
        )

        titleInput = edit(
            "Landmark title",
            draftTitle
        ).also {

            form.addView(it)

            it.doAfterTextChanged { t ->
                draftTitle = t.toString()
            }
        }

        val decimal =
            InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    InputType.TYPE_NUMBER_FLAG_SIGNED

        latInput = edit(
            "Latitude",
            draftLat,
            decimal
        ).also {

            form.addView(it)

            it.doAfterTextChanged { t ->
                draftLat = t.toString()
            }
        }

        lonInput = edit(
            "Longitude",
            draftLon,
            decimal
        ).also {

            form.addView(it)

            it.doAfterTextChanged { t ->
                draftLon = t.toString()
            }
        }

        form.addView(

            button("Use current GPS location") {

                useLocation { lat, lon ->

                    draftLat = lat.toString()
                    draftLon = lon.toString()

                    latInput?.setText(draftLat)
                    lonInput?.setText(draftLon)
                }
            }
        )

        preview = ImageView(this).apply {

            layoutParams =
                LinearLayout.LayoutParams(-1, dp(140))

            scaleType =
                ImageView.ScaleType.CENTER_CROP

            background = rounded(
                Color.rgb(224, 235, 231)
            )

            contentDescription =
                "Selected image preview"

        }.also {
            form.addView(it)
        }

        imageLabel = text(
            "Image optional • JPEG, PNG or WebP ≤ 2 MB",
            12,
            color = muted
        ).also {
            form.addView(it)
        }

        form.addView(

            button("Choose image") {

                picker.launch(
                    PickVisualMediaRequest(
                        ActivityResultContracts
                            .PickVisualMedia.ImageOnly
                    )
                )
            }
        )

        form.addView(

            button("Remove image") {

                selectedImage = null
                renderImage()
            }
        )

        form.addView(

            button("Create landmark") {

                createLandmark()
            }
        )

        page.addView(form)

        renderImage()

        manageBody = column().also {
            page.addView(it)
        }

        renderManage()
    }

    private fun renderImage() {

        val img = preview ?: return
        val uri = selectedImage

        if (uri != null) {

            Glide.with(this)
                .load(uri)
                .into(img)

            imageLabel?.text =
                "Image selected • maximum 2 MB"

        } else {

            Glide.with(this).clear(img)

            img.setImageResource(R.drawable.ic_pin)

            imageLabel?.text =
                "Image optional • JPEG, PNG or WebP ≤ 2 MB"
        }
    }

    // MULTIPART IMAGE UPLOAD

    private suspend fun imagePart(
        uri: Uri?
    ): MultipartBody.Part? = withContext(Dispatchers.IO) {

        if (uri == null) {
            return@withContext null
        }

        val type = contentResolver
            .getType(uri)
            ?.lowercase(Locale.US)
            ?: error("Unknown image type.")

        val ext = when (type) {

            "image/jpeg" -> "jpg"

            "image/png" -> "png"

            "image/webp" -> "webp"

            else -> error(
                "Choose a JPEG, PNG or WebP image."
            )
        }

        val stream =
            contentResolver.openInputStream(uri)
                ?: error("Cannot read selected image.")

        val data = stream.use { input ->

            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()

            while (true) {

                val count = input.read(buffer)

                if (count == -1) break

                if (
                    output.size() + count > 2_000_000
                ) {
                    error(
                        "Image exceeds 2 MB. Choose a smaller file."
                    )
                }

                output.write(
                    buffer,
                    0,
                    count
                )
            }

            output.toByteArray()
        }

        require(data.isNotEmpty()) {
            "Image is empty."
        }

        MultipartBody.Part.createFormData(
            "image",
            "landmark.$ext",
            data.toRequestBody(
                type.toMediaType()
            )
        )
    }

    // CREATE LANDMARK

    private fun createLandmark() {

        val title = draftTitle.trim()
        val lat = draftLat.toDoubleOrNull()
        val lon = draftLon.toDoubleOrNull()
        val uri = selectedImage

        if (title.isBlank()) {

            titleInput?.error = "Title required"

            return
        }

        if (!Presentation.validCoordinates(lat, lon)) {

            showError(
                "Enter valid latitude (−90 to 90) " +
                        "and longitude (−180 to 180)."
            )

            return
        }

        mutate("Landmark created") {

            repo.create(
                title,
                requireNotNull(lat),
                requireNotNull(lon),
                imagePart(uri)
            )

            draftTitle = ""
            draftLat = ""
            draftLon = ""
            selectedImage = null

            if (activeTab == R.id.nav_add) {

                titleInput?.setText("")
                latInput?.setText("")
                lonInput?.setText("")

                renderImage()
            }
        }
    }

    // DELETE AND RESTORE LANDMARKS

    private fun renderManage() {

        val body = manageBody ?: return

        body.removeAllViews()

        body.addView(
            text(
                "Active landmarks (${landmarks.size})",
                19,
                true
            )
        )

        gap(body)

        if (landmarks.isEmpty()) {

            body.addView(
                text(
                    "No active landmarks cached.",
                    13,
                    color = muted
                )
            )
        }

        landmarks.forEach { item ->

            body.addView(

                card().apply {

                    addView(
                        text(item.title, 16, true)
                    )

                    addView(
                        text(
                            "ID ${item.id} • Score ${fmt(item.score)}",
                            13,
                            color = muted
                        )
                    )

                    addView(

                        button("Soft delete") {

                            MaterialAlertDialogBuilder(
                                this@MainActivity
                            )
                                .setTitle(
                                    "Delete ${item.title}?"
                                )
                                .setMessage(
                                    "The landmark will be hidden from " +
                                            "the map and list. " +
                                            "You can restore it later."
                                )
                                .setNegativeButton(
                                    "Cancel",
                                    null
                                )
                                .setPositiveButton(
                                    "Delete"
                                ) { _, _ ->

                                    mutate("Landmark deleted") {
                                        repo.delete(item)
                                    }
                                }
                                .show()
                        }
                    )
                }
            )
        }

        gap(body)

        body.addView(
            text(
                "Deleted on this device (${trash.size})",
                19,
                true
            )
        )

        gap(body)

        if (trash.isEmpty()) {

            body.addView(
                text(
                    "No locally recorded deletions.",
                    13,
                    color = muted
                )
            )
        }

        trash.forEach { item ->

            body.addView(

                card().apply {

                    addView(
                        text(item.title, 16, true)
                    )

                    addView(

                        button("Restore") {

                            mutate("Landmark restored") {

                                repo.restore(item.id)
                            }
                        }
                    )
                }
            )
        }

        gap(body)

        body.addView(

            card().apply {

                addView(
                    text("Restore by ID", 16, true)
                )

                addView(
                    text(
                        "The API does not list deleted landmarks. " +
                                "If you know an earlier deleted ID, enter it here.",
                        12,
                        color = muted
                    )
                )

                val idInput = edit(
                    "Landmark ID",
                    "",
                    InputType.TYPE_CLASS_NUMBER
                )

                addView(idInput)

                addView(

                    button("Restore ID") {

                        val id = idInput.text
                            .toString()
                            .toLongOrNull()

                        if (id == null || id <= 0) {

                            idInput.error =
                                "Enter a positive ID"

                        } else {

                            mutate("Landmark restored") {

                                repo.restore(id)
                            }
                        }
                    }
                )
            }
        )
    }

    // API MUTATIONS AND ERROR HANDLING

    private fun mutate(
        success: String,
        operation: suspend () -> Unit
    ) {

        if (repo.key.isBlank()) {

            askKey()

            return
        }

        if (mutationInProgress) {

            message("Another change is in progress.")

            return
        }

        mutationInProgress = true

        lifecycleScope.launch {

            try {

                operation()

                message(success)

                try {

                    repo.refresh()

                    status.text =
                        "Landmarks synchronized"

                } catch (e: CancellationException) {

                    throw e

                } catch (e: Exception) {

                    status.text =
                        "Change saved • refresh to update list"

                    message(
                        "$success. Refresh failed; " +
                                "try Refresh when online."
                    )
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                showError(errorMessage(e))

            } finally {

                mutationInProgress = false
            }
        }
    }
}
