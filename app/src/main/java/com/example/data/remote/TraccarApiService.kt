package com.example.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface TraccarApiService {
    @GET("api/server")
    suspend fun getServerInfo(): TraccarServerInfo

    @FormUrlEncoded
    @POST("api/session")
    suspend fun createSession(
        @Field("email") email: String,
        @Field("password") password: String
    ): TraccarUser

    @GET("api/session")
    suspend fun getSessionWithToken(@Query("token") token: String): TraccarUser

    @DELETE("api/session")
    suspend fun deleteSession(): Response<Unit>

    @POST("api/users")
    suspend fun registerUser(@Body request: TraccarRegisterRequest): TraccarUser

    @GET("api/devices")
    suspend fun getDevices(): List<TraccarDevice>

    @POST("api/devices")
    suspend fun createDevice(@Body request: TraccarCreateDeviceRequest): TraccarDevice

    @PUT("api/devices/{id}")
    suspend fun updateDevice(
        @Path("id") id: Long,
        @Body device: TraccarDevice
    ): TraccarDevice

    @GET("api/positions")
    suspend fun getLatestPositions(): List<TraccarPosition>

    @GET("api/positions")
    suspend fun getHistoricalPositions(
        @Query("deviceId") deviceId: Long,
        @Query("from") fromIsoUtc: String,
        @Query("to") toIsoUtc: String
    ): List<TraccarPosition>

    @Headers("Accept: application/json")
    @GET("api/reports/route")
    suspend fun getRouteReport(
        @Query("deviceId") deviceId: Long,
        @Query("from") fromIsoUtc: String,
        @Query("to") toIsoUtc: String
    ): List<TraccarPosition>

    @Headers("Accept: application/json")
    @GET("api/reports/summary")
    suspend fun getSummaryReport(
        @Query("deviceId") deviceId: Long,
        @Query("from") fromIsoUtc: String,
        @Query("to") toIsoUtc: String
    ): List<TraccarSummaryReport>

    @Headers("Accept: application/json")
    @GET("api/reports/trips")
    suspend fun getTripsReport(
        @Query("deviceId") deviceId: Long,
        @Query("from") fromIsoUtc: String,
        @Query("to") toIsoUtc: String
    ): List<TraccarTripReport>

    @Headers("Accept: application/json")
    @GET("api/reports/stops")
    suspend fun getStopsReport(
        @Query("deviceId") deviceId: Long,
        @Query("from") fromIsoUtc: String,
        @Query("to") toIsoUtc: String
    ): List<TraccarStopReport>

    @GET("api/geofences")
    suspend fun getGeofences(): List<TraccarGeofence>

    @POST("api/geofences")
    suspend fun createGeofence(@Body request: TraccarCreateGeofenceRequest): TraccarGeofence

    @DELETE("api/geofences/{id}")
    suspend fun deleteGeofence(@Path("id") id: Long): Response<Unit>

    @POST("api/permissions")
    suspend fun linkPermission(@Body request: TraccarPermissionRequest): Response<Unit>

    @POST("api/commands/send")
    suspend fun sendCommand(@Body request: TraccarCommandRequest): Response<TraccarCommandResponse>
}
