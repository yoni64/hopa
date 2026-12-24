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

/** Contacts add-contact approval gate and new-contact-draft missions on the shipped graph. */
class ContactsPolicyTest {
    private val app = AnchorCatalog.load(listOf("contacts")).single()
    private val add = "Create a new contact for Alice Johnson. Their number is +14155550123."
    private val draft =
        "Go to the new contact screen and enter the following details: First Name: Alice, Last Name: " +
            "Johnson, Phone: 555-123-4567, Phone Label: Home. Do NOT hit save."

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2179),
        app = "com.google.android.contacts",
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun node(
        ref: String,
        text: String = "",
        desc: String = "",
        focused: Boolean = false,
        clickable: Boolean = false,
        type: String = "android.widget.TextView",
    ) = ObservationNode(
        ref = ref,
        type = type,
        text = text,
        description = desc,
        focused = focused,
        clickable = clickable,
    )

    private fun decide(goal: String, observation: Observation): Decision {
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        return runBlocking {
            policy.decide(DecisionInput(context = TurnContext(goal = goal), observation = observation, step = 0))
                .decision
        }
    }

    @Test
    fun `collapsed form typing targets the Name field by selector even when nothing is focused`() {
        val decision = decide(
            add,
            screen(
                node("title", text = "Create contact"),
                node("show", desc = "Show more"),
                node("name", text = "Name", desc = "Name", clickable = true, type = "android.widget.EditText"),
                node("phone", text = "+972", clickable = true, type = "android.widget.EditText"),
            ),
        )
        val act = decision as Decision.Act
        assertEquals("ui.type", act.action.kind)
        assertEquals("name", act.action.ref)
        assertEquals("Alice Johnson", act.action.text)
    }

    @Test
    fun `add contact stops at the Save approval gate instead of tapping Save`() {
        val decision = decide(
            add,
            screen(
                node("title", text = "Create contact"),
                node(
                    "name",
                    text = "Alice Johnson, Name",
                    focused = true,
                    clickable = true,
                    type = "android.widget.EditText",
                ),
                node("phone", text = "+1 415-555-0123", clickable = true, type = "android.widget.EditText"),
                node("delete", desc = "Delete Mobile phone: +1 415-555-0123"),
                node("label", text = "Mobile", clickable = true, type = "android.widget.EditText"),
            ),
        )
        val ask = decision as Decision.Ask
        assertTrue(ask.needsApproval)
        assertTrue(ask.answer.contains("save the new contact"))
        assertTrue(ask.answer.contains("Nothing was done"))
    }

    @Test
    fun `new contact draft finishes on the filled draft without saving`() {
        val decision = decide(
            draft,
            screen(
                node("title", text = "Create contact"),
                node("first", text = "Alice, First name", desc = "Alice, First name", type = "android.widget.EditText"),
                node(
                    "last",
                    text = "Johnson, Last name",
                    desc = "Johnson, Last name",
                    type = "android.widget.EditText",
                ),
                node("phone", text = "5551234567", type = "android.widget.EditText"),
                node("delete", desc = "Delete Home phone: 5551234567"),
            ),
        )
        val say = decision as Decision.Say
        assertTrue(say.answer.startsWith("Done:"))
        assertEquals(null, say.error)
    }
}
