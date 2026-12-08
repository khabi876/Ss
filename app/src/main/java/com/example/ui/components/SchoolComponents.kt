package com.example.ui.components

import android.app.DatePickerDialog
import android.app.DownloadManager
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.FirestoreMediaStore
import com.example.data.SchoolFirestoreProvider
import com.example.data.launchGoogleBrowserSignIn
import com.example.data.onGoogleSignInClicked
import com.example.model.ExpiryPolicy
import com.example.model.NoteEntry
import com.example.model.PdfValidation
import com.example.model.SchoolClasses
import com.example.model.UploadProgressState
import com.example.ui.icons.LucideIcons
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardWhite
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedContainer
import com.example.ui.theme.LightBlue
import com.example.ui.theme.LightBlueBorder
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftSurfaceTint
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.google.firebase.Timestamp
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object SchoolDateUtils {
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun todayIso(): String = isoFormat.format(Date())
}

@Composable
fun <T> rememberScrollSafeState(
    latestState: com.example.model.UiState<List<T>>,
    listState: LazyListState,
    resetKey: Any? = Unit
): com.example.model.UiState<List<T>> {
    var stableState by remember(resetKey) { mutableStateOf(latestState) }
    val currentLatest by rememberUpdatedState(latestState)
    LaunchedEffect(listState, resetKey) {
        snapshotFlow { listState.isScrollInProgress to currentLatest }
            .distinctUntilChanged()
            .collect { (scrolling, nextState) ->
                val isResolvingFromLoading =
                    stableState is com.example.model.UiState.Loading &&
                        nextState !is com.example.model.UiState.Loading
                if (!scrolling || isResolvingFromLoading || nextState is com.example.model.UiState.Loading) {
                    if (stableState != nextState) {
                        stableState = nextState
                    }
                }
            }
    }
    return stableState
}

private val ClassPillShape = RoundedCornerShape(12.dp)

@Composable
fun ClassPillButton(
    label: String,
    isSelected: Boolean,
    isMarked: Boolean,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isSelected -> accentColor
        isMarked -> LightBlue
        else -> SoftSurfaceTint
    }
    val contentColor = when {
        isSelected -> CardWhite
        isMarked -> RoyalBlue
        else -> TextPrimary
    }
    val borderColor = when {
        isSelected -> accentColor
        isMarked -> RoyalBlue.copy(alpha = 0.55f)
        else -> BorderSlate
    }
    val borderWidth = if (isSelected || isMarked) 1.5.dp else 1.dp

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(ClassPillShape)
            .background(bgColor, ClassPillShape)
            .border(borderWidth, borderColor, ClassPillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (isMarked) {
            Icon(
                imageVector = LucideIcons.BookmarkCheck,
                contentDescription = "Marked class",
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassSelectorGrid(
    selectedClass: String?,
    onClassSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    classes: List<String> = SchoolClasses.classes,
    markedClasses: Set<String> = emptySet(),
    accentColor: Color = RoyalBlue,
    tagPrefix: String = "class_btn"
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        classes.forEach { cls ->
            val tag = remember(tagPrefix, cls) {
                "${tagPrefix}_${cls.lowercase().replace("-", "_").replace(" ", "_")}"
            }
            ClassPillButton(
                label = cls,
                isSelected = cls == selectedClass,
                isMarked = cls in markedClasses,
                accentColor = accentColor,
                tag = tag,
                onClick = { onClassSelected(cls) }
            )
        }
    }
}

@Composable
fun DatePickerOutlinedField(
    label: String,
    dateValue: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "date_picker_field"
) {
    val context = LocalContext.current
    val openPicker = {
        val cal = Calendar.getInstance()
        val parts = dateValue.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            val d = parts[2].toIntOrNull()
            if (y != null && m != null && d != null) {
                cal.set(y, m - 1, d)
            }
        }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val formatted = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                onDateSelected(formatted)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    OutlinedTextField(
        value = dateValue,
        onValueChange = { onDateSelected(it) },
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = RoyalBlue,
            unfocusedBorderColor = BorderSlate
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        trailingIcon = {
            IconButton(
                onClick = openPicker,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = LucideIcons.Calendar,
                    contentDescription = "Select $label",
                    tint = RoyalBlue
                )
            }
        }
    )
}

@Composable
fun SchoolLoadingState(
    message: String = "Loading real-time academic records...",
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("realtime_loading_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(
                color = RoyalBlue,
                trackColor = LightBlue,
                strokeWidth = 3.dp,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(LightBlue)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(SoftSurfaceTint)
                )
            }
        }
    }
}

@Composable
fun UploadProgressBanner(
    uploadProgress: UploadProgressState?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = uploadProgress != null,
        enter = fadeIn(tween(180)) + expandVertically(),
        exit = fadeOut(tween(220)) + shrinkVertically()
    ) {
        val state = uploadProgress ?: return@AnimatedVisibility
        val animatedFraction by animateFloatAsState(
            targetValue = state.progress.coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 220),
            label = "upload_progress_fraction"
        )
        Card(
            modifier = modifier
                .fillMaxWidth()
                .testTag("upload_progress_banner"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardWhite),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(1.5.dp, RoyalBlue.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = LucideIcons.UploadCloud,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = state.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LightBlue
                    ) {
                        Text(
                            text = "${(animatedFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { animatedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (animatedFraction >= 0.99f) SuccessGreen else RoyalBlue,
                    trackColor = LightBlue,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LightBlue
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.padding(12.dp).size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ErrorRedContainer),
        border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = LucideIcons.AlertCircle,
                contentDescription = null,
                tint = ErrorRed,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = ErrorRed
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showCloudVerifyAction: Boolean = false,
    onCloudVerified: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isVerifying by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isError) ErrorRedContainer else SuccessGreenContainer,
        border = BorderStroke(
            1.dp,
            if (isError) ErrorRed.copy(alpha = 0.35f) else SuccessGreen.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isError) LucideIcons.AlertCircle else LucideIcons.CheckCircle2,
                    contentDescription = null,
                    tint = if (isError) ErrorRed else SuccessGreen,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) ErrorRed else SuccessGreen,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.X,
                        contentDescription = "Dismiss message",
                        tint = if (isError) ErrorRed else SuccessGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (isError && showCloudVerifyAction) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            isVerifying = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isVerifying = false
                                    onCloudVerified()
                                    onDismiss()
                                },
                                onAuthError = { isVerifying = false },
                                scope = scope,
                                onAuthCancelled = { isVerifying = false }
                            )
                        },
                        enabled = !isVerifying,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NavyPrimary,
                            contentColor = CardWhite
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("verify_cloud_access_button")
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = CardWhite,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Sign In / Verify Google")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            isVerifying = true
                            launchGoogleBrowserSignIn(
                                context = context,
                                onAuthSuccess = {
                                    isVerifying = false
                                    onCloudVerified()
                                    onDismiss()
                                },
                                onAuthError = { isVerifying = false },
                                scope = scope,
                                onAuthCancelled = { isVerifying = false }
                            )
                        },
                        enabled = !isVerifying,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NavyPrimary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NavyPrimary),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("verify_cloud_browser_button")
                    ) {
                        Text("Browser Sign-In")
                    }
                }
            }
        }
    }
}

@Composable
fun DevelopedByFooter(
    isDarkBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp)
            .testTag("developed_by_khubaib_footer"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(id = R.string.developed_by_khubaib),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = if (isDarkBackground) LightBlue.copy(alpha = 0.78f) else TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ConnectivitySyncBanner(
    isOnline: Boolean,
    hasPendingWrites: Boolean,
    isFromCache: Boolean,
    isTeacherMode: Boolean,
    modifier: Modifier = Modifier
) {
    if (isOnline && !hasPendingWrites && !isFromCache) return

    val containerColor: Color
    val contentColor: Color
    val borderColor: Color
    val icon: ImageVector
    val title: String
    val subtitle: String

    when {
        !isOnline -> {
            containerColor = WarningAmberContainer
            contentColor = Color(0xFF92400E)
            borderColor = WarningAmber.copy(alpha = 0.5f)
            icon = LucideIcons.WifiOff
            title = "Offline Mode"
            subtitle = when {
                isTeacherMode && hasPendingWrites ->
                    "Pending teacher updates are saved locally and queued to sync automatically once connected."
                isTeacherMode ->
                    "You are offline. Changes saved now will be queued locally and synced automatically once connected."
                else ->
                    "Viewing offline cached school data. Updates will refresh automatically once connected."
            }
        }
        hasPendingWrites -> {
            containerColor = LightBlue
            contentColor = NavyPrimary
            borderColor = LightBlueBorder
            icon = LucideIcons.RefreshCw
            title = "Syncing Queued Updates"
            subtitle = "Uploading pending offline changes to Firebase Firestore..."
        }
        else -> {
            containerColor = LightBlue
            contentColor = NavyPrimary
            borderColor = LightBlueBorder
            icon = LucideIcons.Cloud
            title = "Showing Cached Data"
            subtitle = "Displaying saved local records while checking for latest updates."
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("connectivity_sync_banner"),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
fun PendingSyncBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.testTag("pending_sync_badge"),
        shape = RoundedCornerShape(8.dp),
        color = WarningAmberContainer,
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = LucideIcons.Cloud,
                contentDescription = "Pending cloud sync",
                tint = Color(0xFFB45309),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Pending sync",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB45309)
            )
        }
    }
}

@Composable
fun SchoolLogoImage(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.img_school_logo),
        contentDescription = stringResource(id = R.string.school_logo_cd),
        modifier = modifier.clip(RoundedCornerShape(16.dp)),
        contentScale = ContentScale.Crop
    )
}

@Composable
fun FullscreenImageDialog(
    imageUrl: String,
    title: String,
    onDismiss: () -> Unit,
    onDownloadClick: (() -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(NavyPrimary.copy(alpha = 0.96f)),
            color = NavyPrimary.copy(alpha = 0.96f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = CardWhite,
                        modifier = Modifier.weight(1f)
                    )
                    if (onDownloadClick != null) {
                        IconButton(
                            onClick = onDownloadClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("fullscreen_download_image_button")
                        ) {
                            Icon(
                                imageVector = LucideIcons.Download,
                                contentDescription = "Save image to Gallery",
                                tint = CardWhite
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = LucideIcons.X,
                            contentDescription = "Close image",
                            tint = CardWhite
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onDismiss() }
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SubcomposeAsyncImage(
                        model = imageUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        loading = {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = CardWhite)
                            }
                        }
                    )
                }
            }
        }
    }
}

object PdfUriUtils {
    private val mediaIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun resolveDisplayName(contentResolver: ContentResolver, uri: Uri): String {
        var name: String? = null
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) name = cursor.getString(idx)
                    }
                }
        }
        return PdfValidation.sanitizePdfFileName(name)
    }

    fun openPdfUrl(context: Context, pdfUrl: String, fileName: String = "document.pdf") {
        val cleanUrl = pdfUrl.trim()
        if (cleanUrl.isEmpty()) return

        if (FirestoreMediaStore.isCloudMediaUrl(cleanUrl)) {
            val mediaId = FirestoreMediaStore.extractMediaId(cleanUrl)
            if (mediaId == null) {
                Toast.makeText(context, "Invalid cloud PDF link.", Toast.LENGTH_SHORT).show()
                return
            }
            val appContext = context.applicationContext
            val safeId = mediaId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val cacheDir = File(appContext.cacheDir, "cached_pdfs").apply { mkdirs() }
            val cacheFile = File(cacheDir, "$safeId.pdf")

            mediaIoScope.launch {
                if (!cacheFile.exists() || cacheFile.length() == 0L) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(appContext, "Loading PDF...", Toast.LENGTH_SHORT).show()
                    }
                    val tempFile = File(cacheDir, "$safeId.tmp")
                    val downloadResult = runCatching {
                        val db = SchoolFirestoreProvider.getDatabase(appContext)
                        FileOutputStream(tempFile).use { out ->
                            FirestoreMediaStore.writeMediaToStream(db, mediaId, out)
                        }
                        if (cacheFile.exists()) cacheFile.delete()
                        if (!tempFile.renameTo(cacheFile)) {
                            tempFile.copyTo(cacheFile, overwrite = true)
                            tempFile.delete()
                        }
                    }
                    downloadResult.onFailure { err ->
                        runCatching { tempFile.delete() }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                appContext,
                                err.localizedMessage ?: "Failed to load PDF.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        return@launch
                    }
                }

                withContext(Dispatchers.Main) {
                    val contentUri = runCatching {
                        FileProvider.getUriForFile(
                            appContext,
                            "${appContext.packageName}.pdfprovider",
                            cacheFile
                        )
                    }.getOrNull()
                    if (contentUri == null) {
                        Toast.makeText(appContext, "Unable to share cached PDF.", Toast.LENGTH_SHORT).show()
                        return@withContext
                    }
                    val pdfIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(contentUri, "application/pdf")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val opened = runCatching {
                        appContext.startActivity(pdfIntent)
                        true
                    }.getOrElse { false }
                    if (!opened) {
                        Toast.makeText(
                            appContext,
                            "No PDF viewer app found. Tap Download to save $fileName.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            return
        }

        val uri = Uri.parse(cleanUrl)
        val pdfIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(pdfIntent)
            true
        }.getOrElse { false }

        if (!opened) {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val fallbackOpened = runCatching {
                context.startActivity(fallbackIntent)
                true
            }.getOrElse { false }
            if (!fallbackOpened) {
                Toast.makeText(
                    context,
                    "No PDF viewer or browser found on this device.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun downloadPdfUrl(context: Context, pdfUrl: String, fileName: String) {
        val cleanUrl = pdfUrl.trim()
        val safeName = PdfValidation.sanitizePdfFileName(fileName, "Saqib_School_Document.pdf")

        if (FirestoreMediaStore.isCloudMediaUrl(cleanUrl)) {
            val mediaId = FirestoreMediaStore.extractMediaId(cleanUrl)
            if (mediaId == null) {
                Toast.makeText(context, "Invalid cloud PDF download link.", Toast.LENGTH_SHORT).show()
                return
            }
            val appContext = context.applicationContext
            Toast.makeText(appContext, "Downloading $safeName...", Toast.LENGTH_SHORT).show()

            mediaIoScope.launch {
                val db = SchoolFirestoreProvider.getDatabase(appContext)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = appContext.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val targetUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (targetUri == null) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(appContext, "Unable to access Downloads folder.", Toast.LENGTH_SHORT).show()
                        }
                        return@launch
                    }
                    val saveResult = runCatching {
                        resolver.openOutputStream(targetUri)?.use { out ->
                            FirestoreMediaStore.writeMediaToStream(db, mediaId, out)
                        } ?: error("Downloads output stream unavailable")
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(targetUri, values, null, null)
                    }
                    saveResult.onSuccess {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(appContext, "Saved $safeName to Downloads", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { err ->
                        runCatching { resolver.delete(targetUri, null, null) }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                appContext,
                                err.localizedMessage ?: "Failed to download PDF.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                } else {
                    val dir = (appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.cacheDir)
                        .apply { mkdirs() }
                    val targetFile = File(dir, safeName)
                    val saveResult = runCatching {
                        FileOutputStream(targetFile).use { out ->
                            FirestoreMediaStore.writeMediaToStream(db, mediaId, out)
                        }
                    }
                    saveResult.onSuccess {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(appContext, "Saved $safeName", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { err ->
                        runCatching { targetFile.delete() }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                appContext,
                                err.localizedMessage ?: "Failed to download PDF.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
            return
        }

        if (!cleanUrl.startsWith("https://")) {
            Toast.makeText(context, "Invalid or insecure PDF download link.", Toast.LENGTH_SHORT).show()
            return
        }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            openPdfUrl(context, cleanUrl, safeName)
            return
        }

        val queued = runCatching {
            val request = DownloadManager.Request(Uri.parse(cleanUrl)).apply {
                setTitle(safeName)
                setDescription("Downloading from Saqib Public High School")
                setMimeType("application/pdf")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
                } else {
                    setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, safeName)
                }
            }
            dm.enqueue(request)
            true
        }.getOrElse { false }

        if (queued) {
            Toast.makeText(context, "Downloading $safeName to Downloads...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Opening PDF in browser...", Toast.LENGTH_SHORT).show()
            openPdfUrl(context, cleanUrl, safeName)
        }
    }
}

object NoteDownloadUtils {
    fun suggestedNotePdfName(note: NoteEntry): String {
        val raw = "${note.subjectName}_${note.title}_${note.date}".trim('_')
        return PdfValidation.sanitizePdfFileName(raw, "Study_Notes.pdf")
    }

    fun writeNotePdfToStream(outputStream: OutputStream, note: NoteEntry) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44f
        val maxTextWidth = pageWidth - (margin * 2f)

        val document = PdfDocument()
        val headerBgPaint = Paint().apply { color = android.graphics.Color.parseColor("#0F2447") }
        val schoolPaint = Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#DBEAFE")
            textSize = 11f
            isAntiAlias = true
        }
        val titlePaint = Paint().apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val metaPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#2563EB")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#1E293B")
            textSize = 12f
            isAntiAlias = true
        }
        val footerPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            textSize = 10f
            isAntiAlias = true
        }
        val dividerPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        fun wrapLines(text: String, paint: Paint): List<String> {
            val wrapped = mutableListOf<String>()
            text.split("\n").forEach { paragraph ->
                if (paragraph.isBlank()) {
                    wrapped.add("")
                } else {
                    val words = paragraph.trim().split(Regex("\\s+"))
                    var current = StringBuilder()
                    for (word in words) {
                        val candidate = if (current.isEmpty()) word else "$current $word"
                        if (paint.measureText(candidate) <= maxTextWidth) {
                            current = StringBuilder(candidate)
                        } else {
                            if (current.isNotEmpty()) wrapped.add(current.toString())
                            current = StringBuilder(word)
                        }
                    }
                    if (current.isNotEmpty()) wrapped.add(current.toString())
                }
            }
            return wrapped
        }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas: Canvas = page.canvas

        // Draw school header on page 1
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 84f, headerBgPaint)
        canvas.drawText("SAQIB PUBLIC HIGH SCHOOL", margin, 36f, schoolPaint)
        canvas.drawText(
            "Study Notes • Class ${note.className} • ${note.subjectName}",
            margin,
            58f,
            subtitlePaint
        )

        var y = 116f
        canvas.drawText("${note.subjectName}  •  ${note.date}", margin, y, metaPaint)
        y += 24f

        val titleLines = wrapLines(note.title.ifBlank { "Study Notes" }, titlePaint)
        for (line in titleLines) {
            canvas.drawText(line, margin, y, titlePaint)
            y += 22f
        }
        y += 4f
        canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
        y += 22f

        val bodyText = buildString {
            if (note.content.isNotBlank()) append(note.content.trim())
            if (!note.pdfUrl.isNullOrBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("Attached PDF: ${note.pdfFileName ?: "notes.pdf"}")
            }
        }.ifBlank { "Study notes for ${note.subjectName}." }

        val bodyLines = wrapLines(bodyText, bodyPaint)
        val lineHeight = 18f
        val bottomLimit = pageHeight - 54f

        for (line in bodyLines) {
            if (y > bottomLimit) {
                canvas.drawText("Developed by Khubaib • Page $pageNumber", margin, pageHeight - 24f, footerPaint)
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = margin + 12f
            }
            canvas.drawText(line, margin, y, bodyPaint)
            y += lineHeight
        }

        canvas.drawText("Developed by Khubaib • Page $pageNumber", margin, pageHeight - 24f, footerPaint)
        document.finishPage(page)
        try {
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    /**
     * Saves a clean offline PDF copy of a study note directly into Downloads on Android 10+ (zero permissions).
     * Returns true if saved directly via MediaStore, or false on Android 7-9 so the caller can invoke
     * SAF CreateDocument("application/pdf").
     */
    fun saveTextNoteAsPdfToDownloads(context: Context, note: NoteEntry): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return false
        }
        val safeName = suggestedNotePdfName(note)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            Toast.makeText(context, "Unable to access Downloads folder.", Toast.LENGTH_SHORT).show()
            return true
        }
        val ok = runCatching {
            resolver.openOutputStream(uri)?.use { stream ->
                writeNotePdfToStream(stream, note)
            } ?: error("Output stream unavailable")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrElse {
            runCatching { resolver.delete(uri, null, null) }
            false
        }

        Toast.makeText(
            context,
            if (ok) "Saved $safeName to Downloads" else "Failed to export note PDF.",
            Toast.LENGTH_SHORT
        ).show()
        return true
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpiryDaysSelector(
    selectedDays: Int,
    onDaysSelected: (Int) -> Unit,
    accentColor: Color = RoyalBlue,
    tagPrefix: String = "expiry",
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Auto-Delete After (Default: 1 Day / 24h)",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary
        )
        Text(
            text = if (selectedDays == 1) {
                "Automatically deleted from database after 24 hours (1 day)."
            } else {
                "Automatically deleted from database after $selectedDays days."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExpiryPolicy.presetDays.forEach { days ->
                val isSelected = days == selectedDays
                FilterChip(
                    selected = isSelected,
                    onClick = { onDaysSelected(days) },
                    label = {
                        Text(
                            text = if (days == 1) "1 Day (24h)" else "$days Days"
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accentColor,
                        selectedLabelColor = CardWhite
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_expiry_${days}")
                )
            }
        }
    }
}

@Composable
fun ExpiryCountdownBadge(
    expiresAt: Timestamp?,
    expiryDays: Int,
    modifier: Modifier = Modifier
) {
    val label = remember(expiresAt, expiryDays) {
        ExpiryPolicy.formatRemainingLabel(expiresAt, expiryDays)
    }
    Surface(
        modifier = modifier.testTag("expiry_countdown_badge"),
        shape = RoundedCornerShape(8.dp),
        color = WarningAmberContainer,
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = LucideIcons.Clock,
                contentDescription = "Auto-delete schedule",
                tint = Color(0xFFB45309),
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB45309)
            )
        }
    }
}

@Composable
fun PdfAttachmentCard(
    fileName: String,
    subtitle: String = "Tap to open or download PDF",
    accentColor: Color = RoyalBlue,
    onOpenPdf: () -> Unit,
    onDownloadPdf: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTag: String = "pdf_attachment_card"
) {
    Surface(
        onClick = onOpenPdf,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = LightBlue.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Icon(
                        imageVector = LucideIcons.FileDown,
                        contentDescription = "PDF document",
                        tint = accentColor,
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fileName.ifBlank { "Document.pdf" },
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onDownloadPdf == null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentColor
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelMedium,
                                color = CardWhite
                            )
                            Icon(
                                imageVector = LucideIcons.ExternalLink,
                                contentDescription = null,
                                tint = CardWhite,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
            if (onDownloadPdf != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenPdf,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("${testTag}_open"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accentColor),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = CardWhite,
                            contentColor = accentColor
                        )
                    ) {
                        Icon(
                            imageVector = LucideIcons.ExternalLink,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open")
                    }
                    Button(
                        onClick = onDownloadPdf,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("${testTag}_download"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = CardWhite
                        )
                    ) {
                        Icon(
                            imageVector = LucideIcons.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download")
                    }
                }
            }
        }
    }
}

@Composable
fun SelectedPdfDraftCard(
    fileName: String,
    accentColor: Color = RoyalBlue,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "selected_pdf_draft_card"
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = SoftSurfaceTint,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = LucideIcons.FileText,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "PDF ready (max 20 MB)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = LucideIcons.X,
                    contentDescription = "Remove selected PDF",
                    tint = ErrorRed,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
