package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.itachi.universe.ui.FolderCard
import com.itachi.universe.ui.ItachiTheme
import com.itachi.universe.ui.ScreenScaffold
import com.itachi.universe.ui.SectionTitle

/** Inside a batch: its subjects as 16:9 cards, and any lectures added straight into the batch. */
class SubjectsActivity : BaseActivity() {
    private var cards: LectureCards? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bi = intent.getIntExtra("b", 0)
        if (bi >= Catalog.batches.size) { finish(); return }
        val batch = Catalog.batches[bi]
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = UI.dark(this)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        if (batch.direct.lectures.isNotEmpty()) {
            val holder = Models.Subject().apply { name = batch.name }
            cards = LectureCards(this, holder, batch.direct, batch.direct)
        }
        val glassOn = LiquidFx.enabled(this)
        setContent {
            ItachiTheme(dark) {
                ScreenScaffold(glassOn, "Batch", batch.name, { finish() }) { pad ->
                    LazyColumn(androidx.compose.ui.Modifier, contentPadding = pad) {
                        if (batch.subjects.isNotEmpty()) item { SectionTitle("Subjects") }
                        batch.subjects.forEachIndexed { si, s ->
                            item(key = "s${s.id}") {
                                FolderCard(
                                    title = s.name,
                                    subtitle = "${s.units.size} units / ${s.lectures()} lectures",
                                    badge = null, kind = "subject", id = s.id, thumbV = s.thumbV,
                                    tint = Color(s.tint or 0xFF000000.toInt()),
                                    icon = if (si % 2 == 0) R.drawable.m_book_open_variant_outline else R.drawable.m_folder_outline,
                                    onClick = {
                                        startActivity(Intent(this@SubjectsActivity, UnitsActivity::class.java).putExtra("b", bi).putExtra("s", si))
                                    },
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                            }
                        }
                        if (batch.direct.lectures.isNotEmpty()) {
                            if (batch.subjects.isNotEmpty()) item { SectionTitle("Lectures") }
                            batch.direct.lectures.forEach { l ->
                                item(key = "l${l.id}") {
                                    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                                        AndroidView(factory = { cards!!.lectureCard(l) }, modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() { super.onStart(); cards?.start() }
    override fun onStop() { super.onStop(); cards?.stop() }
}
