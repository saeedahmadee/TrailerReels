package com.example.trailerreels

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                TrailerReelsApp()
            }
        }
    }
}

@Composable
fun TrailerReelsApp(vm: TrailerViewModel = viewModel()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        ReelsFeed(
            trailers = vm.trailers,
            allYoutubeKeys = vm.allYoutubeKeys,
            isLoading = vm.isLoading.value,
            errorMessage = vm.errorMessage.value,
            onLoadMore = { vm.loadNextPage() }
        )
    }
}

@Composable
fun ReelsFeed(
    trailers: List<MovieTrailerItem>,
    allYoutubeKeys: Map<Int, List<String>>,
    isLoading: Boolean,
    errorMessage: String?,
    onLoadMore: () -> Unit
) {
    if (errorMessage != null && trailers.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = errorMessage, color = Color.White, fontSize = 20.sp)
        }
        return
    }

    if (trailers.isEmpty() && isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { trailers.size })
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var togglePlayTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage >= trailers.size - 3) {
            onLoadMore()
        }
    }

    VerticalPager(
        state = pagerState,
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionDown -> {
                            if (pagerState.currentPage < trailers.size - 1) {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (pagerState.currentPage > 0) {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.MediaPlayPause -> {
                            togglePlayTrigger++
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) { page ->
        val movie = trailers[page]
        val isCurrentPage = pagerState.currentPage == page && !pagerState.isScrollInProgress
        val candidateKeys = allYoutubeKeys[movie.id] ?: listOf(movie.youtubeKey)

        ReelSlide(
            movie = movie,
            candidateKeys = candidateKeys,
            isActive = isCurrentPage,
            pageIndex = page,
            totalCount = trailers.size,
            togglePlayTrigger = if (isCurrentPage) togglePlayTrigger else 0,
            onSkipNext = {
                if (pagerState.currentPage < trailers.size - 1) {
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            }
        )
    }
}

@Composable
fun ReelSlide(
    movie: MovieTrailerItem,
    candidateKeys: List<String>,
    isActive: Boolean,
    pageIndex: Int,
    totalCount: Int,
    togglePlayTrigger: Int,
    onSkipNext: () -> Unit
) {
    var isVideoPlaying by remember(movie.id) { mutableStateOf(false) }
    var isPaused by remember(movie.id) { mutableStateOf(false) }
    var keyIndex by remember(movie.id) { mutableIntStateOf(0) }
    var playerRef by remember(movie.id) { mutableStateOf<YouTubePlayer?>(null) }

    LaunchedEffect(isActive) {
        if (!isActive) {
            isVideoPlaying = false
            isPaused = false
            playerRef = null
        }
    }

    LaunchedEffect(isActive, keyIndex, isVideoPlaying) {
        if (isActive && !isVideoPlaying) {
            delay(6500)
            if (!isVideoPlaying) {
                if (keyIndex + 1 < candidateKeys.size) {
                    keyIndex++
                } else {
                    onSkipNext()
                }
            }
        }
    }

    LaunchedEffect(togglePlayTrigger) {
        if (togglePlayTrigger > 0 && isActive) {
            val player = playerRef
            if (player != null && isVideoPlaying) {
                if (isPaused) {
                    player.play()
                    isPaused = false
                } else {
                    player.pause()
                    isPaused = true
                }
            } else if (keyIndex + 1 < candidateKeys.size) {
                keyIndex++
            } else {
                onSkipNext()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (isActive && keyIndex < candidateKeys.size) {
            val currentVideoId = candidateKeys[keyIndex]
            AutoPlayYoutubeLayer(
                videoId = currentVideoId,
                onPlayerReady = { playerRef = it },
                onPlayingStateChanged = { playing, paused ->
                    isVideoPlaying = playing
                    isPaused = paused
                },
                onVideoError = {
                    if (keyIndex + 1 < candidateKeys.size) {
                        keyIndex++
                    } else {
                        onSkipNext()
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = !isVideoPlaying,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            AsyncImage(
                model = movie.backdropUrl,
                contentDescription = movie.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.85f)
                        ),
                        startY = 420f
                    )
                )
        )

        if (isPaused) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(76.dp)
                    .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Paused",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 48.dp, vertical = 36.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${movie.year}  •  ★ ${movie.rating}",
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (!isVideoPlaying && isActive) {
                    Spacer(modifier = Modifier.width(12.dp))
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = movie.title,
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Text(
            text = "${pageIndex + 1} / $totalCount",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 14.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(28.dp)
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureInnerWebView(view: ViewGroup) {
    for (i in 0 until view.childCount) {
        val child = view.getChildAt(i)
        if (view is FrameLayout && child.layoutParams !is FrameLayout.LayoutParams) {
            child.layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        if (child is WebView) {
            child.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                userAgentString =
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            }
        } else if (child is ViewGroup) {
            configureInnerWebView(child)
        }
    }
}

@Composable
fun AutoPlayYoutubeLayer(
    videoId: String,
    onPlayerReady: (YouTubePlayer) -> Unit,
    onPlayingStateChanged: (isPlaying: Boolean, isPaused: Boolean) -> Unit,
    onVideoError: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentView by remember { mutableStateOf<YouTubePlayerView?>(null) }

    DisposableEffect(videoId) {
        onDispose {
            currentView?.let {
                lifecycleOwner.lifecycle.removeObserver(it)
                it.release()
            }
        }
    }

    key(videoId) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                YouTubePlayerView(context).apply {
                    currentView = this
                    enableAutomaticInitialization = false
                    lifecycleOwner.lifecycle.addObserver(this)
                    configureInnerWebView(this)

                    val options = IFramePlayerOptions.Builder()
                        .controls(0)
                        .autoplay(1)
                        .rel(0)
                        .ivLoadPolicy(3)
                        .ccLoadPolicy(0)
                        .origin("https://www.youtube.com")
                        .build()

                    initialize(object : AbstractYouTubePlayerListener() {
                        override fun onReady(youTubePlayer: YouTubePlayer) {
                            onPlayerReady(youTubePlayer)
                            youTubePlayer.loadVideo(videoId, 0f)
                        }

                        override fun onStateChange(
                            youTubePlayer: YouTubePlayer,
                            state: PlayerConstants.PlayerState
                        ) {
                            when (state) {
                                PlayerConstants.PlayerState.PLAYING -> {
                                    onPlayingStateChanged(true, false)
                                }
                                PlayerConstants.PlayerState.PAUSED -> {
                                    onPlayingStateChanged(true, true)
                                }
                                PlayerConstants.PlayerState.ENDED -> {
                                    youTubePlayer.seekTo(0f)
                                    youTubePlayer.play()
                                }
                                else -> {}
                            }
                        }

                        override fun onError(
                            youTubePlayer: YouTubePlayer,
                            error: PlayerConstants.PlayerError
                        ) {
                            onVideoError()
                        }
                    }, options)

                    configureInnerWebView(this)
                }
            }
        )
    }
}
