package com.algorhythm.pro.fingerprint

object RealFft {

    fun powerSpectrum(samples: ShortArray, window: FloatArray, out: FloatArray) {
        require(window.size == samples.size) { "Window must match the sample frame" }
        val n = samples.size
        val re = FloatArray(n)
        val im = FloatArray(n)
        for (i in 0 until n) {
            re[i] = samples[i] * window[i]
        }
        transform(re, im)
        val bins = n / 2 + 1
        require(out.size >= bins)
        for (k in 0 until bins) {
            val power = re[k] * re[k] + im[k] * im[k]
            out[k] = (power / 131072.0f).coerceAtLeast(1e-10f)
        }
    }

    fun hannWindow(frameLength: Int): FloatArray {
        val period = (frameLength + 1).toDouble()
        val window = FloatArray(frameLength)
        for (i in 1..frameLength) {
            val s = Math.sin(Math.PI * i / period)
            window[i - 1] = (s * s).toFloat()
        }
        return window
    }

    fun transform(re: FloatArray, im: FloatArray) {
        val n = re.size
        require(n > 0 && n and (n - 1) == 0) { "FFT size must be a power of two" }

        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * Math.PI / len
            val wLenRe = Math.cos(ang).toFloat()
            val wLenIm = Math.sin(ang).toFloat()
            var start = 0
            while (start < n) {
                var wRe = 1.0f
                var wIm = 0.0f
                var k = 0
                while (k < len / 2) {
                    val uRe = re[start + k]
                    val uIm = im[start + k]
                    val vRe = re[start + k + len / 2] * wRe - im[start + k + len / 2] * wIm
                    val vIm = re[start + k + len / 2] * wIm + im[start + k + len / 2] * wRe
                    re[start + k] = uRe + vRe
                    im[start + k] = uIm + vIm
                    re[start + k + len / 2] = uRe - vRe
                    im[start + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                    k++
                }
                start += len
            }
            len = len shl 1
        }
    }
}
