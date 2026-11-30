package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LanguageSkin
import com.example.domain.PreviewCodeLine
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OledBlack
import com.example.ui.theme.SurfaceObsidian
import com.example.ui.theme.SyntaxAmber
import com.example.ui.theme.SyntaxBlue
import com.example.ui.theme.SyntaxCoral
import com.example.ui.theme.SyntaxCrimson
import com.example.ui.theme.SyntaxCyan
import com.example.ui.theme.SyntaxEmerald
import com.example.ui.theme.SyntaxGold
import com.example.ui.theme.SyntaxViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun VsCodePreviewCard(
    songTitle: String,
    fileName: String,
    fnName: String,
    skin: LanguageSkin,
    lines: List<PreviewCodeLine>,
    modifier: Modifier = Modifier
) {
    val brand = songTitle.trim().uppercase().ifBlank { "UNTITLED" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(OledBlack)
            .border(1.dp, BorderHairline, RoundedCornerShape(16.dp))
    ) {
        // Native VS Code Titlebar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceObsidian)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(SyntaxCoral))
                Box(Modifier.size(8.dp).clip(CircleShape).background(SyntaxGold))
                Box(Modifier.size(8.dp).clip(CircleShape).background(SyntaxEmerald))
            }
            Text(
                text = "$fileName — $brand",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 1
            )
            Text(
                text = skin.fileIcon,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = SyntaxBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF142136))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Breadcrumbs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF04060A))
                .padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$brand › src › $fileName › ƒ $fnName",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = SyntaxViolet,
                maxLines = 1
            )
        }

        // Pure OLED #010203 Editor Code Lines (Full-Color One Dark Pro)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF010203))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            lines.take(10).forEach { line ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(if (line.isHero) Color(0xFF111826) else Color.Transparent, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = line.num,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = if (line.isHero) SyntaxBlue else TextMuted,
                        modifier = Modifier.width(24.dp)
                    )
                    val annotated = buildAnnotatedString {
                        if (line.indent > 0) append(" ".repeat(line.indent))
                        for (tk in line.tokens) {
                            withStyle(SpanStyle(color = syntaxColorFor(tk.colorKey))) {
                                append(tk.text)
                            }
                        }
                    }
                    Text(
                        text = annotated,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        softWrap = false
                    )
                }
            }
            if (lines.size > 10) {
                Text(
                    text = "   ... +${lines.size - 10} baris lagi (auto-scroll aktif)",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Native Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF080B12))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "⎇ main*   @${brand.take(14)}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = SyntaxViolet
            )
            Text(
                text = "${skin.langLabel} · OLED 240Hz",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = TextMuted
            )
        }
    }
}

private fun syntaxColorFor(key: String): Color = when (key) {
    "kw", "brViolet" -> SyntaxViolet
    "fn" -> SyntaxBlue
    "obj" -> SyntaxCoral
    "strGold", "brGold" -> SyntaxGold
    "strGreen" -> SyntaxEmerald
    "teal", "brCyan" -> SyntaxCyan
    "orange" -> SyntaxAmber
    "danger" -> SyntaxCrimson
    "comment" -> TextMuted
    "punct" -> TextSecondary
    else -> TextPrimary
}
