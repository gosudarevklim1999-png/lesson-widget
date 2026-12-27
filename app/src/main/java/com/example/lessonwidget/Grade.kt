package com.example.lessonwidget

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp

/** Класс ученика: 0, пока не выбран. */
object SchoolClass {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("profile", Context.MODE_PRIVATE)
    fun get(c: Context): Int = prefs(c).getInt("class", 0)
    fun set(c: Context, value: Int) = prefs(c).edit().putInt("class", value).apply()
}

@Composable
fun ClassDialog(onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("В каком классе ученик?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..11).chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { n ->
                            FilterChip(SchoolClass.get(ctx) == n, {
                                SchoolClass.set(ctx, n)
                                onClose()
                            }, label = { Text("$n") })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Позже") } }
    )
}
