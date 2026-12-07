package com.akenory.semsovet.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.ui.theme.SemsovetTheme
import io.github.alexzhirkevich.qrose.rememberQrCodePainter

const val QR_TAG = "qr"

/**
 * QR-код ссылки (шаг 1.8б): чёрный на белом в обеих темах — так его читает любая камера; белая плашка со
 * скруглением 20 и тонкой рамкой, как в макетах «Приглашение готово» и «Вход Тёмы».
 */
@Composable
fun QrImage(text: String, size: Dp, description: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .clip(shape)
            .background(Color.White)
            .border(1.dp, SemsovetTheme.colors.line, shape)
            .padding(12.dp)
            .testTag(QR_TAG),
    ) {
        Image(rememberQrCodePainter(text), contentDescription = description, modifier = Modifier.size(size))
    }
}
