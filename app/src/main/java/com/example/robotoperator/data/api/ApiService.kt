package com.example.robotoperator.data.api

import com.example.robotoperator.data.model.*
import retrofit2.Response
import retrofit2.http.*

interface ApiService {

    // Health
    @GET("health")
    suspend fun checkHealth(): HealthResponse

    // Auth
    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): LoginResponse

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest): LoginResponse

    @POST("auth/refresh")
    suspend fun refresh(): RefreshResponse

    @GET("auth/me")
    suspend fun getMe(): User

    @GET("auth/me/robots")
    suspend fun getMyRobots(): List<RobotStatus>

    // Admin robot provisioning; the raw gateway key is returned once.
    @POST("admin/robots")
    suspend fun createRobot(@Body body: CreateRobotRequest): ProvisionedRobot

    @POST("admin/robots/{robot_id}/sync-routes")
    suspend fun syncRobotRoutes(@Path("robot_id") robotId: String): Response<Unit>

    @POST("auth/logout")
    suspend fun logout(): Response<Unit>

    @POST("dashboard/ws-ticket")
    suspend fun createDashboardWebSocketTicket(): DashboardWebSocketTicket

    // Robot Control & Telemetry
    @GET("robot/status")
    suspend fun getRobotStatus(): RobotStatus

    // The rover's own report, relayed unchanged. It carries the side distance
    // and the uptime that the dashboard feed leaves out.
    @GET("robot/telemetry")
    suspend fun getRobotTelemetry(): RawRoverTelemetry

    // The newest frame from the phone mounted on the rover.
    @GET("robot/camera/frame.jpg")
    suspend fun getCameraFrame(): okhttp3.ResponseBody

    // The marker ids the rover's camera sees in the newest frame.
    @GET("robot/camera/markers")
    suspend fun getCameraMarkers(): CameraMarkersResponse

    // Points the backend at the rover. The app never drives the ESP32 itself.
    @GET("admin/robot-connection")
    suspend fun getRobotConnection(): RobotConnectionResponse

    @POST("admin/robot-connection")
    suspend fun connectRobotBridge(@Body body: RobotConnectionRequest): RobotConnectionResponse

    @POST("robot/emergency-stop")
    suspend fun emergencyStop(@Body body: EmergencyStopRequest = EmergencyStopRequest()): SafetyStateResponse

    @POST("robot/emergency-stop/reset")
    suspend fun resetEmergencyStop(): SafetyStateResponse

    @GET("robot/safety-state")
    suspend fun getSafetyState(): SafetyStateResponse

    // Manual drive and motor speed. The backend forwards them to the rover,
    // so every command stays in the audit trail.
    @POST("robot/drive")
    suspend fun driveRover(@Body body: DriveRequest): DriveResponse

    @POST("robot/speed")
    suspend fun setRoverSpeed(@Body body: SpeedRequest): DriveResponse

    // The addresses this backend can be reached on.
    @GET("network")
    suspend fun getNetworkInfo(): NetworkInfo

    // Destinations
    @GET("destinations")
    suspend fun getDestinations(
        @Query("map_id") mapId: String? = null
    ): List<Destination>

    @POST("destinations")
    suspend fun createDestination(@Body body: CreateDestinationRequest): Destination

    // Multi-stop routes and markers
    @POST("destinations/stops")
    suspend fun createStop(@Body body: CreateStopRequest): Destination

    @GET("route-maps")
    suspend fun getRouteMaps(@Query("robot_id") robotId: String? = null): List<RouteMap>

    @GET("robot/capabilities")
    suspend fun getRoverCapabilities(): RoverCapabilities

    // kind = aruco | qr | sheet; returns a PNG
    @GET("destinations/{id}/marker.png")
    suspend fun getMarker(
        @Path("id") id: String,
        @Query("kind") kind: String = "sheet",
        @Query("px") px: Int? = null
    ): okhttp3.ResponseBody

    @PATCH("destinations/{id}")
    suspend fun updateDestination(
        @Path("id") id: String,
        @Body body: UpdateDestinationRequest
    ): Destination

    @DELETE("destinations/{id}")
    suspend fun deleteDestination(@Path("id") id: String): Response<Unit>

    // Deliveries
    @GET("deliveries")
    suspend fun getDeliveries(): List<Delivery>

    @GET("deliveries/mine")
    suspend fun getMyDeliveries(): List<Delivery>

    @POST("deliveries")
    suspend fun createDelivery(@Body body: CreateDeliveryRequest): Delivery

    // Read-only for users: the maps they can book on, and which one the rover is on.
    @GET("destinations/maps")
    suspend fun getBookingMaps(): List<com.example.robotoperator.data.model.BookingMapInfo>

    @GET("deliveries/{id}")
    suspend fun getDelivery(@Path("id") id: String): Delivery

    @POST("deliveries/{id}/dispatch")
    suspend fun dispatchDelivery(@Path("id") id: String): Delivery

    // Admin: the road is blocked or the delivery is stuck, so send the rover back to its dock.
    @POST("deliveries/{id}/return-to-dock")
    suspend fun returnDeliveryToDock(@Path("id") id: String): Delivery

    // Only CANCELLED and EMERGENCY_STOP deliveries can be deleted (a user: their own; an admin: any).
    @retrofit2.http.DELETE("deliveries/{id}")
    suspend fun deleteDelivery(@Path("id") id: String): DeletedResponse

    @retrofit2.http.DELETE("deliveries/cleanup")
    suspend fun clearCancelledDeliveries(): DeletedResponse

    // Admin-only Mode 1 route recording on a ROS 2 rover, relayed by the backend over the robot gateway.
    @POST("robots/{robot_id}/mapping/start")
    suspend fun startMapping(@Path("robot_id") robotId: String, @Body body: com.example.robotoperator.data.model.StartMappingBody): com.example.robotoperator.data.model.MappingCommandResponse

    @POST("robots/{robot_id}/mapping/record")
    suspend fun recordMapping(@Path("robot_id") robotId: String, @Body body: com.example.robotoperator.data.model.RecordMappingBody): com.example.robotoperator.data.model.MappingCommandResponse

    @POST("robots/{robot_id}/mapping/stop")
    suspend fun stopMapping(@Path("robot_id") robotId: String, @Body body: com.example.robotoperator.data.model.StopMappingBody): com.example.robotoperator.data.model.MappingCommandResponse

    @POST("robots/{robot_id}/mapping/clear")
    suspend fun clearMapping(@Path("robot_id") robotId: String, @Body body: com.example.robotoperator.data.model.ClearMappingBody): com.example.robotoperator.data.model.MappingCommandResponse

    @POST("robots/{robot_id}/mapping/reset-pose")
    suspend fun resetMappingPose(@Path("robot_id") robotId: String, @Body body: com.example.robotoperator.data.model.ClearMappingBody): com.example.robotoperator.data.model.MappingCommandResponse

    @POST("robots/{robot_id}/mapping/sync")
    suspend fun syncMappingDestinations(@Path("robot_id") robotId: String, @Body body: com.example.robotoperator.data.model.ClearMappingBody): com.example.robotoperator.data.model.SyncMappingResponse

    // Several maps per rover: the saved maps, and switching the one deliveries run on (Mode 2 restarts on it).
    @GET("robots/{robot_id}/mapping/maps")
    suspend fun getMaps(@Path("robot_id") robotId: String): com.example.robotoperator.data.model.MapsResponse

    @POST("robots/{robot_id}/mapping/maps/select")
    suspend fun selectMap(@Path("robot_id") robotId: String, @Body body: com.example.robotoperator.data.model.SelectMapBody): com.example.robotoperator.data.model.MappingCommandResponse

    @GET("robots/{robot_id}/mapping/status")
    suspend fun getMappingStatus(@Path("robot_id") robotId: String): com.example.robotoperator.data.model.MappingStatusResponse

    @POST("deliveries/{id}/verify-qr")
    suspend fun verifyDeliveryQr(@Path("id") id: String, @Body body: com.example.robotoperator.data.model.VerifyQrRequest): Delivery

    @POST("deliveries/{id}/confirm-pickup")
    suspend fun confirmPickupDelivery(@Path("id") id: String): Delivery

    @POST("deliveries/{id}/confirm-loading")
    suspend fun confirmLoadingDelivery(@Path("id") id: String): Delivery

    @POST("deliveries/{id}/cancel")
    suspend fun cancelDelivery(@Path("id") id: String): Delivery

    // Events (Audit log)
    @GET("events")
    suspend fun getEvents(
        @Query("severity") severity: String? = null,
        @Query("type") type: String? = null,
        @Query("robot_id") robotId: String? = null,
        @Query("user_id") userId: String? = null,
        @Query("from_date") fromDate: String? = null,
        @Query("to_date") toDate: String? = null,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 50
    ): EventsResponse

    // Users (admin)
    @GET("admin/users")
    suspend fun getUsers(): List<User>

    @POST("admin/users")
    suspend fun createUser(@Body body: CreateUserRequest): User

    @PATCH("admin/users/{id}")
    suspend fun updateUser(
        @Path("id") id: String,
        @Body body: UpdateUserRequest
    ): User

    @DELETE("admin/users/{id}")
    suspend fun deleteUser(@Path("id") id: String): Response<Unit>

    @POST("admin/users/{user_id}/robots/{robot_id}")
    suspend fun grantRobotAccess(
        @Path("user_id") userId: String,
        @Path("robot_id") robotId: String
    ): Response<Unit>

    @DELETE("admin/users/{user_id}/robots/{robot_id}")
    suspend fun revokeRobotAccess(
        @Path("user_id") userId: String,
        @Path("robot_id") robotId: String
    ): Response<Unit>

    @GET("admin/users/{user_id}/robots")
    suspend fun getUserRobots(@Path("user_id") userId: String): List<RobotAccessGrant>

    // Groups: operators that share access to the same rovers.
    @GET("admin/groups")
    suspend fun getGroups(): List<GroupResponse>

    @POST("admin/groups")
    suspend fun createGroup(@Body body: GroupCreateRequest): GroupResponse

    @DELETE("admin/groups/{group_id}")
    suspend fun deleteGroup(@Path("group_id") groupId: String): Response<Unit>

    @POST("admin/groups/{group_id}/members/{user_id}")
    suspend fun addGroupMember(
        @Path("group_id") groupId: String,
        @Path("user_id") userId: String
    ): Response<Unit>

    @DELETE("admin/groups/{group_id}/members/{user_id}")
    suspend fun removeGroupMember(
        @Path("group_id") groupId: String,
        @Path("user_id") userId: String
    ): Response<Unit>

    @POST("admin/groups/{group_id}/robots/{robot_id}")
    suspend fun addGroupRobot(
        @Path("group_id") groupId: String,
        @Path("robot_id") robotId: String
    ): Response<Unit>

    @DELETE("admin/groups/{group_id}/robots/{robot_id}")
    suspend fun removeGroupRobot(
        @Path("group_id") groupId: String,
        @Path("robot_id") robotId: String
    ): Response<Unit>
}
