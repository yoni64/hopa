package com.hopa.agent.decision.anchor

import com.hopa.agent.decision.Decision
import com.hopa.agent.decision.DecisionInput
import com.hopa.contracts.turn.TurnContext
import com.hopa.contracts.wire.Observation
import com.hopa.contracts.wire.ObservationNode
import com.hopa.contracts.wire.ScreenSize
import com.hopa.decision.anchor.AnchorCatalog
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Android System settings (Wi-Fi, Bluetooth, brightness) on the shipped system anchor. */
class SystemPolicyTest {
    private val app = AnchorCatalog.load(listOf("system")).single()
    private val pkg = "com.android.settings"
    private val title = "$pkg:id/action_bar_title_expand"

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2179),
        app = pkg,
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun title(text: String) = ObservationNode(id = title, text = text)

    private fun checkboxRow(checked: Boolean, ref: String = "row") = ObservationNode(
        ref = ref,
        type = "android.widget.LinearLayout",
        clickable = true,
        children = listOf(
            ObservationNode(
                ref = "checkbox",
                id = "android:id/checkbox",
                type = "android.widget.CheckBox",
                checked = checked,
            ),
        ),
    )

    private fun home() = screen(
        title("Settings"),
        ObservationNode(id = "android:id/input", text = "Search settings"),
        ObservationNode(id = "$pkg:id/scroll_headers"),
        ObservationNode(
            ref = "wifi_row",
            clickable = true,
            children = listOf(ObservationNode(id = "android:id/title", text = "Wi-Fi")),
        ),
        ObservationNode(
            ref = "bt_row",
            clickable = true,
            children = listOf(ObservationNode(id = "android:id/title", text = "Bluetooth")),
        ),
        ObservationNode(
            ref = "display_row",
            clickable = true,
            children = listOf(ObservationNode(id = "android:id/title", text = "Display")),
        ),
    )

    private fun wifi(checked: Boolean) = screen(
        title("Wi-Fi"),
        checkboxRow(checked, ref = "wifi_switch"),
    )

    private fun bluetooth(checked: Boolean) = screen(
        title("Bluetooth"),
        checkboxRow(checked, ref = "bluetooth_switch"),
    )

    private fun display() = screen(
        title("Display"),
        ObservationNode(id = "android:id/title", text = "Brightness level"),
        ObservationNode(id = "$pkg:id/recycler_view"),
    )

    private fun brightness(automatic: Boolean, level: String = "") = screen(
        title("Brightness level"),
        ObservationNode(
            id = "$pkg:id/seekbar",
            description = "Screen brightness" + if (level.isBlank()) "" else " [$level]",
            bounds = listOf(76, 570, 1004, 650),
        ),
        ObservationNode(
            ref = "automatic_row",
            type = "android.widget.LinearLayout",
            clickable = true,
            children = listOf(
                ObservationNode(
                    ref = "automatic_title",
                    id = "android:id/title",
                    text = "Automatic brightness",
                ),
                ObservationNode(
                    ref = "checkbox",
                    id = "android:id/checkbox",
                    type = "android.widget.CheckBox",
                    checked = automatic,
                ),
            ),
        ),
    )

    private fun decide(goal: String, observation: Observation): Decision {
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        return runBlocking {
            policy.decide(
                DecisionInput(context = TurnContext(goal = goal), observation = observation, step = 0),
            ).decision
        }
    }

    @Test
    fun `wifi off from home opens the Wi-Fi settings row`() {
        val act = decide("Turn wifi off", home()) as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("wifi_row", act.action.ref)
    }

    @Test
    fun `wifi off taps the switch row when Wi-Fi is on`() {
        val act = decide("Turn wifi off", wifi(checked = true)) as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("wifi_switch", act.action.ref)
    }

    @Test
    fun `wifi off finishes when Wi-Fi is already off`() {
        assertTrue(decide("Turn wifi off", wifi(checked = false)) is Decision.Say)
    }

    @Test
    fun `wifi on taps the switch row when Wi-Fi is off`() {
        val act = decide("Turn wifi on.", wifi(checked = false)) as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("wifi_switch", act.action.ref)
    }

    @Test
    fun `bluetooth on taps the switch row when Bluetooth is off`() {
        val act = decide("Turn bluetooth on.", bluetooth(checked = false)) as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("bluetooth_switch", act.action.ref)
    }

    @Test
    fun `bluetooth off taps the switch row when Bluetooth is on`() {
        val act = decide("Turn bluetooth off.", bluetooth(checked = true)) as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("bluetooth_switch", act.action.ref)
    }

    @Test
    fun `brightness max opens Display from home`() {
        val act = decide("Turn brightness to the max value.", home()) as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("display_row", act.action.ref)
    }

    @Test
    fun `brightness max turns automatic brightness off first`() {
        val act = decide("Turn brightness to the max value.", brightness(automatic = true)) as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("automatic_row", act.action.ref)
    }

    @Test
    fun `brightness max drags the seekbar to the right`() {
        val act = decide("Turn brightness to the max value.", brightness(automatic = false)) as Decision.Act
        assertEquals("ui.swipe", act.action.kind)
        assertEquals(200, act.action.x)
        assertEquals(1060, act.action.toX)
    }

    @Test
    fun `brightness min drags the seekbar to the left`() {
        val act = decide("Turn brightness to the min value.", brightness(automatic = false)) as Decision.Act
        assertEquals("ui.swipe", act.action.kind)
        assertEquals(800, act.action.x)
        assertEquals(20, act.action.toX)
    }

    @Test
    fun `brightness max only finishes when the seekbar reports the max endpoint`() {
        val goal = "Turn brightness to the max value."
        var now = 0L
        val policy = AnchorDecisionPolicy(goal, listOf(app), clock = { now })
        fun decide(observation: Observation): Decision = runBlocking {
            policy.decide(
                DecisionInput(context = TurnContext(goal = goal), observation = observation, step = 0),
            ).decision
        }
        assertTrue(decide(brightness(automatic = false)) is Decision.Act)
        assertEquals("ui.wait", (decide(brightness(automatic = false)) as Decision.Act).action.kind)
        now += 1_000
        // A missed swipe leaves the manual page unchanged: it must not finish.
        val missed = decide(brightness(automatic = false))
        assertTrue(missed !is Decision.Say, "missed swipe must not be reported as success: $missed")
        val done = decide(brightness(automatic = false, level = "max"))
        assertTrue(done is Decision.Say, "decision=$done")
    }

    @Test
    fun `brightness min only finishes when the seekbar reports the min endpoint`() {
        val goal = "Turn brightness to the min value."
        var now = 0L
        val policy = AnchorDecisionPolicy(goal, listOf(app), clock = { now })
        fun decide(observation: Observation): Decision = runBlocking {
            policy.decide(
                DecisionInput(context = TurnContext(goal = goal), observation = observation, step = 0),
            ).decision
        }
        assertTrue(decide(brightness(automatic = false)) is Decision.Act)
        assertEquals("ui.wait", (decide(brightness(automatic = false)) as Decision.Act).action.kind)
        now += 1_000
        assertTrue(decide(brightness(automatic = false)) !is Decision.Say)
        val done = decide(brightness(automatic = false, level = "min"))
        assertTrue(done is Decision.Say, "decision=$done")
    }
}
