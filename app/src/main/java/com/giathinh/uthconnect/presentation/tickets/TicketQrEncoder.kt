package com.giathinh.uthconnect.presentation.tickets

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter

internal fun encodeTicketQr(payload: String): BitMatrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0)

internal fun createLiveQrBitmap(token: String): ImageBitmap {
    val qr = QRCodeWriter().encode(
        token,
        BarcodeFormat.QR_CODE,
        0,
        0,
        mapOf(EncodeHintType.MARGIN to 2),
    )
    val width = qr.width
    val height = qr.height
    val pixels = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        if (qr.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
