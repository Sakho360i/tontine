package sn.tontine.solidaire.data

import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

interface TontineApi {
    @POST("api/auth/inscription")
    suspend fun inscription(@Body requete: InscriptionRequete): AuthReponse

    @POST("api/auth/connexion")
    suspend fun connexion(@Body requete: ConnexionRequete): AuthReponse

    @GET("api/tontines")
    suspend fun mesTontines(): List<TontineResume>

    @POST("api/tontines")
    suspend fun creer(@Body requete: CreationRequete): TontineDetail

    @POST("api/tontines/rejoindre")
    suspend fun rejoindre(@Body requete: CodeRequete): TontineDetail

    @GET("api/tontines/{id}")
    suspend fun detail(@Path("id") id: Int): TontineDetail

    @DELETE("api/tontines/{id}/membres/moi")
    suspend fun quitter(@Path("id") id: Int): Response<Unit>

    @POST("api/tontines/{id}/demarrer")
    suspend fun demarrer(@Path("id") id: Int, @Body requete: DemarrageRequete): TontineDetail

    @POST("api/tontines/{id}/cotisations")
    suspend fun cotiser(@Path("id") id: Int, @Body requete: MethodeRequete): TontineDetail

    @POST("api/tontines/{id}/cotisations/{cid}/confirmer")
    suspend fun confirmerCotisation(@Path("id") id: Int, @Path("cid") cotisationId: Int): TontineDetail

    @POST("api/tontines/{id}/cotisations/{cid}/refuser")
    suspend fun refuserCotisation(@Path("id") id: Int, @Path("cid") cotisationId: Int): TontineDetail

    @POST("api/tontines/{id}/tours/{tid}/verser")
    suspend fun verser(@Path("id") id: Int, @Path("tid") tourId: Int, @Body requete: MethodeRequete): TontineDetail

    companion object {
        fun creer(baseUrl: String, jeton: () -> String?): TontineApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS) // l'offre gratuite de Render met ~30 s à se réveiller
                .addInterceptor { chain ->
                    val requete = chain.request().newBuilder()
                    jeton()?.let { requete.header("Authorization", "Bearer $it") }
                    chain.proceed(requete.build())
                }
                .build()
            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(TontineApi::class.java)
        }
    }
}
