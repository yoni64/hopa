package com.hopa.agent.decision.anchor

import com.hopa.agent.decision.Decision
import com.hopa.agent.decision.DecisionInput
import com.hopa.contracts.turn.TurnContext
import com.hopa.contracts.wire.Observation
import com.hopa.contracts.wire.ObservationNode
import com.hopa.contracts.wire.ScreenSize
import com.hopa.decision.anchor.AnchorCatalog
import com.hopa.decision.anchor.MissionParser
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Tasks.org due-date, priority and completed missions on the shipped graph. */
class TasksPolicyTest {
    private val app = AnchorCatalog.load(listOf("tasks")).single()

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2400),
        app = "org.tasks",
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun node(
        ref: String,
        text: String = "",
        desc: String = "",
        id: String = "",
        type: String = "android.widget.TextView",
        clickable: Boolean = false,
        focused: Boolean = false,
        bounds: List<Int>? = null,
    ) = ObservationNode(
        ref = ref,
        type = type,
        text = text,
        description = desc,
        id = if (id.isBlank()) "" else "org.tasks:id/$id",
        bounds = bounds,
        clickable = clickable,
        focused = focused,
    )

    private fun decide(
        goal: String,
        observation: Observation,
        policy: AnchorDecisionPolicy = AnchorDecisionPolicy(goal, listOf(app)),
        step: Int = 0,
    ): Decision {
        var current = step
        while (true) {
            val decision = runBlocking {
                policy.decide(
                    DecisionInput(context = TurnContext(goal = goal), observation = observation, step = current),
                ).decision
            }
            if (decision is Decision.Act && decision.action.kind == "ui.observe") {
                current++
                continue
            }
            return decision
        }
    }

    private fun list(title: String, vararg ids: String = arrayOf("recycler_view")) = screen(
        node("title", text = title),
        node("scroll", id = "recycler_view", clickable = true),
        *ids.filter { it != "recycler_view" }.map { node(it, id = it) }.toTypedArray(),
        node("nav", type = "android.widget.ImageButton", clickable = true, bounds = listOf(11, 2050, 165, 2270)),
    )

    private fun myTasks() = list("My Tasks", "fab")

    private fun highList() = list("HOPA High priority")

    private fun completedList() = screen(
        node("title", text = "HOPA Completed"),
        node("scroll", id = "recycler_view", clickable = true),
        node("completed_header", text = "Completed", clickable = true),
        node("row_title", id = "title"),
    )

    private fun completedCollapsed() = screen(
        node("title", text = "HOPA Completed"),
        node("scroll", id = "recycler_view", clickable = true),
        node("completed_header", text = "Completed", clickable = true),
    )

    private fun otherList() = list("Recently modified", "fab")

    private fun drawer() = screen(
        node("drawer", id = "navigation_drawer"),
        node("close", desc = "Close navigation menu", clickable = true),
        node("my_tasks_row", text = "My Tasks", clickable = true),
        node("filters", text = "Filters"),
        node("new_filter", desc = "Create new filter", clickable = true),
        node("today", text = "Today", clickable = true),
        node("recent", text = "Recently modified", clickable = true),
    )

    private fun newFilterDialog() = screen(
        node("list", id = "select_dialog_listview"),
        node("custom", text = "Custom…", clickable = true),
        node("overdue", text = "Overdue", clickable = true),
        node("today", text = "Today only", clickable = true),
        node("tomorrow", text = "Tomorrow", clickable = true),
        node("high", text = "High priority", clickable = true),
        node("medium", text = "Medium priority", clickable = true),
    )

    private fun editor(criteria: List<String>, name: String = "") = screen(
        node("scroll", type = "android.widget.ScrollView"),
        node("display_label", text = "Display name"),
        node(
            "name",
            text = name,
            type = "android.widget.EditText",
            clickable = true,
            focused = name.isNotBlank(),
            bounds = listOf(44, 354, 1036, 479),
        ),
        node("criteria_label", text = "Filter criteria"),
        *criteria.map { node("criterion_$it", text = it) }.toTypedArray(),
        node("save", desc = "Save", clickable = true),
        node("title", text = "Create new filter"),
        node("add", text = "Add Criteria", clickable = true),
    )

    private fun criteriaMenu() = screen(
        node("tag", text = "Tag…", clickable = true),
        node("start", text = "Start by…", clickable = true),
        node("due", text = "Due By…", clickable = true),
        node("priority", text = "Priority…", clickable = true),
        node("title", text = "Title contains…", clickable = true),
        node("complete", text = "Complete", clickable = true),
        node("not_started", text = "Not started", clickable = true),
    )

    private fun tapPoint(decision: Decision, x: Int, y: Int) {
        assertTrue(decision is Decision.Act, "expected an act, got $decision")
        decision as Decision.Act
        assertEquals("ui.tap", decision.action.kind)
        assertEquals(x, decision.action.x)
        assertEquals(y, decision.action.y)
    }

    private fun tapRef(decision: Decision, ref: String) {
        assertTrue(decision is Decision.Act, "expected an act, got $decision")
        decision as Decision.Act
        assertEquals("ui.tap", decision.action.kind)
        assertEquals(ref, decision.action.ref)
    }

    private fun type(decision: Decision, text: String) {
        assertTrue(decision is Decision.Act, "expected an act, got $decision")
        decision as Decision.Act
        assertEquals("ui.type", decision.action.kind)
        assertEquals(text, decision.action.text)
    }

    @Test
    fun `all supplied Tasks prompts parse with their mission kinds and dates`() {
        val cases = mapOf(
            "Show tasks due to December 30 2026" to ("tasks_due_on_date" to "December 30 2026"),
            "Show tasks do I have due December 30 2026" to ("tasks_due_on_date" to "December 30 2026"),
            "Show high priority tasks" to ("high_priority_tasks" to ""),
            "Show tasks with high priority that due to January 18 2027" to
                ("high_priority_tasks_due_on_date" to "January 18 2027"),
            "Show tasks with high priority that are due to January 18 2027" to
                ("high_priority_tasks_due_on_date" to "January 18 2027"),
            "Show completed tasks for December 30 2026" to ("completed_tasks_for_date" to "December 30 2026"),
            "Show incomplete tasks by December 30 2026" to ("incomplete_tasks_by_date" to "December 30 2026"),
        )
        for ((goal, expected) in cases) {
            val parsed = MissionParser.parse(app, goal)
            assertEquals("OK", parsed.status, goal)
            assertEquals(expected.first, parsed.kind, goal)
            if (expected.second.isNotEmpty()) {
                assertEquals(expected.second, parsed.variables["date"], goal)
            }
        }
        assertEquals("NEEDS_MODEL", MissionParser.parse(app, "Delete all tasks").status)
    }

    @Test
    fun `due and incomplete prompts show My Tasks, including from another list`() {
        val dueGoal = "Show tasks due to December 30 2026"
        val dueDone = decide(dueGoal, myTasks(), AnchorDecisionPolicy(dueGoal, listOf(app)), 0)
        assertTrue(dueDone is Decision.Say, "expected finish, got $dueDone")
        assertTrue((dueDone as Decision.Say).answer.startsWith("Done:"))

        val fromListGoal = "Show tasks do I have due December 30 2026"
        val fromList = AnchorDecisionPolicy(fromListGoal, listOf(app))
        tapPoint(decide(fromListGoal, otherList(), fromList, 0), 88, 2160)
        tapRef(decide(fromListGoal, drawer(), fromList, 1), "my_tasks_row")
        val fromListDone = decide(fromListGoal, myTasks(), fromList, 2)
        assertTrue(fromListDone is Decision.Say, "expected finish, got $fromListDone")

        val incompleteGoal = "Show incomplete tasks by December 30 2026"
        val incomplete = AnchorDecisionPolicy(incompleteGoal, listOf(app))
        tapPoint(decide(incompleteGoal, highList(), incomplete, 0), 88, 2160)
        tapRef(decide(incompleteGoal, drawer(), incomplete, 1), "my_tasks_row")
        val incompleteDone = decide(incompleteGoal, myTasks(), incomplete, 2)
        assertTrue(incompleteDone is Decision.Say, "expected finish, got $incompleteDone")
    }

    @Test
    fun `high priority prompt creates and opens the High priority filter`() {
        val goal = "Show high priority tasks"
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        tapPoint(decide(goal, myTasks(), policy, 0), 88, 2160)
        tapRef(decide(goal, drawer(), policy, 1), "new_filter")
        tapRef(decide(goal, newFilterDialog(), policy, 2), "high")
        type(decide(goal, editor(listOf("My Tasks", "Priority at least !!!")), policy, 3), "HOPA High priority")
        tapRef(
            decide(goal, editor(listOf("My Tasks", "Priority at least !!!"), name = "HOPA High priority"), policy, 4),
            "save",
        )
        val done = decide(goal, highList(), policy, 5)
        assertTrue(done is Decision.Say, "expected finish, got $done")
    }

    @Test
    fun `high priority due-on-date prompt uses the same High priority filter and accepts an already shown list`() {
        val goal = "Show tasks with high priority that are due to January 18 2027"
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        tapPoint(decide(goal, myTasks(), policy, 0), 88, 2160)
        tapRef(decide(goal, drawer(), policy, 1), "new_filter")
        tapRef(decide(goal, newFilterDialog(), policy, 2), "high")
        type(decide(goal, editor(listOf("My Tasks", "Priority at least !!!")), policy, 3), "HOPA High priority")
        tapRef(
            decide(goal, editor(listOf("My Tasks", "Priority at least !!!"), name = "HOPA High priority"), policy, 4),
            "save",
        )
        val done = decide(goal, highList(), policy, 5)
        assertTrue(done is Decision.Say, "expected finish, got $done")

        val alreadyShown = decide(goal, highList(), AnchorDecisionPolicy(goal, listOf(app)), 0)
        assertTrue(alreadyShown is Decision.Say, "expected finish, got $alreadyShown")
    }

    @Test
    fun `completed prompt creates the Complete filter and expands its Completed section`() {
        val goal = "Show completed tasks for December 30 2026"
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        tapPoint(decide(goal, myTasks(), policy, 0), 88, 2160)
        tapRef(decide(goal, drawer(), policy, 1), "new_filter")
        tapRef(decide(goal, newFilterDialog(), policy, 2), "custom")
        tapRef(decide(goal, editor(listOf("My Tasks")), policy, 3), "add")
        tapRef(decide(goal, criteriaMenu(), policy, 4), "complete")
        type(decide(goal, editor(listOf("My Tasks", "Complete")), policy, 5), "HOPA Completed")
        tapRef(decide(goal, editor(listOf("My Tasks", "Complete"), name = "HOPA Completed"), policy, 6), "save")
        tapRef(decide(goal, completedCollapsed(), policy, 7), "completed_header")
        val done = decide(goal, completedList(), policy, 8)
        assertTrue(done is Decision.Say, "expected finish, got $done")
    }
}
