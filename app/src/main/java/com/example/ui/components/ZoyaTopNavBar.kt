package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose

data class TopNavTab(
    val route: String,
    val label: String,
    val testTag: String
)

val ZOYA_TOP_TABS = listOf(
    TopNavTab(route = "zoya_home", label = "ZOYA AI", testTag = "tab_zoya_ai"),
    TopNavTab(route = "voice_studio", label = "Voice Studio", testTag = "tab_voice_studio"),
    TopNavTab(route = "android_source", label = "Android Source", testTag = "tab_android_source"),
    TopNavTab(route = "apk_cicd", label = "APK & CI/CD", testTag = "tab_apk_cicd")
)

@Composable
fun ZoyaTopNavBar(
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    overlayMode: Boolean,
    modifier: Modifier = Modifier
) {
    val containerColor = if (overlayMode) Color(0xB8140529) else Color(0xF017082B)
    val borderBrush = Brush.horizontalGradient(
        listOf(ZoyaRose.copy(alpha = 0.65f), ZoyaCyan.copy(alpha = 0.65f))
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (overlayMode) Modifier.statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp) else Modifier),
        shape = if (overlayMode) RoundedCornerShape(24.dp) else RoundedCornerShape(0.dp),
        color = containerColor,
        border = if (overlayMode) BorderStroke(1.dp, borderBrush) else null,
        shadowElevation = if (overlayMode) 8.dp else 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!overlayMode) Modifier.statusBarsPadding() else Modifier)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ZOYA_TOP_TABS.forEach { tab ->
                val selected = currentRoute == tab.route
                Surface(
                    onClick = { onSelectRoute(tab.route) },
                    modifier = Modifier.testTag(tab.testTag),
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) {
                        ZoyaRose.copy(alpha = 0.28f)
                    } else {
                        Color.Transparent
                    },
                    border = if (selected) {
                        BorderStroke(1.dp, Brush.horizontalGradient(listOf(ZoyaRose, ZoyaCyan)))
                    } else null
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) Color.White else Color.White.copy(alpha = 0.74f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
