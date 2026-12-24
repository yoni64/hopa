package com.hopa.agent.decision.anchor

import com.hopa.agent.decision.Decision
import com.hopa.agent.decision.DecisionInput
import com.hopa.contracts.turn.TurnContext
import com.hopa.contracts.wire.Observation
import com.hopa.contracts.wire.ObservationNode
import com.hopa.contracts.wire.ScreenSize
import com.hopa.decision.anchor.AnchorCatalog
import com.hopa.decision.anchor.ScreenMatcher
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Markor create/edit/merge/move/delete missions on the shipped graph. */
class MarkorPolicyTest {
    private val app = AnchorCatalog.load(listOf("markor")).single()
    private val pkg = "net.gsantner.markor:id/"
    private val createNote = "Create new note film.md with content Harri Poter"
    private val editTop = "Edit films.md add to the top of the note \"this is the top\""
    private val mergeNotes = "Merge the contents of films.md with books.md to a new note named books_films.md"
    private val moveNote = "Move the note calm_river_final.md from DailyNotes to WorkProjects."
    private val deleteNote = "Delete the note named film.md"

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2179),
        app = "net.gsantner.markor",
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun node(
        ref: String,
        text: String = "",
        desc: String = "",
        id: String = "",
        enabled: Boolean = true,
        checked: Boolean = false,
        focused: Boolean = false,
        clickable: Boolean = false,
        type: String = "android.widget.TextView",
        children: List<ObservationNode> = emptyList(),
    ) = ObservationNode(
        ref = ref,
        type = type,
        text = text,
        description = desc,
        id = id,
        enabled = enabled,
        checked = checked,
        focused = focused,
        clickable = clickable,
        children = children,
    )

    private fun button(ref: String, desc: String, id: String = "") =
        node(ref, desc = desc, id = id, clickable = true, type = "android.widget.Button")

    private fun row(ref: String, title: String) = node(
        ref,
        id = pkg + "opoc_filesystem_item__root",
        clickable = true,
        type = "android.widget.LinearLayout",
        children = listOf(
            node(
                ref + "_title",
                text = title,
                id = pkg + "opoc_filesystem_item__title",
            ),
        ),
    )

    private fun home(vararg rows: ObservationNode) = screen(
        node("markor", text = "Markor", id = pkg + "toolbar"),
        node("list", id = pkg + "ui__filesystem_dialog__list"),
        node("fab", id = pkg + "fab_add_new_item", desc = "Create a new file or folder", clickable = true),
        *rows,
    )

    private fun dialog(name: String, ext: String) = screen(
        node("name", text = name, id = pkg + "new_file_dialog__name", type = "android.widget.EditText"),
        node("ext", text = ext, id = pkg + "new_file_dialog__ext", type = "android.widget.EditText"),
        node("format", text = "{{title}}", id = pkg + "new_file_dialog__name_format"),
        button("folder", "FOLDER", "android:id/button3"),
        button("cancel", "CANCEL", "android:id/button2"),
        button("ok", "OK", "android:id/button1"),
    ).let { obs ->
        // The dialog buttons carry their labels as text rather than descriptions.
        val children = obs.tree.children.map { child ->
            when (child.ref) {
                "folder" -> child.copy(text = "FOLDER")
                "cancel" -> child.copy(text = "CANCEL")
                "ok" -> child.copy(text = "OK")
                else -> child
            }
        }
        screen(*children.toTypedArray())
    }

    private fun editor(
        title: String,
        body: String,
        dirty: Boolean,
    ) = screen(
        node("title", text = title),
        node(
            "editor",
            text = body,
            id = pkg + "document__fragment__edit__highlighting_editor",
            focused = true,
            clickable = true,
            type = "android.widget.EditText",
        ),
        button("preview", "View mode", pkg + "action_preview").copy(enabled = true),
        button("save", "Save", pkg + "action_save").copy(enabled = dirty),
    )

    private fun decide(
        policy: AnchorDecisionPolicy,
        observation: Observation,
        step: Int,
    ): Decision = runBlocking {
        policy.decide(
            DecisionInput(context = TurnContext(goal = policyGoal(policy)), observation = observation, step = step),
        ).decision
    }

    private fun policyGoal(policy: AnchorDecisionPolicy): String {
        val field = policy.javaClass.getDeclaredField("goal")
        field.isAccessible = true
        return field.get(policy) as String
    }

    @Test
    fun `create note fills the new-file dialog, types content, saves and finishes`() {
        val policy = AnchorDecisionPolicy(createNote, listOf(app))
        val fab = decide(policy, home(), 0) as Decision.Act
        assertEquals("ui.tap", fab.action.kind)
        assertEquals("fab", fab.action.ref)

        val name = decide(policy, dialog("Title", ".md"), 1) as Decision.Act
        assertEquals("ui.type", name.action.kind)
        assertEquals("film", name.action.text)
        assertEquals("name", name.action.ref)

        val ok = decide(policy, dialog("film", ".md"), 2) as Decision.Act
        assertEquals("ui.tap", ok.action.kind)
        assertEquals("ok", ok.action.ref)

        val type = decide(policy, editor("film", "", dirty = false), 3) as Decision.Act
        assertEquals("ui.type", type.action.kind)
        assertEquals("Harri Poter", type.action.text)
        assertEquals("editor", type.action.ref)

        val save = decide(policy, editor("film", "Harri Poter", dirty = true), 4) as Decision.Act
        assertEquals("ui.tap", save.action.kind)
        assertEquals("save", save.action.ref)

        val done = decide(policy, editor("film", "Harri Poter", dirty = false), 5)
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `edit top prepends with set_text mode and accepts case-insensitive heading`() {
        val policy = AnchorDecisionPolicy(editTop, listOf(app))
        val open = decide(policy, home(row("films", "films.md")), 0) as Decision.Act
        assertEquals("ui.tap", open.action.kind)
        assertEquals("films", open.action.ref)

        val type = decide(policy, editor("films", "Huld", dirty = false), 1) as Decision.Act
        assertEquals("ui.type", type.action.kind)
        assertEquals("this is the top\nHuld", type.action.text)
        assertEquals("editor", type.action.ref)

        val save = decide(policy, editor("films", "This is the top\nHuld", dirty = true), 2) as Decision.Act
        assertEquals("ui.tap", save.action.kind)
        assertEquals("save", save.action.ref)

        val done = decide(policy, editor("films", "This is the top\nHuld", dirty = false), 3)
        assertTrue(done is Decision.Say)
    }

    @Test
    fun `merge captures both source editors and types their contents separated by a newline`() {
        val policy = AnchorDecisionPolicy(mergeNotes, listOf(app))
        val list = home(row("films", "films.md"), row("books", "books.md"))
        val openFirst = decide(policy, list, 0) as Decision.Act
        assertEquals("films", openFirst.action.ref)

        val backFirst = decide(policy, editor("films", "Film content", dirty = false), 1) as Decision.Act
        assertEquals("ui.back", backFirst.action.kind)

        val openSecond = decide(policy, list, 2) as Decision.Act
        assertEquals("books", openSecond.action.ref)

        val backSecond = decide(policy, editor("books", "Book content", dirty = false), 3) as Decision.Act
        assertEquals("ui.back", backSecond.action.kind)

        val fab = decide(policy, list, 4) as Decision.Act
        assertEquals("fab", fab.action.ref)

        val name = decide(policy, dialog("Title", ".md"), 5) as Decision.Act
        assertEquals("books_films", name.action.text)

        val ok = decide(policy, dialog("books_films", ".md"), 6) as Decision.Act
        assertEquals("ok", ok.action.ref)

        val type = decide(policy, editor("books_films", "", dirty = false), 7) as Decision.Act
        assertEquals("ui.type", type.action.kind)
        assertEquals("Film content\nBook content", type.action.text)

        val save = decide(policy, editor("books_films", "Film content\nBook content", dirty = true), 8)
            as Decision.Act
        assertEquals("save", save.action.ref)

        val done = decide(policy, editor("books_films", "Film content\nBook content", dirty = false), 9)
        assertTrue(done is Decision.Say)
    }

    @Test
    fun `move note picks the source folder, destination folder and confirms with SELECT THIS FOLDER`() {
        val policy = AnchorDecisionPolicy(moveNote, listOf(app))
        val root = home(
            row("daily", "DailyNotes"),
            row("work", "WorkProjects"),
        )
        val open = decide(policy, root, 0) as Decision.Act
        assertEquals("daily", open.action.ref)

        val folder = screen(
            node("title", text = "> DailyNotes"),
            node("list", id = pkg + "ui__filesystem_dialog__list"),
            node("fab", id = pkg + "fab_add_new_item", clickable = true),
            row("calm", "calm_river_final.md"),
        )
        val select = decide(policy, folder, 1) as Decision.Act
        assertEquals("ui.longPress", select.action.kind)
        assertEquals("calm", select.action.ref)

        val selection = screen(
            button("rename", "Rename", pkg + "action_rename_selected_item"),
            button("delete", "Delete", pkg + "action_delete_selected_items"),
            button("info", "Details", pkg + "action_info_selected_item"),
            button("fav", "Favourite", pkg + "action_favourite"),
            button("more", "More options"),
        )
        val more = decide(policy, selection, 2) as Decision.Act
        assertEquals("more", more.action.ref)

        val menu = screen(
            node("clip", text = "Clipboard"),
            node("move", text = "Move", clickable = true),
            node("copy", text = "Copy"),
            node("share", text = "Share"),
            node("clear", text = "Clear selection"),
        )
        val move = decide(policy, menu, 3) as Decision.Act
        assertEquals("move", move.action.ref)

        val picker = screen(
            node("title", text = "Move"),
            node("path", text = "/storage/emulated/0/Documents/markor/DailyNotes"),
            node("up", text = "..", id = pkg + "opoc_filesystem_item__title", clickable = true),
            node("ok", text = "SELECT THIS FOLDER", id = pkg + "ui__filesystem_dialog__button_ok"),
            node("cancel", text = "CANCEL", id = pkg + "ui__filesystem_dialog__button_cancel"),
        )
        val up = decide(policy, picker, 4) as Decision.Act
        assertEquals("up", up.action.ref)

        val parent = screen(
            node("title", text = "Move"),
            node("path", text = "/storage/emulated/0/Documents/markor"),
            node("up", text = "..", id = pkg + "opoc_filesystem_item__title"),
            node(
                "daily",
                id = pkg + "opoc_filesystem_item__root",
                clickable = true,
                children = listOf(
                    node("daily_title", text = "DailyNotes", id = pkg + "opoc_filesystem_item__title"),
                ),
            ),
            node(
                "work",
                id = pkg + "opoc_filesystem_item__root",
                clickable = true,
                children = listOf(
                    node("work_title", text = "WorkProjects", id = pkg + "opoc_filesystem_item__title"),
                ),
            ),
            node("ok", text = "SELECT THIS FOLDER", id = pkg + "ui__filesystem_dialog__button_ok"),
            node("cancel", text = "CANCEL", id = pkg + "ui__filesystem_dialog__button_cancel"),
        )
        val into = decide(policy, parent, 5) as Decision.Act
        assertEquals("work", into.action.ref)

        val destPicker = screen(
            node("title", text = "Move"),
            node("path", text = "/storage/emulated/0/Documents/markor/WorkProjects"),
            node("up", text = "..", id = pkg + "opoc_filesystem_item__title"),
            node(
                "ok",
                text = "SELECT THIS FOLDER",
                id = pkg + "ui__filesystem_dialog__button_ok",
                clickable = true,
            ),
            node("cancel", text = "CANCEL", id = pkg + "ui__filesystem_dialog__button_cancel"),
        )
        val confirm = decide(policy, destPicker, 6) as Decision.Act
        assertEquals("ui.tap", confirm.action.kind)
        assertEquals("ok", confirm.action.ref)

        val moved = screen(
            node("title", text = "> DailyNotes"),
            node("list", id = pkg + "ui__filesystem_dialog__list"),
            node("fab", id = pkg + "fab_add_new_item"),
        )
        val done = decide(policy, moved, 7)
        assertTrue(done is Decision.Say)
    }

    @Test
    fun `sort dialog checked landmarks choose the Date plus Reverse order state`() {
        fun checked(ref: String, text: String, isChecked: Boolean) = ObservationNode(
            ref = ref,
            type = "android.widget.CheckedTextView",
            text = text,
            checked = isChecked,
        )
        val root = ObservationNode(
            ref = "root",
            type = "root",
            children = listOf(
                ObservationNode(ref = "title", text = "Sort by"),
                checked("name", "Name", false),
                checked("date", "Date", true),
                checked("folder", "Folder first", true),
                checked("reverse", "Reverse order", true),
            ),
        )
        val nodes = ScreenMatcher.flatten(root)
        assertEquals("s_sort_r_date", ScreenMatcher.identify(app.graph, nodes, emptyMap()))
    }

    @Test
    fun `delete note asks approval before confirming`() {
        val policy = AnchorDecisionPolicy(deleteNote, listOf(app))
        val select = decide(policy, home(row("film", "film.md")), 0) as Decision.Act
        assertEquals("ui.longPress", select.action.kind)
        assertEquals("film", select.action.ref)

        val selection = screen(
            button("rename", "Rename", pkg + "action_rename_selected_item"),
            button("delete", "Delete", pkg + "action_delete_selected_items"),
            button("info", "Details", pkg + "action_info_selected_item"),
            button("fav", "Favourite", pkg + "action_favourite"),
            button("more", "More options"),
        )
        val delete = decide(policy, selection, 1) as Decision.Act
        assertEquals("ui.tap", delete.action.kind)
        assertEquals("delete", delete.action.ref)

        val confirm = screen(
            node("title", text = "Confirm Delete"),
            node(
                "message",
                text = "Do you really want to delete this Document?\n\n\nfilm.md",
                id = "android:id/message",
            ),
            button("cancel", "CANCEL", "android:id/button2").copy(text = "CANCEL"),
            button("ok", "OK", "android:id/button1").copy(text = "OK"),
        )
        val ask = decide(policy, confirm, 2)
        assertTrue(ask is Decision.Ask)
        ask as Decision.Ask
        assertTrue(ask.needsApproval)
        assertTrue(ask.answer.contains("Confirm Delete"))
    }
}
