package com.copyfree.editor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** হোম: দুই মোড — বড় দুই বোতাম, ২–৩ ট্যাপেই কাজ। */
@Composable
fun HomeScreen(onAuto: () -> Unit, onManual: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("কপিফ্রি এডিটর", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("ভিডিও দিন → কপিরাইট-ফ্রি করে দ্রুত বের করুন",
            fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(32.dp))
        Button(onClick = onAuto, modifier = Modifier.fillMaxWidth().height(64.dp)) {
            Text("⚡ অটো এডিট", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text("এক ট্যাপে: লোগো ক্রপ + কালার + স্পিড — তারপর এক্সপোর্ট",
            fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(20.dp))
        Button(onClick = onManual, modifier = Modifier.fillMaxWidth().height(64.dp)) {
            Text("✂️ ম্যানুয়াল এডিট", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Text("ট্রিম, কাট, টেক্সট, অডিও, ক্রোমা, ব্লার — নিজের মতো করে",
            fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(32.dp))
        Text("অফলাইনে চলে • হার্ডওয়্যার রেন্ডার • ৪৮০/৭২০/১০৮০পি",
            fontSize = 13.sp)
    }
}
