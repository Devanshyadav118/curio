package net.newpipe.newplayer.ui.common.speed_and_pitch

import org.junit.Assert.assertEquals
import org.junit.Test

class SliderMappingTest {

    // NewPipe's constants, so the reference values below are directly comparable.
    private val min = 0.1f
    private val max = 3.0f

    @Test
    fun `fixed points match NewPipe's quadratic strategy`() {
        assertEquals(min, sliderFractionToValue(0f, min, max), TOLERANCE)
        assertEquals(1f, sliderFractionToValue(0.5f, min, max), TOLERANCE)
        assertEquals(max, sliderFractionToValue(1f, min, max), TOLERANCE)
        assertEquals(1.5f, sliderFractionToValue(0.75f, min, max), TOLERANCE)
        assertEquals(0.775f, sliderFractionToValue(0.25f, min, max), TOLERANCE)
    }

    @Test
    fun `center sits on the midpoint of the travel`() {
        assertEquals(0.5f, valueToSliderFraction(1f, min, max), TOLERANCE)
        assertEquals(0.5f, valueToSliderFraction(1f, 0.1f, 5.0f), TOLERANCE)
    }

    @Test
    fun `value round trips through the slider fraction`() {
        var fraction = 0f
        while (fraction <= 1f) {
            val value = sliderFractionToValue(fraction, min, max)
            assertEquals(fraction, valueToSliderFraction(value, min, max), TOLERANCE)
            fraction += 0.01f
        }
    }

    @Test
    fun `out of range input is clamped`() {
        assertEquals(min, sliderFractionToValue(-1f, min, max), TOLERANCE)
        assertEquals(max, sliderFractionToValue(2f, min, max), TOLERANCE)
        assertEquals(0f, valueToSliderFraction(0f, min, max), TOLERANCE)
        assertEquals(1f, valueToSliderFraction(10f, min, max), TOLERANCE)
    }

    @Test
    fun `mapping is monotonically increasing`() {
        var previous = sliderFractionToValue(0f, min, max)
        var fraction = 0.01f
        while (fraction <= 1f) {
            val value = sliderFractionToValue(fraction, min, max)
            assert(value > previous) { "not monotonic at $fraction: $value <= $previous" }
            previous = value
            fraction += 0.01f
        }
    }

    companion object {
        private const val TOLERANCE = 0.001f
    }
}
