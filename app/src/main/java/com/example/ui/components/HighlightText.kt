package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import com.example.ui.theme.KeywordBadgeBg
import com.example.ui.theme.KeywordBadgeText
import com.example.ui.theme.PitfallBg
import com.example.ui.theme.PitfallText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PitfallSection(
    pitfallsText: String,
    keywords: List<String>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PitfallBg)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "易错点",
                tint = PitfallText,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "易错点分析",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = PitfallText
            )
        }

        if (keywords.isNotEmpty()) {
            Spacer(modifier = Modifier.padding(top = 6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                keywords.forEach { kw ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(KeywordBadgeBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "# $kw",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = KeywordBadgeText
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.padding(top = 4.dp))

        // Render highlighted text string
        val annotatedText = buildAnnotatedString {
            var currIndex = 0
            val sortedKeywords = keywords.filter { it.isNotBlank() }.sortedBy { text -> text.length }.reversed()

            val pitfallFull = pitfallsText
            // For simple highlighting
            var remaining = pitfallFull

            if (sortedKeywords.isEmpty()) {
                append(pitfallFull)
            } else {
                var pos = 0
                while (pos < pitfallFull.length) {
                    var matchedKw: String? = null
                    for (kw in sortedKeywords) {
                        if (pitfallFull.startsWith(kw, pos, ignoreCase = true)) {
                            matchedKw = kw
                            break
                        }
                    }

                    if (matchedKw != null) {
                        withStyle(
                            style = SpanStyle(
                                color = KeywordBadgeText,
                                fontWeight = FontWeight.Bold,
                                background = Color(0xFFFDE8E8)
                            )
                        ) {
                            append(matchedKw)
                        }
                        pos += matchedKw.length
                    } else {
                        append(pitfallFull[pos])
                        pos++
                    }
                }
            }
        }

        Text(
            text = annotatedText,
            fontSize = 12.sp,
            color = Color(0xFF7F1D1D),
            lineHeight = 18.sp
        )
    }
}
