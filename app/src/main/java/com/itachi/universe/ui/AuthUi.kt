package com.itachi.universe.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Form screen body: big display title, grey description, then [content]. Used inside ScreenScaffold or standalone. */
@Composable
fun FormColumn(pad: PaddingValues, title: String, desc: String, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pad).imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(title, color = cs.onSurface, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont)
        Text(desc, color = cs.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp)
        Spacer(Modifier.height(4.dp))
        content()
    }
}

@Composable
fun AuthField(
    value: String, onChange: (String) -> Unit, label: String, hint: String,
    keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false, mono: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        placeholder = { Text(hint) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = if (mono) androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp)
        else androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
    )
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ChoiceCard(title: String, sub: String, highlighted: Boolean = false, icon: Int? = null, tag: String? = null, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = MaterialTheme.shapes.large,
        color = if (highlighted) cs.primaryContainer else cs.surfaceContainer,
        modifier = Modifier.fillMaxWidth().outlined(MaterialTheme.shapes.large),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (icon != null) {
                Surface(shape = androidx.compose.foundation.shape.CircleShape, color = cs.primary, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = androidx.compose.ui.Alignment.Center) { MIcon(icon, cs.onPrimary, 22.dp) }
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp, fontFamily = DisplayFont)
                Text(sub, color = cs.onSurfaceVariant, fontSize = 13.sp)
            }
            if (tag != null) Text(tag, color = cs.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

fun com.itachi.universe.BaseActivity.edgeToEdge(dark: Boolean) {
    androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = !dark
        isAppearanceLightNavigationBars = !dark
    }
}

/** Screen without a header (Welcome, account setup): solid background with system-bar padding. */
@Composable
fun PlainScreen(content: @Composable (PaddingValues) -> Unit) {
    run {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                content(PaddingValues(horizontal = 20.dp, vertical = 12.dp))
            }
        }
    }
}
