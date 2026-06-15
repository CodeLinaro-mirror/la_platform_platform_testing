package platform.test.screenshot

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MaterialYouColorsRuleTest {
    private val colors = MaterialYouColors.GreenBlue

    @get:Rule val colorsRule = MaterialYouColorsRule(colors)

    @Test
    fun testApplyMaterialYouColors() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Assert that all colors are the same.
        val firstResourceId = android.R.color.system_neutral1_0
        val lastResourceId = android.R.color.system_accent3_1000
        val nColors = lastResourceId - firstResourceId + 1
        val resourceIds = List(nColors) { firstResourceId + it }

        val resources = context.resources
        val expectedColors = resourceIds.map { colors.colors[it] }.toTypedArray()
        val actualColors = resourceIds.map { resources.getColor(it) }.toTypedArray()

        Assert.assertArrayEquals(expectedColors, actualColors)
    }

    @Test
    fun testRuleCleanupAndReapplication() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resources = context.resources
        val testResourceId = android.R.color.system_accent1_500

        // Save the default system color before applying the rule
        val defaultColor = resources.getColor(testResourceId, context.theme)
        val targetColor = colors.colors[testResourceId]

        val rule = MaterialYouColorsRule(colors)
        val statement =
            rule.apply(
                object : org.junit.runners.model.Statement() {
                    override fun evaluate() {
                        // Inside the rule: colors should be applied
                        val colorDuring = resources.getColor(testResourceId, context.theme)
                        Assert.assertEquals(targetColor, colorDuring)
                    }
                },
                org.junit.runner.Description.EMPTY,
            )

        // Run the rule
        statement.evaluate()

        // After the rule finishes: colors should be reverted to default!
        val colorAfter = resources.getColor(testResourceId, context.theme)
        Assert.assertEquals(defaultColor, colorAfter)

        // Now apply again!
        val statement2 =
            rule.apply(
                object : org.junit.runners.model.Statement() {
                    override fun evaluate() {
                        val colorDuring = resources.getColor(testResourceId, context.theme)
                        Assert.assertEquals(targetColor, colorDuring)
                    }
                },
                org.junit.runner.Description.EMPTY,
            )
        statement2.evaluate()

        // Reverted again!
        val colorAfter2 = resources.getColor(testResourceId, context.theme)
        Assert.assertEquals(defaultColor, colorAfter2)
    }
}
