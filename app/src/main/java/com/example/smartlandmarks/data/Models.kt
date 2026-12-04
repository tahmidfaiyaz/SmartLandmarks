
package com.example.smartlandmarks.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName

data class LandmarkDto(
    val id: Long,
    val title: String?,
    val lat: Double,
    val lon: Double,
    val image: String?,
    val score: Double?,

    @SerializedName("is_active")
    val isActive: Int?,

    @SerializedName("visit_count")
    val visitCount: Int?,

    @SerializedName("avg_distance")
    val avgDistance: Double?
) {
    fun entity() = Landmark(
        id = id,
        title = title?.trim()?.takeIf {
            it.isNotEmpty()
        } ?: "Unnamed Landmark #$id",
        lat = lat,
        lon = lon,
        image = image.orEmpty(),
        score = score ?: 0.0,
        visitCount = visitCount ?: 0,
        avgDistance = avgDistance
    )
}

@Entity(tableName = "landmarks")
data class Landmark(
    @PrimaryKey val id: Long,
    val title: String,
    val lat: Double,
    val lon: Double,
    val image: String,
    val score: Double,
    val visitCount: Int,
    val avgDistance: Double?
)

@Entity(tableName = "trash")
data class DeletedLandmark(
    @PrimaryKey val id: Long,
    val title: String
)

@Entity(tableName = "visits")
data class Visit(
    @PrimaryKey(autoGenerate = true)
    val localId: Long = 0,
    val landmarkId: Long,
    val landmarkName: String,
    val userLat: Double,
    val userLon: Double,
    val time: Long = System.currentTimeMillis(),
    val jobId: Long? = null,
    val status: String = "queued",
    val distance: Double? = null,
    val error: String? = null
)

data class VisitRequest(
    @SerializedName("landmark_id")
    val landmarkId: Long,

    @SerializedName("user_lat")
    val userLat: Double,

    @SerializedName("user_lon")
    val userLon: Double
)

data class JobResponse(
    @SerializedName("job_id")
    val jobId: Long,
    val status: String,
    val distance: Double? = null,
    val error: String? = null
)

data class CreateResponse(
    val id: String?
)

data class StatusResponse(
    val status: String?
)
