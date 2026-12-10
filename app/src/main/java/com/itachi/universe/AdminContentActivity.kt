package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.itachi.universe.ui.*

/** Manage batches > subjects > units > lectures. */
class AdminContentActivity : BaseActivity() {
    companion object {
        private val KINDS = arrayOf("batches", "subjects", "units", "lectures")
        private val WORDS = arrayOf("batch", "subject", "unit", "lecture")
        private const val THUMB_HINT = "Thumbnail link (optional, blank = none)"
    }

    private var data by mutableStateOf(JsonArray())
    private var path by mutableStateOf<List<Int>>(emptyList())
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)

    private fun level(): Int = path.size

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val glassOn = LiquidFx.enabled(this)
        setContent { ItachiTheme(dark) { Root(glassOn) } }
        load()
    }

    private fun goUp() {
        if (path.isEmpty()) { finish(); return }
        path = path.dropLast(1)
    }

    private fun toLogin() {
        startActivity(Intent(this, AdminLoginActivity::class.java))
        finish()
    }

    private fun findObj(arr: JsonArray, id: Int): JsonObject? {
        for (e in arr) {
            val o = e.asJsonObject
            if (Models.num(o, "id") == id) return o
        }
        return null
    }

    private fun current(d: JsonArray, p: List<Int>, lvl: Int): JsonObject? {
        if (p.size < lvl || lvl <= 0) return null
        var m = findObj(d, p[0]) ?: return null
        if (lvl >= 2) m = findObj(m.getAsJsonArray("subjects"), p[1]) ?: return null
        if (lvl >= 3) m = findObj(m.getAsJsonArray("units"), p[2]) ?: return null
        return m
    }

    private fun folders(d: JsonArray, p: List<Int>): List<JsonObject> {
        val arr = when (p.size) {
            0 -> d
            1 -> current(d, p, 1)?.getAsJsonArray("subjects") ?: JsonArray()
            2 -> current(d, p, 2)?.getAsJsonArray("units") ?: JsonArray()
            else -> JsonArray()
        }
        return arr.map { it.asJsonObject }
    }

    private fun lecturesHere(d: JsonArray, p: List<Int>): List<JsonObject> {
        if (p.isEmpty()) return emptyList()
        val cur = current(d, p, p.size) ?: return emptyList()
        val arr = if (cur.has("lectures") && cur.get("lectures").isJsonArray) cur.getAsJsonArray("lectures") else JsonArray()
        return arr.map { it.asJsonObject }
    }

    private fun titleOf(m: JsonObject): String =
        if (m.has("name")) Models.str(m, "name") else Models.str(m, "title")

    private fun lecturesIn(m: JsonObject): Int {
        var n = if (m.has("lectures")) m.getAsJsonArray("lectures").size() else 0
        for (key in arrayOf("subjects", "units")) {
            if (!m.has(key)) continue
            for (c in m.getAsJsonArray(key)) n += lecturesIn(c.asJsonObject)
        }
        return n
    }

    private fun subtitle(m: JsonObject, lecture: Boolean, lvl: Int): String {
        if (lecture) {
            val parts = mutableListOf<String>()
            if (Models.bool(m, "free")) parts.add("FREE")
            if (Models.str(m, "video_url").isNotEmpty()) parts.add("Video")
            if (Models.str(m, "pdf_url").isNotEmpty()) parts.add("PDF")
            return parts.joinToString("  \u00B7  ")
        }
        return when (lvl) {
            0 -> "${m.getAsJsonArray("subjects").size()} subjects, ${lecturesIn(m)} lectures"
            1 -> "${m.getAsJsonArray("units").size()} units, ${lecturesIn(m)} lectures"
            else -> "${lecturesIn(m)} lectures"
        }
    }

    private fun load() {
        loading = true
        error = null
        run(Api.Job<JsonArray> { Api.adminContent() }, object : Api.Callback<JsonArray> {
            override fun onSuccess(d: JsonArray) {
                var p = path
                if (p.size >= 1 && findObj(d, p[0]) == null) p = emptyList()
                if (p.size >= 2 && current(d, p, 2) == null) p = p.take(1)
                if (p.size >= 3 && current(d, p, 3) == null) p = p.take(2)
                data = d
                path = p
                loading = false
            }
            override fun onError(e: Api.ApiException) {
                loading = false
                if (e.unauthorized) { toLogin(); return }
                error = e.message ?: "Could not load content."
            }
        })
    }

    private fun change(job: Api.Job<Any?>, done: String) {
        run(job, object : Api.Callback<Any?> {
            override fun onSuccess(r: Any?) { toast(done); load() }
            override fun onError(e: Api.ApiException) {
                if (e.unauthorized) toLogin() else toast(e.message ?: "Action failed.")
            }
        })
    }

    private data class FolderDialogState(val title: String, val initialName: String, val initialThumb: String, val editId: Int?, val lvl: Int)

    @Composable
    private fun Root(glassOn: Boolean) {
        val cs = MaterialTheme.colorScheme
        val lvl = path.size
        val curObj = current(data, path, lvl)
        val caption = if (lvl == 0) "Admin" else "Back"
        val title = if (lvl == 0) "Lectures" else curObj?.let { titleOf(it) } ?: "Lectures"

        var showAddChoice by remember { mutableStateOf(false) }
        var folderDialog by remember { mutableStateOf<FolderDialogState?>(null) }
        var lectureDialog by remember { mutableStateOf<Pair<Boolean, JsonObject?>>(false to null) }
        var deleteDialog by remember { mutableStateOf<Pair<JsonObject, Boolean>?>(null) }

        BackHandler { goUp() }

        val folderItems = remember(data, path) { folders(data, path) }
        val lectureItems = remember(data, path) { lecturesHere(data, path) }

        Box(Modifier.fillMaxSize()) {
            ScreenScaffold(glassOn, caption, title, { goUp() }) { pad ->
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 18.dp, end = 18.dp,
                        top = pad.calculateTopPadding(), bottom = 104.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (loading && data.size() == 0) {
                        item(key = "load") {
                            Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = cs.primary)
                            }
                        }
                    } else if (error != null) {
                        item(key = "err") {
                            val shape = RoundedCornerShape(24.dp)
                            Column(Modifier.fillMaxWidth().cardSurface(shape).padding(16.dp)) {
                                Text(error ?: "", color = cs.onSurfaceVariant, fontSize = 14.sp)
                                TextButton(onClick = { load() }) { Text("Try again") }
                            }
                        }
                    } else if (folderItems.isEmpty() && lectureItems.isEmpty()) {
                        item(key = "empty") {
                            Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    if (lvl == 3) "No lectures yet. Tap + Add." else "Nothing here yet. Tap + Add.",
                                    color = cs.onSurfaceVariant, fontSize = 14.sp,
                                )
                            }
                        }
                    } else {
                        items(folderItems, key = { "f-${Models.num(it, "id")}" }) { m ->
                            ContentCard(
                                m = m,
                                lecture = false,
                                sub = subtitle(m, false, lvl),
                                onClick = { path = path + Models.num(m, "id") },
                                onEdit = {
                                    folderDialog = FolderDialogState(
                                        "Edit ${WORDS[lvl]}", titleOf(m), Models.str(m, "thumb_url"), Models.num(m, "id"), lvl,
                                    )
                                },
                                onDelete = { deleteDialog = m to false },
                            )
                        }
                        items(lectureItems, key = { "l-${Models.num(it, "id")}" }) { m ->
                            ContentCard(
                                m = m,
                                lecture = true,
                                sub = subtitle(m, true, lvl),
                                onClick = { lectureDialog = true to m },
                                onEdit = { lectureDialog = true to m },
                                onDelete = { deleteDialog = m to true },
                            )
                        }
                    }
                }
            }

            ExtendedFloatingActionButton(
                onClick = {
                    if (lvl == 3) lectureDialog = true to null
                    else if (lvl > 0) showAddChoice = true
                    else folderDialog = FolderDialogState("New ${WORDS[lvl]}", "", "", null, lvl)
                },
                containerColor = cs.primary,
                contentColor = cs.onPrimary,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 20.dp, bottom = 20.dp),
            ) {
                Text("+  Add", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        if (showAddChoice && lvl > 0) {
            AlertDialog(
                onDismissRequest = { showAddChoice = false },
                title = { Text("Add to this ${WORDS[lvl - 1]}", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChoiceCard("New ${WORDS[lvl]}", "Create a folder inside this ${WORDS[lvl - 1]}", icon = R.drawable.m_folder_outline) {
                            showAddChoice = false
                            folderDialog = FolderDialogState("New ${WORDS[lvl]}", "", "", null, lvl)
                        }
                        ChoiceCard("New lecture here", "Add a video or PDF directly inside", icon = R.drawable.m_play) {
                            showAddChoice = false
                            lectureDialog = true to null
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showAddChoice = false }) { Text("Cancel") } },
            )
        }

        folderDialog?.let { st ->
            var name by remember(st) { mutableStateOf(st.initialName) }
            var thumb by remember(st) { mutableStateOf(st.initialThumb) }
            AlertDialog(
                onDismissRequest = { folderDialog = null },
                title = { Text(st.title, fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = name, onValueChange = { name = it },
                            label = { Text("Name") }, singleLine = true,
                            shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = thumb, onValueChange = { thumb = it },
                            label = { Text(THUMB_HINT) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Image link, Google Drive link (shared with anyone) or a public Telegram post link.",
                            color = cs.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.sp,
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { folderDialog = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            val n = name.trim()
                            val th = thumb.trim()
                            if (n.isEmpty()) return@Button
                            folderDialog = null
                            if (st.editId == null) {
                                val parentId: Int? = if (st.lvl == 0) null else path[st.lvl - 1]
                                change(Api.Job { Api.addItem(KINDS[st.lvl], n, parentId, th); null }, "Added.")
                            } else {
                                change(Api.Job { Api.renameItem(KINDS[st.lvl], st.editId, n, th); null }, "Saved.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Save") }
                },
            )
        }

        if (lectureDialog.first) {
            val existing = lectureDialog.second
            LectureDialog(
                lecture = existing,
                lvl = lvl,
                folderId = if (lvl == 0) null else path[lvl - 1],
                onDismiss = { lectureDialog = false to null },
                onSave = { id, folderKind, folderId, t, v, p, free, th ->
                    lectureDialog = false to null
                    change(Api.Job { Api.saveLecture(id, folderKind, folderId, t, v, p, free, th); null }, "Saved.")
                },
            )
        }

        deleteDialog?.let { (m, lecture) ->
            val dLvl = if (lecture) 3 else lvl
            AlertDialog(
                onDismissRequest = { deleteDialog = null },
                title = { Text("Delete ${WORDS[dLvl]}?", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = { Text(if (lecture) "This lecture is deleted." else "Everything inside it is deleted too.") },
                dismissButton = { TextButton(onClick = { deleteDialog = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            deleteDialog = null
                            change(Api.Job { Api.deleteItem(KINDS[dLvl], Models.num(m, "id")); null }, "Deleted.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Delete") }
                },
            )
        }
    }

    @Composable
    private fun ContentCard(
        m: JsonObject,
        lecture: Boolean,
        sub: String,
        onClick: () -> Unit,
        onEdit: () -> Unit,
        onDelete: () -> Unit,
    ) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(22.dp)
        var menuOpen by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().cardSurface(shape).clickable(onClick = onClick)
                .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(
                    if (lecture) Brush.linearGradient(listOf(cs.surfaceContainerHighest, cs.surfaceContainerHighest))
                    else Brush.linearGradient(listOf(cs.primary, Color(0xFF4A0D16)))
                ),
                contentAlignment = Alignment.Center,
            ) {
                MIcon(
                    if (lecture) R.drawable.m_play else R.drawable.m_folder_outline,
                    if (lecture) cs.primary else Color.White, 22.dp,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    titleOf(m), color = cs.onSurface, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, fontFamily = DisplayFont,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (sub.isNotEmpty()) {
                    Text(sub, color = cs.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    MIcon(R.drawable.ic_more, cs.onSurface, 22.dp)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text("Delete", color = cs.error) }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
    }

    @Composable
    private fun LectureDialog(
        lecture: JsonObject?,
        lvl: Int,
        folderId: Int?,
        onDismiss: () -> Unit,
        onSave: (Int?, String, Int?, String, String, String, Boolean, String) -> Unit,
    ) {
        val cs = MaterialTheme.colorScheme
        var title by remember(lecture) { mutableStateOf(lecture?.let { Models.str(it, "title") } ?: "") }
        var video by remember(lecture) { mutableStateOf(lecture?.let { Models.str(it, "video_url") } ?: "") }
        var pdf by remember(lecture) { mutableStateOf(lecture?.let { Models.str(it, "pdf_url") } ?: "") }
        var thumb by remember(lecture) { mutableStateOf(lecture?.let { Models.str(it, "thumb_url") } ?: "") }
        var free by remember(lecture) { mutableStateOf(lecture?.let { Models.bool(it, "free") } ?: false) }

        val id: Int? = lecture?.let { Models.num(it, "id") }
        val folderKind = when (lvl) { 3 -> "unit"; 2 -> "subject"; else -> "batch" }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (lecture == null) "New lecture" else "Edit lecture", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it },
                        label = { Text("Lecture title") }, singleLine = true,
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = video, onValueChange = { video = it },
                        label = { Text("Video link (optional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pdf, onValueChange = { pdf = it },
                        label = { Text("PDF link (optional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = thumb, onValueChange = { thumb = it },
                        label = { Text(THUMB_HINT) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Free in Demo Mode", color = cs.onSurface, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(checked = free, onCheckedChange = { free = it })
                    }
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val t = title.trim()
                        if (t.isEmpty()) { toast("Enter a title."); return@Button }
                        onSave(id, folderKind, folderId, t, video.trim(), pdf.trim(), free, thumb.trim())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                ) { Text("Save") }
            },
        )
    }
}
