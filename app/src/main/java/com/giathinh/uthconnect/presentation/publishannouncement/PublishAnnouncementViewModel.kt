package com.giathinh.uthconnect.presentation.publishannouncement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.AnnouncementAudience
import com.giathinh.uthconnect.domain.model.AnnouncementCoverImage
import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.usecase.PublishAnnouncementUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PublishAnnouncementViewModel @Inject constructor(
    private val publishing: PublishAnnouncementUseCase,
) : ViewModel() {
    private val state = MutableStateFlow(PublishAnnouncementUiState())
    val uiState = state.asStateFlow()
    private var publisherEmail: String? = null
    private var lookupJob: Job? = null
    private var coverImageJob: Job? = null
    private var publishJob: Job? = null

    init {
        viewModelScope.launch {
            publishing.observeSession().map { session ->
                val profile = session.profile?.takeIf { it.role.canPublishAnnouncements }
                Triple(session.isRestoring, profile?.email, profile?.role == UserRole.ORGANIZER)
            }.distinctUntilChanged().collect { (restoring, email, organizerOnly) ->
                lookupJob?.cancel()
                coverImageJob?.cancel()
                publishJob?.cancel()
                publisherEmail = email.takeUnless { restoring }
                val access = when {
                    restoring -> PublishAnnouncementAccess.LOADING
                    email != null -> PublishAnnouncementAccess.ALLOWED
                    else -> PublishAnnouncementAccess.DENIED
                }
                state.value = PublishAnnouncementUiState(
                    access = access,
                    organizerOnly = organizerOnly,
                    category = if (organizerOnly) NotificationCategory.ACTIVITIES else NotificationCategory.GENERAL,
                )
            }
        }
    }

    fun onAction(action: PublishAnnouncementAction) {
        val current = state.value
        if (current.access != PublishAnnouncementAccess.ALLOWED || current.isPublishing) return
        when (action) {
            is PublishAnnouncementAction.SelectScope -> selectScope(action.scope)

            is PublishAnnouncementAction.EditTitle -> state.update { it.copy(title = action.value, published = false) }

            is PublishAnnouncementAction.EditSummary -> state.update {
                it.copy(summary = action.value, published = false)
            }

            is PublishAnnouncementAction.EditContent -> state.update {
                it.copy(content = action.value, published = false)
            }

            is PublishAnnouncementAction.SelectCategory -> state.update {
                it.copy(category = action.category, published = false)
            }

            is PublishAnnouncementAction.EditRecipient -> editRecipient(action.value)

            PublishAnnouncementAction.RemoveCover -> removeCover()

            PublishAnnouncementAction.FindRecipient -> findRecipient()

            PublishAnnouncementAction.RequestConfirmation -> state.update {
                it.copy(showConfirmation = it.canPublish)
            }

            PublishAnnouncementAction.CloseConfirmation -> state.update { it.copy(showConfirmation = false) }

            PublishAnnouncementAction.Confirm -> publish()
        }
    }

    fun prepareCoverImage(compress: suspend () -> ByteArray?) {
        val current = state.value
        if (current.access != PublishAnnouncementAccess.ALLOWED) return
        if (current.scope != PublishAnnouncementScope.GENERAL || current.isPublishing) return
        coverImageJob?.cancel()
        state.update { it.copy(isPreparingCover = true, coverImageFailed = false, published = false) }
        coverImageJob = viewModelScope.launch {
            val image = readCoverImage(compress)
            ensureActive()
            state.update {
                it.copy(
                    coverImage = image ?: it.coverImage,
                    isPreparingCover = false,
                    coverImageFailed = image == null,
                )
            }
        }
    }

    // DocumentsProvider implementations can throw unchecked exceptions when reading external URIs.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun readCoverImage(compress: suspend () -> ByteArray?): AnnouncementCoverImage? = try {
        compress()?.let(::AnnouncementCoverImage)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun removeCover() {
        coverImageJob?.cancel()
        state.update { it.copy(coverImage = null, isPreparingCover = false, coverImageFailed = false) }
    }

    private fun selectScope(scope: PublishAnnouncementScope) {
        if (state.value.organizerOnly && scope != PublishAnnouncementScope.GENERAL) return
        if (state.value.scope == scope) return
        lookupJob?.cancel()
        coverImageJob?.cancel()
        state.update {
            it.copy(
                scope = scope,
                coverImage = null,
                isPreparingCover = false,
                coverImageFailed = false,
                isLookingUp = false,
                lookupFailure = null,
                showConfirmation = false,
                publishFailed = false,
                published = false,
            )
        }
    }

    private fun editRecipient(query: String) {
        lookupJob?.cancel()
        state.update {
            it.copy(
                recipientQuery = query,
                recipient = null,
                isLookingUp = false,
                lookupFailure = null,
                published = false,
            )
        }
    }

    private fun findRecipient() {
        val email = publisherEmail ?: return
        val current = state.value
        val query = current.recipientQuery.trim()
        if (current.scope != PublishAnnouncementScope.PERSONAL || current.isLookingUp || query.isEmpty()) return
        state.update { it.copy(recipient = null, isLookingUp = true, lookupFailure = null, published = false) }
        lookupJob = viewModelScope.launch {
            val result = publishing.findRecipient(email, query)
            val match = result.getOrNull()
            val error = when {
                result.isFailure -> RecipientLookupFailure.UNAVAILABLE
                match == null -> RecipientLookupFailure.NOT_FOUND
                else -> null
            }
            state.update { it.copy(isLookingUp = false, recipient = match, lookupFailure = error) }
        }
    }

    private fun publish() {
        val email = publisherEmail ?: return
        val current = state.value
        if (!current.showConfirmation || !current.canPublish) return
        val audience = when (current.scope) {
            PublishAnnouncementScope.GENERAL -> AnnouncementAudience.Campus
            PublishAnnouncementScope.PERSONAL -> AnnouncementAudience.Personal(requireNotNull(current.recipient))
        }
        val draft = AnnouncementDraft(
            title = current.title,
            content = current.content,
            category = current.category,
            audience = audience,
            coverImage = current.coverImage,
            summary = current.summary.takeIf { audience == AnnouncementAudience.Campus },
        )
        state.update { it.copy(showConfirmation = false, isPublishing = true, publishFailed = false) }
        publishJob = viewModelScope.launch {
            publishing.publish(email, draft).fold(
                onSuccess = {
                    state.value = PublishAnnouncementUiState(
                        access = PublishAnnouncementAccess.ALLOWED,
                        scope = current.scope,
                        published = true,
                    )
                },
                onFailure = { state.update { it.copy(isPublishing = false, publishFailed = true) } },
            )
        }
    }
}
