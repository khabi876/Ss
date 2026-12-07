package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.DevelopedByFooter
import com.example.ui.components.SchoolLogoImage
import com.example.ui.icons.LucideIcons
import com.example.ui.theme.CardWhite
import com.example.ui.theme.LightBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavySecondary
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.update.GitHubReleaseInfo

@Composable
fun LandingScreen(
    isInitialAppLoading: Boolean = false,
    availableRelease: GitHubReleaseInfo? = null,
    currentVersionLabel: String = "",
    onOpenUpdatesClick: () -> Unit = {},
    onTeacherPanelClick: () -> Unit,
    onStudentPanelClick: () -> Unit
) {
    Scaffold(
        containerColor = NavyPrimary,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NavyPrimary,
                            NavySecondary,
                            NavyPrimary
                        )
                    )
                )
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AnimatedVisibility(
                    visible = isInitialAppLoading,
                    enter = fadeIn(tween(150)) + expandVertically(),
                    exit = fadeOut(tween(220)) + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .testTag("initial_app_loading_pill"),
                        shape = RoundedCornerShape(14.dp),
                        color = RoyalBlue.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, LightBlue.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = LightBlue,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Loading latest school updates...",
                                style = MaterialTheme.typography.labelLarge,
                                color = CardWhite
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = availableRelease != null,
                    enter = fadeIn(tween(200)) + expandVertically(),
                    exit = fadeOut(tween(180)) + shrinkVertically()
                ) {
                    val release = availableRelease
                    if (release != null) {
                        Surface(
                            onClick = onOpenUpdatesClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                                .testTag("landing_update_available_banner"),
                            shape = RoundedCornerShape(14.dp),
                            color = SuccessGreen.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color(0xFF6EE7B7).copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = LucideIcons.FileDown,
                                    contentDescription = "App update available",
                                    tint = Color(0xFFA7F3D0),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "New App Update Available (${release.tagName})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = CardWhite
                                    )
                                    Text(
                                        text = "Tap to download & install directly inside the app",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LightBlue
                                    )
                                }
                                Icon(
                                    imageVector = LucideIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = CardWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = CardWhite.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, CardWhite.copy(alpha = 0.18f)),
                    modifier = Modifier.size(108.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        SchoolLogoImage(modifier = Modifier.fillMaxSize())
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Surface(
                    shape = CircleShape,
                    color = RoyalBlue.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "OFFICIAL ACADEMIC PORTAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = LightBlue,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(id = R.string.school_name_caps),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = CardWhite,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(id = R.string.school_tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = LightBlue.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(30.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Choose Your Portal",
                        style = MaterialTheme.typography.titleSmall,
                        color = LightBlue.copy(alpha = 0.9f),
                        modifier = Modifier.padding(start = 4.dp)
                    )

                    PortalRoleCard(
                        title = stringResource(id = R.string.student_panel),
                        subtitle = "Announcements, diary, attendance, tests, syllabus & results",
                        badge = "No Login Required",
                        icon = LucideIcons.GraduationCap,
                        iconContainerColor = LightBlue,
                        iconTint = RoyalBlue,
                        accentChipContainer = LightBlue,
                        accentChipText = RoyalBlue,
                        onClick = onStudentPanelClick,
                        testTag = "student_panel_button"
                    )

                    PortalRoleCard(
                        title = stringResource(id = R.string.teacher_panel),
                        subtitle = "Manage classes, publish notices, attendance, diary & marks",
                        badge = "Passcode + Google Account",
                        icon = LucideIcons.ShieldCheck,
                        iconContainerColor = Color(0xFF1E335A),
                        iconTint = CardWhite,
                        accentChipContainer = NavyPrimary.copy(alpha = 0.08f),
                        accentChipText = NavyPrimary,
                        onClick = onTeacherPanelClick,
                        testTag = "teacher_panel_button"
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                OutlinedButton(
                    onClick = onOpenUpdatesClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("check_app_updates_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, LightBlue.copy(alpha = 0.35f)),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        contentColor = LightBlue
                    )
                ) {
                    Icon(
                        imageVector = LucideIcons.RefreshCw,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (currentVersionLabel.isNotBlank()) {
                            "Check GitHub App Updates • $currentVersionLabel"
                        } else {
                            "Check GitHub App Updates"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                DevelopedByFooter(isDarkBackground = true)
            }
        }
    }
}

@Composable
private fun PortalRoleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    iconContainerColor: Color,
    iconTint: Color,
    accentChipContainer: Color,
    accentChipText: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = iconContainerColor,
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentChipContainer
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentChipText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(RoyalBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = LucideIcons.ArrowRight,
                    contentDescription = "Open $title",
                    tint = CardWhite,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
