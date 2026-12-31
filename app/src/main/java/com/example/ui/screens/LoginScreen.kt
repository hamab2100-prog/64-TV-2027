package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.IPTVViewModel
import androidx.compose.ui.platform.LocalUriHandler
import com.example.ui.theme.tvFocus
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    viewModel: IPTVViewModel,
    onBack: () -> Unit,
    onAdminLogin: () -> Unit
) {
    val username by viewModel.username.collectAsState()
    val expiry by viewModel.expirationDate.collectAsState()
    val plan by viewModel.subscriptionPlan.collectAsState()

    val uriHandler = LocalUriHandler.current

    var usernameInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var loginMessage by remember { mutableStateOf("") }

    val isUserLoggedIn = username != "Guest"

    val backgroundBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0E0728),
            Color(0xFF171033),
            Color(0xFF0E0728)
        )
    )

    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .padding(24.dp)
            .testTag("login_root")
    ) {
        val parentWidth = this.maxWidth
        val parentHeight = this.maxHeight
        Column(modifier = Modifier.fillMaxSize()) {
            
            // Sub Header with Circular Emblem
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isUserLoggedIn) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            coroutineScope.launch {
                                kotlinx.coroutines.delay(180)
                                onBack()
                            }
                        },
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
                            .tvFocus(shape = RoundedCornerShape(50))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                }
                
                // Unified circular app logo emblem
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .border(1.8.dp, Brush.sweepGradient(listOf(Color(0xFF8065D8), Color(0xFFB8B1D0), Color(0xFF8065D8))), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = com.example.R.drawable.img_app_icon_clean_1781088825402),
                        contentDescription = "App Logo",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
                
                Spacer(modifier = Modifier.width(12.dp))
                
                Text(
                    text = "نظام الاشتراكات والحسابات الذكي",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            val isPortrait = parentWidth < parentHeight
            val screenHeight = parentHeight
            val screenWidth = parentWidth

            val spacingMultiplier = if (screenHeight < 480.dp) 0.6f else 1.0f
            val paddingValue = (24 * spacingMultiplier).dp
            val cardPaddingValue = (24 * spacingMultiplier).dp
            val fieldSpacing = (12 * spacingMultiplier).dp
            val submitSpacing = (20 * spacingMultiplier).dp

            if (isPortrait) {
                // PORTRAIT LAYOUT: Stack vertically inside a main scrollable Column
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Subscription overview or Form Entry Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF171033).copy(alpha = 0.9f))
                            .border(1.dp, Color(0xFF514477), RoundedCornerShape(16.dp))
                            .padding(paddingValue),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isUserLoggedIn) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = "Verified status",
                                    tint = Color.White,
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "حسابك نشط ومحمي بنجاح",
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171033).copy(alpha = 0.8f))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        ProfileInfoRow(label = "اسم المستخدم", value = username)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        ProfileInfoRow(label = "الباقة المفعلة", value = plan)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        ProfileInfoRow(label = "تاريخ الانتهاء", value = expiry)
                                    }
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = {
                                        viewModel.logout()
                                        loginMessage = "تم تسجيل الخروج بنجاح."
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8065D8)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .tvFocus(shape = RoundedCornerShape(8.dp))
                                        .testTag("logout_btn")
                                ) {
                                    Text("تسجيل الخروج من الحساب", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "تسجيل الدخول للاشتراك الخاص بك",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Right,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { usernameInput = it },
                                    label = { Text("اسم المستخدم (Username)") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color.Gray) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_username_input"),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Color(0xFF514477),
                                        unfocusedBorderColor = Color(0xFF514477)
                                    )
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = codeInput,
                                    onValueChange = { codeInput = it },
                                    label = { Text("الباسوورد / رمز التفعيل (Password/Code)") },
                                    leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, tint = Color.Gray) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("login_code_input"),
                                    singleLine = true,
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { passwordVisible = !passwordVisible },
                                            modifier = Modifier.testTag("login_password_visibility_toggle")
                                        ) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = if (passwordVisible) "إخفاء كلمة المرور" else "إظهار كلمة المرور",
                                                tint = Color.Gray
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = Color(0xFF514477),
                                        unfocusedBorderColor = Color(0xFF514477)
                                    )
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Button(
                                    onClick = {
                                        val uName = usernameInput.trim()
                                        val pwd = codeInput.trim()
                                        if (uName.isEmpty()) {
                                            loginMessage = "الرجاء كتابة اسم المستخدم أولاً."
                                            return@Button
                                        }
                                        if (pwd.isEmpty()) {
                                            loginMessage = "الرجاء كتابة الباسوورد / رمز التفعيل."
                                            return@Button
                                        }
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        coroutineScope.launch {
                                            kotlinx.coroutines.delay(200)
                                            val cleanU = uName.trim()
                                            val cleanP = pwd.trim()
                                            if (cleanU.contains("@") || cleanU.equals("hama", ignoreCase = true)) {
                                                val result = viewModel.loginAdmin(cleanU, cleanP)
                                                if (result.isSuccess) {
                                                    loginMessage = "تم التحقق من حساب الإدارة وصلاحيته بنجاح."
                                                    kotlinx.coroutines.delay(200)
                                                    onAdminLogin()
                                                } else {
                                                    loginMessage = result.exceptionOrNull()?.message ?: "تعذر التحقق من صلاحية المدير."
                                                }
                                            } else {
                                                val checked = viewModel.login(cleanU, cleanP)
                                                if (checked) {
                                                    loginMessage = "تم التحقق من الحساب وتفعيل باقة الاشتراك بنجاح!"
                                                    kotlinx.coroutines.delay(200)
                                                    onBack()
                                                } else {
                                                    loginMessage = "خطأ: اسم المستخدم أو رمز الاشتراك غير صحيح!"
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF514477)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .tvFocus(shape = RoundedCornerShape(8.dp))
                                        .testTag("login_submit_btn")
                                ) {
                                    Text("تفعيل تسجيل الدخول الآن", color = Color.White, fontWeight = FontWeight.Bold)
                                }

                                if (loginMessage.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = loginMessage,
                                        color = if (loginMessage.contains("خطأ") || loginMessage.contains("الرجاء")) Color(0xFF8065D8) else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    // Telegram Promo Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF171033).copy(alpha = 0.9f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF514477), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(paddingValue),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Send,
                                contentDescription = "Telegram",
                                tint = Color(0xFFB8B1D0),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "احصل على الكود المجاني لتفعيل باقتك",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "يمكنك الانضمام مباشرة إلى قناتنا الرسمية على تلغرام للحصول على آخر الأكواد المجانية والاشتراكات المتجددة مجاناً بالكامل.",
                                color = Color.LightGray,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    uriHandler.openUri("https://t.me/KCHELLALA64TV")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF514477)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .tvFocus(shape = RoundedCornerShape(8.dp))
                                    .testTag("get_free_code_btn")
                            ) {
                                Text("احصل على الكود المجاني", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            } else {
                // LANDSCAPE LAYOUT: Side-by-side Row, but make card content vertically scrollable of itself
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // LEFT: Subscription overview or Form Entry
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF171033).copy(alpha = 0.9f))
                            .border(1.dp, Color(0xFF514477), RoundedCornerShape(16.dp))
                            .padding(cardPaddingValue),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (isUserLoggedIn) {
                                // User Profile UI representation
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = "Verified status",
                                        tint = Color.White,
                                        modifier = Modifier.size(if (screenHeight < 480.dp) 48.dp else 72.dp)
                                    )
                                    Spacer(modifier = Modifier.height(fieldSpacing))
                                    Text(
                                        text = "حسابك نشط ومحمي بنجاح",
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(fieldSpacing))
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFF171033).copy(alpha = 0.8f))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            ProfileInfoRow(label = "اسم المستخدم", value = username)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            ProfileInfoRow(label = "الباقة المفعلة", value = plan)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            ProfileInfoRow(label = "تاريخ الانتهاء", value = expiry)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(submitSpacing))
                                    Button(
                                        onClick = {
                                            viewModel.logout()
                                            loginMessage = "تم تسجيل الخروج بنجاح."
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8065D8)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .tvFocus(shape = RoundedCornerShape(8.dp))
                                            .testTag("logout_btn")
                                    ) {
                                        Text("تسجيل الخروج من الحساب", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                // Login Form Entry screen
                                Column(
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "تسجيل الدخول للاشتراك الخاص بك",
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Right,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(fieldSpacing))

                                    OutlinedTextField(
                                        value = usernameInput,
                                        onValueChange = { usernameInput = it },
                                        label = { Text("اسم المستخدم (Username)") },
                                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color.Gray) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("login_username_input"),
                                         keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                         keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF514477),
                                            unfocusedBorderColor = Color(0xFF514477)
                                        )
                                    )

                                    Spacer(modifier = Modifier.height(fieldSpacing))

                                    OutlinedTextField(
                                        value = codeInput,
                                        onValueChange = { codeInput = it },
                                        label = { Text("الباسوورد / رمز التفعيل (Password/Code)") },
                                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, tint = Color.Gray) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("login_code_input"),
                                         keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                         keyboardActions = KeyboardActions(onDone = {
                                             focusManager.clearFocus()
                                             keyboardController?.hide()
                                         }),
                                        singleLine = true,
                                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { passwordVisible = !passwordVisible },
                                                modifier = Modifier.testTag("login_password_visibility_toggle")
                                            ) {
                                                Icon(
                                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (passwordVisible) "إخفاء كلمة المرور" else "إظهار كلمة المرور",
                                                    tint = Color.Gray
                                                )
                                            }
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF514477),
                                            unfocusedBorderColor = Color(0xFF514477)
                                        )
                                    )

                                    Spacer(modifier = Modifier.height(submitSpacing))
                                     Button(
                                        onClick = {
                                            val uName = usernameInput.trim()
                                            val pwd = codeInput.trim()
                                            if (uName.isEmpty()) {
                                                loginMessage = "الرجاء كتابة اسم المستخدم أولاً."
                                                return@Button
                                            }
                                            if (pwd.isEmpty()) {
                                                loginMessage = "الرجاء كتابة الباسوورد / رمز التفعيل."
                                                return@Button
                                            }
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            coroutineScope.launch {
                                                kotlinx.coroutines.delay(200)
                                                if (uName.contains("@") || uName.equals("hama", ignoreCase = true)) {
                                                    val result = viewModel.loginAdmin(uName, pwd)
                                                    if (result.isSuccess) {
                                                        loginMessage = "تم التحقق من حساب الإدارة وصلاحيته بنجاح."
                                                        kotlinx.coroutines.delay(200)
                                                        onAdminLogin()
                                                    } else {
                                                        loginMessage = result.exceptionOrNull()?.message ?: "تعذر التحقق من صلاحية المدير."
                                                    }
                                                } else {
                                                    val checked = viewModel.login(uName, pwd)
                                                    if (checked) {
                                                        loginMessage = "تم التحقق من الحساب وتفعيل باقة الاشتراك بنجاح!"
                                                        kotlinx.coroutines.delay(200)
                                                        onBack()
                                                    } else {
                                                        loginMessage = "خطأ: اسم المستخدم أو رمز الاشتراك غير صحيح!"
                                                    }
                                                }
                                            }
                                        },

                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF514477)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .tvFocus(shape = RoundedCornerShape(8.dp))
                                            .testTag("login_submit_btn")
                                    ) {
                                        Text("تفعيل تسجيل الدخول الآن", color = Color.White, fontWeight = FontWeight.Bold)
                                    }

                                    if (loginMessage.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = loginMessage,
                                            color = if (loginMessage.contains("خطأ") || loginMessage.contains("الرجاء")) Color(0xFFFF5252) else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // RIGHT: Telegram Button Promo card
                    Box(
                        modifier = Modifier
                            .weight(0.8f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF171033).copy(alpha = 0.9f))
                            .border(1.dp, Color(0xFF514477), RoundedCornerShape(16.dp))
                            .padding(cardPaddingValue),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Send,
                                contentDescription = "Telegram",
                                tint = Color(0xFFB8B1D0),
                                modifier = Modifier.size(if (screenHeight < 480.dp) 40.dp else 56.dp)
                            )
                            Spacer(modifier = Modifier.height(fieldSpacing))
                            Text(
                                "احصل على الكود المجاني لتفعيل باقتك",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "يمكنك الانضمام مباشرة إلى قناتنا الرسمية على تلغرام للحصول على آخر الأكواد المجانية والاشتراكات المتجددة مجاناً بالكامل.",
                                color = Color.LightGray,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(submitSpacing))
                            Button(
                                onClick = {
                                    uriHandler.openUri("https://t.me/KCHELLALA64TV")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF514477)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .tvFocus(shape = RoundedCornerShape(8.dp))
                                    .testTag("get_free_code_btn")
                            ) {
                                Text("احصل على الكود المجاني", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.Gray, fontSize = 13.sp)
        Text(text = value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
