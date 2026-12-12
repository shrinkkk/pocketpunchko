package com.shrinkkk.pocketpunch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp

/** Phase 0 placeholder: proves taps reach the native engine. Replaced in phase 2. */
@Composable
fun TestToneScreen(onTap: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1F2A44))
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = stringResource(R.string.test_tone_hint),
            style = TextStyle(color = Color.White, fontSize = 18.sp),
        )
    }
}

@Preview
@Composable
private fun TestToneScreenPreview() {
    TestToneScreen(onTap = {})
}
