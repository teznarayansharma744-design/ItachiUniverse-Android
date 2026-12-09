package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.itachi.universe.ui.FolderCard
import com.itachi.universe.ui.ItachiTheme
import com.itachi.universe.ui.ScreenScaffold
import com.itachi.universe.ui.SectionTitle

/** Inside a subject: its units as 16:9 cards, and any lectures added straight into the subject. */
class UnitsActivity : BaseActivity() {
    private var cards: LectureCards? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bi = intent.getIntExtra("b", 0)
        val si = intent.getIntExtra("s", 0)
        if (bi >= Catalog.batches.size || si >= Catalog.batches[bi].subjects.size) { finish(); return }
        val batch = Catalog.batches[bi]
        val subject = batch.subjects[si]
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = UI.dark(this)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        if (subject.direct.lectures.isNotEmpty()) cards = LectureCards(this, subject, subject.direct, null)
        val glassOn = LiquidFx.enabled(this)
        val demo = Access.isDemo()
        setContent {
            ItachiTheme(dark) {
                ScreenScaffold(glassOn, batch.name, subject.name, { finish() }) { pad ->
                    LazyColumn(Modifier, contentPadding = pad) {
                        subject.units.forEachIndexed { ui, unit ->
                            item(key = "u${unit.id}") {
                                val badge = when {
                                    demo && unit.freeCount() > 0 -> "${unit.freeCount()} FREE"
                                    demo -> "Locked"
                                    else -> null
                                }
                                FolderCard(
                                    title = unit.name,
                                    pills = listOf("${unit.videos()} videos", "${unit.pdfs()} PDFs"),
                                    flag = badge, leadingText = "${ui + 1}", kind = "unit", id = unit.id, thumbV = unit.thumbV,
                                    tint = Color(subject.tint or 0xFF000000.toInt()),
                                    icon = R.drawable.m_folder_outline,
                                    onClick = {
                                        startActivity(Intent(this@UnitsActivity, LecturesActivity::class.java)
                                            .putExtra("b", bi).putExtra("s", si).putExtra("u", ui))
                                    },
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                            }
                        }
                        if (subject.direct.lectures.isNotEmpty()) {
                            if (subject.units.isNotEmpty()) item { SectionTitle("Lectures") }
                            subject.direct.lectures.forEach { l ->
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
