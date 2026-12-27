package com.rk.store.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.rk.account.AccountManager
import com.rk.account.AccountManager.accessToken
import com.rk.activities.settings.SettingsRoutes
import com.rk.activities.settings.settingsNavController
import com.rk.common.PackageType
import com.rk.components.InfoBlock
import com.rk.components.StateScreen
import com.rk.components.XedCard
import com.rk.feature.FeatureRegistry
import com.rk.packages.StoreManager
import com.rk.packages.model.Package
import com.rk.packages.model.PersonalReview
import com.rk.packages.model.Review
import com.rk.packages.model.ReviewStats
import com.rk.packages.model.ReviewsResponse
import com.rk.resources.drawables
import com.rk.resources.strings
import com.rk.utils.logError
import com.rk.utils.okHttpClient
import com.rk.utils.timeAgo
import com.rk.utils.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface ReviewsStatus {
    object Loading : ReviewsStatus

    sealed class Error(val stringRes: Int, val drawableRes: Int) : ReviewsStatus {
        object Network : Error(strings.network_err, drawables.cloud_off)

        object Unknown : Error(strings.unknown_err, drawables.error)

        object NotSupported : Error(strings.reviews_not_supported, drawables.comment)
    }

    data class Success(val response: ReviewsResponse) : ReviewsStatus
}

@Composable
fun ReviewsPage(
    pkg: Package,
    refreshKey: Int,
    onLoaded: () -> Unit,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    onRatingChanged: (Float?) -> Unit = {},
) {
    var state by remember(pkg) { mutableStateOf<ReviewsStatus>(ReviewsStatus.Loading) }
    var personalReview by remember(pkg) { mutableStateOf<PersonalReview?>(null) }
    var isEditing by remember(pkg) { mutableStateOf(false) }
    var showDeleteDialog by remember(pkg) { mutableStateOf(false) }
    var isProcessing by remember(pkg) { mutableStateOf(false) }

    val session by AccountManager.session.collectAsState()

    val client = remember { okHttpClient }

    LaunchedEffect(pkg, refreshKey) {
        if (!pkg.supportsReviews) {
            state = ReviewsStatus.Error.NotSupported
            return@LaunchedEffect
        }

        state = ReviewsStatus.Loading
        isEditing = false
        showDeleteDialog = false
        val forceRefresh = refreshKey > 0
        val result = loadReviews(pkg.id, pkg.type, client, forceRefresh)
        state = result
        if (result is ReviewsStatus.Success) {
            personalReview = result.response.userReview
            onRatingChanged(result.response.stats.average)
        }
        onLoaded()
    }

    val onPostReview: (Int, String) -> Unit = { score, content ->
        val trimmed = content.trim()
        val previousScore = personalReview?.score
        scope.launch {
            isProcessing = true
            runCatching { StoreManager.postReview(pkg.type, pkg.id, score, trimmed) }
                .onSuccess { review ->
                    val createdReview = review.toPersonalReview()

                    val current = state
                    if (current is ReviewsStatus.Success) {
                        val updatedStats = current.response.stats.afterReviewSaved(previousScore, createdReview.score)
                        val newResponse =
                            current.response.copy(
                                userReview = createdReview,
                                stats = updatedStats,
                            )
                        state = ReviewsStatus.Success(newResponse)
                        onRatingChanged(updatedStats.average)
                    }
                    personalReview = createdReview
                    isEditing = false
                }
                .onFailure {
                    logError(it)
                    toast(strings.rating_update_failed)
                }
                .also {
                    isProcessing = false
                }
        }
    }

    val onDeleteReview: () -> Unit = {
        val existing = personalReview
        if (existing != null) {
            scope.launch {
                isProcessing = true
                runCatching { StoreManager.deleteReview(existing.id) }
                    .onSuccess {
                        val current = state
                        if (current is ReviewsStatus.Success) {
                            val updatedStats = current.response.stats.afterReviewDeleted(existing.score)
                            val newResponse =
                                current.response.copy(
                                    reviews = current.response.reviews.filterNot { it.id == existing.id },
                                    userReview = null,
                                    stats = updatedStats,
                                )
                            state = ReviewsStatus.Success(newResponse)
                            onRatingChanged(updatedStats.average)
                        }
                        personalReview = null
                        isEditing = false
                    }
                    .onFailure {
                        logError(it)
                        toast(strings.rating_update_failed)
                    }
                    .also {
                        isProcessing = false
                    }
            }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        AnimatedContent(targetState = state, modifier = Modifier.fillMaxWidth()) { state ->
            when (state) {
                ReviewsStatus.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is ReviewsStatus.Error -> {
                    val color =
                        when (state) {
                            is ReviewsStatus.Error.NotSupported -> LocalContentColor.current
                            else -> MaterialTheme.colorScheme.error
                        }
                    StateScreen(
                        painter = painterResource(state.drawableRes),
                        text = stringResource(state.stringRes),
                        color = color,
                    )
                }

                is ReviewsStatus.Success -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val otherReviews =
                            state.response.reviews.filterNot { review -> review.id == personalReview?.id }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val myReview = personalReview
                            when {
                                session == null -> {
                                    InfoBlock(
                                        text = stringResource(strings.review_sign_in_required),
                                        icon = {
                                            Icon(painter = painterResource(drawables.lock), contentDescription = null)
                                        },
                                        horizontalPadding = 0.dp,
                                        onClick =
                                            if (FeatureRegistry.isEnabled("account")) {
                                                { settingsNavController.get()?.navigate(SettingsRoutes.Account.route) }
                                            } else null,
                                    )
                                }

                                myReview == null -> {
                                    ReviewEditorCard(
                                        title = stringResource(strings.rate_package),
                                        initialScore = 0,
                                        initialContent = "",
                                        confirmLabel = stringResource(strings.submit_review),
                                        isProcessing = isProcessing,
                                        onConfirm = onPostReview,
                                    )
                                }

                                isEditing -> {
                                    ReviewEditorCard(
                                        title = stringResource(strings.edit_rating),
                                        initialScore = myReview.score,
                                        initialContent = myReview.content.orEmpty(),
                                        confirmLabel = stringResource(strings.save),
                                        isProcessing = isProcessing,
                                        onConfirm = onPostReview,
                                        onCancel = { isEditing = false },
                                    )
                                }

                                else -> {
                                    PersonalReviewItem(
                                        personalReview = myReview,
                                        enabled = !isProcessing,
                                        onEdit = { isEditing = true },
                                        onDelete = { showDeleteDialog = true },
                                    )
                                }
                            }

                            if (myReview == null || otherReviews.isNotEmpty()) {
                                ReviewList(otherReviews)
                            }
                        }
                    }
                }
            }
        }

        if (showDeleteDialog && personalReview != null) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text(stringResource(strings.delete_rating_confirm_title)) },
                text = { Text(stringResource(strings.delete_rating_confirm_msg)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteDialog = false
                            onDeleteReview()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(strings.delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(strings.cancel)) }
                },
            )
        }
    }
}

@Composable
fun ReviewList(reviews: List<Review>, modifier: Modifier = Modifier) {
    if (reviews.isEmpty()) {
        Column(
            modifier = modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(drawables.comment),
                contentDescription = null,
                tint = LocalContentColor.current,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(strings.no_reviews),
                color = LocalContentColor.current,
                modifier = Modifier.padding(top = 8.dp),
                textAlign = TextAlign.Center,
            )
        }
    } else {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            reviews.forEach { ReviewItem(it) }
        }
    }
}

@Composable
fun ReviewEditorCard(
    title: String,
    initialScore: Int,
    initialContent: String,
    confirmLabel: String,
    isProcessing: Boolean,
    onConfirm: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null,
) {
    var score by remember(initialScore) { mutableIntStateOf(initialScore) }
    var content by remember(initialContent) { mutableStateOf(initialContent) }

    XedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            RatingInput(score = score, onScoreChange = { score = it })

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(strings.rating_comment_hint)) },
                minLines = 2,
                maxLines = 4,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onCancel != null) {
                    TextButton(onClick = onCancel, enabled = !isProcessing) { Text(stringResource(strings.cancel)) }
                    Spacer(Modifier.width(8.dp))
                }
                Button(
                    onClick = { onConfirm(score, content) },
                    enabled = score in 1..5 && !isProcessing,
                ) {
                    Text(confirmLabel)
                }
            }
        }
    }
}

@Composable
fun RatingInput(score: Int, onScoreChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ratingLabel = stringResource(strings.rating)

    Row(modifier = modifier) {
        for (i in 1..5) {
            val isTinted = i <= score
            IconButton(onClick = { onScoreChange(i) }, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "$ratingLabel $i",
                    tint =
                        if (isTinted) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
fun PersonalReviewItem(
    personalReview: PersonalReview,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val session by AccountManager.session.collectAsState()
    val currentUserName = session?.user?.name ?: stringResource(strings.you)
    val currentUserImage = session?.user?.image.orEmpty()

    val review =
        Review(
            id = personalReview.id,
            score = personalReview.score,
            content = personalReview.content,
            createdAt = personalReview.createdAt,
            updatedAt = personalReview.updatedAt ?: personalReview.createdAt,
            userName = currentUserName,
            userImage = currentUserImage,
        )

    ReviewItem(
        review = review,
        modifier = modifier,
        isOwn = true,
        enabled = enabled,
        onEdit = onEdit,
        onDelete = onDelete,
    )
}

@Composable
fun ReviewItem(
    review: Review,
    modifier: Modifier = Modifier,
    isOwn: Boolean = false,
    enabled: Boolean = true,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val isEdited = review.createdAt != review.updatedAt

    XedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model =
                        ImageRequest.Builder(context)
                            .data(review.userImage)
                            .fallback(drawables.person)
                            .placeholder(drawables.person)
                            .error(drawables.person)
                            .crossfade(true)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .build(),
                    contentDescription = null,
                    modifier = Modifier.size(42.dp).clip(CircleShape),
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isOwn) stringResource(strings.your_rating) else review.userName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (isEdited) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(strings.edited),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    ReviewStars(review.score)
                }

                val timeAgo = timeAgo(System.currentTimeMillis(), review.createdAt)
                timeAgo?.let {
                    Text(
                        modifier = Modifier.align(Alignment.Top),
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val content = review.content
            if (!content.isNullOrBlank()) {
                SelectionContainer {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (onEdit != null || onDelete != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onEdit != null) {
                        TextButton(onClick = onEdit, enabled = enabled) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(strings.edit_rating))
                        }
                    }
                    if (onDelete != null) {
                        TextButton(
                            onClick = onDelete,
                            enabled = enabled,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(strings.delete_rating))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewStars(score: Int) {
    Row {
        for (i in 1..5) {
            val isTinted = i <= score
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint =
                    if (isTinted) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun ReviewStats.afterReviewSaved(previousScore: Int?, newScore: Int): ReviewStats {
    val oldAverage = average
    if (previousScore != null && oldAverage != null && count > 0) {
        val total = oldAverage * count - previousScore + newScore
        return ReviewStats(average = (total / count).coerceIn(0f, 5f), count = count)
    }

    val newCount = count + 1
    val total = (oldAverage ?: 0f) * count + newScore
    return ReviewStats(average = (total / newCount).coerceIn(0f, 5f), count = newCount)
}

private fun ReviewStats.afterReviewDeleted(score: Int): ReviewStats {
    val newCount = (count - 1).coerceAtLeast(0)
    if (newCount == 0) return ReviewStats(average = null, count = 0)

    val oldAverage = average ?: return ReviewStats(average = null, count = newCount)
    val total = (oldAverage * count - score).coerceAtLeast(0f)
    return ReviewStats(average = (total / newCount).coerceIn(0f, 5f), count = newCount)
}

private suspend fun loadReviews(
    packageId: String,
    packageType: PackageType,
    client: OkHttpClient,
    forceRefresh: Boolean = false,
): ReviewsStatus {
    return withContext(Dispatchers.IO) {
        runCatching {
            val url = StoreManager.reviewsUrl(packageType, packageId)

            val requestBuilder = Request.Builder().accessToken().url(url)
            if (forceRefresh) {
                requestBuilder.cacheControl(CacheControl.FORCE_NETWORK)
            }

            val request = requestBuilder.build()

            val jsonString =
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ReviewsStatus.Error.Unknown
                    }
                    response.body.string()
                }

            val json = Json {
                ignoreUnknownKeys = true
                allowTrailingComma = true
            }
            val reviews = json.decodeFromString<ReviewsResponse>(jsonString)

            return@runCatching ReviewsStatus.Success(reviews)
        }
            .getOrElse {
                logError(it)
                ReviewsStatus.Error.Network
            }
    }
}
