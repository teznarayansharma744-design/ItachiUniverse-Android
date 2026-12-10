package com.itachi.universe

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.itachi.universe.ui.*
import java.io.ByteArrayOutputStream

/** Edit the About Developer page: header, sections, buttons with links. Every change saves at once. */
class AdminAboutActivity : BaseActivity() {
    private var doc by mutableStateOf(JsonObject())
    private var version by mutableIntStateOf(0)
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        onPhotoPicked(uri)
    }

    /** Crops the picture to a square, shrinks it to 480 px, and stores it inside the About page as a data URI. */
    private fun onPhotoPicked(uri: Uri?) {
        if (uri == null) return
        toast("Preparing photo...")
        Thread {
            var out: String? = null
            try {
                val src: Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { dec, info, _ ->
                        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val big = maxOf(info.size.width, info.size.height)
                        if (big > 1200) dec.setTargetSampleSize(big / 1200 + 1)
                    }
                } else {
                    contentResolver.openInputStream(uri)?.use { input ->
                        val o = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeStream(input, null, o)
                    }
                }
                if (src != null) {
                    val side = minOf(src.width, src.height)
                    val sq = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
                    val small = Bitmap.createScaledBitmap(sq, minOf(480, side), minOf(480, side), true)
                    val bo = ByteArrayOutputStream()
                    small.compress(Bitmap.CompressFormat.JPEG, 82, bo)
                    out = "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
                }
            } catch (_: Exception) {
            }
            val result = out
            runOnUiThread {
                if (!alive()) return@runOnUiThread
                if (result == null) { toast("Could not read that picture."); return@runOnUiThread }
                doc.addProperty("photo", result)
                save("Photo saved.")
            }
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val glassOn = LiquidFx.enabled(this)
        setContent { ItachiTheme(dark) { Root(glassOn) } }
        load()
    }

    private fun sectionsOf(d: JsonObject): JsonArray {
        if (!d.has("sections") || !d.get("sections").isJsonArray) d.add("sections", JsonArray())
        return d.getAsJsonArray("sections")
    }

    private fun load() {
        loading = true
        error = null
        run(Api.Job<JsonObject> { Api.about() }, object : Api.Callback<JsonObject> {
            override fun onSuccess(d: JsonObject) {
                doc = d
                version++
                loading = false
            }
            override fun onError(e: Api.ApiException) {
                loading = false
                error = e.message ?: "Could not load About page."
            }
        })
    }

    private fun save(done: String) {
        run(Api.Job<JsonObject> { Api.saveAbout(doc) }, object : Api.Callback<JsonObject> {
            override fun onSuccess(d: JsonObject) {
                doc = d
                version++
                toast(done)
            }
            override fun onError(e: Api.ApiException) {
                toast(e.message ?: "Save failed.")
                load()
            }
        })
    }

    private fun moveSection(idx: Int, by: Int) {
        val secs = sectionsOf(doc)
        val to = idx + by
        if (to < 0 || to >= secs.size()) return
        val items = secs.toMutableList()
        val moved = items.removeAt(idx)
        items.add(to, moved)
        val out = JsonArray()
        items.forEach { out.add(it) }
        doc.add("sections", out)
        save("Moved.")
    }

    private fun deleteSection(idx: Int) {
        val secs = sectionsOf(doc)
        val out = JsonArray()
        for (i in 0 until secs.size()) if (i != idx) out.add(secs[i])
        doc.add("sections", out)
        save("Deleted.")
    }

    @Composable
    private fun Root(glassOn: Boolean) {
        val cs = MaterialTheme.colorScheme
        val v = version
        val d = doc
        val secs = remember(v) { sectionsOf(d).map { it.asJsonObject } }

        var showHeaderDialog by remember { mutableStateOf(false) }
        var editSectionIdx by remember { mutableStateOf<Int?>(null) } // null = closed, -1 = new, >=0 = edit
        var deleteIdx by remember { mutableStateOf<Int?>(null) }

        val name = remember(v) { Models.str(d, "name") }
        val tagline = remember(v) { Models.str(d, "tagline") }
        val photoUri = remember(v) { Models.str(d, "photo") }
        val photoBmp = remember(photoUri) { decodeDataUri(photoUri) }

        Box(Modifier.fillMaxSize()) {
            ScreenScaffold(glassOn, "Admin", "About Developer", { finish() }) { pad ->
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 18.dp, end = 18.dp,
                        top = pad.calculateTopPadding(), bottom = 104.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (loading && v == 0) {
                        item(key = "load") {
                            Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = cs.primary)
                            }
                        }
                    } else if (error != null && v == 0) {
                        item(key = "err") {
                            val shape = RoundedCornerShape(24.dp)
                            Column(Modifier.fillMaxWidth().cardSurface(shape).padding(16.dp)) {
                                Text(error ?: "", color = cs.onSurfaceVariant, fontSize = 14.sp)
                                TextButton(onClick = { load() }) { Text("Try again") }
                            }
                        }
                    } else {
                        item(key = "header-$v") {
                            val shape = RoundedCornerShape(26.dp)
                            Column(Modifier.fillMaxWidth().cardSurface(shape).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    if (photoBmp != null) {
                                        Image(
                                            photoBmp.asImageBitmap(), null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(74.dp).clip(CircleShape).border(2.dp, cs.primary, CircleShape),
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (name.isEmpty()) "(no name)" else name,
                                            color = cs.onSurface, fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont,
                                        )
                                        Text(
                                            if (tagline.isEmpty()) "(no tagline)" else tagline,
                                            color = cs.onSurfaceVariant, fontSize = 14.sp,
                                        )
                                    }
                                }
                                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { showHeaderDialog = true }) { Text("Edit name & tagline") }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { picker.launch("image/*") }) {
                                        Text(if (photoUri.isEmpty()) "Add photo" else "Change photo")
                                    }
                                    if (photoUri.isNotEmpty()) {
                                        TextButton(onClick = { doc.addProperty("photo", ""); save("Photo removed.") }) {
                                            Text("Remove photo", color = cs.error)
                                        }
                                    }
                                }
                            }
                        }

                        if (secs.isEmpty()) {
                            item(key = "empty") {
                                Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                                    Text("No sections yet. Tap + Add section.", color = cs.onSurfaceVariant, fontSize = 14.sp)
                                }
                            }
                        } else {
                            itemsIndexed(secs, key = { idx, _ -> "sec-$v-$idx" }) { idx, s ->
                                val shape = RoundedCornerShape(24.dp)
                                val h = Models.str(s, "heading")
                                val body = Models.str(s, "body")
                                val links = if (s.has("links") && s.get("links").isJsonArray) s.getAsJsonArray("links").size() else 0
                                Column(Modifier.fillMaxWidth().cardSurface(shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        if (h.isEmpty()) "(no heading)" else h,
                                        color = cs.onSurface, fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold, fontFamily = DisplayFont,
                                    )
                                    if (body.isNotEmpty()) {
                                        Text(body, color = cs.onSurfaceVariant, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (links > 0) {
                                        InfoPill("$links ${if (links == 1) "button" else "buttons"}")
                                    }
                                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { editSectionIdx = idx }) { Text("Edit") }
                                        IconButton(onClick = { moveSection(idx, -1) }, enabled = idx > 0) {
                                            MIcon(R.drawable.ic_up, if (idx > 0) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.35f), 18.dp)
                                        }
                                        IconButton(onClick = { moveSection(idx, 1) }, enabled = idx < secs.lastIndex) {
                                            MIcon(R.drawable.ic_down, if (idx < secs.lastIndex) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.35f), 18.dp)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        TextButton(onClick = { deleteIdx = idx }) { Text("Delete", color = cs.error) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ExtendedFloatingActionButton(
                onClick = { editSectionIdx = -1 },
                containerColor = cs.primary,
                contentColor = cs.onPrimary,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 20.dp, bottom = 20.dp),
            ) {
                Text("+  Add section", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        if (showHeaderDialog) {
            var n by remember { mutableStateOf(name) }
            var t by remember { mutableStateOf(tagline) }
            AlertDialog(
                onDismissRequest = { showHeaderDialog = false },
                title = { Text("Name and tagline", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = n, onValueChange = { n = it },
                            label = { Text("Name") }, placeholder = { Text("Your name or brand") },
                            singleLine = true, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = t, onValueChange = { t = it },
                            label = { Text("Tagline") }, singleLine = true,
                            shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { showHeaderDialog = false }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            doc.addProperty("name", n.trim())
                            doc.addProperty("tagline", t.trim())
                            showHeaderDialog = false
                            save("Saved.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Save") }
                },
            )
        }

        editSectionIdx?.let { idx ->
            val cur = if (idx >= 0 && idx < secs.size) secs[idx] else JsonObject()
            var heading by remember(idx) { mutableStateOf(Models.str(cur, "heading")) }
            var body by remember(idx) { mutableStateOf(Models.str(cur, "body")) }
            var linksText by remember(idx) {
                val sb = StringBuilder()
                if (cur.has("links") && cur.get("links").isJsonArray) {
                    for (e in cur.getAsJsonArray("links")) {
                        val l = e.asJsonObject
                        if (sb.isNotEmpty()) sb.append('\n')
                        sb.append(Models.str(l, "label")).append(" | ").append(Models.str(l, "url"))
                    }
                }
                mutableStateOf(sb.toString())
            }
            AlertDialog(
                onDismissRequest = { editSectionIdx = null },
                title = { Text(if (idx >= 0) "Edit section" else "New section", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = heading, onValueChange = { heading = it },
                            label = { Text("Heading") }, singleLine = true,
                            shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = body, onValueChange = { body = it },
                            label = { Text("Text") }, minLines = 3,
                            shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = linksText, onValueChange = { linksText = it },
                            label = { Text("Buttons (Label | https://link)") },
                            placeholder = { Text("Telegram | https://t.me/yourname") },
                            minLines = 2, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { editSectionIdx = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            val parsed = JsonArray()
                            for (raw in linksText.split("\n")) {
                                val line = raw.trim()
                                if (line.isEmpty()) continue
                                val bar = line.indexOf('|')
                                val label = if (bar > 0) line.substring(0, bar).trim() else ""
                                val url = if (bar > 0) line.substring(bar + 1).trim() else ""
                                if (label.isEmpty() || url.isEmpty()) {
                                    toast("Write each button as: Label | https://link")
                                    return@Button
                                }
                                val l = JsonObject()
                                l.addProperty("label", label)
                                l.addProperty("url", url)
                                parsed.add(l)
                            }
                            val s = JsonObject()
                            s.addProperty("heading", heading.trim())
                            s.addProperty("body", body.trim())
                            s.add("links", parsed)
                            val arr = sectionsOf(doc)
                            if (idx >= 0) arr.set(idx, s) else arr.add(s)
                            editSectionIdx = null
                            save("Saved.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Save") }
                },
            )
        }

        deleteIdx?.let { idx ->
            AlertDialog(
                onDismissRequest = { deleteIdx = null },
                title = { Text("Delete this section?", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                dismissButton = { TextButton(onClick = { deleteIdx = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = { deleteIdx = null; deleteSection(idx) },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Delete") }
                },
            )
        }
    }

    private fun decodeDataUri(dataUri: String): Bitmap? {
        if (!dataUri.startsWith("data:")) return null
        return try {
            val comma = dataUri.indexOf(',')
            if (comma < 0) return null
            val raw = Base64.decode(dataUri.substring(comma + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(raw, 0, raw.size)
        } catch (_: Exception) {
            null
        }
    }
}
