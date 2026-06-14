package com.lamprism.stoxio.market.collector.eastmoney.captcha

import java.util.concurrent.ThreadLocalRandom

/**
 * Generates a human-like drag trajectory for the slider captcha.
 *
 * The captcha script records pointer samples as `[x, y, t]` triples (x relative to the slider start,
 * y the vertical wobble, t milliseconds since drag start) via `RecordStart([0,0,0])` then repeated
 * `RecordMouse([...])`, and serializes them as `GetRecord`: each triple joined by "," and triples
 * joined by ":" (for example `0,0,0:3,1,16:7,2,32`). This builder produces the same string for a
 * given target distance, shaping the motion so it does not look mechanical:
 *
 *  - An ease-in-out velocity profile (slow start, fast middle, slow end) rather than constant speed.
 *  - A slight overshoot past the target followed by a small pull-back, as a real drag tends to do.
 *  - Minor vertical wobble and non-uniform time steps so the samples are not perfectly regular.
 *
 * The output pairs with `userresponse` (the final x, i.e. the gap distance) in the Validate request.
 *
 * @author RollW
 */
class TrajectoryBuilder {

    /**
     * The result of building a trajectory: the serialized track plus the timing the request needs.
     *
     * @property track the `GetRecord`-style string, e.g. "0,0,0:3,1,16:..."
     * @property elapsedMillis total drag duration, used for the request's `t` field
     */
    data class Trajectory(
        val track: String,
        val elapsedMillis: Long,
    )

    /**
     * Builds a trajectory that ends at [distance] horizontal pixels.
     *
     * @param distance the target slide distance (the detected gap x offset)
     * @return the serialized track and its elapsed time
     */
    fun build(distance: Int): Trajectory {
        val random = ThreadLocalRandom.current()
        // Total drag time scales loosely with distance plus jitter, kept in a human range.
        val durationMillis = (distance * MILLIS_PER_PIXEL + random.nextInt(MIN_EXTRA_MILLIS, MAX_EXTRA_MILLIS)).toLong()
        val steps = MIN_STEPS + random.nextInt(0, STEP_JITTER)
        // Overshoot a few pixels past the gap before settling back onto it.
        val overshoot = OVERSHOOT_MIN + random.nextInt(0, OVERSHOOT_JITTER)
        val peak = distance + overshoot

        val points = ArrayList<IntArray>(steps + OVERSHOOT_SETTLE_STEPS + 1)
        points.add(intArrayOf(0, 0, 0)) // RecordStart

        var lastX = 0
        for (i in 1..steps) {
            val progress = i.toDouble() / steps
            val eased = easeInOut(progress)
            var x = Math.round(eased * peak).toInt()
            if (x < lastX) {
                x = lastX // x is monotonic up to the overshoot peak
            }
            lastX = x
            val y = verticalWobble(progress, random)
            val t = Math.round(progress * durationMillis).toInt()
            points.add(intArrayOf(x, y, t))
        }

        // Settle from the overshoot peak back down to the exact target distance.
        for (i in 1..OVERSHOOT_SETTLE_STEPS) {
            val progress = i.toDouble() / OVERSHOOT_SETTLE_STEPS
            val x = Math.round(peak - progress * overshoot).toInt()
            val y = verticalWobble(1.0, random)
            val t = durationMillis.toInt() + i * SETTLE_STEP_MILLIS
            points.add(intArrayOf(x, y, t))
        }

        val totalElapsed = points.last()[2].toLong()
        val track = points.joinToString(":") { point -> "${point[0]},${point[1]},${point[2]}" }
        return Trajectory(track, totalElapsed)
    }

    /**
     * Smoothstep ease-in-out (3t^2 - 2t^3): zero velocity at both ends, fastest in the middle,
     * approximating how a hand accelerates then decelerates over a drag.
     */
    private fun easeInOut(t: Double): Double {
        return t * t * (3 - 2 * t)
    }

    /**
     * Small vertical drift that grows slightly toward mid-drag, since a real pointer never travels a
     * perfectly straight horizontal line.
     */
    private fun verticalWobble(progress: Double, random: ThreadLocalRandom): Int {
        val amplitude = Math.sin(progress * Math.PI) * MAX_WOBBLE
        return Math.round(amplitude).toInt() + random.nextInt(-1, 2)
    }

    companion object {
        // Calibrated from observed human traffic: a 135 px drag took ~444 ms with ~14 ms sampling,
        // i.e. roughly 3 ms/px. Keeping the duration in that range matters because the server's
        // behaviour check rejects tracks that move too slowly or sample too coarsely.
        private const val MILLIS_PER_PIXEL = 3
        private const val MIN_EXTRA_MILLIS = 120
        private const val MAX_EXTRA_MILLIS = 280
        private const val MIN_STEPS = 28
        private const val STEP_JITTER = 12
        private const val OVERSHOOT_MIN = 3
        private const val OVERSHOOT_JITTER = 5
        private const val OVERSHOOT_SETTLE_STEPS = 4
        private const val SETTLE_STEP_MILLIS = 16
        private const val MAX_WOBBLE = 2.0
    }
}
