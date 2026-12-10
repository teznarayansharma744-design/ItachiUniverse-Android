package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itachi.universe.ui.*

/** First screen: demo, key, log in, or buy. Tap the logo 7 times quickly for the hidden admin login. */
class WelcomeActivity : BaseActivity() {
    private var taps = 0
    private var lastTap = 0L

    private fun secretTap() {
        val now = System.currentTimeMillis()
        if (now - lastTap > 2000) taps = 0
        lastTap = now
        if (++taps >= 7) {
            taps = 0
            startActivity(Intent(this, AdminLoginActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        setContent {
            ItachiTheme(dark) {
                val cs = MaterialTheme.colorScheme
                PlainScreen { pad ->
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pad),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable { UI.toggleTheme(this@WelcomeActivity) },
                                contentAlignment = Alignment.Center,
                            ) { MIcon(if (dark) R.drawable.ic_sun else R.drawable.ic_moon, cs.onSurface, 24.dp) }
                        }
                        Image(
                            painterResource(R.drawable.logo), null,
                            Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).clickable { secretTap() },
                        )
                        Text("Itachi Universe", color = cs.onSurface, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont)
                        Text(
                            "Learn at your own pace. Subject-wise videos and PDFs, all in one place.",
                            color = cs.onSurfaceVariant, fontSize = 16.sp, lineHeight = 23.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        ChoiceCard("Demo Mode", "Browse everything. Only free lectures play.", icon = R.drawable.ic_play, tag = "DEMO") {
                            Access.premium = false
                            startActivity(Intent(this@WelcomeActivity, HomeActivity::class.java))
                        }
                        ChoiceCard("Enter Premium Key", "Enter your key to unlock the full course", highlighted = true, icon = R.drawable.ic_key) {
                            startActivity(Intent(this@WelcomeActivity, KeyActivity::class.java))
                        }
                        ChoiceCard("Log in", "Already created a password? Log in with it", icon = R.drawable.ic_shield) {
                            startActivity(Intent(this@WelcomeActivity, LoginActivity::class.java))
                        }
                        ChoiceCard("Get Premium", "Pay in Telegram and get your key instantly", icon = R.drawable.ic_star) { openShopBot() }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "One key, one device. Your key works only on your phone.",
                            color = cs.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
