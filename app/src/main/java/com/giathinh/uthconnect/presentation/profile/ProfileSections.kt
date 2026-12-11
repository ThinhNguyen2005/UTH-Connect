package com.giathinh.uthconnect.presentation.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole

@Composable
internal fun UserProfileIdentityCard(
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
internal fun ProfileSectionLabel(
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
internal fun ProfileDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.SubtleDivider),
    )
}

@Composable
internal fun RoleScopeSection(role: UserRole) {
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
internal fun SchoolInfoSection(
    student: StudentProfile,
    showNote: Boolean = false,
) {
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
internal fun ContactInfoSection(student: StudentProfile) {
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
private fun StudentAvatar(
    student: StudentProfile,
    modifier: Modifier = Modifier,
) {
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
