package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.model.UtilityModule
import com.giathinh.uthconnect.domain.model.UtilityModuleId
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.UtilityModuleRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Một UseCase = một nghiệp vụ mà Screen cần, đặt tên theo ngôi thứ ba dạng
 * `Get/Set/...` + `UseCase`.
 *
 * Quy tắc cả nhóm phải giữ (`README.md` mục 5.2): Screen **không** gọi Repository
 * trực tiếp mà đi qua UseCase. ViewModel cũng không tự chứa nghiệp vụ — nó chỉ
 * điều phối UseCase và gói kết quả thành `UiState`.
 *
 * UseCase thuần Kotlin: không `Context`, không `Modifier`, không tài nguyên UI.
 * Annotation duy nhất được phép ở `domain/` là `@Inject` của JSR-330
 * (`javax.inject`) — nó không phải `android.*`/`androidx.*` nên không phá quy tắc
 * tầng; Hilt tự sinh binding từ constructor này, không cần `@Provides`.
 *
 * Lỗi trả về bằng `Result` để UI quyết định cách hiển thị (ViewModel không được
 * cầm `@StringRes`).
 */
class GetUtilityModulesUseCase @Inject constructor(
    private val repository: UtilityModuleRepository,
    private val sessions: SessionRepository,
) {
    fun observePublishingAccess() = sessions.session
        .map { it.profile?.role?.canPublishAnnouncements == true && !it.isRestoring }
        .distinctUntilChanged()

    suspend operator fun invoke(): Result<List<UtilityModule>> = repository.modules().map { modules ->
        val session = sessions.session.value
        val canPublish = !session.isRestoring && session.profile?.role?.canPublishAnnouncements == true
        modules.filter { it.id != UtilityModuleId.PUBLISH_ANNOUNCEMENT || canPublish }
    }
}
