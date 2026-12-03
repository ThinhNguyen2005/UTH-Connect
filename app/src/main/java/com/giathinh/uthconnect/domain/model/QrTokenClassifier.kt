package com.giathinh.uthconnect.domain.model

sealed interface ScannedQrKind {
    data class EventCheckInQr(val token: String) : ScannedQrKind

    data class StudentTicketQr(val token: String) : ScannedQrKind

    data object Unrecognized : ScannedQrKind
}

/**
 * Phân loại mã QR trước khi gọi RPC: phân biệt mã sự kiện do BTC chiếu (`EVQR.*`)
 * với mã vé của sinh viên (`<event>.<user>.<hmac>` hoặc bản 5 phần cũ), để báo lỗi
 * đúng ngữ cảnh ngay nếu quét nhầm chiều.
 */
object QrTokenClassifier {
    private const val MAX_TOKEN_LENGTH = 350
    private const val EVENT_QR_PREFIX = "EVQR"
    private const val EVENT_QR_PART_COUNT = 5
    private const val LEGACY_TICKET_PART_COUNT = 5
    private const val TICKET_QR_PART_COUNT = 3

    private const val IDX_PREFIX_OR_EVENT = 0
    private const val IDX_EVENT_OR_USER = 1
    private const val IDX_EXP_OR_HMAC = 2
    private const val IDX_NONCE = 3
    private const val IDX_HMAC_5PART = 4

    private val uuidRegex = Regex("^[0-9a-fA-F-]{36}$")
    private val epochRegex = Regex("^[0-9]{10,11}$")
    private val nonceHexRegex = Regex("^[0-9a-fA-F]{32}$")
    private val hmacHexRegex = Regex("^[0-9a-fA-F]{64}$")

    fun classify(raw: String): ScannedQrKind {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_TOKEN_LENGTH) {
            return ScannedQrKind.Unrecognized
        }
        val parts = trimmed.split('.')
        return when {
            isEventCheckInQr(parts) -> ScannedQrKind.EventCheckInQr(trimmed)
            isStudentTicketQr(parts) -> ScannedQrKind.StudentTicketQr(trimmed)
            else -> ScannedQrKind.Unrecognized
        }
    }

    private fun isEventCheckInQr(parts: List<String>): Boolean = parts.size == EVENT_QR_PART_COUNT &&
        parts[IDX_PREFIX_OR_EVENT] == EVENT_QR_PREFIX &&
        uuidRegex.matches(parts[IDX_EVENT_OR_USER]) &&
        epochRegex.matches(parts[IDX_EXP_OR_HMAC]) &&
        nonceHexRegex.matches(parts[IDX_NONCE]) &&
        hmacHexRegex.matches(parts[IDX_HMAC_5PART])

    private fun isStudentTicketQr(parts: List<String>): Boolean = when (parts.size) {
        TICKET_QR_PART_COUNT -> uuidRegex.matches(parts[IDX_PREFIX_OR_EVENT]) &&
            uuidRegex.matches(parts[IDX_EVENT_OR_USER]) &&
            hmacHexRegex.matches(parts[IDX_EXP_OR_HMAC])

        LEGACY_TICKET_PART_COUNT -> uuidRegex.matches(parts[IDX_PREFIX_OR_EVENT]) &&
            uuidRegex.matches(parts[IDX_EVENT_OR_USER]) &&
            epochRegex.matches(parts[IDX_EXP_OR_HMAC]) &&
            nonceHexRegex.matches(parts[IDX_NONCE]) &&
            hmacHexRegex.matches(parts[IDX_HMAC_5PART])

        else -> false
    }
}
