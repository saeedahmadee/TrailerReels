package com.example.trailerreels

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class MovieResponse(val results: List<MovieDto>)

data class MovieDto(
    val id: Int,
    val title: String,
    val overview: String,
    val backdrop_path: String?,
    val release_date: String?,
    val vote_average: Double
)

data class VideoResponse(val results: List<VideoDto>)

data class VideoDto(
    val key: String,
    val site: String,
    val type: String,
    val official: Boolean
)

data class MovieTrailerItem(
    val id: Int,
    val title: String,
    val year: String,
    val rating: String,
    val backdropUrl: String,
    val youtubeKey: String
)

interface TmdbService {
    @GET("movie/now_playing")
    suspend fun getNowPlaying(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1
    ): MovieResponse

    @GET("movie/upcoming")
    suspend fun getUpcoming(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1
    ): MovieResponse

    @GET("movie/{movie_id}/videos")
    suspend fun getMovieVideos(
        @Path("movie_id") movieId: Int,
        @Query("api_key") apiKey: String
    ): VideoResponse
}

object TmdbClient {
    const val API_KEY = "de7fb6c14c1937ef259bce1c7d9505b1"

    val service: TmdbService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.themoviedb.org/3/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbService::class.java)
    }
}
