package com.giathinh.uthconnect.presentation.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthInlineProgress
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonText
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole

@Composable
fun ProfileScreen(
    uiState: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
    onOpenTickets: () -> Unit = {},
) {
    when (uiState.page) {
        ProfilePage.ChangePassword -> PasswordChangePage(
            state = uiState,
            onAction = onAction,
            modifier = modifier,
        )

        ProfilePage.EditContact -> ContactEditPage(
            state = uiState,
            onAction = onAction,
            modifier = modifier,
        )

        ProfilePage.Overview -> ProfileOverviewPage(
            uiState = uiState,
            onAction = onAction,
            onOpenTickets = onOpenTickets,
            modifier = modifier,
        )
    }
    if (uiState.confirmLogout) {
        LogoutConfirmationDialog(uiState = uiState, onAction = onAction)
    }
}

@Composable
private fun ProfileOverviewPage(
    uiState: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
    onOpenTickets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = UthDimens.Spacing.Xl),
    ) {
        Spacer(Modifier.height(UthDimens.Spacing.Lg))
        Text(
            text = stringResource(R.string.auth_profile_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.profile_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = UthTheme.extendedColors.textSecondary,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Lg))

        when {
            uiState.isLoading && uiState.student == null -> ProfileOverviewSkeleton()

            uiState.failure == ProfileFailure.LoadFailed -> UthEmptyState(
                title = stringResource(R.string.auth_profile_error),
                body = stringResource(R.string.auth_profile_try_again),
                actionLabel = stringResource(R.string.auth_profile_retry),
                onAction = { onAction(ProfileAction.RetryLoad) },
            )

            uiState.student == null -> UthEmptyState(
                title = stringResource(R.string.auth_profile_empty),
                body = stringResource(R.string.auth_profile_empty_body),
            )

            else -> ProfileOverviewContent(uiState, onAction, onOpenTickets)
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
    }
}

@Composable
private fun ProfileOverviewSkeleton() {
    val progress = rememberUthSkeletonProgress()
    val typography = MaterialTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth().progressSemantics(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        UthCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UthSkeletonBlock(progress, Modifier.size(UthDimens.Size.AvatarLarge), CircleShape)
                Spacer(Modifier.width(UthDimens.Spacing.Lg))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
                ) {
                    UthSkeletonText(progress, typography.titleLarge, Modifier.fillMaxWidth(0.85f), lines = 2)
                    UthSkeletonText(progress, typography.bodyMedium, Modifier.fillMaxWidth(0.7f))
                    UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.55f))
                }
            }
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            HorizontalDivider()
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            UthSkeletonText(progress, typography.labelSmall, Modifier.fillMaxWidth(0.45f))
        }
        UthCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UthSkeletonBlock(progress, Modifier.size(UthDimens.Size.UtilityIconContainer))
                Spacer(Modifier.width(UthDimens.Spacing.Md))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
                ) {
                    UthSkeletonText(progress, typography.titleSmall, Modifier.fillMaxWidth(0.55f))
                    UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.85f))
                }
            }
        }
    }
}

@Composable
private fun ProfileOverviewContent(
    state: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
    onOpenTickets: () -> Unit,
) {
    val student = state.student ?: return
    UserProfileIdentityCard(student)
    Spacer(Modifier.height(UthDimens.Spacing.Md))
    CompactTicketsRow(
        onClick = onOpenTickets,
        modifier = Modifier.testTag("profile_open_tickets"),
    )
    RoleScopeSection(student.role)
    SchoolInfoSection(student)
    ContactInfoSection(student)
    ProfileActionsSection(state, onAction)
}

@Composable
private fun CompactTicketsRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    UthCard(
        modifier = modifier.fillMaxWidth().heightIn(min = UthDimens.Size.MinTouchTarget),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(UthDimens.Size.UtilityIconContainer)
                    .background(colors.primaryContainer, UthDimens.Radius.UtilityIconShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_profile_tickets),
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            Spacer(Modifier.width(UthDimens.Spacing.Md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.tab_tickets),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(UthDimens.Spacing.Xxs))
                Text(
                    text = stringResource(R.string.profile_tickets_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = UthTheme.extendedColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = UthTheme.extendedColors.textTertiary,
            )
        }
    }
}

@Composable
private fun ProfileActionsSection(
    state: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val extended = UthTheme.extendedColors
    val loadingDescription = stringResource(R.string.common_loading)
    val logoutContentColor = if (state.isLoggingOut) {
        extended.textTertiary
    } else {
        extended.onDangerContainer
    }
    val logoutIconBg = if (state.isLoggingOut) {
        extended.surfaceSubtle
    } else {
        extended.dangerContainer
    }

    ProfileSectionLabel(stringResource(R.string.profile_section_account))
    UthCard(modifier = Modifier.fillMaxWidth(), contentPadding = false) {
        ProfileActionRow(
            icon = Icons.Filled.Edit,
            title = stringResource(R.string.auth_contact_edit_title),
            containerColor = colors.primaryContainer,
            iconTint = colors.onPrimaryContainer,
            titleColor = colors.onSurface,
            onClick = { onAction(ProfileAction.OpenContact) },
            modifier = Modifier.testTag("profile_edit_contact"),
        )
        ProfileDivider(modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg))
        ProfileActionRow(
            icon = Icons.Filled.Lock,
            title = stringResource(R.string.auth_password_change_title),
            containerColor = colors.primaryContainer,
            iconTint = colors.onPrimaryContainer,
            titleColor = colors.onSurface,
            onClick = { onAction(ProfileAction.OpenPassword) },
            modifier = Modifier.testTag("profile_change_password"),
        )
    }

    Spacer(Modifier.height(UthDimens.Spacing.Md))
    DisplayFeedback(state)

    UthCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = UthDimens.Size.MinTouchTarget)
            .semantics {
                if (state.isLoggingOut) stateDescription = loadingDescription
            }
            .testTag("logout_button"),
        onClick = { onAction(ProfileAction.RequestLogout) },
        enabled = !state.isLoggingOut,
        contentPadding = false,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(UthDimens.Spacing.Lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(UthDimens.Size.UtilityIconContainer)
                    .background(logoutIconBg, UthDimens.Radius.UtilityIconShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = logoutContentColor,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            Spacer(Modifier.width(UthDimens.Spacing.Md))
            Text(
                text = stringResource(R.string.auth_logout),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = logoutContentColor,
                modifier = Modifier.weight(1f),
            )
            if (state.isLoggingOut) {
                UthInlineProgress(color = extended.textTertiary, announce = false)
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = logoutContentColor,
                )
            }
        }
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    containerColor: Color,
    iconTint: Color,
    titleColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = UthDimens.Size.MinTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(UthDimens.Spacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(UthDimens.Size.UtilityIconContainer)
                .background(containerColor, UthDimens.Radius.UtilityIconShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Md))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = UthTheme.extendedColors.textTertiary,
        )
    }
}

@Composable
private fun LogoutConfirmationDialog(
    uiState: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
) {
    val extended = UthTheme.extendedColors
    AlertDialog(
        onDismissRequest = { onAction(ProfileAction.CancelLogout) },
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = extended.textSecondary,
        title = { Text(stringResource(R.string.auth_logout_confirm_title)) },
        text = {
            Column {
                Text(stringResource(R.string.auth_logout_confirm_body))
                if (uiState.failure == ProfileFailure.LogoutFailed) {
                    Spacer(Modifier.height(UthDimens.Spacing.Sm))
                    Text(
                        text = stringResource(R.string.auth_logout_failed),
                        color = extended.onDangerContainer,
                        modifier = Modifier.testTag("logout_retry_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAction(
                        if (uiState.failure == ProfileFailure.LogoutFailed) {
                            ProfileAction.RetryLogout
                        } else {
                            ProfileAction.ConfirmLogout
                        },
                    )
                },
                enabled = !uiState.isLoggingOut,
                modifier = Modifier.testTag("logout_retry_or_confirm"),
            ) {
                Text(
                    text = stringResource(
                        if (uiState.failure == ProfileFailure.LogoutFailed) {
                            R.string.auth_logout_retry
                        } else {
                            R.string.auth_logout
                        },
                    ),
                    color = extended.onDangerContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onAction(ProfileAction.CancelLogout) },
                enabled = !uiState.isLoggingOut,
            ) {
                Text(stringResource(R.string.auth_cancel))
            }
        },
    )
}

private val PreviewStudent = StudentProfile(
    "2023040123",
    "student@ut.edu.vn",
    "Nguyễn Minh Anh",
    "CN23A",
    "Công nghệ thông tin",
    "Khoa Công nghệ thông tin",
)

@Composable
private fun PreviewProfile(
    state: ProfileUiState,
    dark: Boolean = false,
) = UthPreview(darkTheme = dark) { ProfileScreen(state, onAction = {}) }

@Preview(name = "Profile content light", showBackground = true)
@Composable
private fun ProfileContentLight() = PreviewProfile(ProfileUiState(false, PreviewStudent))

@Preview(name = "Profile content dark", showBackground = true)
@Composable
private fun ProfileContentDark() = PreviewProfile(ProfileUiState(false, PreviewStudent), true)

@Preview(name = "Profile organizer light", showBackground = true)
@Composable
private fun ProfileOrganizerLight() = PreviewProfile(
    ProfileUiState(false, PreviewStudent.copy(role = UserRole.ORGANIZER, uthVerified = true)),
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Profile lecturer light", showBackground = true)
@Composable
private fun ProfileLecturerLight() = PreviewProfile(
    ProfileUiState(false, PreviewStudent.copy(role = UserRole.LECTURER, uthVerified = true)),
)

@Preview(name = "Profile password light", showBackground = true)
@Composable
private fun ProfilePasswordLight() = PreviewProfile(
    ProfileUiState(false, PreviewStudent, page = ProfilePage.ChangePassword),
)

@Preview(name = "Profile password dark", showBackground = true)
@Composable
private fun ProfilePasswordDark() = PreviewProfile(
    ProfileUiState(false, PreviewStudent, page = ProfilePage.ChangePassword),
    true,
)

@Preview(name = "Profile contact light", showBackground = true)
@Composable
private fun ProfileContactLight() = PreviewProfile(
    ProfileUiState(false, PreviewStudent, page = ProfilePage.EditContact),
)

@Preview(name = "Profile contact dark", showBackground = true)
@Composable
private fun ProfileContactDark() = PreviewProfile(
    ProfileUiState(false, PreviewStudent, page = ProfilePage.EditContact),
    true,
)

@Preview(name = "Profile empty light", showBackground = true)
@Composable
private fun ProfileEmptyLight() = PreviewProfile(ProfileUiState(false))

@Suppress("UnusedPrivateMember")
@Preview(name = "Profile empty dark", showBackground = true)
@Composable
private fun ProfileEmptyDark() = PreviewProfile(ProfileUiState(false), true)

@Preview(name = "Profile logout confirmation", showBackground = true)
@Composable
private fun ProfileLogoutDialog() = PreviewProfile(
    ProfileUiState(false, PreviewStudent, confirmLogout = true),
)
