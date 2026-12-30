package com.company.noir.presentation.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.CastMember
import com.company.noir.data.model.CrewMember
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.PersonDetails
import com.company.noir.presentation.components.BadgeTone
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirAsyncImage
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirFilterChip
import com.company.noir.presentation.components.NoirGlassIconButton
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirWhiteCapsuleButton
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.LocalNoirAccentSoft
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.NoirRadii
import com.company.noir.presentation.viewmodel.MainViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenStreams: (MediaItem, String?) -> Unit
) {
    val media by viewModel.selectedMedia.collectAsState()
    val isLoadingDetails by viewModel.isLoadingDetails.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val selectedPerson by viewModel.selectedPerson.collectAsState()
    val isLoadingPerson by viewModel.isLoadingPerson.collectAsState()
    val accent = LocalNoirAccent.current
    val accentSoft = LocalNoirAccentSoft.current
    val context = LocalContext.current

    var showAllCastSheet by remember { mutableStateOf(false) }
    var overviewExpanded by remember(media?.id) { mutableStateOf(false) }

    val item = media
    if (item == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NoirColors.Background)
                .statusBarsPadding()
        ) {
            NoirEmptyState(
                title = "No title selected",
                subtitle = "Go back to pick a movie or show.",
                actionLabel = "Back",
                onAction = onBack
            )
        }
        return
    }

    val inWatchlist = watchlist.any { it.id == item.id }
    val inFavorites = favorites.any { it.id == item.id }
    val seasons = remember(item.episodes, item.totalSeasons) {
        val fromEps = item.episodes.map { it.season }.distinct().sorted()
        if (fromEps.isNotEmpty()) fromEps
        else if ((item.totalSeasons ?: 0) > 0) (1..item.totalSeasons!!.coerceAtMost(20)).toList()
        else emptyList()
    }
    var selectedSeason by remember(item.id, seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    val seasonEpisodes = remember(item.episodes, selectedSeason) {
        item.episodes.filter { it.season == selectedSeason }.sortedBy { it.episode }
    }

    LaunchedEffect(item.tmdbId, selectedSeason) {
        val tid = item.tmdbId ?: return@LaunchedEffect
        if (selectedSeason > 0) {
            viewModel.loadTmdbSeasonIfNeeded(tid, selectedSeason)
        }
    }

    val hasCrewSummary = !item.director.isNullOrBlank() ||
        item.writers.isNotEmpty() ||
        item.producers.isNotEmpty() ||
        item.creators.isNotEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Background),
        contentPadding = PaddingValues(bottom = 72.dp)
    ) {
        // Hero Backdrop
        item(key = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .background(NoirColors.Background)
            ) {
                NoirAsyncImage(
                    url = item.backdropUrl ?: item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    fallbackIcon = Icons.Default.Movie,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.42f),
                                0.35f to Color.Transparent,
                                0.68f to Color.Black.copy(alpha = 0.68f),
                                1.0f to Color.Black
                            )
                        )
                )

                // Floating Liquid Glass top actions (Back + Enriching/Favourite)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NoirGlassIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        onClick = onBack,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isLoadingDetails) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(NoirColors.GlassBackground)
                                    .border(0.75.dp, NoirColors.GlassBorder, CircleShape)
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text("Loading...", fontSize = 11.sp, color = Color.White, maxLines = 1)
                            }
                        }
                        NoirGlassIconButton(
                            icon = if (inFavorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            onClick = { viewModel.toggleFavorite(item) },
                            size = 40.dp,
                            iconSize = 20.dp,
                            tint = if (inFavorites) NoirColors.Error else Color.White
                        )
                    }
                }

                // Poster + Title / Logo row anchored cleanly at bottom
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NoirColors.Card)
                            .border(1.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                    ) {
                        NoirAsyncImage(
                            url = item.posterUrl ?: item.backdropUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            fallbackIcon = Icons.Default.Movie,
                            fallbackText = item.title,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (item.isTamilNative || item.isTamilDubbed) TamilAudioBadge()
                            item.year?.let { MediaBadge(it.toString()) }
                            item.runtimeMinutes?.let {
                                MediaBadge(TimeFormatters.formatRuntimeMinutes(it), tone = BadgeTone.MUTED)
                            }
                            item.certification?.takeIf { it.isNotBlank() }?.let {
                                MediaBadge(it, tone = BadgeTone.MUTED)
                            }
                        }

                        if (!item.logoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.logoUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxWidth(0.82f)
                                    .heightIn(max = 52.dp)
                            )
                        } else {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 27.sp),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        item.primaryRating?.takeIf { it > 0.0 }?.let { rating ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = NoirColors.Warning,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", rating)} / 10",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                val sourceText = buildString {
                                    item.origin?.sourceName?.takeIf { it.isNotBlank() }?.let { append(it) }
                                    if (item.tmdbEnriched && item.origin?.sourceId != "tmdb") {
                                        if (isNotEmpty()) append(" + ")
                                        append("TMDB")
                                    }
                                }
                                if (sourceText.isNotBlank()) {
                                    Text(
                                        text = "· $sourceText",
                                        fontSize = 12.sp,
                                        color = NoirColors.TextTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Action Bar: White Capsule Play + Glass Watchlist + Glass Share
        item(key = "actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoirWhiteCapsuleButton(
                    text = "Play",
                    leadingIcon = Icons.Default.PlayArrow,
                    onClick = {
                        val firstEpId = seasonEpisodes.firstOrNull()?.id
                        onOpenStreams(item, firstEpId)
                    },
                    minHeight = 50.dp,
                    modifier = Modifier.weight(1f)
                )
                NoirGlassIconButton(
                    icon = if (inWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Watchlist",
                    onClick = { viewModel.toggleWatchlist(item) },
                    size = 50.dp,
                    iconSize = 21.dp,
                    tint = Color.White,
                    backgroundColor = if (inWatchlist) Color.White.copy(alpha = 0.22f) else NoirColors.GlassBackground,
                    borderColor = if (inWatchlist) Color.White.copy(alpha = 0.45f) else NoirColors.GlassBorder
                )
                NoirGlassIconButton(
                    icon = Icons.Default.Share,
                    contentDescription = "Share",
                    onClick = {
                        val shareText = buildString {
                            append(item.title)
                            item.year?.let { append(" ($it)") }
                            append(" — Check it out on NOIR")
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Share ${item.title}"))
                        }
                    },
                    size = 50.dp,
                    iconSize = 20.dp
                )
            }
        }

        // Borderless Expandable Overview + Genres directly on pure #000000
        if (item.overview.isNotBlank() || item.genres.isNotEmpty()) {
            item(key = "overview") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!item.logoUrl.isNullOrBlank()) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                    }
                    if (item.overview.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = item.overview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD4D4D8),
                                maxLines = if (overviewExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.overview.length > 140) {
                                Text(
                                    text = if (overviewExpanded) "Less" else "More",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { overviewExpanded = !overviewExpanded }
                                        .padding(vertical = 2.dp, horizontal = 2.dp)
                                )
                            }
                        }
                    }
                    if (item.genres.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item.genres.forEach { g ->
                                MediaBadge(g, tone = BadgeTone.MUTED)
                            }
                        }
                    }
                }
            }
        }

        // Borderless Crew Details directly on pure #000000 with subtle divider
        if (hasCrewSummary) {
            item(key = "crew") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = NoirColors.Divider, thickness = 0.5.dp, modifier = Modifier.padding(bottom = 4.dp))
                    Text("Crew & Creators", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    item.creators.takeIf { it.isNotEmpty() }?.let { creators ->
                        CrewInfoLine(label = "Creators", value = creators.joinToString(", "))
                    }
                    item.director?.takeIf { it.isNotBlank() }?.let { director ->
                        CrewInfoLine(label = "Director", value = director)
                    }
                    item.writers.takeIf { it.isNotEmpty() }?.let { writers ->
                        CrewInfoLine(label = "Writers", value = writers.take(4).joinToString(", "))
                    }
                    item.producers.takeIf { it.isNotEmpty() }?.let { producers ->
                        CrewInfoLine(label = "Producers", value = producers.take(4).joinToString(", "))
                    }
                }
            }
        }

        // Horizontal Scrollable Cast Section with Profile Images, Character Names & View All
        if (item.cast.isNotEmpty()) {
            item(key = "cast") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Cast", style = MaterialTheme.typography.titleLarge)
                        Surface(
                            onClick = { showAllCastSheet = true },
                            shape = RoundedCornerShape(8.dp),
                            color = NoirColors.Card,
                            border = BorderStroke(0.75.dp, NoirColors.Border)
                        ) {
                            Text(
                                text = "View All Cast",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(item.cast.take(18), key = { it.id }) { member ->
                            CastCard(
                                member = member,
                                onClick = {
                                    member.tmdbPersonId?.let { pid -> viewModel.openPersonDetails(pid) }
                                        ?: viewModel.showMessage("Save a valid TMDB key to view ${member.name}'s profile.")
                                }
                            )
                        }
                    }
                }
            }
        }

        // Seasons & Episodes
        if (seasons.isNotEmpty()) {
            item(key = "seasons") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Episodes",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        seasons.forEach { s ->
                            NoirFilterChip(
                                label = "Season $s",
                                selected = selectedSeason == s,
                                onClick = { selectedSeason = s }
                            )
                        }
                    }
                }
            }

            items(seasonEpisodes, key = { it.id }) { ep ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NoirColors.Card)
                        .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                        .clickable { onOpenStreams(item, ep.id) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 108.dp, height = 62.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NoirColors.Elevated),
                        contentAlignment = Alignment.Center
                    ) {
                        NoirAsyncImage(
                            url = ep.thumbnailUrl ?: item.backdropUrl,
                            contentDescription = ep.title,
                            contentScale = ContentScale.Crop,
                            fallbackIcon = Icons.Default.Movie,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f))
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "E${ep.episode} · ${ep.title}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (ep.overview.isNotBlank()) {
                            Text(
                                text = ep.overview,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ep.runtimeMinutes?.let { rt ->
                            Text(
                                text = TimeFormatters.formatRuntimeMinutes(rt),
                                fontSize = 10.5.sp,
                                color = NoirColors.TextTertiary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Recommendations Row
        if (item.recommendations.isNotEmpty()) {
            item(key = "recommendations") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Recommendations",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(item.recommendations, key = { "rec_${it.id}" }) { rec ->
                            NoirPosterCard(
                                item = rec,
                                width = 132.dp,
                                onClick = { viewModel.openDetails(rec) }
                            )
                        }
                    }
                }
            }
        }

        // Similar Titles Row
        if (item.similarTitles.isNotEmpty()) {
            item(key = "similar") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "More Like This",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(item.similarTitles, key = { "sim_${it.id}" }) { sim ->
                            NoirPosterCard(
                                item = sim,
                                width = 132.dp,
                                onClick = { viewModel.openDetails(sim) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Full Cast & Crew Modal Sheet
    if (showAllCastSheet) {
        AllCastCrewSheet(
            title = item.title,
            cast = item.cast,
            crew = item.crew,
            onSelectActor = { member ->
                showAllCastSheet = false
                member.tmdbPersonId?.let { viewModel.openPersonDetails(it) }
            },
            onDismiss = { showAllCastSheet = false }
        )
    }

    // Actor Details Modal Sheet
    if (isLoadingPerson || selectedPerson != null) {
        PersonDetailsSheet(
            person = selectedPerson,
            isLoading = isLoadingPerson,
            onSelectCredit = { credit ->
                viewModel.dismissPersonDetails()
                viewModel.openDetails(credit)
            },
            onDismiss = { viewModel.dismissPersonDetails() }
        )
    }
}

@Composable
private fun CrewInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = NoirColors.TextTertiary,
            modifier = Modifier.width(74.dp)
        )
        Text(
            text = value,
            fontSize = 12.5.sp,
            color = Color(0xFFE4E4E7),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CastCard(
    member: CastMember,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(84.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(NoirColors.Elevated)
                .border(0.75.dp, NoirColors.GlassBorder, CircleShape)
        ) {
            NoirAsyncImage(
                url = member.profileUrl,
                contentDescription = member.name,
                contentScale = ContentScale.Crop,
                fallbackIcon = Icons.Default.Person,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = member.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (member.character.isNotBlank()) {
                Text(
                    text = member.character,
                    fontSize = 10.5.sp,
                    color = NoirColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllCastCrewSheet(
    title: String,
    cast: List<CastMember>,
    crew: List<CrewMember>,
    onSelectActor: (CastMember) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = NoirRadii.BottomSheet, topEnd = NoirRadii.BottomSheet),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cast & Crew", style = MaterialTheme.typography.titleLarge)
                    Text(title, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                }
            }
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(cast, key = { it.id }) { member ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NoirColors.Card)
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                            .clickable(enabled = member.tmdbPersonId != null) { onSelectActor(member) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(NoirColors.Elevated)
                        ) {
                            NoirAsyncImage(
                                url = member.profileUrl,
                                contentDescription = member.name,
                                fallbackIcon = Icons.Default.Person,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(member.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (member.character.isNotBlank()) {
                                Text(member.character, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            member.episodeCount?.takeIf { it > 0 }?.let { eps ->
                                Text("$eps episodes", fontSize = 10.5.sp, color = NoirColors.TextTertiary)
                            }
                        }
                    }
                }
                if (crew.isNotEmpty()) {
                    item(key = "crew_sep") {
                        Text(
                            text = "KEY CREW",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirColors.TextTertiary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(crew.take(20), key = { it.id }) { cm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(NoirColors.Card)
                                .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cm.name, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            MediaBadge(cm.job, tone = BadgeTone.MUTED)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonDetailsSheet(
    person: PersonDetails?,
    isLoading: Boolean,
    onSelectCredit: (MediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalNoirAccent.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        shape = RoundedCornerShape(topStart = NoirRadii.BottomSheet, topEnd = NoirRadii.BottomSheet),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(min = 240.dp, max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = person?.name ?: "Actor Profile",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                }
            }
            HorizontalDivider(color = NoirColors.BorderSubtle, thickness = 0.5.dp)

            if (isLoading || person == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .aspectRatio(3f / 4f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NoirColors.Card)
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                    ) {
                        NoirAsyncImage(
                            url = person.profileUrl,
                            contentDescription = person.name,
                            fallbackIcon = Icons.Default.Person,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        person.knownForDepartment?.let { dept ->
                            MediaBadge(dept, tone = BadgeTone.ACCENT)
                        }
                        person.birthday?.let { dob ->
                            Text("Born: $dob", style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                        }
                        person.placeOfBirth?.let { place ->
                            Text(place, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (person.biography.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NoirColors.Card)
                            .border(0.75.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Biography", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = person.biography,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = Color(0xFFD4D4D8)
                        )
                    }
                }

                if (person.knownForCredits.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Known For",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(person.knownForCredits, key = { "pcredit_${it.id}" }) { credit ->
                                NoirPosterCard(
                                    item = credit,
                                    width = 118.dp,
                                    onClick = { onSelectCredit(credit) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
