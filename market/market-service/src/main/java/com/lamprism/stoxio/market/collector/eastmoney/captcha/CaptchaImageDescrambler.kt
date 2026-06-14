package com.lamprism.stoxio.market.collector.eastmoney.captcha

import com.lamprism.stoxio.market.collector.eastmoney.captcha.CaptchaImageDescrambler.Companion.STRIP_WIDTH
import java.awt.image.BufferedImage

/**
 * Reassembles EastMoney's deliberately scrambled captcha background images.
 *
 * As an anti-scraping measure the `get` endpoint serves the background (`fullbg`) and gapped (`bg`)
 * images cut into 52 vertical strips that are shuffled out of order; the browser only puts them back
 * via CSS `background-position` (the `k(...)` function in `main.js`). A naive pixel diff on the raw
 * downloaded JPEG therefore finds the wrong gap (a scrambled sample diffed to x=96 whereas the true
 * notch, after unscrambling, is at x=47). This class applies the same permutation so [GapDetector]
 * sees the real, contiguous image.
 *
 * Layout reversed from `main.js`:
 *  - The image is a 26-column by 2-row grid of strips, each [STRIP_WIDTH] px wide and half the image
 *    height tall, giving 52 source blocks.
 *  - A fixed seed string drives a permutation `a[0..51]`: display slot `l` is painted from source
 *    block `a[l]`. The source block's column is `a[l] % 26` and its row (upper/lower half) is chosen
 *    by `a[l] <= 25` (which in the CSS shifts the background up by half a height, i.e. the lower
 *    half of the source).
 *  - Display slots fill the top row for `l in 0..25` and the bottom row for `l in 26..51`.
 *
 * Note the source x also includes the `+1` px offset the original CSS uses (`a[l]%26*12 + 1`).
 *
 * @author RollW
 */
class CaptchaImageDescrambler {

    /**
     * Returns a new image with the scrambled strips of [scrambled] put back into their original
     * order. The input is expected to be the raw JPEG/PNG as downloaded from the captcha `get`
     * response; output width is the descrambled widget width (26 strips).
     *
     * @param scrambled the shuffled source image
     * @return the reassembled image ready for gap detection
     */
    fun descramble(scrambled: BufferedImage): BufferedImage {
        val permutation = PERMUTATION
        val height = scrambled.height
        val halfHeight = height / 2
        val output = BufferedImage(COLUMNS * STRIP_WIDTH, height, BufferedImage.TYPE_INT_RGB)

        for (slot in 0 until SLOT_COUNT) {
            val sourceBlock = permutation[slot]
            val sourceX = (sourceBlock % COLUMNS) * STRIP_WIDTH + SOURCE_X_OFFSET
            // a[l] <= 25 maps to the lower half of the source (CSS shifts the background up by h/2).
            val sourceY = if (sourceBlock <= COLUMNS - 1) halfHeight else 0
            val destColumn = slot % COLUMNS
            val destY = if (slot < COLUMNS) 0 else halfHeight
            copyStrip(scrambled, output, sourceX, sourceY, destColumn * STRIP_WIDTH, destY, halfHeight)
        }
        return output
    }

    /**
     * Copies one [STRIP_WIDTH] x [stripHeight] block from source to destination, clamping the source
     * x at the right edge so the trailing `+1` offset cannot read past the image bounds.
     */
    private fun copyStrip(
        source: BufferedImage,
        dest: BufferedImage,
        sourceX: Int,
        sourceY: Int,
        destX: Int,
        destY: Int,
        stripHeight: Int,
    ) {
        for (dx in 0 until STRIP_WIDTH) {
            val sx = (sourceX + dx).coerceAtMost(source.width - 1)
            for (dy in 0 until stripHeight) {
                dest.setRGB(destX + dx, destY + dy, source.getRGB(sx, sourceY + dy))
            }
        }
    }

    companion object {

        /**
         * Seed digits from `main.js` that generate the strip permutation.
         */
        private val SEED = intArrayOf(6, 11, 7, 10, 4, 12, 3, 1, 0, 5, 2, 9, 8)

        private const val SLOT_COUNT = 52
        private const val COLUMNS = 26
        private const val STRIP_WIDTH = 12
        private const val SOURCE_X_OFFSET = 1

        /**
         * The display-slot to source-block permutation, computed once with the exact arithmetic from
         * the obfuscated generator:
         *
         * ```
         * n = 2 * seed[(r % 26) / 2] + r % 2
         * if ((r / 2) % 2 == 0) n += (r % 2 != 0) ? -1 : 1
         * n += (r < 26) ? 26 : 0
         * ```
         */
        private val PERMUTATION: IntArray = buildPermutation()

        private fun buildPermutation(): IntArray {
            val result = IntArray(SLOT_COUNT)
            for (r in 0 until SLOT_COUNT) {
                var n = 2 * SEED[(r % COLUMNS) / 2] + r % 2
                if ((r / 2) % 2 == 0) {
                    n += if (r % 2 != 0) -1 else 1
                }
                if (r < COLUMNS) {
                    n += COLUMNS
                }
                result[r] = n
            }
            return result
        }
    }
}
