package com.tallerpro.app.data.remote

import com.tallerpro.app.data.remote.dto.*
import retrofit2.http.*

/** Endpoints de la API propia. El token lo agrega AuthInterceptor; aquí no se menciona. */
interface TallerApi {
    @POST("auth/login") suspend fun login(@Body body: LoginRequestDto): AuthResponseDto
    @POST("auth/register") suspend fun register(@Body body: RegisterRequestDto): AuthResponseDto
    @GET("users/me") suspend fun me(): UserDto

    @POST("devices") suspend fun registerDevice(@Body body: DeviceRequestDto)
    @DELETE("devices/{token}") suspend fun unregisterDevice(@Path("token") token: String)

    @GET("contact/info") suspend fun contactInfo(): ContactInfoDto
    @POST("contact") suspend fun sendContact(@Body body: ContactRequestDto)

    @GET("tools") suspend fun tools(): List<ToolDto>
    @GET("tools/code/{code}") suspend fun toolByCode(@Path("code") code: String): ToolDto
    @POST("tools") suspend fun createTool(@Body body: ToolRequestDto): ToolDto
    @PUT("tools/{id}") suspend fun updateTool(@Path("id") id: Int, @Body body: ToolRequestDto): ToolDto
    @DELETE("tools/{id}") suspend fun deleteTool(@Path("id") id: Int)

    @POST("loans") suspend fun takeTool(@Body body: CreateLoanDto): LoanDto
    @POST("loans/{id}/return") suspend fun returnTool(@Path("id") id: Int, @Body body: ReturnLoanDto): LoanDto
    @GET("loans/mine") suspend fun myLoans(): List<LoanDto>
    @GET("loans") suspend fun loans(@Query("status") status: String): List<LoanDto>
    @GET("loans/{id}") suspend fun loan(@Path("id") id: Int): LoanDto

    @GET("projects") suspend fun projects(): List<ProjectDto>
    @POST("projects") suspend fun createProject(@Body body: ProjectRequestDto): ProjectDto
    @PUT("projects/{id}") suspend fun updateProject(@Path("id") id: Int, @Body body: ProjectRequestDto): ProjectDto
    @DELETE("projects/{id}") suspend fun closeProject(@Path("id") id: Int)
    @GET("projects/{id}/cost") suspend fun projectCost(@Path("id") id: Int): ProjectCostDto

    @GET("materials") suspend fun materials(): List<MaterialDto>
    @POST("materials") suspend fun createMaterial(@Body body: MaterialRequestDto): MaterialDto
    @PUT("materials/{id}") suspend fun updateMaterial(@Path("id") id: Int, @Body body: MaterialRequestDto): MaterialDto
    @POST("movements") suspend fun registerMovement(@Body body: MovementRequestDto): MovementDto

    @POST("requests") suspend fun createRequest(@Body body: CreatePurchaseRequestDto): PurchaseRequestDto
    @GET("requests/mine") suspend fun myRequests(): List<PurchaseRequestDto>
    @GET("requests") suspend fun requests(@Query("status") status: String = "PENDING"): List<PurchaseRequestDto>
    @GET("requests/{id}") suspend fun request(@Path("id") id: Int): PurchaseRequestDto
    @POST("requests/{id}/approve") suspend fun approve(@Path("id") id: Int): PurchaseRequestDto
    @POST("requests/{id}/reject") suspend fun reject(@Path("id") id: Int, @Body body: RejectDto): PurchaseRequestDto
}
