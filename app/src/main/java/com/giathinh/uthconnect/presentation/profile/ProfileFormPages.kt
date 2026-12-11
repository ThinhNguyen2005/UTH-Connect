package com.giathinh.uthconnect.presentation.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthMinimalTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.validation.ContactFieldError
import com.giathinh.uthconnect.domain.validation.PasswordError

@Composable
internal fun PasswordChangePage(
    state: ProfileUiState,
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.passwordForm
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            UthMinimalTopBar(
                title = stringResource(R.string.auth_password_change_title),
                onNavigateBack = { onAction(ProfileAction.Back) },
                navigationEnabled = !state.isSaving,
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
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            if (!state.isSaving) onAction(ProfileAction.SubmitPassword)
                        },
                    ),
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

@Composable
internal fun ContactEditPage(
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
            UthMinimalTopBar(
                title = stringResource(R.string.auth_contact_edit_title),
                onNavigateBack = { onAction(ProfileAction.Back) },
                navigationEnabled = !state.isSaving,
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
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
            keyboardActions = KeyboardActions(
                onDone = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    if (!isSaving) onAction(ProfileAction.SubmitContact)
                },
            ),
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
    keyboardActions: KeyboardActions = KeyboardActions.Default,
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
        keyboardActions = keyboardActions,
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
    keyboardActions: KeyboardActions = KeyboardActions.Default,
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
        keyboardActions = keyboardActions,
        isError = errorText != null,
        supportingText = errorText?.let { message -> { Text(message) } },
    )
}

@Composable
internal fun DisplayFeedback(state: ProfileUiState) {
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

private fun passwordErrorRes(error: PasswordError): Int = when (error) {
    PasswordError.Required -> R.string.auth_required
    PasswordError.Weak -> R.string.auth_password_weak
    PasswordError.SameAsOld -> R.string.auth_password_same
    PasswordError.ConfirmationMismatch -> R.string.auth_password_mismatch
}

private fun contactErrorRes(error: ContactFieldError): Int = when (error) {
    ContactFieldError.InvalidPhone -> R.string.auth_contact_invalid_phone
    ContactFieldError.InvalidEmail -> R.string.auth_contact_invalid_email
    ContactFieldError.AddressTooLong -> R.string.auth_contact_invalid_address
}
