package com.developersforrum.company.app.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.abs

data class QrMatrix(
    val size: Int,
    val modules: BooleanArray
) {
    operator fun get(x: Int, y: Int): Boolean = modules[y * size + x]
}

/**
 * Spec-compliant ISO/IEC 18004 QR Code encoder (Byte mode, Error Correction Level H — 30% recovery)
 * with high-res card PNG export and zero-permission MediaStore gallery saving.
 */
object QrCodeMatrixEncoder {

    private data class VersionSpec(
        val version: Int,
        val g1Blocks: Int,
        val g1DataCw: Int,
        val g2Blocks: Int,
        val g2DataCw: Int,
        val ecCwPerBlock: Int,
        val alignments: IntArray
    ) {
        val totalDataCodewords: Int get() = g1Blocks * g1DataCw + g2Blocks * g2DataCw
        val charCountBits: Int get() = if (version <= 9) 8 else 16
        val maxBytes: Int get() = ((totalDataCodewords * 8) - 4 - charCountBits) / 8
    }

    // Error Correction Level H (30% recovery so center owner avatar keeps QR reliably scannable)
    private val VERSION_SPECS_H = listOf(
        VersionSpec(1, 1, 9, 0, 0, 17, intArrayOf()),
        VersionSpec(2, 1, 16, 0, 0, 28, intArrayOf(6, 18)),
        VersionSpec(3, 2, 13, 0, 0, 22, intArrayOf(6, 22)),
        VersionSpec(4, 4, 9, 0, 0, 16, intArrayOf(6, 26)),
        VersionSpec(5, 2, 11, 2, 12, 22, intArrayOf(6, 30)),
        VersionSpec(6, 4, 15, 0, 0, 28, intArrayOf(6, 34)),
        VersionSpec(7, 4, 13, 1, 14, 26, intArrayOf(6, 22, 38)),
        VersionSpec(8, 4, 14, 2, 15, 26, intArrayOf(6, 24, 42)),
        VersionSpec(9, 4, 12, 4, 13, 24, intArrayOf(6, 26, 46)),
        VersionSpec(10, 6, 15, 2, 16, 28, intArrayOf(6, 28, 50)),
        VersionSpec(11, 3, 12, 8, 13, 24, intArrayOf(6, 30, 54))
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    fun encode(payload: String): QrMatrix {
        val bytes = payload.toByteArray(StandardCharsets.UTF_8)
        val spec = VERSION_SPECS_H.firstOrNull { bytes.size <= it.maxBytes }
            ?: VERSION_SPECS_H.last()
        val dataBytes = bytes.copyOf(bytes.size.coerceAtMost(spec.maxBytes))
        val codewords = buildFinalCodewords(dataBytes, spec)

        val size = 17 + 4 * spec.version
        val isFunction = BooleanArray(size * size)
        val baseModules = BooleanArray(size * size)

        placeFindersAndSeparators(size, baseModules, isFunction)
        placeAlignmentPatterns(size, spec.alignments, baseModules, isFunction)
        placeTimingPatterns(size, baseModules, isFunction)
        // Dark module
        setFunc(size, 8, 4 * spec.version + 9, true, baseModules, isFunction)
        // Reserve format info cells
        reserveFormatAndVersion(size, spec.version, isFunction)
        placeDataBits(size, codewords, baseModules, isFunction)

        var bestPenalty = Int.MAX_VALUE
        var bestModules = baseModules
        for (mask in 0..7) {
            val candidate = baseModules.copyOf()
            applyMask(size, mask, candidate, isFunction)
            writeFormatInfo(size, mask, candidate)
            if (spec.version >= 7) {
                writeVersionInfo(size, spec.version, candidate)
            }
            val penalty = computePenalty(size, candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestModules = candidate
            }
        }
        return QrMatrix(size = size, modules = bestModules)
    }

    suspend fun saveQrCardToPictures(
        context: Context,
        matrix: QrMatrix,
        moduleColorInt: Int,
        avatarBitmap: Bitmap?,
        initialChar: String,
        username: String
    ): String? = withContext(Dispatchers.IO) {
        val outBmp = renderQrCardBitmap(
            matrix = matrix,
            moduleColorInt = moduleColorInt,
            avatarBitmap = avatarBitmap,
            initialChar = initialChar
        )
        val fileName = "DevHub_${username}_${System.currentTimeMillis()}.png"
        return@withContext try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DevHub")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext null
                resolver.openOutputStream(uri)?.use { stream ->
                    outBmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Pictures/DevHub/$fileName"
            } else {
                val dir = File(context.filesDir, "qr_exports").apply { mkdirs() }
                val file = File(dir, fileName)
                FileOutputStream(file).use { outBmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                file.absolutePath
            }
        } catch (_: Throwable) {
            null
        } finally {
            outBmp.recycle()
        }
    }

    private fun renderQrCardBitmap(
        matrix: QrMatrix,
        moduleColorInt: Int,
        avatarBitmap: Bitmap?,
        initialChar: String
    ): Bitmap {
        val cardSize = 1080
        val qrAreaSize = 860f
        val margin = (cardSize - qrAreaSize) / 2f
        val cellSize = qrAreaSize / matrix.size.toFloat()

        val bmp = Bitmap.createBitmap(cardSize, cardSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(android.graphics.Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = moduleColorInt
            style = Paint.Style.FILL
        }

        val r = cellSize * 0.24f
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix[x, y]) {
                    val left = margin + x * cellSize
                    val top = margin + y * cellSize
                    canvas.drawRoundRect(
                        left,
                        top,
                        left + cellSize * 0.96f,
                        top + cellSize * 0.96f,
                        r,
                        r,
                        paint
                    )
                }
            }
        }

        // Circular white halo + owner avatar centered inside high-ECC QR
        val cx = cardSize / 2f
        val cy = cardSize / 2f
        val haloRadius = cardSize * 0.105f
        val avatarRadius = cardSize * 0.088f

        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        canvas.drawCircle(cx, cy, haloRadius, whitePaint)

        if (avatarBitmap != null && !avatarBitmap.isRecycled) {
            val scaled = Bitmap.createScaledBitmap(
                avatarBitmap,
                (avatarRadius * 2).toInt(),
                (avatarRadius * 2).toInt(),
                true
            )
            val circleOut = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
            val cCanvas = Canvas(circleOut)
            val cPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = Rect(0, 0, scaled.width, scaled.height)
            cCanvas.drawCircle(scaled.width / 2f, scaled.height / 2f, scaled.width / 2f, cPaint)
            cPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            cCanvas.drawBitmap(scaled, rect, rect, cPaint)
            canvas.drawBitmap(
                circleOut,
                null,
                RectF(cx - avatarRadius, cy - avatarRadius, cx + avatarRadius, cy + avatarRadius),
                null
            )
            scaled.recycle()
            circleOut.recycle()
        } else {
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = moduleColorInt }
            canvas.drawCircle(cx, cy, avatarRadius, badgePaint)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = avatarRadius * 1.05f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(initialChar, cx, textY, textPaint)
        }
        return bmp
    }

    private fun buildFinalCodewords(data: ByteArray, spec: VersionSpec): ByteArray {
        val totalBits = spec.totalDataCodewords * 8
        val bits = ArrayList<Int>(totalBits)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }

        // Byte mode = 0100
        appendBits(0b0100, 4)
        appendBits(data.size, spec.charCountBits)
        for (b in data) appendBits(b.toInt() and 0xFF, 8)
        val term = minOf(4, totalBits - bits.size)
        appendBits(0, term)
        while (bits.size % 8 != 0) bits.add(0)
        var padByte = 0xEC
        while (bits.size < totalBits) {
            appendBits(padByte, 8)
            padByte = if (padByte == 0xEC) 0x11 else 0xEC
        }

        val rawData = ByteArray(spec.totalDataCodewords) { idx ->
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[idx * 8 + b]
            v.toByte()
        }

        val dataBlocks = ArrayList<ByteArray>()
        val ecBlocks = ArrayList<ByteArray>()
        val gen = rsGeneratorPoly(spec.ecCwPerBlock)
        var offset = 0

        repeat(spec.g1Blocks) {
            val block = rawData.copyOfRange(offset, offset + spec.g1DataCw)
            offset += spec.g1DataCw
            dataBlocks.add(block)
            ecBlocks.add(rsComputeEc(block, gen))
        }
        repeat(spec.g2Blocks) {
            val block = rawData.copyOfRange(offset, offset + spec.g2DataCw)
            offset += spec.g2DataCw
            dataBlocks.add(block)
            ecBlocks.add(rsComputeEc(block, gen))
        }

        val result = ArrayList<Byte>(spec.totalDataCodewords + dataBlocks.size * spec.ecCwPerBlock)
        val maxDataCw = maxOf(spec.g1DataCw, spec.g2DataCw)
        for (i in 0 until maxDataCw) {
            for (blk in dataBlocks) if (i < blk.size) result.add(blk[i])
        }
        for (i in 0 until spec.ecCwPerBlock) {
            for (ec in ecBlocks) result.add(ec[i])
        }
        return result.toByteArray()
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[(GF_LOG[a] + GF_LOG[b]) % 255]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = GF_EXP[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeEc(data: ByteArray, gen: IntArray): ByteArray {
        val ecLen = gen.size - 1
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            if (factor != 0) {
                for (i in 0 until ecLen) {
                    rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
                }
            }
        }
        return ByteArray(ecLen) { rem[it].toByte() }
    }

    private fun setFunc(
        size: Int,
        x: Int,
        y: Int,
        dark: Boolean,
        modules: BooleanArray,
        isFunc: BooleanArray
    ) {
        if (x in 0 until size && y in 0 until size) {
            modules[y * size + x] = dark
            isFunc[y * size + x] = true
        }
    }

    private fun placeFindersAndSeparators(size: Int, modules: BooleanArray, isFunc: BooleanArray) {
        val corners = listOf(0 to 0, (size - 7) to 0, 0 to (size - 7))
        for ((ox, oy) in corners) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val x = ox + dx
                    val y = oy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dist = maxOf(abs(dx - 3), abs(dy - 3))
                    val dark = (dx in 0..6 && dy in 0..6) && (dist != 2)
                    setFunc(size, x, y, dark, modules, isFunc)
                }
            }
        }
    }

    private fun placeAlignmentPatterns(
        size: Int,
        centers: IntArray,
        modules: BooleanArray,
        isFunc: BooleanArray
    ) {
        for (cy in centers) {
            for (cx in centers) {
                if (isFunc[cy * size + cx]) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dark = maxOf(abs(dx), abs(dy)) != 1
                        setFunc(size, cx + dx, cy + dy, dark, modules, isFunc)
                    }
                }
            }
        }
    }

    private fun placeTimingPatterns(size: Int, modules: BooleanArray, isFunc: BooleanArray) {
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            if (!isFunc[6 * size + i]) setFunc(size, i, 6, dark, modules, isFunc)
            if (!isFunc[i * size + 6]) setFunc(size, 6, i, dark, modules, isFunc)
        }
    }

    private fun reserveFormatAndVersion(size: Int, version: Int, isFunc: BooleanArray) {
        for (i in 0..8) {
            if (i != 6) {
                isFunc[8 * size + i] = true
                isFunc[i * size + 8] = true
            }
        }
        for (i in size - 8 until size) {
            isFunc[8 * size + i] = true
            isFunc[i * size + 8] = true
        }
        if (version >= 7) {
            for (i in 0..5) {
                for (j in 0..2) {
                    isFunc[i * size + (size - 11 + j)] = true
                    isFunc[(size - 11 + j) * size + i] = true
                }
            }
        }
    }

    private fun placeDataBits(
        size: Int,
        codewords: ByteArray,
        modules: BooleanArray,
        isFunc: BooleanArray
    ) {
        var bitIdx = 0
        val totalDataBits = codewords.size * 8
        var up = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (step in 0 until size) {
                val y = if (up) size - 1 - step else step
                for (dx in 0..1) {
                    val x = right - dx
                    if (!isFunc[y * size + x]) {
                        val dark = if (bitIdx < totalDataBits) {
                            ((codewords[bitIdx ushr 3].toInt() ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else {
                            false
                        }
                        modules[y * size + x] = dark
                        bitIdx++
                    }
                }
            }
            up = !up
            right -= 2
        }
    }

    private fun applyMask(size: Int, mask: Int, modules: BooleanArray, isFunc: BooleanArray) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (isFunc[y * size + x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> ((y / 2) + (x / 3)) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    else -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                }
                if (invert) modules[y * size + x] = !modules[y * size + x]
            }
        }
    }

    private fun writeFormatInfo(size: Int, mask: Int, modules: BooleanArray) {
        // Error correction level H = 0b10
        val data = (0b10 shl 3) or mask
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) modules[8 * size + i] = ((bits ushr i) and 1) != 0
        modules[8 * size + 7] = ((bits ushr 6) and 1) != 0
        modules[8 * size + 8] = ((bits ushr 7) and 1) != 0
        modules[7 * size + 8] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) modules[(14 - i) * size + 8] = ((bits ushr i) and 1) != 0

        for (i in 0..6) modules[(size - 1 - i) * size + 8] = ((bits ushr i) and 1) != 0
        for (i in 7..14) modules[8 * size + (size - 15 + i)] = ((bits ushr i) and 1) != 0
    }

    private fun writeVersionInfo(size: Int, version: Int, modules: BooleanArray) {
        var rem = version
        repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + i % 3
            val b = i / 3
            modules[b * size + a] = dark
            modules[a * size + b] = dark
        }
    }

    private fun computePenalty(size: Int, modules: BooleanArray): Int {
        var penalty = 0
        for (y in 0 until size) {
            var runLen = 1
            for (x in 1 until size) {
                if (modules[y * size + x] == modules[y * size + x - 1]) {
                    runLen++
                    if (runLen == 5) penalty += 3 else if (runLen > 5) penalty++
                } else {
                    runLen = 1
                }
            }
        }
        for (x in 0 until size) {
            var runLen = 1
            for (y in 1 until size) {
                if (modules[y * size + x] == modules[(y - 1) * size + x]) {
                    runLen++
                    if (runLen == 5) penalty += 3 else if (runLen > 5) penalty++
                } else {
                    runLen = 1
                }
            }
        }
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = modules[y * size + x]
                if (c == modules[y * size + x + 1] &&
                    c == modules[(y + 1) * size + x] &&
                    c == modules[(y + 1) * size + x + 1]
                ) {
                    penalty += 3
                }
            }
        }
        return penalty
    }
}
