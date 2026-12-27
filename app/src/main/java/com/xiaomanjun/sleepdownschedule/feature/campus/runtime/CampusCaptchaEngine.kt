package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCaptchaModelSpec
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCaptchaPreprocess
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCnnCaptchaModelSpec
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCrypto
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExprException
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusLinearCaptchaModelSpec
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

/**
 * Pure-Kotlin inference engine for `campus-packs` v2 `captcha_models`
 * (`linear_char` and `cnn_char`, `float32`/`float16`, optional `split_slots` & preprocess).
 */
internal object CampusCaptchaEngine {
    private const val MAX_IMAGE_DIM = 2048
    private const val MAX_IMAGE_PIXELS = 2_000_000L
    private val weightCache = Collections.synchronizedMap(WeakHashMap<CampusCaptchaModelSpec, FloatArray>())

    fun solve(pack: CampusPack, image: Any?, modelName: String): String {
        val model = pack.captchaModels[modelName]
            ?: throw CampusExprException("验证码模型不存在：$modelName")
        val bytes = decodeImageBytes(image) ?: return ""
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0 || rawW > MAX_IMAGE_DIM || rawH > MAX_IMAGE_DIM ||
            rawW.toLong() * rawH.toLong() > MAX_IMAGE_PIXELS
        ) {
            return ""
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
        ) ?: return ""
        val bitmap = if (decoded.config == Bitmap.Config.ARGB_8888) {
            decoded
        } else {
            decoded.copy(Bitmap.Config.ARGB_8888, false)?.also { decoded.recycle() } ?: decoded
        }
        return try {
            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) return ""
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            solvePixels(model, pixels, width, height)
        } finally {
            bitmap.recycle()
        }
    }

    internal fun solvePixels(
        model: CampusCaptchaModelSpec,
        argbPixels: IntArray,
        width: Int,
        height: Int,
    ): String {
        val gray = preprocessGray(argbPixels, width, height, model.preprocess)
        return when (model) {
            is CampusLinearCaptchaModelSpec ->
                inferLinear(model, gray, width, height, cachedWeights(model, model.weightsBase64))
            is CampusCnnCaptchaModelSpec ->
                inferCnn(model, gray, width, height, cachedWeights(model, model.weightsBase64))
        }
    }

    private fun cachedWeights(model: CampusCaptchaModelSpec, base64: String): FloatArray =
        weightCache[model] ?: decodeWeights(base64, model.weightsDtype).also {
            weightCache[model] = it
        }

    private fun decodeImageBytes(image: Any?): ByteArray? = when (image) {
        is ByteArray -> image.takeIf { it.isNotEmpty() }
        is String -> {
            val trimmed = image.trim()
            if (trimmed.isEmpty()) return null
            val b64 = if (trimmed.startsWith("data:", ignoreCase = true) && ',' in trimmed) {
                trimmed.substringAfter(',')
            } else {
                trimmed
            }
            runCatching { CampusCrypto.base64Decode(b64) }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
        else -> null
    }

    internal fun preprocessGray(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        pre: CampusCaptchaPreprocess,
    ): FloatArray {
        val n = width * height
        val raw = IntArray(n)
        for (i in 0 until n) {
            val px = argbPixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            var v = (30 * r + 59 * g + 11 * b + 50) / 100
            if (v > 255) v = 255
            if (pre.invert) v = 255 - v
            raw[i] = v
        }
        if (pre.autoContrast && n > 0) {
            var lo = 255
            var hi = 0
            for (v in raw) {
                if (v < lo) lo = v
                if (v > hi) hi = v
            }
            val span = hi - lo
            if (span > 0) {
                for (i in 0 until n) {
                    raw[i] = ((raw[i] - lo) * 255) / span
                }
            }
        }
        val out = FloatArray(n)
        val thresh = when {
            pre.otsu -> otsuThreshold(raw)
            pre.threshold != null -> pre.threshold.coerceIn(0, 255)
            else -> null
        }
        if (thresh != null) {
            for (i in 0 until n) {
                out[i] = if (raw[i] <= thresh) 0f else 1f
            }
        } else {
            for (i in 0 until n) {
                out[i] = raw[i] / 255f
            }
        }
        return out
    }

    private fun otsuThreshold(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) hist[v.coerceIn(0, 255)]++
        val total = gray.size.toDouble()
        var sumAll = 0.0
        for (t in 0..255) sumAll += t * hist[t]
        var sumB = 0.0
        var wB = 0.0
        var maxVar = -1.0
        var threshold = 127
        for (t in 0..255) {
            wB += hist[t]
            if (wB <= 0.0) continue
            val wF = total - wB
            if (wF <= 0.0) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sumAll - sumB) / wF
            val diff = mB - mF
            val between = wB * wF * diff * diff
            if (between > maxVar) {
                maxVar = between
                threshold = t
            }
        }
        return threshold
    }

    internal fun decodeWeights(base64: String, dtype: String): FloatArray {
        val bytes = CampusCrypto.base64Decode(base64)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return if (dtype == "float16") {
            val count = bytes.size / 2
            FloatArray(count) { halfToFloat(buf.short.toInt() and 0xFFFF) }
        } else {
            val count = bytes.size / 4
            FloatArray(count) { buf.float }
        }
    }

    private fun halfToFloat(bits: Int): Float {
        val sign = (bits and 0x8000) shl 16
        val exp = (bits ushr 10) and 0x1F
        val mant = bits and 0x03FF
        val result = when (exp) {
            0 -> {
                if (mant == 0) {
                    sign
                } else {
                    var e = -1
                    var m = mant
                    do {
                        e++
                        m = m shl 1
                    } while ((m and 0x0400) == 0)
                    m = m and 0x03FF
                    sign or ((127 - 15 - e) shl 23) or (m shl 13)
                }
            }
            0x1F -> sign or 0x7F800000 or (mant shl 13)
            else -> sign or ((exp - 15 + 127) shl 23) or (mant shl 13)
        }
        return Float.fromBits(result)
    }

    private fun inferLinear(
        model: CampusLinearCaptchaModelSpec,
        gray: FloatArray,
        width: Int,
        height: Int,
        weights: FloatArray,
    ): String {
        if (model.marginX < 0 || model.pad < 0 || model.top < 0 || model.bottom < 0) {
            throw CampusExprException("linear_char 切字参数非法：${model.name}")
        }
        val piece = (width - model.marginX) / (2 * model.charCount)
        val winW = 2L * piece + 2L * model.pad
        val rowStart = model.top
        val rowEnd = height - model.bottom
        if (piece <= 0 || winW <= 0L || rowEnd <= rowStart) return ""
        val featCountLong = 1L + winW * (rowEnd - rowStart).toLong()
        val classes = model.alphabet.length
        if (featCountLong > Int.MAX_VALUE || weights.size.toLong() < classes.toLong() * featCountLong) {
            throw CampusExprException("linear_char 权重长度不足：${model.name}")
        }
        val featCount = featCountLong.toInt()
        val winWInt = winW.toInt()
        val sb = StringBuilder(model.charCount)
        val feat = FloatArray(featCount)
        for (c in 0 until model.charCount) {
            // margin_x only shrinks `piece`; the window starts at `pad`, matching the pack trainer.
            val xStart = model.pad + c * 2 * piece
            var f = 0
            feat[f++] = 1f
            for (y in rowStart until rowEnd) {
                val rowOffset = y * width
                for (dx in 0 until winWInt) {
                    val x = xStart + dx
                    feat[f++] = if (x in 0 until width && y in 0 until height) gray[rowOffset + x] else 0f
                }
            }
            var bestIdx = 0
            var bestScore = Float.NEGATIVE_INFINITY
            for (cls in 0 until classes) {
                val wOff = cls * featCount
                var sum = 0f
                for (i in 0 until featCount) sum += weights[wOff + i] * feat[i]
                if (sum > bestScore) {
                    bestScore = sum
                    bestIdx = cls
                }
            }
            sb.append(model.alphabet[bestIdx])
        }
        return sb.toString()
    }

    private fun inferCnn(
        model: CampusCnnCaptchaModelSpec,
        gray: FloatArray,
        width: Int,
        height: Int,
        weights: FloatArray,
    ): String {
        val classes = model.alphabet.length
        if (!model.splitSlots) {
            val input = resizeBilinear(gray, width, height, model.inputWidth, model.inputHeight)
            val logits = runCnn(model, input, model.inputWidth, model.inputHeight, weights)
            val sb = StringBuilder(model.charCount)
            for (pos in 0 until model.charCount) {
                sb.append(model.alphabet[argmax(logits, pos * classes, classes)])
            }
            return sb.toString()
        }
        val sb = StringBuilder(model.charCount)
        val scaledH = model.inputHeight
        val scaledW = if (height == scaledH) max(model.inputWidth, width)
        else max(model.inputWidth, (width * scaledH) / max(1, height))
        val resized = resizeBilinear(gray, width, height, scaledW, scaledH)
        val span = max(0, scaledW - model.inputWidth)
        val denom = max(1, model.charCount - 1)
        val slot = FloatArray(model.inputWidth * model.inputHeight)
        for (k in 0 until model.charCount) {
            val x0 = if (model.charCount == 1) 0 else (k * span) / denom
            for (y in 0 until model.inputHeight) {
                System.arraycopy(resized, y * scaledW + x0, slot, y * model.inputWidth, model.inputWidth)
            }
            val logits = runCnn(model, slot, model.inputWidth, model.inputHeight, weights)
            sb.append(model.alphabet[argmax(logits, 0, classes)])
        }
        return sb.toString()
    }

    private fun runCnn(
        model: CampusCnnCaptchaModelSpec,
        input: FloatArray,
        inW: Int,
        inH: Int,
        weights: FloatArray,
    ): FloatArray {
        var data = input
        var c = 1
        var w = inW
        var h = inH
        var wPos = 0
        var flat: FloatArray? = null

        for (layer in model.layers) {
            when (layer.op) {
                "conv" -> {
                    val outC = layer.outChannels
                    val k = layer.kernel
                    val stride = layer.stride
                    val pad = layer.padding
                    val outW = (w + 2 * pad - k) / stride + 1
                    val outH = (h + 2 * pad - k) / stride + 1
                    val out = FloatArray(outC * outH * outW)
                    val kArea = k * k
                    val bOff = wPos + outC * c * kArea
                    for (oc in 0 until outC) {
                        val bias = weights[bOff + oc]
                        val ocWOff = wPos + oc * c * kArea
                        val ocOutOff = oc * outH * outW
                        for (oy in 0 until outH) {
                            val inYBase = oy * stride - pad
                            for (ox in 0 until outW) {
                                val inXBase = ox * stride - pad
                                var sum = bias
                                for (ic in 0 until c) {
                                    val icInOff = ic * h * w
                                    val icWOff = ocWOff + ic * kArea
                                    for (ky in 0 until k) {
                                        val iy = inYBase + ky
                                        if (iy !in 0 until h) continue
                                        val rowOff = icInOff + iy * w
                                        val wRowOff = icWOff + ky * k
                                        for (kx in 0 until k) {
                                            val ix = inXBase + kx
                                            if (ix !in 0 until w) continue
                                            sum += data[rowOff + ix] * weights[wRowOff + kx]
                                        }
                                    }
                                }
                                out[ocOutOff + oy * outW + ox] = activate(sum, layer.activation)
                            }
                        }
                    }
                    wPos = bOff + outC
                    data = out
                    c = outC
                    w = outW
                    h = outH
                }
                "maxpool", "avgpool" -> {
                    val sz = layer.size
                    val stride = if (layer.stride > 0) layer.stride else sz
                    val outW = (w - sz) / stride + 1
                    val outH = (h - sz) / stride + 1
                    val out = FloatArray(c * outH * outW)
                    val isMax = layer.op == "maxpool"
                    val area = (sz * sz).toFloat()
                    for (ch in 0 until c) {
                        val inChOff = ch * h * w
                        val outChOff = ch * outH * outW
                        for (oy in 0 until outH) {
                            val iyBase = oy * stride
                            for (ox in 0 until outW) {
                                val ixBase = ox * stride
                                var acc = if (isMax) Float.NEGATIVE_INFINITY else 0f
                                for (py in 0 until sz) {
                                    val rOff = inChOff + (iyBase + py) * w
                                    for (px in 0 until sz) {
                                        val v = data[rOff + ixBase + px]
                                        acc = if (isMax) max(acc, v) else acc + v
                                    }
                                }
                                out[outChOff + oy * outW + ox] = if (isMax) acc else acc / area
                            }
                        }
                    }
                    data = out
                    w = outW
                    h = outH
                }
                "global_pool" -> {
                    val out = FloatArray(c)
                    val spatial = w * h
                    val isMax = layer.mode == "max"
                    for (ch in 0 until c) {
                        val off = ch * spatial
                        var acc = if (isMax) Float.NEGATIVE_INFINITY else 0f
                        for (i in 0 until spatial) {
                            val v = data[off + i]
                            acc = if (isMax) max(acc, v) else acc + v
                        }
                        out[ch] = if (isMax) acc else acc / spatial.toFloat()
                    }
                    data = out
                    w = 1
                    h = 1
                }
                "dropout" -> Unit
                "flatten" -> flat = data
                "dense" -> {
                    val vec = flat ?: data
                    val inSize = vec.size
                    val outSize = layer.outSize
                    val bOff = wPos + outSize * inSize
                    val out = FloatArray(outSize)
                    for (o in 0 until outSize) {
                        var sum = weights[bOff + o]
                        val rowOff = wPos + o * inSize
                        for (i in 0 until inSize) sum += vec[i] * weights[rowOff + i]
                        out[o] = activate(sum, layer.activation)
                    }
                    wPos = bOff + outSize
                    flat = out
                    data = out
                }
            }
        }
        return flat ?: data
    }

    private fun activate(x: Float, name: String): Float = when (name) {
        "relu" -> if (x > 0f) x else 0f
        "leaky_relu" -> if (x > 0f) x else 0.01f * x
        "sigmoid" -> (1.0 / (1.0 + exp(-x.toDouble()))).toFloat()
        "tanh" -> tanh(x.toDouble()).toFloat()
        else -> x
    }

    private fun resizeBilinear(src: FloatArray, srcW: Int, srcH: Int, dstW: Int, dstH: Int): FloatArray {
        if (srcW == dstW && srcH == dstH) return src
        val out = FloatArray(dstW * dstH)
        val scaleX = srcW.toFloat() / dstW.toFloat()
        val scaleY = srcH.toFloat() / dstH.toFloat()
        for (y in 0 until dstH) {
            val fy = ((y + 0.5f) * scaleY - 0.5f).coerceIn(0f, (srcH - 1).toFloat())
            val y0 = floor(fy).toInt()
            val y1 = min(srcH - 1, y0 + 1)
            val dy = fy - y0
            for (x in 0 until dstW) {
                val fx = ((x + 0.5f) * scaleX - 0.5f).coerceIn(0f, (srcW - 1).toFloat())
                val x0 = floor(fx).toInt()
                val x1 = min(srcW - 1, x0 + 1)
                val dx = fx - x0
                val top = src[y0 * srcW + x0] * (1f - dx) + src[y0 * srcW + x1] * dx
                val bot = src[y1 * srcW + x0] * (1f - dx) + src[y1 * srcW + x1] * dx
                out[y * dstW + x] = top * (1f - dy) + bot * dy
            }
        }
        return out
    }

    private fun argmax(values: FloatArray, offset: Int, count: Int): Int {
        var best = 0
        var bestVal = Float.NEGATIVE_INFINITY
        for (i in 0 until count) {
            val v = values[offset + i]
            if (v > bestVal) {
                bestVal = v
                best = i
            }
        }
        return best
    }
}
