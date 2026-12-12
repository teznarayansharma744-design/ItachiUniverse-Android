package com.itachi.universe

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.itachi.universe.ui.DisplayFont
import com.itachi.universe.ui.ItachiTheme
import com.itachi.universe.ui.MIcon
import com.itachi.universe.ui.ScreenScaffold
import com.itachi.universe.ui.cardSurface
import com.itachi.universe.ui.outlined
import kotlin.math.roundToInt

data class QuizQuestionItem(
    val unit: String,
    val question: String,
    val questionEn: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String,
)

data class QuizScoreEntry(
    val score: Int,
    val total: Int,
    val percent: Int,
    val unitFilter: String,
)

/**
 * Material 3 + Glass Objective Quiz / Test Screen.
 * Supports Unit filter chips, Fisher-Yates shuffle on every start, instant right/wrong highlight,
 * detailed Explanation box for both right and wrong answers, Result screen & score history.
 */
class QuizActivity : BaseActivity() {
    private var testId = 0
    private var testTitle by mutableStateOf("Objective Test")
    private var captionText = "Test"

    private var loading by mutableStateOf(true)
    private var errorMsg by mutableStateOf<String?>(null)
    private var allQuestions by mutableStateOf<List<QuizQuestionItem>>(emptyList())
    private var bestPercent by mutableIntStateOf(-1)
    private var recentScores by mutableStateOf<List<QuizScoreEntry>>(emptyList())

    // Phase: 0 = Start/Unit selector, 1 = Quiz, 2 = Result
    private var phase by mutableIntStateOf(0)
    private var selectedUnit by mutableStateOf("All")
    private var activeQuestions by mutableStateOf<List<QuizQuestionItem>>(emptyList())
    private var currentIdx by mutableIntStateOf(0)
    private var chosenOpt by mutableIntStateOf(-1)
    private var submitted by mutableStateOf(false)
    private var score by mutableIntStateOf(0)
    private var savingScore by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        testId = intent.getIntExtra("test_id", 0)
        testTitle = intent.getStringExtra("test_title") ?: "Objective Test"
        captionText = intent.getStringExtra("caption") ?: "Test"
        if (testId <= 0) {
            finish()
            return
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = UI.dark(this)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        val glassOn = LiquidFx.enabled(this)
        setContent {
            ItachiTheme(dark) {
                ScreenScaffold(glassOn, captionText, testTitle, { finish() }) { pad ->
                    Body(pad)
                }
            }
        }
        loadTest()
    }

    private fun loadTest() {
        loading = true
        errorMsg = null
        run(Api.Job { Api.studyGetTest(testId) }, object : Api.Callback<com.google.gson.JsonObject> {
            override fun onSuccess(res: com.google.gson.JsonObject) {
                testTitle = Models.str(res, "title").ifEmpty { testTitle }
                bestPercent = if (res.has("best_percent") && !res.get("best_percent").isJsonNull) {
                    res.get("best_percent").asInt
                } else -1

                val parsedQs = ArrayList<QuizQuestionItem>()
                if (res.has("questions") && res.get("questions").isJsonArray) {
                    for (el in res.getAsJsonArray("questions")) {
                        if (!el.isJsonObject) continue
                        val o = el.asJsonObject
                        val q = Models.str(o, "q")
                        val opts = ArrayList<String>()
                        if (o.has("options") && o.get("options").isJsonArray) {
                            for (oe in o.getAsJsonArray("options")) {
                                if (!oe.isJsonNull) opts.add(oe.asString)
                            }
                        }
                        if (q.isNotEmpty() && opts.size >= 2) {
                            val ans = Models.num(o, "ans").coerceIn(0, opts.lastIndex)
                            parsedQs.add(
                                QuizQuestionItem(
                                    unit = Models.str(o, "unit").ifEmpty { "General" },
                                    question = q,
                                    questionEn = Models.str(o, "q_en"),
                                    options = opts,
                                    answerIndex = ans,
                                    explanation = Models.str(o, "exp"),
                                )
                            )
                        }
                    }
                }
                val rec = ArrayList<QuizScoreEntry>()
                if (res.has("recent_scores") && res.get("recent_scores").isJsonArray) {
                    for (el in res.getAsJsonArray("recent_scores")) {
                        if (!el.isJsonObject) continue
                        val o = el.asJsonObject
                        rec.add(
                            QuizScoreEntry(
                                score = Models.num(o, "score"),
                                total = Models.num(o, "total"),
                                percent = Models.num(o, "percent"),
                                unitFilter = Models.str(o, "unit_filter").ifEmpty { "All" },
                            )
                        )
                    }
                }
                allQuestions = parsedQs
                recentScores = rec
                loading = false
            }

            override fun onError(e: Api.ApiException) {
                loading = false
                errorMsg = e.message ?: "Test load nahi ho paya."
            }
        })
    }

    private fun startQuiz(unitFilter: String) {
        val pool = if (unitFilter == "All") allQuestions else allQuestions.filter { it.unit == unitFilter }
        if (pool.isEmpty()) {
            toast("Is unit me koi question nahi hai.")
            return
        }
        selectedUnit = unitFilter
        activeQuestions = pool.shuffled()
        currentIdx = 0
        chosenOpt = -1
        submitted = false
        score = 0
        phase = 1
    }

    private fun submitCurrentAnswer() {
        if (submitted || chosenOpt < 0 || currentIdx >= activeQuestions.size) return
        val q = activeQuestions[currentIdx]
        submitted = true
        if (chosenOpt == q.answerIndex) {
            score += 1
        }
    }

    private fun nextOrFinish() {
        if (currentIdx + 1 < activeQuestions.size) {
            currentIdx += 1
            chosenOpt = -1
            submitted = false
        } else {
            phase = 2
            saveScoreToBackend()
        }
    }

    private fun saveScoreToBackend() {
        val total = activeQuestions.size.coerceAtLeast(1)
        val pct = ((score * 100.0) / total).roundToInt()
        if (pct > bestPercent) bestPercent = pct
        savingScore = true
        run(
            Api.Job { Api.studySubmitScore(testId, score, total, selectedUnit) },
            object : Api.Callback<com.google.gson.JsonObject> {
                override fun onSuccess(r: com.google.gson.JsonObject) {
                    savingScore = false
                    if (r.has("best_percent") && !r.get("best_percent").isJsonNull) {
                        bestPercent = r.get("best_percent").asInt
                    }
                    recentScores = (listOf(QuizScoreEntry(score, total, pct, selectedUnit)) + recentScores).take(5)
                }

                override fun onError(e: Api.ApiException) {
                    savingScore = false
                }
            }
        )
    }

    @Composable
    private fun Body(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        when {
            loading -> {
                Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = cs.primary)
                        Text("Test load ho raha hai...", color = cs.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            }
            errorMsg != null -> {
                Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.fillMaxWidth().cardSurface(RoundedCornerShape(24.dp)).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(errorMsg ?: "Error", color = cs.error, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Button(onClick = { loadTest() }, shape = RoundedCornerShape(14.dp)) {
                            Text("Retry")
                        }
                    }
                }
            }
            phase == 0 -> StartView(pad)
            phase == 1 -> QuestionView(pad)
            else -> ResultView(pad)
        }
    }

    @Composable
    private fun StartView(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        val units = remember(allQuestions) {
            listOf("All") + allQuestions.map { it.unit }.distinct()
        }
        val filteredCount = if (selectedUnit == "All") allQuestions.size else allQuestions.count { it.unit == selectedUnit }
        val green = Color(0xFF22C55E)

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero Glass Card
            Column(
                Modifier
                    .fillMaxWidth()
                    .cardSurface(RoundedCornerShape(26.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyPill("${allQuestions.size} Total Qs", cs.primary.copy(alpha = 0.14f), cs.primary)
                    if (bestPercent >= 0) {
                        StudyPill("Best Score: $bestPercent%", green.copy(alpha = 0.16f), green)
                    }
                }
                Text(
                    text = testTitle,
                    color = cs.onSurface,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = DisplayFont,
                )
                Text(
                    text = "Har baar questions random order me shuffle honge. Answer submit karne par turant sahi/galat aur explanation milega.",
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )

                if (units.size > 2) {
                    Text(
                        text = "Unit / Topic chunein",
                        color = cs.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        units.forEach { u ->
                            val active = selectedUnit == u
                            val cnt = if (u == "All") allQuestions.size else allQuestions.count { it.unit == u }
                            val label = if (u == "All") "All ($cnt)" else "$u ($cnt)"
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) cs.primary else cs.surfaceVariant.copy(alpha = 0.7f))
                                    .clickable { selectedUnit = u }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (active) cs.onPrimary else cs.onSurface,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { startQuiz(selectedUnit) },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Start Quiz ($filteredCount Questions)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = DisplayFont,
                    )
                }
            }

            if (recentScores.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .cardSurface(RoundedCornerShape(24.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Recent Scores",
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = DisplayFont,
                    )
                    recentScores.forEach { s ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cs.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(s.unitFilter, color = cs.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("${s.score} / ${s.total} correct", color = cs.onSurfaceVariant, fontSize = 11.5.sp)
                            }
                            StudyPill(
                                "${s.percent}%",
                                if (s.percent >= 70) green.copy(alpha = 0.18f) else cs.primary.copy(alpha = 0.15f),
                                if (s.percent >= 70) green else cs.primary,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun QuestionView(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        if (currentIdx >= activeQuestions.size) return
        val q = activeQuestions[currentIdx]
        val total = activeQuestions.size
        val progress = (currentIdx + 1).toFloat() / total.coerceAtLeast(1).toFloat()
        val letters = listOf("A", "B", "C", "D", "E")
        val green = Color(0xFF22C55E)
        val red = Color(0xFFEF4444)

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top Status Bar
            Column(
                Modifier
                    .fillMaxWidth()
                    .cardSurface(RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Q ${currentIdx + 1} / $total",
                        color = cs.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = DisplayFont,
                    )
                    StudyPill(q.unit, cs.primary.copy(alpha = 0.14f), cs.primary)
                    StudyPill("Score: $score", green.copy(alpha = 0.16f), green)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                    color = cs.primary,
                    trackColor = cs.surfaceVariant,
                )
            }

            // Question Card
            Column(
                Modifier
                    .fillMaxWidth()
                    .cardSurface(RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = q.question,
                        color = cs.onSurface,
                        fontSize = 17.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (q.questionEn.isNotEmpty()) {
                        Text(
                            text = q.questionEn,
                            color = cs.onSurfaceVariant,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                // Options
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    q.options.forEachIndexed { idx, optText ->
                        val isSelected = chosenOpt == idx
                        val isCorrect = idx == q.answerIndex

                        val borderColor = when {
                            submitted && isCorrect -> green
                            submitted && isSelected && !isCorrect -> red
                            !submitted && isSelected -> cs.primary
                            else -> cs.outlineVariant.copy(alpha = 0.55f)
                        }
                        val bgColor = when {
                            submitted && isCorrect -> green.copy(alpha = 0.14f)
                            submitted && isSelected && !isCorrect -> red.copy(alpha = 0.14f)
                            !submitted && isSelected -> cs.primary.copy(alpha = 0.12f)
                            else -> cs.surfaceVariant.copy(alpha = 0.35f)
                        }
                        val badgeBg = when {
                            submitted && isCorrect -> green
                            submitted && isSelected && !isCorrect -> red
                            !submitted && isSelected -> cs.primary
                            else -> cs.surfaceVariant
                        }
                        val badgeFg = if (
                            (submitted && (isCorrect || isSelected)) || (!submitted && isSelected)
                        ) Color.White else cs.onSurface

                        val optShape = RoundedCornerShape(16.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(optShape)
                                .background(bgColor)
                                .border(BorderStroke(if (isSelected || (submitted && isCorrect)) 1.8.dp else 1.dp, borderColor), optShape)
                                .clickable(enabled = !submitted) { chosenOpt = idx }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(badgeBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    letters.getOrElse(idx) { "${idx + 1}" },
                                    color = badgeFg,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = optText,
                                color = cs.onSurface,
                                fontSize = 14.5.sp,
                                lineHeight = 20.sp,
                                fontWeight = if (isSelected || (submitted && isCorrect)) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Explanation Box (Shown for BOTH right and wrong answers!)
                if (submitted) {
                    val wasRight = chosenOpt == q.answerIndex
                    val expColor = if (wasRight) green else red
                    val correctLetter = letters.getOrElse(q.answerIndex) { "A" }
                    val correctText = q.options.getOrElse(q.answerIndex) { "" }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(expColor.copy(alpha = 0.12f))
                            .border(1.2.dp, expColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (wasRight) "Sahi Jawab! (Correct)" else "Galat Jawab — Sahi Answer: $correctLetter) $correctText",
                            color = expColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        if (q.explanation.isNotEmpty()) {
                            Text(
                                text = "Explanation: ${q.explanation}",
                                color = cs.onSurface,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }

                // Action Button
                if (!submitted) {
                    Button(
                        onClick = { submitCurrentAnswer() },
                        enabled = chosenOpt >= 0,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Submit Answer", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Button(
                        onClick = { nextOrFinish() },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                        contentPadding = PaddingValues(vertical = 13.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (currentIdx + 1 < total) "Next Question" else "See Final Result",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ResultView(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        val total = activeQuestions.size.coerceAtLeast(1)
        val wrong = (total - score).coerceAtLeast(0)
        val pct = ((score * 100.0) / total).roundToInt()
        val green = Color(0xFF22C55E)
        val red = Color(0xFFEF4444)
        val feedback = when {
            pct >= 85 -> "Shabaash! Top-level taiyari hai!"
            pct >= 65 -> "Badhiya koshish! Thoda aur revise karo."
            pct >= 40 -> "Achha prayas! Galat questions dobara practice karo."
            else -> "Koi baat nahi — phir se try karo, zaroor improve hoga!"
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .cardSurface(RoundedCornerShape(28.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StudyPill(
                    if (savingScore) "Saving Score..." else "Score Saved • Best $bestPercent%",
                    green.copy(alpha = 0.16f),
                    green,
                )
                Text(
                    text = "$pct%",
                    color = cs.primary,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = DisplayFont,
                )
                Text(
                    text = "$score / $total Correct",
                    color = cs.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = DisplayFont,
                )
                Text(
                    text = feedback,
                    color = cs.onSurfaceVariant,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Center,
                )

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(green.copy(alpha = 0.14f))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("$score", color = green, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Sahi (Right)", color = cs.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(red.copy(alpha = 0.14f))
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("$wrong", color = red, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Galat (Wrong)", color = cs.onSurfaceVariant, fontSize = 12.sp)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { startQuiz(selectedUnit) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Restart Quiz (Shuffled)", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = { phase = 0 },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Change Unit / Back to Start", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
