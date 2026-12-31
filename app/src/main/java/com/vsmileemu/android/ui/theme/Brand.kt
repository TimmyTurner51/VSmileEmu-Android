package com.vsmileemu.android.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.vsmileemu.android.R

@Composable
fun Brand(size: Dp) {
    Image(painterResource(R.drawable.ic_launcher_legacy), null,
        Modifier.size(size).clip(RoundedCornerShape(30)))
}
