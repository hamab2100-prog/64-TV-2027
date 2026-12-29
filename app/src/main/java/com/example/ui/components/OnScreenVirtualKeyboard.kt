package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun OnScreenVirtualKeyboard(
    modifier: Modifier = Modifier,
    queryText: String,
    onKeyClick: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSpace: () -> Unit
) {
    var isArabic by remember { mutableStateOf(false) }
    var isUpperCase by remember { mutableStateOf(true) }

    // Exact Gboard Mocha Color Scheme
    val keyboardBg = Color(0xFF18181C)
    val standardKeyBg = Color(0xFF2C2C30)
    val standardKeyTextColor = Color(0xFFFFFFFF)
    val mochaAccentBg = Color(0xFF4A3525)
    val mochaAccentContent = Color(0xFFF0C09B)
    val topBarIconTint = Color(0xFFC4C4C8)

    val numbersRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")

    val englishRow1 = listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
    val englishRow2 = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L")
    val englishRow3 = listOf("Z", "X", "C", "V", "B", "N", "M")

    val arabicRow1 = listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "هـ", "خ", "ح")
    val arabicRow2 = listOf("ج", "د", "ش", "س", "ي", "ب", "ل", "ا", "ت", "ن")
    val arabicRow3 = listOf("م", "ك", "ط", "ذ", "ر", "ز", "و", "ة", "ء")

    Column(
        modifier = modifier
            .width(360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(keyboardBg)
            .border(1.dp, Color(0xFF2D2D35), RoundedCornerShape(16.dp))
            .padding(10.dp)
    ) {
        // Real-Time Query Display Header (Single integrated input box with Language Switch & Clear All)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0F0F12))
                .border(1.dp, mochaAccentBg, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (queryText.isEmpty()) "اكتب للبحث..." else queryText,
                    color = if (queryText.isEmpty()) Color.Gray else Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Language Switch Button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(mochaAccentBg)
                            .clickable { isArabic = !isArabic }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = "Language",
                                tint = mochaAccentContent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isArabic) "عربي" else "EN",
                                color = mochaAccentContent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (queryText.isNotEmpty()) {
                        Text(
                            text = "مسح الكل",
                            color = mochaAccentContent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { onClear() }
                                .padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        // Row 1: Numbers (1 2 3 4 5 6 7 8 9 0)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            numbersRow.forEach { num ->
                VirtualKeyButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                    onClick = { onKeyClick(num) },
                    containerColor = standardKeyBg,
                    contentColor = standardKeyTextColor
                ) {
                    Text(text = num, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Row 2: Top Letter Row (Q W E R T Y U I O P)
        val row1Keys = if (isArabic) arabicRow1 else englishRow1.map { if (isUpperCase) it else it.lowercase() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            row1Keys.forEach { key ->
                VirtualKeyButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp),
                    onClick = { onKeyClick(key) },
                    containerColor = standardKeyBg,
                    contentColor = standardKeyTextColor
                ) {
                    Text(text = key, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Row 3: Middle Letter Row (A S D F G H J K L)
        val row2Keys = if (isArabic) arabicRow2 else englishRow2.map { if (isUpperCase) it else it.lowercase() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            row2Keys.forEach { key ->
                VirtualKeyButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp),
                    onClick = { onKeyClick(key) },
                    containerColor = standardKeyBg,
                    contentColor = standardKeyTextColor
                ) {
                    Text(text = key, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Row 4: Shift Key + Lower Letter Row (Z X C V B N M) + Backspace Key
        val row3Keys = if (isArabic) arabicRow3 else englishRow3.map { if (isUpperCase) it else it.lowercase() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Shift Key (Up Arrow) - Mocha Accent Color
            VirtualKeyButton(
                modifier = Modifier
                    .weight(1.3f)
                    .height(36.dp),
                onClick = { isUpperCase = !isUpperCase },
                containerColor = mochaAccentBg,
                contentColor = mochaAccentContent
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "Shift",
                    tint = mochaAccentContent,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Letters
            row3Keys.forEach { key ->
                VirtualKeyButton(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp),
                    onClick = { onKeyClick(key) },
                    containerColor = standardKeyBg,
                    contentColor = standardKeyTextColor
                ) {
                    Text(text = key, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Backspace Key - Mocha Accent Color
            VirtualKeyButton(
                modifier = Modifier
                    .weight(1.3f)
                    .height(36.dp),
                onClick = onBackspace,
                containerColor = mochaAccentBg,
                contentColor = mochaAccentContent
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = mochaAccentContent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Row 5: Bottom Utility Row (?123 / Language, Comma, Emoji, Spacebar, Period, Enter/Search)
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ?123 / Lang Key (Mocha)
            VirtualKeyButton(
                modifier = Modifier
                    .weight(1.2f)
                    .height(36.dp),
                onClick = { isArabic = !isArabic },
                containerColor = mochaAccentBg,
                contentColor = mochaAccentContent
            ) {
                Text(
                    text = if (isArabic) "EN" else "عربي",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Comma Key (Mocha)
            VirtualKeyButton(
                modifier = Modifier
                    .weight(0.9f)
                    .height(36.dp),
                onClick = { onKeyClick(",") },
                containerColor = mochaAccentBg,
                contentColor = mochaAccentContent
            ) {
                Text(text = ",", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            // Emoji Key (Standard Dark)
            VirtualKeyButton(
                modifier = Modifier
                    .weight(0.9f)
                    .height(36.dp),
                onClick = { /* Emoji action */ },
                containerColor = standardKeyBg,
                contentColor = standardKeyTextColor
            ) {
                Icon(
                    imageVector = Icons.Default.SentimentSatisfied,
                    contentDescription = "Emoji",
                    tint = standardKeyTextColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Spacebar Key (Wide Standard Dark)
            VirtualKeyButton(
                modifier = Modifier
                    .weight(3.5f)
                    .height(36.dp),
                onClick = onSpace,
                containerColor = standardKeyBg,
                contentColor = standardKeyTextColor
            ) {
                Spacer(modifier = Modifier.fillMaxWidth())
            }

            // Period Key (Mocha)
            VirtualKeyButton(
                modifier = Modifier
                    .weight(0.9f)
                    .height(36.dp),
                onClick = { onKeyClick(".") },
                containerColor = mochaAccentBg,
                contentColor = mochaAccentContent
            ) {
                Text(text = ".", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            // Enter / Search Arrow Key (Mocha)
            VirtualKeyButton(
                modifier = Modifier
                    .weight(1.2f)
                    .height(36.dp),
                onClick = { /* Confirm search */ },
                containerColor = mochaAccentBg,
                contentColor = mochaAccentContent
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Search",
                    tint = mochaAccentContent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun VirtualKeyButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    var lastClickTime by remember { mutableStateOf(0L) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isFocused) Color(0xFFB71C1C) else containerColor)
            .border(
                width = if (isFocused) 2.5.dp else 0.dp,
                color = if (isFocused) Color(0xFFFFD700) else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(interactionSource = interactionSource, indication = null) {
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastClickTime > 50L) {
                    lastClickTime = currentTime
                    onClick()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

