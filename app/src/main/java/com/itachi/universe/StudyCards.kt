package com.itachi.universe

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itachi.universe.ui.DisplayFont
import com.itachi.universe.ui.MIcon
import com.itachi.universe.ui.cardSurface
import com.itachi.universe.ui.outlined
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StudyTestSummary(
    val id: Int,
    val title: String,
    val questionCount: Int,
    val attempts: Int,
    val bestPercent: Int,
    val lastScore: Int,
    val lastTotal: Int,
    val lastPercent: Int,
)

data class StudyVviSummary(
    val id: Int,
    val title: String,
    val questionCount: Int,
)

data class StudyFolderData(
    val tests: List<StudyTestSummary> = emptyList(),
    val vviSets: List<StudyVviSummary> = emptyList(),
    val loaded: Boolean = false,
)

@Composable
fun rememberStudyFolderData(
    batchId: Int? = null,
    subjectId: Int? = null,
    unitId: Int? = null,
    reloadKey: Int = 0,
): StudyFolderData {
    var data by remember(batchId, subjectId, unitId) { mutableStateOf(StudyFolderData()) }
    LaunchedEffect(batchId, subjectId, unitId, reloadKey) {
        val loaded = withContext(Dispatchers.IO) {
            try {
                val res = Api.studyList(batchId, subjectId, unitId)
                val tests = ArrayList<StudyTestSummary>()
                if (res.has("tests") && res.get("tests").isJsonArray) {
                    for (el in res.getAsJsonArray("tests")) {
                        if (!el.isJsonObject) continue
                        val o = el.asJsonObject
                        tests.add(
                            StudyTestSummary(
                                id = Models.num(o, "id"),
                                title = Models.str(o, "title").ifEmpty { "Test" },
                                questionCount = Models.num(o, "question_count"),
                                attempts = Models.num(o, "attempts"),
                                bestPercent = if (o.has("best_percent") && !o.get("best_percent").isJsonNull) o.get("best_percent").asInt else -1,
                                lastScore = Models.num(o, "last_score"),
                                lastTotal = Models.num(o, "last_total"),
                                lastPercent = if (o.has("last_percent") && !o.get("last_percent").isJsonNull) o.get("last_percent").asInt else -1,
                            )
                        )
                    }
                }
                val vvis = ArrayList<StudyVviSummary>()
                if (res.has("vvi_sets") && res.get("vvi_sets").isJsonArray) {
                    for (el in res.getAsJsonArray("vvi_sets")) {
                        if (!el.isJsonObject) continue
                        val o = el.asJsonObject
                        vvis.add(
                            StudyVviSummary(
                                id = Models.num(o, "id"),
                                title = Models.str(o, "title").ifEmpty { "VVI Questions" },
                                questionCount = Models.num(o, "question_count"),
                            )
                        )
                    }
                }
                StudyFolderData(tests = tests, vviSets = vvis, loaded = true)
            } catch (_: Exception) {
                data.copy(loaded = true)
            }
        }
        data = loaded
    }
    return data
}

@Composable
fun StudyTestCard(
    item: StudyTestSummary,
    caption: String,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    val accent = Color(0xFF22C55E)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cardSurface(shape)
            .clip(shape)
            .clickable {
                ctx.startActivity(
                    Intent(ctx, QuizActivity::class.java)
                        .putExtra("test_id", item.id)
                        .putExtra("test_title", item.title)
                        .putExtra("caption", caption)
                )
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(cs.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            MIcon(R.drawable.m_check, cs.primary, 24.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = item.title,
                color = cs.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = DisplayFont,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudyPill("${item.questionCount} Qs", cs.primary.copy(alpha = 0.14f), cs.primary)
                if (item.bestPercent >= 0) {
                    StudyPill("Best ${item.bestPercent}%", accent.copy(alpha = 0.16f), accent)
                }
                if (item.lastTotal > 0) {
                    StudyPill("Last ${item.lastScore}/${item.lastTotal}", cs.surfaceVariant.copy(alpha = 0.85f), cs.onSurfaceVariant)
                } else {
                    StudyPill("MCQ Test", cs.surfaceVariant.copy(alpha = 0.85f), cs.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .outlined(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MIcon(R.drawable.m_chevron_right, cs.onSurfaceVariant, 18.dp)
        }
    }
}

@Composable
fun StudyVviCard(
    item: StudyVviSummary,
    caption: String,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(22.dp)
    val aiTint = Color(0xFF8B5CF6)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cardSurface(shape)
            .clip(shape)
            .clickable {
                ctx.startActivity(
                    Intent(ctx, VviActivity::class.java)
                        .putExtra("vvi_id", item.id)
                        .putExtra("vvi_title", item.title)
                        .putExtra("caption", caption)
                )
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(aiTint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            MIcon(R.drawable.m_book_open_variant, aiTint, 24.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = item.title,
                color = cs.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = DisplayFont,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudyPill("${item.questionCount} VVI Qs", aiTint.copy(alpha = 0.16f), aiTint)
                StudyPill("AI Answers", cs.primary.copy(alpha = 0.14f), cs.primary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .outlined(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MIcon(R.drawable.m_chevron_right, cs.onSurfaceVariant, 18.dp)
        }
    }
}

@Composable
fun StudyPill(text: String, bg: Color, fg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
