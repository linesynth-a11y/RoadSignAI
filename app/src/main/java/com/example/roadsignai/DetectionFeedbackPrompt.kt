package com.example.roadsignai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment

@Composable
fun DetectionFeedbackPrompt(
    isRussian: Boolean,
    detectedLabel: String,
    confidence: Int,
    labels: List<String>,
    selectedClassId: Int,
    choosingCorrection: Boolean,
    onSelectedClassChange: (Int) -> Unit,
    onCorrect: () -> Unit,
    onIncorrect: () -> Unit,
    onSaveCorrection: () -> Unit,
    onDismiss: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DromSurface)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = if (choosingCorrection) {
                    if (isRussian) "Какой знак был на самом деле?" else "Which sign was it?"
                } else if (isRussian) {
                    "Это «$detectedLabel»? Уверенность $confidence%"
                } else {
                    "Is this “$detectedLabel”? Confidence $confidence%"
                },
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (choosingCorrection) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    color = Color(0xFF292929),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.weight(1f)) {
                            TextButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    labels.getOrElse(selectedClassId) {
                                        if (isRussian) "Выбрать знак" else "Select sign"
                                    },
                                    color = DromRed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                labels.forEachIndexed { index, label ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onSelectedClassChange(index)
                                            menuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = onSaveCorrection,
                            modifier = Modifier.padding(start = 4.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DromRed)
                        ) {
                            Text(
                                if (isRussian) "Сохранить" else "Save",
                                maxLines = 1,
                                softWrap = false,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onCorrect) {
                        Text(if (isRussian) "Да" else "Yes", color = DromRed, maxLines = 1)
                    }
                    OutlinedButton(onClick = {
                        onIncorrect()
                    }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)) {
                        Text(if (isRussian) "Нет" else "No", color = Color.White, maxLines = 1)
                    }
                    TextButton(onClick = onDismiss) {
                        Text(
                            if (isRussian) "Закрыть" else "Dismiss",
                            color = Color.LightGray,
                            maxLines = 1,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}
