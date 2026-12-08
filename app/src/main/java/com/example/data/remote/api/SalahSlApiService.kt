package com.example.data.remote.api

import com.example.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface SalahSlApiService {

    @GET("api/v1/health")
    suspend fun getHealth(): Response<ResponseBody>

    @GET("api/v1/locations")
    suspend fun getLocations(): Response<ResponseBody>

    @GET("api/v1/locations/resolve")
    suspend fun resolveLocation(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
    ): Response<ResponseBody>

    @GET("api/v1/prayer-times/today")
    suspend fun getTodayBySlug(
        @Query("location") slug: String,
    ): Response<ResponseBody>

    @GET("api/v1/prayer-times/today")
    suspend fun getTodayByCoords(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
    ): Response<ResponseBody>

    @GET("api/v1/prayer-times/{slug}/{date}")
    suspend fun getPrayerTimesForDate(
        @Path("slug") slug: String,
        @Path("date") date: String,
    ): Response<ResponseBody>

    @GET("api/v1/prayer-times/{slug}/{year}/{month}")
    suspend fun getMonthlyPrayerTimes(
        @Path("slug") slug: String,
        @Path("year") year: Int,
        @Path("month") month: Int,
    ): Response<ResponseBody>

    @GET("api/v1/prayer-times/{slug}")
    suspend fun getPrayerTimesRange(
        @Path("slug") slug: String,
        @Query("from") fromDate: String,
        @Query("to") toDate: String,
    ): Response<ResponseBody>

    companion object {
        const val BASE_URL = "https://salahsl.vercel.app/"

        fun create(): SalahSlApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("Accept", "application/json")
                        .header("User-Agent", "SalahSL-Android/${BuildConfig.VERSION_NAME}")
                        .build()
                    chain.proceed(request)
                }
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .build()
                .create(SalahSlApiService::class.java)
        }
    }
}
