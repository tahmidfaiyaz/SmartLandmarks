
package com.example.smartlandmarks.data

import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

const val BASE_URL =
    "https://labs.anontech.info/cse489/exm3/"

interface LandmarkApi {

    @GET("api.php?action=get_landmarks")
    suspend fun landmarks(
        @Query("key") key: String
    ): List<LandmarkDto>

    @POST("api.php?action=visit_landmark")
    suspend fun visit(
        @Query("key") key: String,
        @Body request: VisitRequest
    ): JobResponse

    @GET("api.php?action=get_job_status")
    suspend fun job(
        @Query("key") key: String,
        @Query("job_id") jobId: Long
    ): JobResponse

    @POST("api.php?action=create_landmark")
    suspend fun create(
        @Query("key") key: String,
        @Body body: MultipartBody
    ): CreateResponse

    @FormUrlEncoded
    @POST("api.php?action=delete_landmark")
    suspend fun delete(
        @Query("key") key: String,
        @Field("id") id: Long
    ): StatusResponse

    @FormUrlEncoded
    @POST("api.php?action=restore_landmark")
    suspend fun restore(
        @Query("key") key: String,
        @Field("id") id: Long
    ): StatusResponse
}

object ApiClient {

    val api: LandmarkApi by lazy {

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(
                GsonConverterFactory.create()
            )
            .build()
            .create(LandmarkApi::class.java)
    }
}
