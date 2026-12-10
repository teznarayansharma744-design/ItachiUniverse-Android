package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itachi.universe.ui.*

/** Search every lecture by title. Tapping a result opens the folder it belongs to. */
class SearchActivity : BaseActivity() {

    private data class Match(
        val key: String,
        val title: String,
        val path: String,
        val hasVideo: Boolean,
        val hasPdf: Boolean,
        val b: Int,
        val s: Int,
        val u: Int,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val glassOn = LiquidFx.enabled(this)
        setContent {
            ItachiTheme(dark) {
                ScreenScaffold(glassOn, "", "Search", { finish() }) { pad -> Body(pad) }
            }
        }
    }

    private fun runSearch(raw: String): List<Match> {
        val q = raw.trim()
        if (q.length < 2) return emptyList()
        val needle = q.lowercase()
        val out = ArrayList<Match>(50)
        for (bi in Catalog.batches.indices) {
            if (out.size >= 50) break
            val batch = Catalog.batches[bi]
            for (l in batch.direct.lectures) {
                if (out.size >= 50) break
                if (l.title.lowercase().contains(needle)) {
                    out.add(Match("b$bi-${l.id}", l.title, batch.name, l.hasVideo, l.hasPdf, bi, -1, -1))
                }
            }
            for (si in batch.subjects.indices) {
                if (out.size >= 50) break
                val sub = batch.subjects[si]
                for (l in sub.direct.lectures) {
                    if (out.size >= 50) break
                    if (l.title.lowercase().contains(needle)) {
                        out.add(Match("s$bi-$si-${l.id}", l.title, "${batch.name} / ${sub.name}", l.hasVideo, l.hasPdf, bi, si, -1))
                    }
                }
                for (ui in sub.units.indices) {
                    if (out.size >= 50) break
                    val unit = sub.units[ui]
                    for (l in unit.lectures) {
                        if (out.size >= 50) break
                        if (l.title.lowercase().contains(needle)) {
                            out.add(Match("u$bi-$si-$ui-${l.id}", l.title, "${batch.name} / ${sub.name} / ${unit.name}", l.hasVideo, l.hasPdf, bi, si, ui))
                        }
                    }
                }
            }
        }
        return out
    }

    @Composable
    private fun Body(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        var query by remember { mutableStateOf("") }
        val focusRequester = remember { FocusRequester() }
        val matches = remember(query) { runSearch(query) }

        LaunchedEffect(Unit) { focusRequester.requestFocus() }

        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "input") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search lectures") },
                    leadingIcon = { MIcon(R.drawable.m_magnify, cs.onSurfaceVariant, 22.dp) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                MIcon(R.drawable.ic_close, cs.onSurfaceVariant, 18.dp)
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = cs.surfaceContainerHigh,
                        unfocusedContainerColor = cs.surfaceContainerHigh,
                        focusedBorderColor = cs.primary,
                        unfocusedBorderColor = cs.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).focusRequester(focusRequester),
                )
            }

            if (query.trim().length < 2) {
                item(key = "hint") {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        Text("Type at least 2 letters.", color = cs.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            } else if (matches.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        Text("No lecture found.", color = cs.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            } else {
                items(matches, key = { it.key }) { m ->
                    val shape = RoundedCornerShape(22.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .cardSurface(shape)
                            .clickable {
                                val i = Intent(this@SearchActivity, LecturesActivity::class.java)
                                i.putExtra("b", m.b).putExtra("s", m.s).putExtra("u", m.u)
                                startActivity(i)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                m.title, color = cs.onSurface, fontSize = 16.sp,
                                fontWeight = FontWeight.Bold, fontFamily = DisplayFont,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                m.path, color = cs.onSurfaceVariant, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (m.hasVideo) InfoPill("Video")
                                if (m.hasPdf) InfoPill("PDF")
                            }
                        }
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(cs.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            MIcon(R.drawable.m_chevron_right, cs.onPrimary, 20.dp)
                        }
                    }
                }
            }
        }
    }
}
