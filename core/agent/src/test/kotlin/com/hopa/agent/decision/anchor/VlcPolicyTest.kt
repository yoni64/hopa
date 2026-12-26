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

/** VLC playlist creation from a named file on the shipped graph. */
class VlcPolicyTest {
    private val app = AnchorCatalog.load(listOf("vlc")).single()
    private val goal = "Create a playlist titled \"Adventure Essentials\" with file   clip_12_HD_final.mp4"
    private val addGoal = "Add file clip_12_HD_final.mp4 to the playlist titled \"Road Trip\""
    private val playlist = "Adventure Essentials"
    private val existingPlaylist = "Road Trip"
    private val file = "clip_12_HD_final.mp4"
    private val fileBase = "clip_12_HD_final"
    private val pkg = "org.videolan.vlc"

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2400),
        app = pkg,
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun node(
        ref: String,
        text: String = "",
        id: String = "",
        type: String = "android.widget.TextView",
        desc: String = "",
        clickable: Boolean = false,
        focused: Boolean = false,
        bounds: List<Int>? = null,
        children: List<ObservationNode> = emptyList(),
    ) = ObservationNode(
        ref = ref,
        type = type,
        text = text,
        description = desc,
        id = when {
            id.isBlank() -> ""
            id.startsWith("android:") -> id
            else -> "$pkg:id/$id"
        },
        bounds = bounds,
        clickable = clickable,
        focused = focused,
        children = children,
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

    private fun act(decision: Decision): Decision.Act {
        assertTrue(decision is Decision.Act, "expected an action, got $decision")
        return decision as Decision.Act
    }

    private fun tabs(): List<ObservationNode> = listOf(
        node("nav_video", type = "android.widget.FrameLayout", id = "nav_video", desc = "Video", clickable = true),
        node("nav_audio", type = "android.widget.FrameLayout", id = "nav_audio", desc = "Audio", clickable = true),
        node(
            "nav_browse",
            type = "android.widget.FrameLayout",
            id = "nav_directories",
            desc = "Browse",
            clickable = true,
        ),
        node(
            "nav_playlists",
            type = "android.widget.FrameLayout",
            id = "nav_playlists",
            desc = "Playlists",
            clickable = true,
        ),
        node("nav_more", type = "android.widget.FrameLayout", id = "nav_more", desc = "More", clickable = true),
    )

    private fun home() = screen(
        node("title", text = "VLC", id = "toolbar_vlc_title"),
        *tabs().toTypedArray(),
    )

    private fun browseRoot() = screen(
        node("title", text = "VLC", id = "toolbar_vlc_title"),
        node("fav", type = "android.view.View", id = "fav_browser_entry"),
        node("local", type = "android.view.View", id = "local_browser_entry"),
        node("network", type = "android.view.View", id = "network_browser_entry"),
        node("head_fav", text = "Favorites", id = "title"),
        node("head_storages", text = "Storages", id = "title"),
        node(
            "download_card",
            type = "androidx.cardview.widget.CardView",
            id = "browser_container",
            clickable = true,
            children = listOf(node("download_title", text = "Download", id = "title")),
        ),
        *tabs().toTypedArray(),
    )

    private fun download() = screen(
        node("navigate_up", type = "android.widget.ImageButton", desc = "Navigate up", clickable = true),
        node("folder_title", text = "Download"),
        node("ariane", type = "android.view.View", id = "ariane"),
        node("folder_list", type = "android.view.View", id = "browser_container"),
        node("fab", type = "android.widget.ImageButton", id = "fab", desc = "Play", clickable = true),
        node("favorite", type = "android.widget.Button", id = "ml_menu_save"),
        node(
            "file_row",
            type = "android.view.ViewGroup",
            id = "browser_container",
            clickable = true,
            children = listOf(
                node("file_title", text = file, id = "title"),
                node("file_duration", text = "0:24", id = "text"),
            ),
        ),
    )

    private fun fileSelected() = screen(
        *download().tree.children.drop(2).toTypedArray(),
        node(
            "action_done",
            type = "android.widget.ImageButton",
            id = "action_mode_close_button",
            desc = "Done",
            clickable = true,
        ),
        node(
            "action_add",
            type = "android.widget.Button",
            id = "action_mode_file_add_playlist",
            desc = "Add to playlist",
            clickable = true,
        ),
        node("action_title", text = "1 selected", id = "action_bar_title"),
    )

    private fun addDialog(name: String = "Playlist name", focused: Boolean = true, withSelected: Boolean = false) =
        screen(
            node("create_title", text = "Create new playlist", id = "textView9"),
            node(
                "name_field",
                type = "android.widget.EditText",
                text = name,
                clickable = true,
                focused = focused,
            ),
            node(
                "create",
                type = "android.widget.Button",
                text = "CREATE",
                id = "dialog_playlist_create",
                clickable = true,
            ),
            node("existing", text = "Add to existing playlist", id = "selected_playlist_count"),
            node("media", text = "1 media", id = "medias"),
            node("list", type = "androidx.recyclerview.widget.RecyclerView", id = "dialog_list_container"),
            if (withSelected) {
                node("selected", type = "android.widget.ImageView", id = "selected_check")
            } else {
                node("empty", text = "No playlist found.", id = "android:id/empty")
            },
            node("new_row", text = playlist, id = "textView16"),
            node("new_subtitle", text = "0 media", id = "subtitle"),
            node("save", type = "android.widget.Button", text = "SAVE", id = "dialog_playlist_save", clickable = true),
        )

    private fun playlistCreated() = screen(
        node("playlists", type = "androidx.recyclerview.widget.RecyclerView", id = "playlist_list"),
        node(
            "tile",
            type = "android.view.ViewGroup",
            id = "container",
            desc = "Playlist: $playlist, 1 track",
            clickable = true,
            children = listOf(
                node("tile_title", text = playlist, id = "title"),
                node("tile_subtitle", text = "1 tracks · 0:24", id = "subtitle"),
                node(
                    "tile_more",
                    type = "android.widget.ImageView",
                    id = "item_more",
                    desc = "More Actions",
                    clickable = true,
                ),
            ),
        ),
        *tabs().toTypedArray(),
    )

    private fun addDialogExistingUnselected() = screen(
        node("create_title", text = "Create new playlist", id = "textView9"),
        node(
            "name_field",
            type = "android.widget.EditText",
            text = "Playlist name",
            clickable = true,
            focused = true,
        ),
        node(
            "create",
            type = "android.widget.Button",
            text = "CREATE",
            id = "dialog_playlist_create",
            clickable = true,
        ),
        node("existing", text = "Add to existing playlist", id = "selected_playlist_count"),
        node("media", text = "1 media", id = "medias"),
        node("list", type = "androidx.recyclerview.widget.RecyclerView", id = "dialog_list_container"),
        node(
            "existing_row",
            type = "android.view.ViewGroup",
            clickable = true,
            children = listOf(
                node("existing_title", text = existingPlaylist, id = "textView16"),
                node("existing_subtitle", text = "1 media", id = "subtitle"),
            ),
        ),
        node("save", type = "android.widget.Button", text = "SAVE", id = "dialog_playlist_save", clickable = true),
    )

    private fun existingSelectedDialog() = screen(
        node("create_title", text = "Create new playlist", id = "textView9"),
        node(
            "name_field",
            type = "android.widget.EditText",
            text = "Playlist name",
            clickable = true,
            focused = true,
        ),
        node(
            "create",
            type = "android.widget.Button",
            text = "CREATE",
            id = "dialog_playlist_create",
            clickable = true,
        ),
        node("selected_count", text = "1 selected", id = "selected_playlist_count"),
        node("media", text = "1 media", id = "medias"),
        node("list", type = "androidx.recyclerview.widget.RecyclerView", id = "dialog_list_container"),
        node(
            "existing_row",
            type = "android.view.ViewGroup",
            clickable = true,
            children = listOf(
                node("existing_title", text = existingPlaylist, id = "textView16"),
                node("existing_subtitle", text = "1 media", id = "subtitle"),
            ),
        ),
        node("selected", type = "android.widget.ImageView", id = "selected_check"),
        node("save", type = "android.widget.Button", text = "SAVE", id = "dialog_playlist_save", clickable = true),
    )

    private fun playlistGrid(name: String, tracks: Int) = screen(
        node("playlists", type = "androidx.recyclerview.widget.RecyclerView", id = "playlist_list"),
        node(
            "tile",
            type = "android.view.ViewGroup",
            id = "container",
            desc = "Playlist: $name, ${if (tracks == 1) "1 track" else "$tracks tracks"}",
            clickable = true,
            children = listOf(
                node("tile_title", text = name, id = "title"),
                node(
                    "tile_subtitle",
                    text = if (tracks == 1) "1 tracks · 0:24" else "$tracks tracks · 0:48",
                    id = "subtitle",
                ),
                node(
                    "tile_more",
                    type = "android.widget.ImageView",
                    id = "item_more",
                    desc = "More Actions",
                    clickable = true,
                ),
            ),
        ),
        *tabs().toTypedArray(),
    )

    private fun playlistDetail(name: String, base: String) = screen(
        node("header", text = name, id = "header_list_title", desc = "Album: $name"),
        node("duration", text = "24s ", id = "duration", desc = "Duration: 24 seconds"),
        node("play", type = "android.widget.Button", text = "PLAY", id = "play_btn", clickable = true),
        node(
            "add",
            type = "android.widget.ImageView",
            id = "btn_add_playlist",
            desc = "Add to playlist",
            clickable = true,
        ),
        node("songs", type = "androidx.recyclerview.widget.RecyclerView", id = "songs"),
        node(
            "row",
            type = "android.view.ViewGroup",
            desc = "Video: $base, Duration: 24 seconds",
            clickable = true,
            children = listOf(
                node("row_title", text = base, id = "title"),
                node("row_subtitle", text = "0:24", id = "subtitle"),
            ),
        ),
    )

    @Test
    fun `supplied prompt parses with normalized whitespace and exact values`() {
        val parsed = MissionParser.parse(app, goal)
        assertEquals("OK", parsed.status, parsed.reason)
        assertEquals("create_playlist", parsed.kind)
        assertEquals(mapOf("playlist" to playlist, "file" to file), parsed.variables)
        val parsedAdd = MissionParser.parse(app, addGoal)
        assertEquals("OK", parsedAdd.status, parsedAdd.reason)
        assertEquals("add_to_playlist", parsedAdd.kind)
        assertEquals(
            mapOf(
                "playlist" to existingPlaylist,
                "file" to file,
                "filebase" to fileBase,
            ),
            parsedAdd.variables,
        )
        assertEquals(
            "NEEDS_MODEL",
            MissionParser.parse(app, "Play $file on VLC").status,
        )
    }

    @Test
    fun `create playlist selects the file, creates and saves the playlist, and finishes on the grid tile`() {
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        val browse = act(decide(goal, home(), policy, 0))
        assertEquals("ui.tap", browse.action.kind)
        assertEquals("nav_browse", browse.action.ref)

        val download = act(decide(goal, browseRoot(), policy, 1))
        assertEquals("ui.tap", download.action.kind)
        assertEquals("download_card", download.action.ref)

        val select = act(decide(goal, download(), policy, 2))
        assertEquals("ui.longPress", select.action.kind)
        assertEquals("file_row", select.action.ref)

        val add = act(decide(goal, fileSelected(), policy, 3))
        assertEquals("ui.tap", add.action.kind)
        assertEquals("action_add", add.action.ref)

        val typeName = act(decide(goal, addDialog(), policy, 4))
        assertEquals("ui.type", typeName.action.kind)
        assertEquals(playlist, typeName.action.text)
        assertEquals("name_field", typeName.action.ref)

        val create = act(decide(goal, addDialog(playlist, focused = true), policy, 5))
        assertEquals("ui.tap", create.action.kind)
        assertEquals("create", create.action.ref)

        val save = act(decide(goal, addDialog("Playlist name", focused = true, withSelected = true), policy, 6))
        assertEquals("ui.tap", save.action.kind)
        assertEquals("save", save.action.ref)

        val up = act(decide(goal, download(), policy, 7))
        assertEquals("ui.tap", up.action.kind)
        assertEquals("navigate_up", up.action.ref)

        val playlists = act(decide(goal, browseRoot(), policy, 8))
        assertEquals("ui.tap", playlists.action.kind)
        assertEquals("nav_playlists", playlists.action.ref)

        val done = decide(goal, playlistCreated(), policy, 9)
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `add to existing playlist selects the row, saves, opens the playlist and finishes on the video row`() {
        val policy = AnchorDecisionPolicy(addGoal, listOf(app))
        assertEquals("nav_browse", act(decide(addGoal, home(), policy, 0)).action.ref)
        assertEquals("download_card", act(decide(addGoal, browseRoot(), policy, 1)).action.ref)
        val select = act(decide(addGoal, download(), policy, 2))
        assertEquals("ui.longPress", select.action.kind)
        assertEquals("file_row", select.action.ref)
        assertEquals("action_add", act(decide(addGoal, fileSelected(), policy, 3)).action.ref)

        val chooseExisting = act(decide(addGoal, addDialogExistingUnselected(), policy, 4))
        assertEquals("ui.tap", chooseExisting.action.kind)
        assertEquals("existing_row", chooseExisting.action.ref)

        val save = act(decide(addGoal, existingSelectedDialog(), policy, 5))
        assertEquals("ui.tap", save.action.kind)
        assertEquals("save", save.action.ref)

        assertEquals("navigate_up", act(decide(addGoal, download(), policy, 6)).action.ref)
        assertEquals("nav_playlists", act(decide(addGoal, browseRoot(), policy, 7)).action.ref)

        val openTile = act(decide(addGoal, playlistGrid(existingPlaylist, 2), policy, 8))
        assertEquals("ui.tap", openTile.action.kind)
        assertEquals("tile", openTile.action.ref)

        val done = decide(addGoal, playlistDetail(existingPlaylist, fileBase), policy, 9)
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `add mission opens Browse from a restored Playlists grid regardless of tile track count`() {
        val twoTracks = AnchorDecisionPolicy(addGoal, listOf(app))
        val fromGrid = act(decide(addGoal, playlistGrid(existingPlaylist, 2), twoTracks, 0))
        assertEquals("ui.tap", fromGrid.action.kind)
        assertEquals("nav_browse", fromGrid.action.ref)

        val oneTrack = AnchorDecisionPolicy(addGoal, listOf(app))
        val fromCreated = act(decide(addGoal, playlistGrid(existingPlaylist, 1), oneTrack, 0))
        assertEquals("ui.tap", fromCreated.action.kind)
        assertEquals("nav_browse", fromCreated.action.ref)
    }

    @Test
    fun `restored Download folder starts the flow directly and an unseen prompt abstains`() {
        val policy = AnchorDecisionPolicy(goal, listOf(app))
        val select = act(decide(goal, download(), policy, 0))
        assertEquals("ui.longPress", select.action.kind)
        assertEquals("file_row", select.action.ref)

        val otherGoal = "Play $file on VLC"
        val other = AnchorDecisionPolicy(otherGoal, listOf(app))
        assertEquals(Decision.NoPath, decide(otherGoal, home(), other, 0))
    }
}
