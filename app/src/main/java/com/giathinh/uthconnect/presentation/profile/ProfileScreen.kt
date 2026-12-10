package com.giathinh.uthconnect.presentation.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.validation.ContactFieldError
import com.giathinh.uthconnect.domain.validation.PasswordError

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
            uiState.isLoading && uiState.student == null -> UthContentSkeleton(detail = true)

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
private fun UserProfileIdentityCard(
    student: StudentProfile,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    UthCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StudentAvatar(student)
            Spacer(Modifier.width(UthDimens.Spacing.Lg))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
            ) {
                Text(
                    text = student.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("profile_name"),
                )
                val studentDesc = listOf(student.studentId, student.className)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (studentDesc.isNotBlank()) {
                    Text(
                        text = studentDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extended.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (student.major.isNotBlank()) {
                    Text(
                        text = student.major,
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (student.email.isNotBlank()) {
                    Text(
                        text = student.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = extended.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Md))
        ProfileDivider()
        Spacer(Modifier.height(UthDimens.Spacing.Md))
        ProfileBadges(student)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileBadges(student: StudentProfile) {
    val colors = MaterialTheme.colorScheme
    val extended = UthTheme.extendedColors
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        if (student.uthVerified) {
            ProfileBadge(
                label = stringResource(R.string.auth_verified_demo_badge),
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                testTag = "profile_verified_badge",
            )
        } else {
            ProfileBadge(
                label = stringResource(R.string.auth_unverified_badge),
                containerColor = extended.surfaceSubtle,
                contentColor = extended.textSecondary,
                testTag = "profile_unverified_badge",
            )
        }
        when (student.role) {
            UserRole.ADMIN -> ProfileBadge(
                label = stringResource(R.string.auth_admin_badge),
                containerColor = colors.tertiaryContainer,
                contentColor = colors.onTertiaryContainer,
                testTag = "profile_admin_badge",
            )

            UserRole.ORGANIZER -> ProfileBadge(
                label = stringResource(R.string.auth_organizer_demo_badge),
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                testTag = "profile_organizer_badge",
            )

            UserRole.LECTURER -> ProfileBadge(
                label = stringResource(R.string.auth_lecturer_badge),
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                testTag = "profile_lecturer_badge",
            )

            UserRole.STUDENT -> ProfileBadge(
                label = stringResource(R.string.auth_student_badge),
                containerColor = extended.surfaceSubtle,
                contentColor = extended.textSecondary,
                testTag = "profile_student_badge",
            )
        }
    }
}

@Composable
private fun ProfileBadge(
    label: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
) {
    Surface(
        color = containerColor,
        shape = UthDimens.Radius.PillShape,
        modifier = Modifier.testTag(testTag),
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = UthDimens.Spacing.Md,
                vertical = UthDimens.Spacing.Xs,
            ),
        )
    }
}

@Composable
private fun ProfileSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = UthTheme.extendedColors.textSecondary,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Xl, bottom = UthDimens.Spacing.Sm),
    )
}

@Composable
private fun ProfileDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.SubtleDivider),
    )
}

@Composable
private fun RoleScopeSection(role: UserRole) {
    val (titleRes, scopeRes) = when (role) {
        UserRole.STUDENT -> R.string.profile_role_title_student to R.string.profile_role_scope_student
        UserRole.ORGANIZER -> R.string.profile_role_title_organizer to R.string.profile_role_scope_organizer
        UserRole.LECTURER -> R.string.profile_role_title_lecturer to R.string.profile_role_scope_lecturer
        UserRole.ADMIN -> R.string.profile_role_title_admin to R.string.profile_role_scope_admin
    }
    ProfileSectionLabel(stringResource(R.string.profile_section_role_scope))
    UthCard(modifier = Modifier.fillMaxWidth().testTag("profile_role_scope_card")) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(scopeRes),
            style = MaterialTheme.typography.bodySmall,
            color = UthTheme.extendedColors.textSecondary,
        )
    }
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
private fun SchoolInfoSection(student: StudentProfile, showNote: Boolean = false) {
    ProfileSectionLabel(stringResource(R.string.profile_section_school))
    UthCard(modifier = Modifier.fillMaxWidth()) {
        ProfileRow(stringResource(R.string.auth_profile_student_id), student.studentId)
        ProfileDivider()
        ProfileRow(stringResource(R.string.auth_profile_class), student.className)
        ProfileDivider()
        ProfileRow(stringResource(R.string.auth_profile_major), student.major)
        ProfileDivider()
        ProfileRow(stringResource(R.string.auth_profile_faculty), student.faculty)
        if (showNote) {
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(R.string.profile_school_info_note),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textSecondary,
            )
        }
    }
}

@Composable
private fun ContactInfoSection(student: StudentProfile) {
    val notSet = stringResource(R.string.auth_contact_not_set)
    ProfileSectionLabel(stringResource(R.string.profile_section_contact))
    UthCard(modifier = Modifier.fillMaxWidth()) {
        ProfileRow(
            label = stringResource(R.string.auth_contact_phone),
            value = student.phoneNumber.ifBlank { notSet },
            isPlaceholder = student.phoneNumber.isBlank(),
        )
        ProfileDivider()
        ProfileRow(
            label = stringResource(R.string.auth_contact_email),
            value = student.personalEmail.ifBlank { notSet },
            isPlaceholder = student.personalEmail.isBlank(),
        )
        ProfileDivider()
        ProfileRow(
            label = stringResource(R.string.auth_contact_address),
            value = student.currentAddress.ifBlank { notSet },
            isPlaceholder = student.currentAddress.isBlank(),
        )
    }
}

@Composable
private fun ProfileActionsSection(state: ProfileUiState, onAction: (ProfileAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val extended = UthTheme.extendedColors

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
            .testTag("logout_button"),
        onClick = if (state.isLoggingOut) null else ({ onAction(ProfileAction.RequestLogout) }),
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
                    .background(extended.dangerContainer, UthDimens.Radius.UtilityIconShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = extended.onDangerContainer,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            Spacer(Modifier.width(UthDimens.Spacing.Md))
            Text(
                text = stringResource(R.string.auth_logout),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = extended.onDangerContainer,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = extended.onDangerContainer,
            )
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
private fun DisplayFeedback(state: ProfileUiState) {
    val extended = UthTheme.extendedColors
    val noticeRes = when (state.notice) {
        ProfileNotice.PasswordChanged -> R.string.auth_password_changed
        ProfileNotice.ContactSaved -> R.string.auth_contact_saved
        ProfileNotice.BiometricEnabled -> R.string.auth_biometric_enabled
        ProfileNotice.BiometricDisabled -> R.string.auth_biometric_disabled
        null -> null
    }
    noticeRes?.let {
        Surface(
            color = extended.successContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = extended.onSuccessContainer,
                modifier = Modifier
                    .padding(UthDimens.Spacing.Md)
                    .testTag("profile_notice"),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Md))
    }
    val errorRes = when (state.failure) {
        ProfileFailure.LogoutFailed -> R.string.auth_logout_failed
        ProfileFailure.SaveFailed -> R.string.auth_save_failed
        ProfileFailure.BiometricFailed -> R.string.auth_biometric_error
        ProfileFailure.LoadFailed -> R.string.auth_profile_error
        null -> null
    }
    errorRes?.let {
        Surface(
            color = extended.dangerContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = extended.onDangerContainer,
                modifier = Modifier
                    .padding(UthDimens.Spacing.Md)
                    .testTag("profile_error"),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Md))
    }
}

@Composable
private fun PasswordChangePage(
    state: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.passwordForm
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.auth_password_change_title),
                onNavigateBack = { if (!state.isSaving) onAction(ProfileAction.Back) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Xl),
        ) {
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            Text(
                text = stringResource(R.string.auth_password_policy),
                style = MaterialTheme.typography.bodyMedium,
                color = UthTheme.extendedColors.textSecondary,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            val currentError = when {
                form.incorrectCurrent -> stringResource(R.string.auth_password_wrong_current)
                else -> form.errors.oldError?.let { stringResource(passwordErrorRes(it)) }
            }
            val newError = form.errors.newError?.let { stringResource(passwordErrorRes(it)) }
            val confirmError = form.errors.confirmationError?.let { stringResource(passwordErrorRes(it)) }
            UthCard(modifier = Modifier.fillMaxWidth()) {
                ProfilePasswordField(
                    value = form.current,
                    onValueChange = { onAction(ProfileAction.OldPasswordChanged(it)) },
                    label = stringResource(R.string.auth_password_current),
                    enabled = !state.isSaving,
                    errorText = currentError,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.fillMaxWidth().testTag("password_current"),
                )
                Spacer(Modifier.height(UthDimens.Spacing.Md))
                ProfilePasswordField(
                    value = form.updated,
                    onValueChange = { onAction(ProfileAction.NewPasswordChanged(it)) },
                    label = stringResource(R.string.auth_password_new),
                    enabled = !state.isSaving,
                    errorText = newError,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.fillMaxWidth().testTag("password_new"),
                )
                Spacer(Modifier.height(UthDimens.Spacing.Md))
                ProfilePasswordField(
                    value = form.confirmed,
                    onValueChange = { onAction(ProfileAction.ConfirmPasswordChanged(it)) },
                    label = stringResource(R.string.auth_password_confirm),
                    enabled = !state.isSaving,
                    errorText = confirmError,
                    imeAction = ImeAction.Done,
                    modifier = Modifier.fillMaxWidth().testTag("password_confirm"),
                )
            }
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            DisplayFeedback(state)
            UthPrimaryButton(
                text = stringResource(R.string.auth_save),
                onClick = { onAction(ProfileAction.SubmitPassword) },
                enabled = !state.isSaving,
                loading = state.isSaving,
                modifier = Modifier.fillMaxWidth().testTag("password_save"),
            )
            Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
        }
    }
}

private fun passwordErrorRes(error: PasswordError): Int = when (error) {
    PasswordError.Required -> R.string.auth_required
    PasswordError.Weak -> R.string.auth_password_weak
    PasswordError.SameAsOld -> R.string.auth_password_same
    PasswordError.ConfirmationMismatch -> R.string.auth_password_mismatch
}

@Composable
private fun ContactEditPage(
    state: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.contactForm
    val student = state.student
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.auth_contact_edit_title),
                onNavigateBack = { if (!state.isSaving) onAction(ProfileAction.Back) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Xl),
        ) {
            if (student != null) {
                Spacer(Modifier.height(UthDimens.Spacing.Lg))
                UserProfileIdentityCard(student)
                SchoolInfoSection(student, showNote = true)
            }
            ProfileSectionLabel(stringResource(R.string.profile_section_contact))
            ContactEditFields(form = form, isSaving = state.isSaving, onAction = onAction)
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            DisplayFeedback(state)
            UthPrimaryButton(
                text = stringResource(R.string.auth_save),
                onClick = { onAction(ProfileAction.SubmitContact) },
                enabled = !state.isSaving,
                loading = state.isSaving,
                modifier = Modifier.fillMaxWidth().testTag("contact_save"),
            )
            Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
        }
    }
}

@Composable
private fun ContactEditFields(
    form: ContactForm,
    isSaving: Boolean,
    onAction: (ProfileAction) -> Unit,
) {
    val phoneError = form.errors.phoneError?.let { stringResource(contactErrorRes(it)) }
    val emailError = form.errors.emailError?.let { stringResource(contactErrorRes(it)) }
    val addressError = form.errors.addressError?.let { stringResource(contactErrorRes(it)) }
    UthCard(modifier = Modifier.fillMaxWidth()) {
        ProfileInputField(
            value = form.phone,
            onValueChange = { onAction(ProfileAction.PhoneChanged(it)) },
            label = stringResource(R.string.auth_contact_phone),
            leadingIcon = Icons.Filled.Phone,
            enabled = !isSaving,
            errorText = phoneError,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth().testTag("contact_phone"),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Md))
        ProfileInputField(
            value = form.email,
            onValueChange = { onAction(ProfileAction.EmailChanged(it)) },
            label = stringResource(R.string.auth_contact_email),
            leadingIcon = Icons.Filled.Email,
            enabled = !isSaving,
            errorText = emailError,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth().testTag("contact_email"),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Md))
        ProfileInputField(
            value = form.address,
            onValueChange = { onAction(ProfileAction.AddressChanged(it)) },
            label = stringResource(R.string.auth_contact_address),
            leadingIcon = Icons.Filled.Place,
            enabled = !isSaving,
            singleLine = false,
            minLines = 2,
            maxLines = 3,
            errorText = addressError,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("contact_address"),
        )
    }
}

@Composable
private fun ProfileInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    leadingIcon: ImageVector,
    enabled: Boolean,
    errorText: String?,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
        },
        modifier = modifier,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = UthDimens.Radius.LgShape,
        colors = uthInputFieldColors(),
        keyboardOptions = keyboardOptions,
        isError = errorText != null,
        supportingText = errorText?.let { message -> { Text(message) } },
    )
}

@Composable
private fun ProfilePasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    errorText: String?,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
        },
        trailingIcon = {
            IconButton(
                onClick = { visible = !visible },
                enabled = enabled,
                modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
            ) {
                Icon(
                    painter = painterResource(
                        if (visible) R.drawable.ic_auth_eye else R.drawable.ic_auth_eye_off,
                    ),
                    contentDescription = stringResource(
                        if (visible) R.string.auth_hide else R.string.auth_show,
                    ),
                    tint = UthTheme.extendedColors.textSecondary,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            }
        },
        modifier = modifier,
        enabled = enabled,
        singleLine = true,
        shape = UthDimens.Radius.LgShape,
        colors = uthInputFieldColors(),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        isError = errorText != null,
        supportingText = errorText?.let { message -> { Text(message) } },
    )
}

private fun contactErrorRes(error: ContactFieldError): Int = when (error) {
    ContactFieldError.InvalidPhone -> R.string.auth_contact_invalid_phone
    ContactFieldError.InvalidEmail -> R.string.auth_contact_invalid_email
    ContactFieldError.AddressTooLong -> R.string.auth_contact_invalid_address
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
            TextButton(onClick = { onAction(ProfileAction.CancelLogout) }, enabled = !uiState.isLoggingOut) {
                Text(stringResource(R.string.auth_cancel))
            }
        },
    )
}

@Composable
private fun StudentAvatar(student: StudentProfile, modifier: Modifier = Modifier) {
    val initials = student.displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        .takeLast(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
    Box(
        modifier = modifier
            .size(UthDimens.Size.AvatarLarge)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials.ifEmpty { "SV" },
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun ProfileRow(
    label: String,
    value: String,
    isPlaceholder: Boolean = false,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = UthTheme.extendedColors.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isPlaceholder) FontWeight.Normal else FontWeight.Medium,
            color = if (isPlaceholder) UthTheme.extendedColors.textTertiary else MaterialTheme.colorScheme.onSurface,
        )
    }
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
private fun PreviewProfile(state: ProfileUiState, dark: Boolean = false) = UthPreview(darkTheme = dark) { ProfileScreen(state, onAction = {}) }

@Preview(name = "Profile content light", showBackground = true)
@Composable
private fun ProfileContentLight() = PreviewProfile(ProfileUiState(false, PreviewStudent))

@Preview(name = "Profile content dark", showBackground = true)
@Composable
private fun ProfileContentDark() = PreviewProfile(ProfileUiState(false, PreviewStudent), true)

@Preview(name = "Profile organizer light", showBackground = true)
@Composable
private fun ProfileOrganizerLight() = PreviewProfile(ProfileUiState(false, PreviewStudent.copy(role = UserRole.ORGANIZER, uthVerified = true)))

@Suppress("UnusedPrivateMember")
@Preview(name = "Profile lecturer light", showBackground = true)
@Composable
private fun ProfileLecturerLight() = PreviewProfile(ProfileUiState(false, PreviewStudent.copy(role = UserRole.LECTURER, uthVerified = true)))

@Preview(name = "Profile password light", showBackground = true)
@Composable
private fun ProfilePasswordLight() = PreviewProfile(ProfileUiState(false, PreviewStudent, page = ProfilePage.ChangePassword))

@Preview(name = "Profile password dark", showBackground = true)
@Composable
private fun ProfilePasswordDark() = PreviewProfile(ProfileUiState(false, PreviewStudent, page = ProfilePage.ChangePassword), true)

@Preview(name = "Profile contact light", showBackground = true)
@Composable
private fun ProfileContactLight() = PreviewProfile(ProfileUiState(false, PreviewStudent, page = ProfilePage.EditContact))

@Preview(name = "Profile contact dark", showBackground = true)
@Composable
private fun ProfileContactDark() = PreviewProfile(ProfileUiState(false, PreviewStudent, page = ProfilePage.EditContact), true)

@Preview(name = "Profile empty light", showBackground = true)
@Composable
private fun ProfileEmptyLight() = PreviewProfile(ProfileUiState(false))

@Suppress("UnusedPrivateMember")
@Preview(name = "Profile empty dark", showBackground = true)
@Composable
private fun ProfileEmptyDark() = PreviewProfile(ProfileUiState(false), true)

@Preview(name = "Profile logout confirmation", showBackground = true)
@Composable
private fun ProfileLogoutDialog() = PreviewProfile(ProfileUiState(false, PreviewStudent, confirmLogout = true))
