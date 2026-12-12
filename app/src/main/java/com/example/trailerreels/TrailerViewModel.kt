package com.example.trailerreels

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import java.util.Locale

class TrailerViewModel : ViewModel() {
    val trailers = mutableStateListOf<MovieTrailerItem>()
    val allYoutubeKeys = mutableStateMapOf<Int, List<String>>()
    val isLoading = mutableStateOf(false)
    val errorMessage = mutableStateOf<String?>(null)

    private var currentPage = 1

    init {
        loadNextPage()
    }

    fun loadNextPage() {
        if (isLoading.value) return
        if (TmdbClient.API_KEY == "YOUR_TMDB_API_KEY" || TmdbClient.API_KEY.isBlank()) {
            errorMessage.value = "لطفاً ابتدا TMDB API Key را در فایل TmdbApi.kt وارد کنید."
            return
        }

        isLoading.value = true
        errorMessage.value = null

        viewModelScope.launch {
            try {
                val nowPlaying = TmdbClient.service.getNowPlaying(TmdbClient.API_KEY, currentPage).results
                val upcoming = TmdbClient.service.getUpcoming(TmdbClient.API_KEY, currentPage).results
                val combined = (nowPlaying + upcoming).distinctBy { it.id }

                val items = combined.map { movie ->
                    async {
                        if (movie.backdrop_path == null) return@async null
                        val videos = try {
                            TmdbClient.service.getMovieVideos(movie.id, TmdbClient.API_KEY).results
                        } catch (e: Exception) {
                            emptyList()
                        }

                        val ytVideos = videos
                            .filter { it.site.equals("YouTube", true) }
                            .sortedWith(
                                compareByDescending<VideoDto> { it.type.equals("Trailer", true) }
                                    .thenByDescending { it.official }
                                    .thenByDescending { it.type.equals("Teaser", true) }
                            )

                        if (ytVideos.isEmpty()) return@async null

                        val keys = ytVideos.map { it.key }.distinct()
                        allYoutubeKeys[movie.id] = keys

                        MovieTrailerItem(
                            id = movie.id,
                            title = movie.title,
                            year = movie.release_date?.take(4) ?: "",
                            rating = String.format(Locale.US, "%.1f", movie.vote_average),
                            backdropUrl = "https://image.tmdb.org/t/p/w1280${movie.backdrop_path}",
                            youtubeKey = keys.first()
                        )
                    }
                }.awaitAll().filterNotNull()

                trailers.addAll(items)
                currentPage++
            } catch (e: Exception) {
                errorMessage.value = "خطا در ارتباط با سرور: ${e.localizedMessage}"
            } finally {
                isLoading.value = false
            }
        }
    }
}
