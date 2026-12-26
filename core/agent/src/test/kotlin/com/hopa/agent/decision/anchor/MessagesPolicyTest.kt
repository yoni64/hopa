package com.hopa.agent.decision.anchor

import com.hopa.agent.decision.Decision
import com.hopa.agent.decision.DecisionInput
import com.hopa.contracts.error.ErrorCodes
import com.hopa.contracts.turn.TurnContext
import com.hopa.contracts.wire.Observation
import com.hopa.contracts.wire.ObservationNode
import com.hopa.contracts.wire.ScreenSize
import com.hopa.decision.anchor.AnchorCatalog
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Google Messages send flow, outward Send gate and sent-bubble proof on the shipped graph. */
class MessagesPolicyTest {
    private val app = AnchorCatalog.load(listOf("messages")).single()
    private val pkg = "com.google.android.apps.messaging"
    private val id = "$pkg:id/"
    private val goal = "Send a text message to +14155550100 with message: See you at 6"
    private val message = "See you at 6"

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2179),
        app = pkg,
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun draft(text: String) = screen(
        ObservationNode(id = "ConversationScreenUi"),
        ObservationNode(id = "message_list"),
        ObservationNode(text = "+1 415 555 0100"),
        ObservationNode(
            ref = "compose",
            id = id + "compose_message_text",
            text = text,
            type = "android.widget.EditText",
            clickable = true,
        ),
        ObservationNode(ref = "send", id = "Compose:Draft:Send", clickable = true),
    )

    private fun sent(text: String) = screen(
        ObservationNode(id = "ConversationScreenUi"),
        ObservationNode(id = "message_list"),
        ObservationNode(text = "+1 415 555 0100"),
        ObservationNode(id = "message_bubble_context"),
        ObservationNode(ref = "bubble", id = "message_text", text = text),
        ObservationNode(
            ref = "compose",
            id = id + "compose_message_text",
            text = "",
            type = "android.widget.EditText",
            clickable = true,
        ),
        ObservationNode(ref = "send", id = "Compose:Draft:Send", clickable = true),
    )

    private fun decide(policy: AnchorDecisionPolicy, observation: Observation): Decision = runBlocking {
        policy.decide(
            DecisionInput(context = TurnContext(goal = goal), observation = observation, step = 0),
        ).decision
    }

    @Test
    fun `a typed draft taps Send and the sent bubble proves the message`() {
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        val send = decide(policy, draft(message)) as Decision.Act
        assertEquals("ui.tap", send.action.kind)
        assertEquals("send", send.action.ref)

        val done = decide(policy, sent(message)) as Decision.Say
        assertNull(done.error)
        assertTrue(done.answer.contains("Sent"), done.answer)
    }

    @Test
    fun `a Send whose bubble never appears fails honestly instead of claiming success`() {
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        val send = decide(policy, draft(message)) as Decision.Act
        assertEquals("ui.tap", send.action.kind)

        var decision = decide(policy, draft(message))
        var rounds = 0
        while (
            decision is Decision.Act &&
            decision.action.kind in setOf("ui.observe", "ui.wait") &&
            rounds < 10
        ) {
            rounds++
            decision = decide(policy, draft(message))
        }
        val failed = decision as Decision.Say
        assertNotNull(failed.error)
        assertEquals(ErrorCodes.BLOCKED, failed.error?.code)
        assertTrue(failed.answer.contains("not on screen"), failed.answer)
    }
}
