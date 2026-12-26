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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Broccoli add-recipe form focus landmarks and the approval-gated delete on the shipped graph. */
class BroccoliPolicyTest {
    private val app = AnchorCatalog.load(listOf("broccoli")).single()
    private val pkg = "com.flauschcode.broccoli"
    private val id = "$pkg:id/"
    private val add = "Add the following recipes: title|description|servings|preparationTime|ingredients|directions " +
        "Spicy Tuna Wraps|A quick meal|2 servings|20 mins|Tuna|Mix it"
    private val delete = "Delete the following recipes from Broccoli app: Avocado Toast."

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2179),
        app = pkg,
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private val fields = linkedMapOf(
        "title" to "new_title",
        "description" to "new_description",
        "servings" to "new_servings",
        "preptime" to "new_preparation_time",
        "ingredients" to "new_ingredients",
        "directions" to "new_directions",
    )

    private fun home() = screen(
        ObservationNode(id = id + "recycler_view"),
        ObservationNode(id = id + "spinner"),
        ObservationNode(ref = "fab", id = id + "fab_recipes", description = "New Recipe", clickable = true),
    )

    private fun form(focused: String? = null, values: Map<String, String> = emptyMap()) = screen(
        ObservationNode(ref = "save", id = id + "button_save_recipe", clickable = true),
        ObservationNode(text = "New Recipe"),
        *fields.map { (name, fieldId) ->
            ObservationNode(
                ref = name,
                id = id + fieldId,
                text = values[name].orEmpty(),
                type = "android.widget.EditText",
                focused = focused == name,
                clickable = true,
            )
        }.toTypedArray(),
    )

    private fun details() = screen(
        ObservationNode(id = id + "details_title", text = "Spicy Tuna Wraps"),
        ObservationNode(id = id + "action_details_like"),
    )

    private fun deleteDialog() = screen(
        ObservationNode(text = "Delete this recipe?"),
        ObservationNode(ref = "delete", id = "android:id/button1", text = "DELETE", clickable = true),
    )

    private fun decide(policy: AnchorDecisionPolicy, observation: Observation, goal: String, step: Int = 0): Decision =
        runBlocking {
            policy.decide(
                DecisionInput(context = TurnContext(goal = goal), observation = observation, step = step),
            ).decision
        }

    private fun settled(
        policy: AnchorDecisionPolicy,
        observation: Observation,
        goal: String,
        step: Int = 0,
    ): Decision {
        var decision = decide(policy, observation, goal, step)
        var rounds = 0
        while (decision is Decision.Act && decision.action.kind == "ui.observe" && rounds < 5) {
            rounds++
            decision = decide(policy, observation, goal, step + rounds)
        }
        return decision
    }

    @Test
    fun `add recipe fills every focused field then saves and finishes`() {
        val policy = AnchorDecisionPolicy(add, listOf(app))
        val fabDecision = settled(policy, home(), add, 0)
        assertTrue(fabDecision is Decision.Act, "decision=$fabDecision reason=${policy.lastReason}")
        val fab = fabDecision as Decision.Act
        assertEquals("ui.tap", fab.action.kind)
        assertEquals("fab", fab.action.ref)

        val title = settled(policy, form(), add, 1) as Decision.Act
        assertEquals("ui.tap", title.action.kind)
        assertEquals("title", title.action.ref)

        val titleText = settled(policy, form(focused = "title"), add, 2) as Decision.Act
        assertEquals("ui.type", titleText.action.kind)
        assertEquals("title", titleText.action.ref)
        assertEquals("Spicy Tuna Wraps", titleText.action.text)

        val desc = settled(
            policy,
            form(focused = "title", values = mapOf("title" to "Spicy Tuna Wraps")),
            add,
            3,
        ) as Decision.Act
        assertEquals("description", desc.action.ref)

        val descText = settled(policy, form(focused = "description"), add, 4) as Decision.Act
        assertEquals("ui.type", descText.action.kind)
        assertEquals("description", descText.action.ref)

        val scrolled = settled(
            policy,
            form(focused = "description", values = mapOf("description" to "A quick meal")),
            add,
            5,
        ) as Decision.Act
        assertEquals("ui.swipe", scrolled.action.kind)

        val servings = settled(
            policy,
            form(focused = "description", values = mapOf("description" to "A quick meal")),
            add,
            6,
        ) as Decision.Act
        assertEquals("servings", servings.action.ref)

        val servingsText = settled(policy, form(focused = "servings"), add, 7) as Decision.Act
        assertEquals("ui.type", servingsText.action.kind)
        assertEquals("servings", servingsText.action.ref)

        val preptime = settled(
            policy,
            form(focused = "servings", values = mapOf("servings" to "2 servings")),
            add,
            8,
        ) as Decision.Act
        assertEquals("preptime", preptime.action.ref)

        val preptimeText = settled(policy, form(focused = "preptime"), add, 9) as Decision.Act
        assertEquals("ui.type", preptimeText.action.kind)
        assertEquals("preptime", preptimeText.action.ref)

        val ingredients = settled(
            policy,
            form(focused = "preptime", values = mapOf("preptime" to "20 mins")),
            add,
            10,
        ) as Decision.Act
        assertEquals("ingredients", ingredients.action.ref)

        val ingredientsText = settled(policy, form(focused = "ingredients"), add, 11) as Decision.Act
        assertEquals("ui.type", ingredientsText.action.kind)
        assertEquals("ingredients", ingredientsText.action.ref)

        val directions = settled(
            policy,
            form(focused = "ingredients", values = mapOf("ingredients" to "Tuna")),
            add,
            12,
        ) as Decision.Act
        assertEquals("directions", directions.action.ref)

        val directionsText = settled(policy, form(focused = "directions"), add, 13) as Decision.Act
        assertEquals("ui.type", directionsText.action.kind)
        assertEquals("directions", directionsText.action.ref)

        val save = settled(
            policy,
            form(focused = "directions", values = mapOf("directions" to "Mix it")),
            add,
            14,
        ) as Decision.Act
        assertEquals("ui.tap", save.action.kind)
        assertEquals("save", save.action.ref)

        val done = settled(policy, details(), add, 15) as Decision.Say
        assertTrue(done.answer.startsWith("Done:"), done.answer)
    }

    @Test
    fun `a missed focus click never types into the previously focused field`() {
        val policy = AnchorDecisionPolicy(add, listOf(app))
        settled(policy, home(), add, 0)
        settled(policy, form(), add, 1)
        settled(policy, form(focused = "title"), add, 2)
        settled(policy, form(focused = "title", values = mapOf("title" to "Spicy Tuna Wraps")), add, 3)
        // The policy expects s5 (description focused) after tapping description.
        val titleEntered = form(focused = "title", values = mapOf("title" to "Spicy Tuna Wraps"))
        val afterMiss: Decision = settled(policy, titleEntered, add, 4)
        assertTrue(afterMiss is Decision.Act && afterMiss.action.kind == "ui.tap", "decision=$afterMiss")
        // The screen still shows s4 on the next look: the repeat guard stops
        // honestly and no ui.type action ever targets the title field.
        val stopped = settled(policy, titleEntered, add, 5)
        assertTrue(stopped is Decision.Say, "decision=$stopped reason=${policy.lastReason}")
        assertEquals(ErrorCodes.BLOCKED, (stopped as Decision.Say).error?.code)
    }

    @Test
    fun `delete recipe asks approval and a No ends the turn as refused`() {
        val store = AnchorApprovalStore()
        val policy = AnchorDecisionPolicy(delete, listOf(app), approvals = store)
        settled(policy, home(), delete, 0)
        val ask = settled(policy, deleteDialog(), delete, 1) as Decision.Ask
        assertTrue(ask.needsApproval)
        assertTrue(ask.answer.contains("Nothing was done"), ask.answer)

        val denied = settled(
            AnchorDecisionPolicy("No, cancel", listOf(app), approvals = store),
            deleteDialog(),
            "No, cancel",
            2,
        ) as Decision.Say
        assertEquals(ErrorCodes.REFUSED, denied.error?.code)
    }
}
