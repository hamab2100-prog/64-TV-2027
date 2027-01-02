package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SubscriberAccount
import com.example.data.SubscriberAccountsRepository
import com.example.ui.IPTVViewModel
import kotlinx.coroutines.launch

private val AccountsBg = Color(0xFF080706)
private val AccountsCard = Color(0xFF17110D)
private val AccountsRaised = Color(0xFF241B15)
private val AccountsAccent = Color(0xFFA66131)
private val AccountsMuted = Color(0xFFA6A3A4)
private val AccountsPlans = listOf(
    "month_1" to "شهر واحد",
    "months_3" to "3 أشهر",
    "months_6" to "6 أشهر",
    "year_1" to "سنة واحدة",
    "lifetime" to "مدى الحياة"
)

@Composable
fun SubscriberAccountsScreen(
    viewModel: IPTVViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val repository = remember { SubscriberAccountsRepository() }
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf(emptyList<SubscriberAccount>()) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SubscriberAccount?>(null) }

    fun loadAccounts() {
        scope.launch {
            loading = true
            error = null
            try {
                val token = viewModel.adminAccessToken()
                    ?: throw IllegalStateException("جلسة المدير غير متاحة. أعد تسجيل الدخول.")
                accounts = repository.listAccounts(token)
            } catch (e: Exception) {
                error = e.message ?: "تعذر تحميل حسابات المشتركين."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { loadAccounts() }

    Column(
        modifier = Modifier.fillMaxSize().background(AccountsBg).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = AccountsAccent)
            }
            Column(Modifier.weight(1f)) {
                Text("حسابات المشتركين", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("كل حساب يحصل على كامل المحتوى المنشور في Supabase", color = AccountsMuted, fontSize = 12.sp)
            }
            Button(
                onClick = { editing = null; editorOpen = true },
                colors = ButtonDefaults.buttonColors(containerColor = AccountsAccent)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(5.dp))
                Text("إنشاء اشتراك")
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = AccountsCard),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.People, tint = AccountsAccent, contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text("إجمالي الحسابات", color = AccountsMuted, fontSize = 12.sp)
                    Text(accounts.size.toString(), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { loadAccounts() }, enabled = !loading) { Text("تحديث", color = AccountsAccent) }
            }
        }

        if (error != null) {
            Text(error.orEmpty(), color = Color(0xFFE28B7B), fontSize = 13.sp)
        }
        if (loading) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = AccountsAccent)
                Text("جارٍ تحميل الحسابات...", color = AccountsMuted)
            }
        } else if (accounts.isEmpty()) {
            Text("لا توجد حسابات مشتركين حالياً.", color = AccountsMuted, modifier = Modifier.padding(16.dp))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(accounts, key = { it.userId }) { account ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = AccountsCard),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(account.username, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("المدة: ${planLabel(account.subscriptionPlan)}", color = AccountsMuted, fontSize = 12.sp)
                                Text(
                                    if (account.expiresAt == null) "الانتهاء: غير محدود" else "الانتهاء: ${account.expiresAt.take(10)}",
                                    color = AccountsMuted,
                                    fontSize = 12.sp
                                )
                                Text(
                                    if (account.status == "active") "الحالة: نشط" else "الحالة: موقوف",
                                    color = if (account.status == "active") Color(0xFF7CBA8A) else Color(0xFFE28B7B),
                                    fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = { editing = account; editorOpen = true }) {
                                Icon(Icons.Default.Edit, contentDescription = null, tint = AccountsAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("تعديل", color = AccountsAccent)
                            }
                        }
                    }
                }
            }
        }
    }

    if (editorOpen) {
        AccountEditorDialog(
            account = editing,
            saving = saving,
            onDismiss = { if (!saving) editorOpen = false },
            onSave = { username, password, plan, active ->
                scope.launch {
                    saving = true
                    error = null
                    try {
                        val token = viewModel.adminAccessToken()
                            ?: throw IllegalStateException("جلسة المدير غير متاحة. أعد تسجيل الدخول.")
                        if (editing == null) {
                            repository.createAccount(username, password, plan, token)
                        } else {
                            repository.updateAccount(
                                userId = editing!!.userId,
                                plan = plan,
                                status = if (active) "active" else "suspended",
                                adminToken = token
                            )
                        }
                        editorOpen = false
                        loadAccounts()
                    } catch (e: Exception) {
                        error = e.message ?: "تعذر حفظ الاشتراك."
                    } finally {
                        saving = false
                    }
                }
            }
        )
    }
}

@Composable
private fun AccountEditorDialog(
    account: SubscriberAccount?,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (username: String, password: String, plan: String, active: Boolean) -> Unit
) {
    var username by remember(account?.userId) { mutableStateOf(account?.username.orEmpty()) }
    var password by remember(account?.userId) { mutableStateOf("") }
    var plan by remember(account?.userId) { mutableStateOf(account?.subscriptionPlan ?: "month_1") }
    var active by remember(account?.userId) { mutableStateOf(account?.status != "suspended") }
    var menuExpanded by remember { mutableStateOf(false) }
    val planText = planLabel(plan)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AccountsCard,
        title = {
            Text(if (account == null) "إنشاء اشتراك جديد" else "تعديل الاشتراك", color = Color.White)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("اسم المستخدم") },
                    singleLine = true,
                    readOnly = account != null
                )
                if (account == null) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("كلمة المرور (8 أحرف على الأقل)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
                Surface(color = AccountsRaised, shape = RoundedCornerShape(10.dp)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("مدة الاشتراك", color = AccountsMuted, fontSize = 12.sp)
                        TextButton(onClick = { menuExpanded = true }) {
                            Text(planText, color = AccountsAccent, fontWeight = FontWeight.Bold)
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            AccountsPlans.forEach { (value, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = { plan = value; menuExpanded = false }
                                )
                            }
                        }
                    }
                }
                if (account != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("الحساب نشط", color = Color.White, modifier = Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
                Text(
                    "سيحصل هذا الحساب على جميع القنوات والأفلام والمسلسلات المنشورة والمتاحة في Supabase تلقائياً.",
                    color = AccountsMuted,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(username, password, plan, active) },
                enabled = !saving && username.isNotBlank() && (account != null || password.length >= 8),
                colors = ButtonDefaults.buttonColors(containerColor = AccountsAccent)
            ) {
                if (saving) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White)
                else Text(if (account == null) "إنشاء" else "حفظ التعديل")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("إلغاء", color = AccountsMuted) }
        }
    )
}

private fun planLabel(plan: String): String =
    AccountsPlans.firstOrNull { it.first == plan }?.second ?: plan
