package com.itachi.universe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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

data class VviQuestionItem(
    val index: Int,
    val topic: String,
    val question: String,
    val questionEn: String,
    val marks: String,
    val hint: String,
)

/**
 * Material 3 + Glass VVI Questions Screen with Google AI Studio (Gemini API) answer generator.
 * Lists all Topics & VVI Questions; tapping any question lets student choose:
 * Sirf Answer (direct) | Explanation (simple) | Exam-Oriented Answer (full marks) in Hindi or English.
 */
class VviActivity : BaseActivity() {
    private var vviId = 0
    private var vviTitle by mutableStateOf("VVI Questions")
    private var captionText = "VVI"

    private var loading by mutableStateOf(true)
    private var errorMsg by mutableStateOf<String?>(null)
    private var aiConfigured by mutableStateOf(true)
    private var questions by mutableStateOf<List<VviQuestionItem>>(emptyList())
    private var selectedTopic by mutableStateOf("All")

    // Active question detail state (-1 = list view)
    private var activeIndex by mutableIntStateOf(-1)
    private var activeMode by mutableStateOf("exam") // direct | explain | exam
    private var activeLang by mutableStateOf("hi")   // hi | en
    private var aiLoading by mutableStateOf(false)
    private var aiAnswer by mutableStateOf("")
    private var aiModel by mutableStateOf("")
    private var aiCached by mutableStateOf(false)
    private var aiError by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vviId = intent.getIntExtra("vvi_id", 0)
        vviTitle = intent.getStringExtra("vvi_title") ?: "VVI Questions"
        captionText = intent.getStringExtra("caption") ?: "VVI"
        if (vviId <= 0) {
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
                ScreenScaffold(
                    glassOn = glassOn,
                    caption = if (activeIndex >= 0) vviTitle else captionText,
                    title = if (activeIndex >= 0) "AI Answer" else vviTitle,
                    onBack = {
                        if (activeIndex >= 0) {
                            activeIndex = -1
                            aiAnswer = ""
                            aiError = null
                        } else {
                            finish()
                        }
                    },
                ) { pad ->
                    Body(pad)
                }
            }
        }
        loadVvi()
    }

    private fun loadVvi() {
        loading = true
        errorMsg = null
        run(Api.Job { Api.studyGetVvi(vviId) }, object : Api.Callback<com.google.gson.JsonObject> {
            override fun onSuccess(res: com.google.gson.JsonObject) {
                vviTitle = Models.str(res, "title").ifEmpty { vviTitle }
                aiConfigured = !res.has("ai_configured") || res.get("ai_configured").asBoolean
                val list = ArrayList<VviQuestionItem>()
                if (res.has("questions") && res.get("questions").isJsonArray) {
                    val arr = res.getAsJsonArray("questions")
                    for (i in 0 until arr.size()) {
                        val el = arr[i]
                        if (!el.isJsonObject) continue
                        val o = el.asJsonObject
                        val q = Models.str(o, "q")
                        if (q.isEmpty()) continue
                        list.add(
                            VviQuestionItem(
                                index = i,
                                topic = Models.str(o, "topic").ifEmpty { "General" },
                                question = q,
                                questionEn = Models.str(o, "q_en"),
                                marks = Models.str(o, "marks"),
                                hint = Models.str(o, "hint"),
                            )
                        )
                    }
                }
                questions = list
                loading = false
            }

            override fun onError(e: Api.ApiException) {
                loading = false
                errorMsg = e.message ?: "VVI questions load nahi ho paye."
            }
        })
    }

    private fun openQuestion(q: VviQuestionItem) {
        activeIndex = q.index
        aiAnswer = ""
        aiError = null
        aiModel = ""
        aiCached = false
    }

    private fun askAi(mode: String, lang: String, refresh: Boolean = false) {
        if (activeIndex < 0) return
        activeMode = mode
        activeLang = lang
        aiLoading = true
        aiError = null
        val qIdx = activeIndex
        run(
            Api.Job { Api.studyAskVvi(vviId, qIdx, mode, lang, refresh) },
            object : Api.Callback<com.google.gson.JsonObject> {
                override fun onSuccess(r: com.google.gson.JsonObject) {
                    aiLoading = false
                    aiAnswer = Models.str(r, "answer")
                    aiModel = Models.str(r, "model")
                    aiCached = r.has("cached") && !r.get("cached").isJsonNull && r.get("cached").asBoolean
                }

                override fun onError(e: Api.ApiException) {
                    aiLoading = false
                    aiError = e.message ?: "AI answer generate nahi ho paya."
                }
            }
        )
    }

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("VVI Answer", text))
        toast("Answer copy ho gaya!")
    }

    @Composable
    private fun Body(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        when {
            loading -> {
                Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = cs.primary)
                        Text("VVI Questions load ho rahe hain...", color = cs.onSurfaceVariant, fontSize = 13.sp)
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
                        Button(onClick = { loadVvi() }, shape = RoundedCornerShape(14.dp)) {
                            Text("Retry")
                        }
                    }
                }
            }
            activeIndex >= 0 -> DetailView(pad)
            else -> ListView(pad)
        }
    }

    @Composable
    private fun ListView(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        val aiTint = Color(0xFF8B5CF6)
        val topics = remember(questions) {
            listOf("All") + questions.map { it.topic }.distinct()
        }
        val visible = remember(questions, selectedTopic) {
            if (selectedTopic == "All") questions else questions.filter { it.topic == selectedTopic }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header + Topic Filter Chips
            item(key = "header") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .cardSurface(RoundedCornerShape(24.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudyPill("${questions.size} VVI Questions", aiTint.copy(alpha = 0.16f), aiTint)
                        StudyPill(
                            if (aiConfigured) "Gemini AI Ready" else "AI Key Pending",
                            if (aiConfigured) Color(0xFF22C55E).copy(alpha = 0.16f) else cs.error.copy(alpha = 0.14f),
                            if (aiConfigured) Color(0xFF22C55E) else cs.error,
                        )
                    }
                    Text(
                        text = "Kisi bhi VVI question par tap karo — AI se Sirf Answer, Simple Explanation ya Exam-Oriented Full Marks Answer pao.",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                    if (topics.size > 2) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            topics.forEach { t ->
                                val active = selectedTopic == t
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) aiTint else cs.surfaceVariant.copy(alpha = 0.7f))
                                        .clickable { selectedTopic = t }
                                        .padding(horizontal = 13.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = if (t == "All") "All Topics (${questions.size})" else t,
                                        color = if (active) Color.White else cs.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(visible, key = { "vvi_${it.index}" }) { item ->
                val shape = RoundedCornerShape(22.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .cardSurface(shape)
                        .clip(shape)
                        .clickable { openQuestion(item) }
                        .padding(15.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(aiTint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${item.index + 1}", color = aiTint, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            StudyPill(item.topic, cs.primary.copy(alpha = 0.12f), cs.primary)
                        }
                        if (item.marks.isNotEmpty()) {
                            StudyPill(item.marks, Color(0xFFF59E0B).copy(alpha = 0.16f), Color(0xFFF59E0B))
                        }
                    }
                    Text(
                        text = item.question,
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (item.questionEn.isNotEmpty()) {
                        Text(
                            text = item.questionEn,
                            color = cs.onSurfaceVariant,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Tap for AI Answer",
                            color = aiTint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.width(4.dp))
                        MIcon(R.drawable.m_chevron_right, aiTint, 16.dp)
                    }
                }
            }
        }
    }

    @Composable
    private fun DetailView(pad: PaddingValues) {
        val cs = MaterialTheme.colorScheme
        val aiTint = Color(0xFF8B5CF6)
        val q = questions.firstOrNull { it.index == activeIndex } ?: return

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pad),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Question Card
            Column(
                Modifier
                    .fillMaxWidth()
                    .cardSurface(RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyPill(q.topic, cs.primary.copy(alpha = 0.14f), cs.primary)
                    if (q.marks.isNotEmpty()) {
                        StudyPill(q.marks, Color(0xFFF59E0B).copy(alpha = 0.16f), Color(0xFFF59E0B))
                    }
                }
                Text(
                    text = q.question,
                    color = cs.onSurface,
                    fontSize = 17.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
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

                // Language Toggle
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Language:", color = cs.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    listOf("hi" to "Hindi", "both" to "Hindi + Eng", "en" to "English").forEach { (code, label) ->
                        val sel = activeLang == code
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) cs.primary else cs.surfaceVariant.copy(alpha = 0.7f))
                                .clickable {
                                    activeLang = code
                                    if (aiAnswer.isNotEmpty()) askAi(activeMode, code, false)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                label,
                                color = if (sel) cs.onPrimary else cs.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Answer Style Buttons (Sirf Answer / Explanation / Exam-Oriented)
            Column(
                Modifier
                    .fillMaxWidth()
                    .cardSurface(RoundedCornerShape(24.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Kaise Answer chahiye?",
                    color = cs.onSurface,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = DisplayFont,
                )
                ModeChoiceButton(
                    title = "Sirf Answer (Direct)",
                    subtitle = "Seedha, crisp & to-the-point answer jaldi yaad karne ke liye",
                    selected = activeMode == "direct" && (aiAnswer.isNotEmpty() || aiLoading),
                    accent = Color(0xFF10B981),
                    onClick = { askAi("direct", activeLang, false) },
                )
                ModeChoiceButton(
                    title = "Explanation (Aasan Bhasha)",
                    subtitle = "Simple example aur daily-life analogy ke saath poora concept",
                    selected = activeMode == "explain" && (aiAnswer.isNotEmpty() || aiLoading),
                    accent = Color(0xFF3B82F6),
                    onClick = { askAi("explain", activeLang, false) },
                )
                ModeChoiceButton(
                    title = "Exam-Oriented Answer (Full Marks)",
                    subtitle = "Headings, bullet points, formula/diagram tips — exam copy ready",
                    selected = activeMode == "exam" && (aiAnswer.isNotEmpty() || aiLoading),
                    accent = aiTint,
                    onClick = { askAi("exam", activeLang, false) },
                )
            }

            // AI Output Card
            when {
                aiLoading -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .cardSurface(RoundedCornerShape(24.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = aiTint)
                        Text(
                            text = "Gemini AI answer taiyar kar raha hai...",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                aiError != null -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .cardSurface(RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(aiError ?: "Error", color = cs.error, fontSize = 13.5.sp)
                        Button(
                            onClick = { askAi(activeMode, activeLang, false) },
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Retry")
                        }
                    }
                }
                aiAnswer.isNotEmpty() -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .cardSurface(RoundedCornerShape(24.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val modeLabel = when (activeMode) {
                                "direct" -> "Sirf Answer"
                                "explain" -> "Explanation"
                                else -> "Exam-Oriented"
                            }
                            StudyPill(modeLabel, aiTint.copy(alpha = 0.16f), aiTint)
                            if (aiModel.isNotEmpty()) {
                                Text(
                                    text = if (aiCached) "$aiModel • Instant" else aiModel,
                                    color = cs.onSurfaceVariant,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        SelectionContainer {
                            Text(
                                text = aiAnswer,
                                color = cs.onSurface,
                                fontSize = 14.5.sp,
                                lineHeight = 23.sp,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { copyText(aiAnswer) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Copy Answer", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { askAi(activeMode, activeLang, true) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Regenerate", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ModeChoiceButton(
        title: String,
        subtitle: String,
        selected: Boolean,
        accent: Color,
        onClick: () -> Unit,
    ) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (selected) accent.copy(alpha = 0.16f) else cs.surfaceVariant.copy(alpha = 0.45f))
                .border(BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) accent else cs.outlineVariant.copy(alpha = 0.45f)), shape)
                .clickable(enabled = !aiLoading, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = if (selected) accent else cs.onSurface, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = cs.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.width(8.dp))
            MIcon(R.drawable.m_chevron_right, if (selected) accent else cs.onSurfaceVariant, 18.dp)
        }
    }
}
