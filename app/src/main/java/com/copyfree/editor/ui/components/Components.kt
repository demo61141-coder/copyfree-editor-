package com.copyfree.editor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** লেবেল + স্লাইডার — সব সেটিংসে একই চেহারা (সহজ, বড় টাচ)। */
@Composable
fun LabeledSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit, format: (Float) -> String = { "%.2f".format(it) },
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row {
            Text(label, fontSize = 15.sp)
            Spacer(Modifier.width(8.dp))
            Text(format(value), fontSize = 15.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range,
            modifier = Modifier.fillMaxWidth().height(36.dp))
    }
}

/** চিপ সারি: অপশন বেছে নেওয়া। */
@Composable
fun ChipRow(
    label: String, options: List<String>, selected: String,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(label, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth()) {
            options.forEach { opt ->
                val isSel = opt == selected
                if (isSel) {
                    Button(onClick = { onSelect(opt) },
                        modifier = Modifier.padding(end = 6.dp)) { Text(opt, fontSize = 14.sp) }
                } else {
                    OutlinedButton(onClick = { onSelect(opt) },
                        modifier = Modifier.padding(end = 6.dp)) { Text(opt, fontSize = 14.sp) }
                }
            }
        }
    }
}

/** বিল্ট-ইন স্টিকার প্যাক — অ্যাপের ভেতরেই আঁকা, ডাউনলোড লাগে না। */
val BUILTIN_STICKERS = listOf("★", "♥", "▶", "✓", "🔥", "💡", "🎬", "⚡", "👍", "🎉")
