// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
package ai.extratunnel.phone.core

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ChecksumException
import com.google.zxing.FormatException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.nio.ByteBuffer

/** Reads a QR code from a camera frame's brightness plane (the Y of YUV), with ZXing's core library only. */
object QrDecoder {
    private val hints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8",
    )

    fun decodeLuminance(buffer: ByteBuffer, rowStride: Int, width: Int, height: Int): String? {
        val bytes = ByteArray(rowStride * height)
        val dup = buffer.duplicate()
        dup.rewind()
        dup.get(bytes, 0, minOf(dup.remaining(), bytes.size))
        return decode(bytes, rowStride, width, height)
    }

    fun decode(luminance: ByteArray, dataWidth: Int, width: Int, height: Int): String? {
        val source = PlanarYUVLuminanceSource(luminance, dataWidth, height, 0, 0, width, height, false)
        val reader = QRCodeReader()
        for (bitmap in listOf(BinaryBitmap(HybridBinarizer(source)), BinaryBitmap(HybridBinarizer(source.invert())))) {
            try {
                return reader.decode(bitmap, hints).text
            } catch (e: NotFoundException) {
            } catch (e: ChecksumException) {
            } catch (e: FormatException) {
            } finally {
                reader.reset()
            }
        }
        return null
    }
}
