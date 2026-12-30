package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.IPTVViewModel
import com.example.ui.AppStrings
import com.example.ui.theme.tvFocus

@Composable
fun SettingsScreen(
    viewModel: IPTVViewModel,
    onBack: () -> Unit
) {
    val isLoading by viewModel.isLoading.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val currentLang by viewModel.language.collectAsState()

    val supabaseUrlState by viewModel.supabaseUrl.collectAsState()
    val supabaseKeyState by viewModel.supabaseKey.collectAsState()
    val supabaseBucketState by viewModel.supabaseBucket.collectAsState()
    val supabaseTableState by viewModel.supabaseTable.collectAsState()
    val supabaseFilenameState by viewModel.supabaseFilename.collectAsState()

    var urlInput by remember(supabaseUrlState) { mutableStateOf(supabaseUrlState) }
    var keyInput by remember(supabaseKeyState) { mutableStateOf(supabaseKeyState) }
    var bucketInput by remember(supabaseBucketState) { mutableStateOf(supabaseBucketState) }
    var tableInput by remember(supabaseTableState) { mutableStateOf(supabaseTableState) }
    var filenameInput by remember(supabaseFilenameState) { mutableStateOf(supabaseFilenameState) }

    val strings = AppStrings(currentLang)

    val backgroundBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF020303),
            Color(0xFF17110D),
            Color(0xFF020303)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .padding(18.dp)
            .testTag("settings_root")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            
            // Sub Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                        .tvFocus(shape = RoundedCornerShape(50))
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = strings.settings_backup,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Highly Prominent Language Setting Selector Card (اللغة)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF17110D).copy(alpha = 0.95f)),
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .border(2.dp, Color(0xFF58544B), RoundedCornerShape(12.dp)) // Glow color
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                  text = strings.language_pref,
                                  color = Color.White,
                                  fontSize = 16.sp,
                                  fontWeight = FontWeight.Bold
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(14.dp))
                        
                        // Arabic Selector Option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (currentLang == "ar") Color(0xFFB30201).copy(alpha = 0.15f) else Color.Transparent)
                                .tvFocus(shape = RoundedCornerShape(8.dp))
                                .clickable { viewModel.changeLanguage("ar") }
                               .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.select_ar,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            RadioButton(
                                selected = currentLang == "ar",
                                onClick = { viewModel.changeLanguage("ar") },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = Color(0xFFB30201),
                                    unselectedColor = Color.LightGray
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // English Selector Option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (currentLang == "en") Color(0xFFB30201).copy(alpha = 0.15f) else Color.Transparent)
                                .tvFocus(shape = RoundedCornerShape(8.dp))
                                .clickable { viewModel.changeLanguage("en") }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.select_en,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            RadioButton(
                                selected = currentLang == "en",
                                onClick = { viewModel.changeLanguage("en") },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = Color(0xFFB30201),
                                    unselectedColor = Color.LightGray
                                )
                            )
                        }
                    }
                }


            }
        }
    }
}
