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

/** Retro Music playlist creation, playing-queue and parameterized-duration playlist missions on the shipped graph. */
class RetroMusicPolicyTest {
    private val app = AnchorCatalog.load(listOf("retro_music")).single()
    private val createGoal = "Create a playlist in Retro Music titled \"Morning Vibes Playlist\" " +
        "with the following songs, in order: My Heart is Yours, Endless Summer, Whispering Wind"
    private val createOneGoal = "Create a playlist in Retro Music titled \"Morning Vibes Playlist\" " +
        "with the following songs, in order: My Heart is Yours"
    private val queueGoal = "Add the following songs, in order, My Heart is Yours, Endless Summer, " +
        "Whispering Wind to my playing queue."
    private val queueOneGoal = "Add the following songs, in order, My Heart is Yours to my playing queue."
    private val durationGoal = "Create a playlist in Retro Music titled \"Morning Vibes Playlist\" " +
        "with a duration between 45 and 50 minutes using the provided songs."

    private fun screen(vararg children: ObservationNode) = Observation(
        id = "obs",
        timestamp = 0,
        screenSize = ScreenSize(1080, 2400),
        app = "code.name.monkey.retromusic",
        tree = ObservationNode(ref = "root", type = "root", children = children.toList()),
    )

    private fun node(
        ref: String,
        text: String = "",
        id: String = "",
        type: String = "android.widget.TextView",
        desc: String = "",
        clickable: Boolean = false,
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
            else -> "code.name.monkey.retromusic:id/$id"
        },
        bounds = bounds,
        clickable = clickable,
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

    private fun hiddenPlayer(): List<ObservationNode> = listOf(
        node("hp_play", id = "playPauseButton", bounds = listOf(463, 4255, 617, 2400), clickable = true),
        node("hp_queue", id = "now_playing", bounds = listOf(837, 4516, 969, 2400), clickable = true),
        node("hp_slider", type = "android.widget.SeekBar", id = "progressSlider"),
        node("hp_time", text = "00:04", id = "songCurrentProgress"),
        node(
            "hp_mini",
            type = "android.widget.LinearLayout",
            id = "miniPlayerFragment",
            clickable = true,
            children = listOf(
                node("hp_mini_title", text = "Old Song • Artist", id = "miniPlayerTitle"),
                node("hp_mini_play", id = "miniPlayerPlayPauseButton", clickable = true),
            ),
        ),
        node("hp_more", desc = "More options", bounds = listOf(969, 4516, 1080, 2400), clickable = true),
    )

    private fun tabs(): List<ObservationNode> = listOf(
        node("tab_home", desc = "For you", id = "action_home", clickable = true),
        node("tab_songs", desc = "Songs", id = "action_song", clickable = true),
        node("tab_albums", desc = "Albums", id = "action_album", clickable = true),
        node("tab_artists", desc = "Artists", id = "action_artist", clickable = true),
        node("tab_playlists", desc = "Playlists", id = "action_playlist", clickable = true),
    )

    private fun songRow(ref: String, title: String, artist: String, withMenu: Boolean = true) = node(
        ref,
        type = "android.view.ViewGroup",
        clickable = true,
        children = listOfNotNull(
            node("${ref}_title", text = title, id = "title"),
            node("${ref}_artist", text = artist, id = "text"),
            if (withMenu) node("${ref}_menu", id = "menu", clickable = true) else null,
        ),
    )

    private fun songsTop() = screen(
        node("title", text = "Songs"),
        node("nav", type = "android.widget.ImageButton", desc = "Navigate up", clickable = true),
        node("more", desc = "More options", bounds = listOf(969, 113, 1080, 245), clickable = true),
        node("more_hidden", desc = "More options", bounds = listOf(969, 0, 1080, 69), clickable = true),
        node("list", type = "android.widget.GridView", id = "recycler_view", clickable = false),
        songRow("r0", "0405 (2).MP3", "<unknown>"),
        songRow("r1", "Beyond the Horizon", "Emma"),
        songRow("r2", "Bright Lights", "Emil"),
        songRow("r3", "Chasing Shadows", "Santiago"),
        songRow("r4", "City of Stars", "Emma"),
        songRow("r5", "Distant Memories", "Jose"),
        songRow("r6", "Dreamer's Awake", "Freya"),
        songRow("r7", "Echoes of Silence", "Mia"),
        songRow("r8", "Endless Summer", "Fatima"),
        *tabs().toTypedArray(),
        *hiddenPlayer().toTypedArray(),
    )

    private fun songsBand2() = screen(
        node("title", text = "Songs"),
        node("nav", type = "android.widget.ImageButton", desc = "Navigate up", clickable = true),
        node("list", type = "android.widget.GridView", id = "recycler_view"),
        songRow("r8", "Endless Summer", "Fatima"),
        songRow("r9", "Eternal Flame", "Juan"),
        songRow("r10", "Falling Feathers", "Laura"),
        songRow("r11", "Forever Young", "Valentina"),
        songRow("r12", "Golden Days", "Miguel"),
        *tabs().toTypedArray(),
        *hiddenPlayer().toTypedArray(),
    )

    private fun searchIdle() = screen(
        node("search", type = "android.widget.EditText", desc = "Search", id = "searchView", clickable = true),
        node("empty", text = "No results", id = "android:id/empty"),
        *tabs().toTypedArray(),
        *hiddenPlayer().toTypedArray(),
    )

    private fun searchResult(song: String) = screen(
        node("search", type = "android.widget.EditText", text = song, id = "searchView", clickable = true),
        songRow("result", song, "Music"),
        node("tab_playlists_search", desc = "Playlists", id = "action_playlist", clickable = true),
        *hiddenPlayer().toTypedArray(),
    )

    private fun menuOverlay(song: String) = screen(
        *searchResult(song).tree.children.toTypedArray(),
        node("m_play_next", text = "Play next", id = "title"),
        node("m_queue", text = "Add to playing queue", id = "title"),
        node("m_playlist", text = "Add to playlist", id = "title"),
    )

    private fun pickDialog(song: String, playlist: String? = null) = screen(
        *searchResult(song).tree.children.toTypedArray(),
        node("dialog_title", text = "Add to playlist", id = "alertTitle"),
        node("new_row", text = "New playlist", id = "android:id/text1", clickable = true),
        if (playlist != null) {
            node("playlist_row", text = playlist, id = "android:id/text1", clickable = true)
        } else {
            node("my_list_row", text = "My List", id = "android:id/text1", clickable = true)
        },
        node("cancel", text = "Cancel", id = "android:id/button2", clickable = true),
    )

    private fun newNameDialog(name: String) = screen(
        node("dialog_title", text = "New playlist", id = "alertTitle"),
        node(
            "name",
            type = "android.widget.EditText",
            text = name,
            desc = if (name.isBlank()) "Playlist name" else "Search",
            id = "actionNewPlaylist",
            clickable = true,
        ),
        node("cancel", text = "Cancel", id = "android:id/button2", clickable = true),
        node("create", text = "Create", id = "android:id/button1", clickable = true),
    )

    private fun playlistsGrid(target: String? = null, targetSubtitle: String = "3 Songs  •  11:59"): Observation {
        val children = mutableListOf(
            node("title", text = "Playlists"),
            node("list", type = "android.widget.GridView", id = "recycler_view"),
            node(
                "tile_my",
                type = "android.view.ViewGroup",
                clickable = true,
                children = listOf(
                    node("tile_my_title", text = "My List", id = "title"),
                    node("tile_my_text", text = "0 Songs  •  00:00", id = "text"),
                    node("tile_my_menu", id = "menu", clickable = true),
                ),
            ),
        )
        if (target != null) {
            children += node(
                "tile_new",
                type = "android.view.ViewGroup",
                clickable = true,
                children = listOf(
                    node("tile_new_title", text = target, id = "title"),
                    node("tile_new_text", text = targetSubtitle, id = "text"),
                    node("tile_new_menu", id = "menu", clickable = true),
                ),
            )
        }
        children += tabs()
        children += hiddenPlayer()
        return screen(*children.toTypedArray())
    }

    private fun playlistDetail(title: String, subtitle: String, songs: List<String>) = screen(
        node("appbar", type = "android.widget.FrameLayout", id = "collapsingAppBarLayout"),
        node("header_title", text = title, id = "title"),
        node("subtitle", text = subtitle, id = "subtitle"),
        node("play", id = "play_button", clickable = true),
        node("shuffle", id = "shuffle_button", clickable = true),
        node("search", type = "android.widget.EditText", text = "Search", id = "playlistSearchView"),
        *songs.mapIndexed { index, song ->
            songRow("ps$index", song, "Artist")
        }.toTypedArray(),
        *hiddenPlayer().toTypedArray(),
    )

    private fun nowPlaying(): Observation {
        val collapsedMini = setOf("hp_mini", "hp_more")
        val underlying = songsTop().tree.children.filter { it.ref !in collapsedMini }
        val player = listOf(
            node("np_play", id = "playPauseButton", clickable = true),
            node("np_queue", desc = "Now playing queue", id = "now_playing", clickable = true),
            node("np_slider", type = "android.widget.SeekBar", id = "progressSlider"),
            node("np_time", text = "00:00", id = "songCurrentProgress"),
            node("np_repeat", id = "repeatButton", clickable = true),
        )
        return screen(*(underlying + player).toTypedArray())
    }

    private fun queueDone(songs: List<String>) = screen(
        node("q_title", text = "Now playing queue"),
        node("q_subtitle", text = "Up next  •  07:28"),
        node("q_list", type = "androidx.recyclerview.widget.RecyclerView", id = "recyclerView"),
        *songs.mapIndexed { index, song -> songRow("q$index", song, "Artist") }.toTypedArray(),
        node("q_clear", text = "Clear queue", id = "clearQueue", clickable = true),
        *hiddenPlayer().toTypedArray(),
    )

    private fun selection(n: Int, scrolled: Boolean = false): Observation {
        val children = mutableListOf(
            node("count", text = "$n selected", id = "down"),
            node("done", desc = "Done", id = "action_mode_close_button", clickable = true),
            node("sel_queue", desc = "Add to playing queue", id = "action_add_to_current_playing", clickable = true),
            node("sel_more", desc = "More options", bounds = listOf(969, 113, 1080, 245), clickable = true),
            node("sel_more_hidden", desc = "More options", bounds = listOf(969, 0, 1080, 69), clickable = true),
            node("list", type = "android.widget.GridView", id = "recycler_view"),
            songRow("s_bright", "Bright Lights", "Emil", withMenu = false),
            songRow("s_chasing", "Chasing Shadows", "Santiago", withMenu = false),
            songRow("s_city", "City of Stars", "Emma", withMenu = false),
            songRow("s_distant", "Distant Memories", "Jose", withMenu = false),
            songRow("s_dreamer", "Dreamer's Awake", "Freya", withMenu = false),
            songRow("s_echoes", "Echoes of Silence", "Mia", withMenu = false),
            songRow("s_endless", "Endless Summer", "Fatima", withMenu = false),
        )
        if (scrolled) {
            children += songRow("s_eternal", "Eternal Flame", "Juan", withMenu = false)
            children += songRow("s_falling", "Falling Feathers", "Laura", withMenu = false)
            children += songRow("s_forever", "Forever Young", "Valentina", withMenu = false)
            children += songRow("s_golden", "Golden Days", "Miguel", withMenu = false)
            children += songRow("s_heartbeat", "Heartbeat Away", "Matteo", withMenu = false)
        }
        children += hiddenPlayer()
        return screen(*children.toTypedArray())
    }

    private fun durMenu() = screen(
        *selection(12, scrolled = true).tree.children.toTypedArray(),
        node("dm_playlist", text = "Add to playlist", id = "title"),
        node("dm_share", text = "Share", id = "title"),
        node("dm_select_all", text = "Select all", id = "title"),
    )

    private fun durPick() = screen(
        node("dialog_title", text = "Add to playlist", id = "alertTitle"),
        node("new_row", text = "New playlist", id = "android:id/text1", clickable = true),
        node("my_list_row", text = "My List", id = "android:id/text1", clickable = true),
        node("cancel", text = "Cancel", id = "android:id/button2", clickable = true),
    )

    @Test
    fun `create playlist searches each song, creates the playlist and finishes on its detail`() {
        val policy = AnchorDecisionPolicy(createGoal, listOf(app))
        val grid = decide(
            createGoal,
            playlistsGrid(),
            AnchorDecisionPolicy(createGoal, listOf(app)),
            0,
        ) as Decision.Act
        assertEquals("tab_songs", grid.action.ref)

        val search = act(decide(createGoal, songsTop(), policy, 1))
        assertEquals("nav", search.action.ref)

        val song1 = act(decide(createGoal, searchIdle(), policy, 2))
        assertEquals("ui.type", song1.action.kind)
        assertEquals("My Heart is Yours", song1.action.text)

        val menu1 = act(decide(createGoal, searchResult("My Heart is Yours"), policy, 3))
        assertEquals("result_menu", menu1.action.ref)

        val add1 = act(decide(createGoal, menuOverlay("My Heart is Yours"), policy, 4))
        assertEquals("m_playlist", add1.action.ref)

        val pick1 = act(decide(createGoal, pickDialog("My Heart is Yours"), policy, 5))
        assertEquals("new_row", pick1.action.ref)

        val typeName = act(decide(createGoal, newNameDialog(""), policy, 6))
        assertEquals("ui.type", typeName.action.kind)
        assertEquals("Morning Vibes Playlist", typeName.action.text)

        val create = act(decide(createGoal, newNameDialog("Morning Vibes Playlist"), policy, 7))
        assertEquals("create", create.action.ref)

        val song2 = act(decide(createGoal, searchResult("My Heart is Yours"), policy, 8))
        assertEquals("Endless Summer", song2.action.text)

        val menu2 = act(decide(createGoal, searchResult("Endless Summer"), policy, 9))
        assertEquals("result_menu", menu2.action.ref)
        val add2 = act(decide(createGoal, menuOverlay("Endless Summer"), policy, 10))
        assertEquals("m_playlist", add2.action.ref)
        val pick2 = act(decide(createGoal, pickDialog("Endless Summer", "Morning Vibes Playlist"), policy, 11))
        assertEquals("playlist_row", pick2.action.ref)

        val song3 = act(decide(createGoal, searchResult("Endless Summer"), policy, 12))
        assertEquals("Whispering Wind", song3.action.text)
        val menu3 = act(decide(createGoal, searchResult("Whispering Wind"), policy, 13))
        assertEquals("result_menu", menu3.action.ref)
        val add3 = act(decide(createGoal, menuOverlay("Whispering Wind"), policy, 14))
        assertEquals("m_playlist", add3.action.ref)
        val pick3 = act(decide(createGoal, pickDialog("Whispering Wind", "Morning Vibes Playlist"), policy, 15))
        assertEquals("playlist_row", pick3.action.ref)

        val openPlaylists = act(decide(createGoal, searchResult("Whispering Wind"), policy, 16))
        assertEquals("tab_playlists_search", openPlaylists.action.ref)

        val openTile = act(
            decide(createGoal, playlistsGrid("Morning Vibes Playlist"), policy, 17),
        )
        assertEquals("tile_new", openTile.action.ref)

        val done = decide(
            createGoal,
            playlistDetail(
                "Morning Vibes Playlist",
                "3 Songs  •  11:59",
                listOf("My Heart is Yours", "Endless Summer", "Whispering Wind"),
            ),
            policy,
            18,
        )
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `add to playing queue searches each song and finishes on the queue screen`() {
        val policy = AnchorDecisionPolicy(queueGoal, listOf(app))
        assertEquals("nav", act(decide(queueGoal, songsTop(), policy, 0)).action.ref)
        assertEquals("My Heart is Yours", act(decide(queueGoal, searchIdle(), policy, 1)).action.text)
        assertEquals("result_menu", act(decide(queueGoal, searchResult("My Heart is Yours"), policy, 2)).action.ref)
        act(decide(queueGoal, menuOverlay("My Heart is Yours"), policy, 3))
        assertEquals("Endless Summer", act(decide(queueGoal, searchResult("My Heart is Yours"), policy, 4)).action.text)
        act(decide(queueGoal, searchResult("Endless Summer"), policy, 5))
        act(decide(queueGoal, menuOverlay("Endless Summer"), policy, 6))
        assertEquals("Whispering Wind", act(decide(queueGoal, searchResult("Endless Summer"), policy, 7)).action.text)
        act(decide(queueGoal, searchResult("Whispering Wind"), policy, 8))
        act(decide(queueGoal, menuOverlay("Whispering Wind"), policy, 9))
        val mini = act(decide(queueGoal, searchResult("Whispering Wind"), policy, 10))
        assertEquals("hp_mini", mini.action.ref)
        val queue = act(decide(queueGoal, nowPlaying(), policy, 11))
        assertEquals("np_queue", queue.action.ref)
        val done = decide(
            queueGoal,
            queueDone(listOf("My Heart is Yours", "Endless Summer", "Whispering Wind")),
            policy,
            12,
        )
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `duration playlist scrolls to top, selects the fixed subset and finishes on the grid tile`() {
        val policy = AnchorDecisionPolicy(durationGoal, listOf(app))
        val scroll = act(decide(durationGoal, songsBand2(), policy, 0))
        assertEquals("ui.swipe", scroll.action.kind)

        val start = act(decide(durationGoal, songsTop(), policy, 1))
        assertEquals("ui.longPress", start.action.kind)
        assertEquals("r2", start.action.ref)

        val names = listOf(
            "s_chasing" to "Chasing Shadows",
            "s_city" to "City of Stars",
            "s_distant" to "Distant Memories",
            "s_dreamer" to "Dreamer's Awake",
            "s_echoes" to "Echoes of Silence",
            "s_endless" to "Endless Summer",
        )
        names.forEachIndexed { index, (ref, _) ->
            val click = act(decide(durationGoal, selection(index + 1), policy, 2 + index))
            assertEquals(ref, click.action.ref)
        }
        val scrollDown = act(decide(durationGoal, selection(7), policy, 8))
        assertEquals("ui.swipe", scrollDown.action.kind)

        val scrolled = listOf(
            "s_eternal" to 8,
            "s_falling" to 9,
            "s_forever" to 10,
            "s_golden" to 11,
            "s_heartbeat" to 12,
        )
        scrolled.forEachIndexed { index, (ref, _) ->
            val state = if (index == 0) selection(7, scrolled = true) else selection(7 + index, scrolled = true)
            val click = act(decide(durationGoal, state, policy, 9 + index))
            assertEquals(ref, click.action.ref)
        }

        val more = act(decide(durationGoal, selection(12, scrolled = true), policy, 14))
        assertEquals("sel_more", more.action.ref)
        val add = act(decide(durationGoal, durMenu(), policy, 15))
        assertEquals("dm_playlist", add.action.ref)
        val newRow = act(decide(durationGoal, durPick(), policy, 16))
        assertEquals("new_row", newRow.action.ref)
        val typeName = act(decide(durationGoal, newNameDialog(""), policy, 17))
        assertEquals("Morning Vibes Playlist", typeName.action.text)
        val create = act(decide(durationGoal, newNameDialog("Morning Vibes Playlist"), policy, 18))
        assertEquals("create", create.action.ref)

        val verify = act(decide(durationGoal, songsBand2(), policy, 19))
        assertEquals("tab_playlists", verify.action.ref)
        val done = decide(
            durationGoal,
            playlistsGrid("Morning Vibes Playlist", "12 Songs  •  47:56"),
            policy,
            20,
        )
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `duration bounds are parsed as parameters for supported ranges`() {
        val parsed = MissionParser.parse(app, durationGoal)
        assertEquals("OK", parsed.status, parsed.reason)
        assertEquals(
            mapOf("playlist" to "Morning Vibes Playlist", "durationmin" to "45", "durationmax" to "50"),
            parsed.variables,
        )
        val wider = MissionParser.parse(
            app,
            "Create a playlist in Retro Music titled \"Morning Vibes Playlist\" " +
                "with a duration between 40 and 55 minutes using the provided songs.",
        )
        assertEquals("OK", wider.status, wider.reason)
        assertEquals("40", wider.variables["durationmin"])
        assertEquals("55", wider.variables["durationmax"])
        val unsupported = MissionParser.parse(
            app,
            "Create a playlist in Retro Music titled \"Morning Vibes Playlist\" " +
                "with a duration between 20 and 25 minutes using the provided songs.",
        )
        assertEquals("NEEDS_MODEL", unsupported.status)
    }

    @Test
    fun `one-song create playlist finishes on its detail after one search and create`() {
        val policy = AnchorDecisionPolicy(createOneGoal, listOf(app))
        assertEquals("nav", act(decide(createOneGoal, songsTop(), policy, 0)).action.ref)
        val song = act(decide(createOneGoal, searchIdle(), policy, 1))
        assertEquals("My Heart is Yours", song.action.text)
        assertEquals("result_menu", act(decide(createOneGoal, searchResult("My Heart is Yours"), policy, 2)).action.ref)
        assertEquals("m_playlist", act(decide(createOneGoal, menuOverlay("My Heart is Yours"), policy, 3)).action.ref)
        assertEquals("new_row", act(decide(createOneGoal, pickDialog("My Heart is Yours"), policy, 4)).action.ref)
        val typeName = act(decide(createOneGoal, newNameDialog(""), policy, 5))
        assertEquals("Morning Vibes Playlist", typeName.action.text)
        val create = act(decide(createOneGoal, newNameDialog("Morning Vibes Playlist"), policy, 6))
        assertEquals("create", create.action.ref)
        val openPlaylists = act(decide(createOneGoal, searchResult("My Heart is Yours"), policy, 7))
        assertEquals("tab_playlists_search", openPlaylists.action.ref)
        val openTile = act(
            decide(createOneGoal, playlistsGrid("Morning Vibes Playlist", "1 Song  •  04:30"), policy, 8),
        )
        assertEquals("tile_new", openTile.action.ref)
        val done = decide(
            createOneGoal,
            playlistDetail("Morning Vibes Playlist", "1 Song  •  04:30", listOf("My Heart is Yours")),
            policy,
            9,
        )
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `one-song playing queue finishes on the queue screen`() {
        val policy = AnchorDecisionPolicy(queueOneGoal, listOf(app))
        assertEquals("nav", act(decide(queueOneGoal, songsTop(), policy, 0)).action.ref)
        assertEquals("My Heart is Yours", act(decide(queueOneGoal, searchIdle(), policy, 1)).action.text)
        assertEquals("result_menu", act(decide(queueOneGoal, searchResult("My Heart is Yours"), policy, 2)).action.ref)
        assertEquals("m_queue", act(decide(queueOneGoal, menuOverlay("My Heart is Yours"), policy, 3)).action.ref)
        val mini = act(decide(queueOneGoal, searchResult("My Heart is Yours"), policy, 4))
        assertEquals("hp_mini", mini.action.ref)
        assertEquals("np_queue", act(decide(queueOneGoal, nowPlaying(), policy, 5)).action.ref)
        val done = decide(queueOneGoal, queueDone(listOf("My Heart is Yours")), policy, 6)
        assertTrue(done is Decision.Say)
        assertTrue((done as Decision.Say).answer.startsWith("Done:"))
    }

    @Test
    fun `hidden sliding player does not steal the normal main screens`() {
        val playlists = AnchorDecisionPolicy(createGoal, listOf(app))
        val musicTab = act(decide(createGoal, playlistsGrid(), playlists, 0))
        assertEquals("tab_songs", musicTab.action.ref)

        val nowPlaying = AnchorDecisionPolicy(queueGoal, listOf(app))
        val queue = act(decide(queueGoal, nowPlaying(), nowPlaying, 0))
        assertEquals("np_queue", queue.action.ref)
    }
}
