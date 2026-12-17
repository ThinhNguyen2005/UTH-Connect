package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.StudentAssistantCitation
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import java.time.LocalDate

@Preview(name = "Document Answer - Light", showBackground = true)
@Composable
internal fun StudentAssistantDocumentLightPreview() {
    UthPreview(darkTheme = false) {
        StudentAssistantScreen(
            state = previewDocumentCitationState(),
            onAction = {},
            onBack = {},
            onOpenItem = { _, _ -> },
            onOpenSource = {},
        )
    }
}

@Preview(name = "Document Answer - Dark Large Font", showBackground = true, fontScale = 1.5f)
@Composable
internal fun StudentAssistantDocumentDarkLargeFontPreview() {
    UthPreview(darkTheme = true) {
        StudentAssistantScreen(
            state = previewDocumentCitationState(),
            onAction = {},
            onBack = {},
            onOpenItem = { _, _ -> },
            onOpenSource = {},
        )
    }
}

private fun previewDocumentCitationState() = StudentAssistantUiState(
    submittedQuestion = "Em muốn xin giấy xác nhận sinh viên ở đâu?",
    response = StudentAssistantResponse(
        requestId = "00000000-0000-4000-8000-000000000001",
        status = StudentAssistantStatus.EXACT_MATCH,
        topic = StudentAssistantTopic.UTH_REGULATION,
        messageCode = StudentAssistantMessageCode.REGULATION_SOURCE_MATCH,
        items = emptyList(),
        parts = emptyList(),
        actions = emptyList(),
        incomplete = false,
        degraded = false,
        context = null,
        citations = listOf(
            StudentAssistantCitation(
                id = "preview-citation",
                title = "Hướng dẫn đăng ký nhận giấy tờ sinh viên",
                url = "https://daotao.ut.edu.vn/fixture/",
                section = "Mục đăng ký trực tuyến",
                excerpt = "Sinh viên đăng nhập Cổng thông tin sinh viên và chọn mục Dịch vụ một cửa.",
                verifiedOn = LocalDate.parse("2026-12-16"),
                effectiveFrom = LocalDate.parse("2026-12-16"),
                version = "2026.1",
            ),
        ),
    ),
)
