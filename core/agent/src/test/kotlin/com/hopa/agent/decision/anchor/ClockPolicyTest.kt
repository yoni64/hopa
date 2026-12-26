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

/** Clock timer entry and stopwatch missions on the shipped graph. */
class ClockPolicyTest {
    private val app = AnchorCatalog.load(listOf("clock")).single()
    private val id = "com.android.deskclock:id/"

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2400),
        app = "com.android.deskclock",
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun timer(hours: String, minutes: String, seconds: String) = screen(
        ObservationNode(id = id + "action_bar_title_expand", text = "Timer"),
        ObservationNode(id = id + "time_picker", bounds = listOf(41, 673, 1039, 1576)),
        ObservationNode(
            id = id + "hour",
            description = hours,
            clickable = true,
            bounds = listOf(41, 673, 373, 1576),
        ),
        ObservationNode(
            id = id + "minute",
            description = minutes,
            clickable = true,
            bounds = listOf(374, 673, 706, 1576),
        ),
        ObservationNode(
            id = id + "second",
            description = seconds,
            clickable = true,
            bounds = listOf(707, 673, 1039, 1576),
        ),
        ObservationNode(
            id = id + "center_btn",
            description = "Start timer",
            clickable = true,
            bounds = listOf(356, 1799, 724, 2022),
        ),
        ObservationNode(id = id + "miuix_bottom_navigation_bar", bounds = listOf(0, 2090, 1080, 2179)),
    )

    private fun idleStopwatch() = screen(
        ObservationNode(id = id + "action_bar_title_expand", text = "Stopwatch"),
        ObservationNode(id = id + "elapsed_time", bounds = listOf(0, 988, 1080, 1180)),
        ObservationNode(
            ref = "start",
            id = id + "center_btn",
            description = "Start",
            clickable = true,
            bounds = listOf(356, 1799, 724, 2022),
        ),
        ObservationNode(id = id + "miuix_bottom_navigation_bar", bounds = listOf(0, 2090, 1080, 2179)),
    )

    private fun stopwatch(paused: Boolean) = screen(
        ObservationNode(id = id + "action_bar_title_expand", text = "Stopwatch"),
        ObservationNode(id = id + "elapsed_time", bounds = listOf(0, 988, 1080, 1180)),
        ObservationNode(
            ref = "left",
            id = id + "start_btn",
            description = if (paused) "Reset" else "Lap",
            clickable = true,
            bounds = listOf(240, 1799, 433, 2022),
        ),
        ObservationNode(
            ref = "right",
            id = id + "end_btn",
            description = if (paused) "Continue" else "Pause",
            clickable = true,
            bounds = listOf(646, 1799, 839, 2022),
        ),
        ObservationNode(id = id + "miuix_bottom_navigation_bar", bounds = listOf(0, 2090, 1080, 2179)),
    )

    private fun decide(goal: String, observation: Observation): Decision {
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        return runBlocking {
            policy.decide(DecisionInput(context = TurnContext(goal = goal), observation = observation, step = 0))
                .decision
        }
    }

    @Test
    fun `timer entry swipes the hour wheel toward the requested value without tapping start`() {
        val decision = decide(
            "Create a timer with 2 hours, 30 minutes, and 45 seconds. Do not start the timer.",
            timer("00H", "05M", "00S"),
        )
        val act = decision as Decision.Act
        assertEquals("ui.swipe", act.action.kind)
        assertEquals(207, act.action.x)
        assertTrue(act.action.y!! in 673..1576)
        assertTrue(act.action.toY!! < act.action.y!!)
    }

    @Test
    fun `timer entry moves on to the minute wheel once the hour matches`() {
        val decision = decide(
            "Create a timer with 2 hours, 30 minutes, and 45 seconds. Do not start the timer.",
            timer("02H", "05M", "00S"),
        )
        val act = decision as Decision.Act
        assertEquals("ui.swipe", act.action.kind)
        assertEquals(540, act.action.x)
        assertTrue(act.action.toY!! < act.action.y!!)
    }

    @Test
    fun `timer entry finishes at the requested picker values without starting`() {
        val decision = decide(
            "Create a timer with 2 hours, 30 minutes, and 45 seconds. Do not start the timer.",
            timer("02H", "30M", "45S"),
        )
        assertTrue(decision is Decision.Say)
    }

    @Test
    fun `timer hour wheel wraps cyclically from 23 toward 2`() {
        val decision = decide(
            "Create a timer with 2 hours, 30 minutes, and 45 seconds. Do not start the timer.",
            timer("23H", "05M", "00S"),
        )
        val act = decision as Decision.Act
        assertEquals("ui.swipe", act.action.kind)
        assertEquals(207, act.action.x)
        assertTrue(act.action.toY!! < act.action.y!!, "23 -> 2 moves up/forward, not down")
    }

    @Test
    fun `stopwatch run starts an idle stopwatch with its Start button`() {
        val decision = decide("Run the stopwatch.", idleStopwatch())
        val act = decision as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("start", act.action.ref)
    }

    @Test
    fun `stopwatch run resumes a paused stopwatch`() {
        val decision = decide("Run the stopwatch.", stopwatch(paused = true))
        val act = decision as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("right", act.action.ref)
    }

    @Test
    fun `stopwatch pause taps the running stopwatch Pause button`() {
        val decision = decide("Pause the stopwatch.", stopwatch(paused = false))
        val act = decision as Decision.Act
        assertEquals("ui.tap", act.action.kind)
        assertEquals("right", act.action.ref)
    }

    @Test
    fun `running stopwatch mission finishes on the running screen`() {
        val decision = decide("Run the stopwatch.", stopwatch(paused = false))
        assertTrue(decision is Decision.Say)
    }
}
