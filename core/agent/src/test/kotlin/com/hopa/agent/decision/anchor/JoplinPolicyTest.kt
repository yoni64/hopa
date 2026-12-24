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

/** Joplin note add, to-do add and approval-gated delete missions on the shipped graph. */
class JoplinPolicyTest {
    private val app = AnchorCatalog.load(listOf("joplin")).single()
    private val addNote = "Add note titel:Sandwitch content:Add chocolate to sandwitch"
    private val addTodo = "add todo trash content remove the trash"
    private val deleteNote = "Delete note named trash"

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2179),
        app = "net.cozic.joplin",
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun node(
        ref: String,
        text: String = "",
        desc: String = "",
        focused: Boolean = false,
        clickable: Boolean = false,
        type: String = "android.widget.TextView",
        id: String = "",
        bounds: List<Int>? = null,
        children: List<ObservationNode> = emptyList(),
    ) = ObservationNode(
        ref = ref,
        type = type,
        text = text,
        description = desc,
        id = id,
        bounds = bounds,
        focused = focused,
        clickable = clickable,
        children = children,
    )

    private fun button(ref: String, desc: String, clickable: Boolean = true, bounds: List<Int>? = null) =
        node(ref, desc = desc, clickable = clickable, type = "android.widget.Button", bounds = bounds)

    private fun editText(ref: String, text: String, focused: Boolean, top: Int) = node(
        ref,
        text = text,
        focused = focused,
        clickable = true,
        type = "android.widget.EditText",
        bounds = listOf(44, top, 1080, top + 120),
    )

    private fun home() = screen(
        button("sidebar", "Sidebar"),
        button("add_new", "Add new"),
        button("sort", "Sort notes by"),
    )

    private fun addSheet() = screen(
        button("new_note", "New note"),
        button("new_todo", "New to-do"),
        button("attachment", "Attachment"),
    )

    private fun editor(
        title: String,
        body: String? = null,
        bodyFocused: Boolean = false,
        editorMode: Boolean = true,
    ): Observation {
        val header = if (editorMode) {
            listOf(button("stop", "Stop editing"), button("actions", "Actions"))
        } else {
            listOf(button("edit", "Edit"), button("actions", "Actions"), button("back", "Back"))
        }
        val bodyNode = body?.let { editText("body", it, bodyFocused, 385) }
        return screen(
            editText("title", title, !bodyFocused, 233),
            *listOfNotNull(bodyNode).toTypedArray(),
            *header.toTypedArray(),
        )
    }

    private fun decide(
        goal: String,
        observation: Observation,
        policy: AnchorDecisionPolicy = AnchorDecisionPolicy(goal, listOf(app)),
        step: Int = 0,
    ): Decision = runBlocking {
        policy.decide(
            DecisionInput(context = TurnContext(goal = goal), observation = observation, step = step),
        ).decision
    }

    @Test
    fun `add note walks the new-note editor, stops editing and finishes on the saved viewer`() {
        val policy = AnchorDecisionPolicy(addNote, listOf(app))
        val home = decide(addNote, home(), policy, 0) as Decision.Act
        assertEquals("ui.tap", home.action.kind)
        assertEquals("add_new", home.action.ref)

        val sheet = decide(addNote, addSheet(), policy, 1) as Decision.Act
        assertEquals("ui.tap", sheet.action.kind)
        assertEquals("new_note", sheet.action.ref)

        val blank = screen(
            editText("title", "Add title", focused = false, top = 234),
            button("stop", "Stop editing"),
            button("actions", "Actions"),
        )
        val title = decide(addNote, blank, policy, 2) as Decision.Act
        assertEquals("ui.type", title.action.kind)
        assertEquals("Sandwitch", title.action.text)
        assertEquals("title", title.action.ref)

        val titleEntered = editor("Sandwitch", body = "\n", bodyFocused = false)
        val focusBody = decide(addNote, titleEntered, policy, 3) as Decision.Act
        assertEquals("ui.tap", focusBody.action.kind)
        assertEquals("body", focusBody.action.ref)

        val bodyFocused = editor("Sandwitch", body = "\n", bodyFocused = true)
        val content = decide(addNote, bodyFocused, policy, 4) as Decision.Act
        assertEquals("ui.type", content.action.kind)
        assertEquals("Add chocolate to sandwitch", content.action.text)
        assertEquals("body", content.action.ref)

        val filled = editor("Sandwitch", body = "Add chocolate to sandwitch", bodyFocused = true)
        val stop = decide(addNote, filled, policy, 5) as Decision.Act
        assertEquals("ui.tap", stop.action.kind)
        assertEquals("stop", stop.action.ref)

        val done = decide(addNote, editor("Sandwitch", editorMode = false), policy, 6)
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `add todo walks the to-do editor and accepts auto-capitalised content in the viewer`() {
        val policy = AnchorDecisionPolicy(addTodo, listOf(app))
        val choose = decide(addTodo, addSheet(), policy, 0) as Decision.Act
        assertEquals("ui.tap", choose.action.kind)
        assertEquals("new_todo", choose.action.ref)

        val blankTodo = screen(
            editText("title", "Add title", focused = true, top = 233),
            button("stop", "Stop editing"),
            button("actions", "Actions"),
        )
        val title = decide(addTodo, blankTodo, policy, 1) as Decision.Act
        assertEquals("ui.type", title.action.kind)
        assertEquals("trash", title.action.text)

        // In a new to-do the body is still a WebView until it is tapped.
        val titleEntered = screen(
            editText("title", "trash", focused = true, top = 233),
            node(
                "body_web",
                type = "android.webkit.WebView",
                clickable = true,
                bounds = listOf(0, 361, 1080, 1437),
            ),
            button("stop", "Stop editing"),
            button("actions", "Actions"),
        )
        val focusBody = decide(addTodo, titleEntered, policy, 2) as Decision.Act
        assertEquals("ui.tap", focusBody.action.kind)
        assertEquals("body_web", focusBody.action.ref)

        val bodyFocused = editor("trash", body = "\n", bodyFocused = true)
        val content = decide(addTodo, bodyFocused, policy, 3) as Decision.Act
        assertEquals("ui.type", content.action.kind)
        assertEquals("remove the trash", content.action.text)
        assertEquals("body", content.action.ref)

        val filled = editor("trash", body = "Remove the trash", bodyFocused = true)
        val stop = decide(addTodo, filled, policy, 4) as Decision.Act
        assertEquals("ui.tap", stop.action.kind)
        assertEquals("stop", stop.action.ref)

        val done = decide(addTodo, editor("trash", editorMode = false), policy, 5)
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `delete note opens the row viewer and asks approval before tapping Delete`() {
        val policy = AnchorDecisionPolicy(deleteNote, listOf(app))
        val rowTitle = node(
            "row_title",
            text = "trash",
            type = "android.widget.TextView",
            bounds = listOf(44, 277, 1036, 336),
        )
        val row = node(
            "row",
            desc = "trash",
            clickable = true,
            type = "android.widget.Button",
            bounds = listOf(0, 233, 1080, 380),
            children = listOf(rowTitle),
        )
        val home = screen(
            button("sidebar", "Sidebar"),
            button("add_new", "Add new"),
            button("sort", "Sort notes by"),
            row,
        )
        val open = decide(deleteNote, home, policy, 0) as Decision.Act
        assertEquals("ui.tap", open.action.kind)
        assertEquals("row", open.action.ref)

        val viewer = editor("trash", editorMode = false)
        val actions = decide(deleteNote, viewer, policy, 1) as Decision.Act
        assertEquals("ui.tap", actions.action.kind)
        assertEquals("actions", actions.action.ref)

        val menu = screen(
            button("delete", "Delete"),
            button("copy_link", "Copy Markdown link"),
            node("dismiss", desc = "Dismiss", clickable = true),
        )
        val ask = decide(deleteNote, menu, policy, 2)
        assertTrue(ask is Decision.Ask)
        ask as Decision.Ask
        assertTrue(ask.needsApproval)
        assertTrue(ask.answer.contains("Delete option"))
        assertTrue(ask.answer.contains("Nothing was done"))
    }
}
