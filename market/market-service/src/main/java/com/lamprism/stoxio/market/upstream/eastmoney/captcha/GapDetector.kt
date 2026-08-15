package com.lamprism.stoxio.market.upstream.eastmoney.captcha

import com.lamprism.stoxio.market.upstream.eastmoney.captcha.GapDetector.Companion.DISPLAY_SCALE
import com.lamprism.stoxio.market.upstream.eastmoney.captcha.GapDetector.Companion.EDGE_CORRECTION
import java.awt.image.BufferedImage
import org.slf4j.LoggerFactory

/**
 * Locates the puzzle gap in EastMoney's slider captcha and reports the slider travel distance.
 *
 * The `Titan/api/captcha/get` slide challenge ships three images: a complete background (`fullbg`),
 * the same background with the notch cut out (`bg`), and the slider piece (`slice`, a PNG whose alpha
 * channel is the puzzle shape). The captcha now renders SEVERAL notch-shaped slots on the same
 * horizontal line, only one of which matches the slider piece; a naive full-vs-bg column diff picks a
 * decoy. So detection is done by sliding the slice's alpha mask across the descrambled background at
 * the slider's vertical band ([ypos]) and scoring how much `fullbg` and `bg` differ under the mask:
 * the real notch is where the mask overlaps the cut-out region, giving the strongest masked diff.
 * This was verified against live traffic (confirmed Validate ReturnCode:0) and rejects decoys that a
 * bounding-box diff would mis-select.
 *
 * Measurements derive from the actual image and slice dimensions (never hard-coded width), so a
 * change in upstream resolution is tolerated. See the captcha package notes / project memory
 * (`eastmoney-captcha.md`) for the calibration story and the known accuracy limitation.
 *
 * @author RollW
 */
class GapDetector {

    /**
     * Returns the slider travel distance in display pixels (the `userresponse` the Validate request
     * expects), or -1 if no slice-shaped notch stands out.
     *
     * @param full the complete background image (descrambled)
     * @param gap the background image with the notch removed (descrambled)
     * @param slice the slider piece image; its alpha channel is the puzzle shape
     * @param ypos the slider piece's vertical position as reported by the get response
     */
    fun detect(full: BufferedImage, gap: BufferedImage, slice: BufferedImage, ypos: Int): Int {
        val width = minOf(full.width, gap.width)
        val height = minOf(full.height, gap.height)
        val sliceWidth = slice.width
        val sliceHeight = slice.height

        // Pixels of the slice that are opaque enough to be part of the puzzle shape.
        val maskPoints = ArrayList<IntArray>()
        for (y in 0 until sliceHeight) {
            for (x in 0 until sliceWidth) {
                val alpha = (slice.getRGB(x, y) ushr 24) and 0xff
                if (alpha > ALPHA_THRESHOLD) {
                    maskPoints.add(intArrayOf(x, y))
                }
            }
        }
        if (maskPoints.isEmpty()) {
            return -1
        }

        // The get response reports ypos in the rendered (DISPLAY_HEIGHT) coordinate space; map it to
        // the native image height so the mask is sampled at the slider's true vertical band.
        val nativeYTop = Math.round(ypos.toDouble() * height / DISPLAY_HEIGHT).toInt()

        val candidates = ArrayList<CandidateScore>()
        var bestScore = -1.0
        for (ox in 0..(width - sliceWidth)) {
            var diffSum = 0L
            var mirroredDiffSum = 0L
            var darknessSum = 0L
            var count = 0
            for (point in maskPoints) {
                val bx = ox + point[0]
                val by = nativeYTop + point[1]
                if (by in 0 until height) {
                    if (bx in 0 until width) {
                        val fullRgb = full.getRGB(bx, by)
                        val gapRgb = gap.getRGB(bx, by)
                        diffSum += pixelDistance(fullRgb, gapRgb)
                        darknessSum += luminance(fullRgb) - luminance(gapRgb)
                        count++
                    }
                    val mirroredBx = ox + (sliceWidth - 1 - point[0])
                    if (mirroredBx in 0 until width) {
                        mirroredDiffSum += pixelDistance(full.getRGB(mirroredBx, by), gap.getRGB(mirroredBx, by))
                    }
                }
            }
            if (count > 0) {
                val score = diffSum.toDouble() / count
                val mirroredScore = mirroredDiffSum.toDouble() / count
                val darkness = darknessSum.toDouble() / count
                candidates.add(CandidateScore(ox, score, mirroredScore, darkness))
                if (score > bestScore) {
                    bestScore = score
                }
            }
        }
        if (candidates.isEmpty() || bestScore <= 0.0) {
            return -1
        }

        // The real notch is measurably darker than the complete background and the decoys are often
        // mirrored slots. Apply those signals only when several template peaks are nearly tied, so
        // the previously verified strongest-masked-diff behavior stays unchanged for unambiguous
        // images.
        val nearTies = candidates.filter { candidate ->
            candidate.diffScore >= bestScore * NEAR_TIE_RATIO &&
                    candidate.orientationAdvantage() >= MIN_ORIENTATION_ADVANTAGE
        }
        val selected = nearTies.maxWithOrNull(
            compareBy<CandidateScore>({ candidate -> candidate.darkness }, { candidate -> candidate.diffScore })
        ) ?: candidates.maxBy { candidate -> candidate.diffScore }
        val distance = toDisplayDistance(selected.sliceLeftNative, width)
        logger.debug(
            "Gap match: sliceLeftNative={} score={} darkness={} orientationAdvantage={} ypos={} -> distance={} (image {}x{}, slice {}x{})",
            selected.sliceLeftNative,
            String.format("%.1f", selected.diffScore),
            String.format("%.1f", selected.darkness),
            String.format("%.1f", selected.orientationAdvantage()),
            ypos,
            distance,
            width,
            height,
            sliceWidth,
            sliceHeight,
        )
        return distance
    }

    /**
     * Converts a native-pixel slice-left position into the slider's display-coordinate travel
     * distance. The widget renders the [imageWidth]-px-wide native background into a narrower display
     * width; the resulting scale plus a small constant correction was calibrated from confirmed
     * successes to [DISPLAY_SCALE] (effective display/native ratio) and [EDGE_CORRECTION] px.
     *
     * @param sliceLeftNative the matched slice-left x in native image pixels
     * @param imageWidth the native width of the descrambled background
     * @return the slider travel distance in display pixels
     */
    fun toDisplayDistance(sliceLeftNative: Int, imageWidth: Int): Int {
        // DISPLAY_SCALE already folds in the display/native ratio observed on the calibrated samples;
        // imageWidth is accepted so a future resolution change can refine this if needed.
        return Math.round(sliceLeftNative * DISPLAY_SCALE).toInt() + EDGE_CORRECTION
    }

    /**
     * Manhattan distance between two packed RGB pixels, used as a cheap per-pixel difference.
     */
    private fun pixelDistance(rgbA: Int, rgbB: Int): Int {
        val rA = (rgbA ushr 16) and 0xff
        val gA = (rgbA ushr 8) and 0xff
        val bA = rgbA and 0xff
        val rB = (rgbB ushr 16) and 0xff
        val gB = (rgbB ushr 8) and 0xff
        val bB = rgbB and 0xff
        return Math.abs(rA - rB) + Math.abs(gA - gB) + Math.abs(bA - bB)
    }

    private fun luminance(rgb: Int): Int {
        val r = (rgb ushr 16) and 0xff
        val g = (rgb ushr 8) and 0xff
        val b = rgb and 0xff
        return (r * RED_LUMA_WEIGHT + g * GREEN_LUMA_WEIGHT + b * BLUE_LUMA_WEIGHT) / LUMA_DIVISOR
    }

    private data class CandidateScore(
        val sliceLeftNative: Int,
        val diffScore: Double,
        val mirroredDiffScore: Double,
        val darkness: Double,
    ) {

        fun orientationAdvantage(): Double = diffScore - mirroredDiffScore
    }

    companion object {

        private val logger = LoggerFactory.getLogger(GapDetector::class.java)

        /**
         * Minimum slice alpha for a pixel to count as part of the puzzle shape.
         */
        private const val ALPHA_THRESHOLD = 40

        /**
         * Rendered widget height in pixels (the slider box height), used to map the get response's
         * ypos into the native image's vertical coordinate.
         */
        private const val DISPLAY_HEIGHT = 162.0

        /**
         * Effective display-per-native horizontal ratio, calibrated from confirmed Validate successes
         * (slice-left native x times this equals the required slider travel). Empirically ~0.813,
         * close to but not exactly the nominal 260/312 widget scaling.
         */
        private const val DISPLAY_SCALE = 0.813

        /**
         * Small constant pixel correction applied after scaling, calibrated alongside [DISPLAY_SCALE].
         */
        private const val EDGE_CORRECTION = 0

        /**
         * Template peaks at least this close to the global best are treated as near ties and ranked
         * by the secondary darkness and orientation signals.
         */
        private const val NEAR_TIE_RATIO = 0.95

        /**
         * A candidate is only eligible for secondary ranking when its original orientation scores at
         * least as well as its horizontally flipped orientation.
         */
        private const val MIN_ORIENTATION_ADVANTAGE = 0.0

        private const val RED_LUMA_WEIGHT = 299
        private const val GREEN_LUMA_WEIGHT = 587
        private const val BLUE_LUMA_WEIGHT = 114
        private const val LUMA_DIVISOR = 1_000
    }
}
