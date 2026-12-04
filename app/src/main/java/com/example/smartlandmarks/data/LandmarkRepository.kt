
package com.example.smartlandmarks.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MultipartBody
import retrofit2.HttpException
import org.json.JSONObject
import java.io.IOException

class LandmarkRepository(
    context: Context,
    val db: LocalDatabase,
    val api: LandmarkApi = ApiClient.api
) {

    private val prefs = context.getSharedPreferences(
        "student_config",
        Context.MODE_PRIVATE
    )

    val key: String
        get() = prefs.getString("key", "").orEmpty()

    val landmarks = db.landmarks().observe()

    val trash = db.landmarks().observeTrash()

    val visits = db.visits().observe()

    private val changes = Mutex()

    fun saveKey(value: String) {

        require(key.isBlank() || key == value) {
            "Clear app data before changing key."
        }

        require(value.isNotBlank())

        check(
            prefs.edit()
                .putString("key", value)
                .commit()
        )
    }

    fun requiredKey(): String =
        key.ifBlank {
            error("Enter your assigned student key first.")
        }

    suspend fun refresh() = changes.withLock {
        refreshLocked()
    }

    private suspend fun refreshLocked() {

        val active = api.landmarks(requiredKey())
            .filter { it.isActive != 0 }
            .map { it.entity() }

        db.withTransaction {

            db.landmarks().clear()

            db.landmarks().insertAll(active)

            active.map { it.id }
                .chunked(500)
                .forEach {
                    db.landmarks().reconcileTrash(it)
                }
        }
    }

    suspend fun create(
        title: String,
        lat: Double,
        lon: Double,
        image: MultipartBody.Part?
    ) = changes.withLock {

        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("title", title)
            .addFormDataPart("lat", lat.toString())
            .addFormDataPart("lon", lon.toString())

        if (image != null) {
            builder.addPart(image)
        }

        val result = api.create(
            requiredKey(),
            builder.build()
        )

        check(!result.id.isNullOrBlank()) {
            "Server did not return a new landmark ID."
        }

        result.id
    }

    suspend fun delete(
        item: Landmark
    ) = changes.withLock {

        check(
            api.delete(
                requiredKey(),
                item.id
            ).status == "deleted"
        ) {
            "Delete was not confirmed."
        }

        db.withTransaction {

            db.landmarks().insertTrash(
                DeletedLandmark(
                    item.id,
                    item.title
                )
            )

            db.landmarks().remove(item.id)
        }
    }

    suspend fun restore(
        id: Long
    ) = changes.withLock {

        check(
            api.restore(
                requiredKey(),
                id
            ).status == "restored"
        ) {
            "Restore was not confirmed."
        }

        db.landmarks().removeTrash(id)
    }

    suspend fun enqueue(
        item: Landmark,
        lat: Double,
        lon: Double
    ): Long {

        requiredKey()

        return db.visits().insert(
            Visit(
                landmarkId = item.id,
                landmarkName = item.title,
                userLat = lat,
                userLon = lon
            )
        )
    }
}

fun errorMessage(e: Throwable): String {

    return when (e) {

        is HttpException -> {

            val raw = runCatching {
                e.response()?.errorBody()?.string()
            }.getOrNull().orEmpty()

            val serverError = runCatching {
                JSONObject(raw).optString("error")
            }.getOrNull().orEmpty()

            when (e.code()) {

                403 -> {

                    when {

                        serverError == "invalid_or_expired_key" ->
                            "The server rejected your student key (403)."

                        raw.contains("<html", ignoreCase = true) ->
                            "The server returned an HTML access denied response (403)."

                        else ->
                            "Request forbidden (403). The server rejected this action."
                    }
                }

                404 ->
                    "Landmark or visit job not found (404)."

                400 ->
                    "Invalid request (400). Check your input."

                else ->
                    "Server error (HTTP ${e.code()})."
            }
        }

        is IOException ->
            "Network unavailable or server unreachable. Cached data is retained."

        else ->
            e.message ?: "Unexpected error."
    }
}
