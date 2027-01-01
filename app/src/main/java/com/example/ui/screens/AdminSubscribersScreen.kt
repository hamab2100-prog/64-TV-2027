package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SubscriberAccount
import com.example.data.SubscriberAdminRepository
import com.example.data.SubscriberCatalog
import com.example.data.SubscriberCatalogItem
import kotlinx.coroutines.launch

private val SubscriberGold = AdminPalette.AccentRed
private val SubscriberSurface = AdminPalette.Surface
private val SubscriberElevated = AdminPalette.SurfaceElevated
private val SubscriberMuted = AdminPalette.TextMuted

private val subscriptionPlans = listOf(
    "month_1" to "شهر واحد",
    "months_3" to "3 أشهر",
    "months_6" to "6 أشهر",
    "year_1" to "سنة كاملة",
    "lifetime" to "مدى الحياة"
)

// Manager-only subscription workspace: every grant is stored centrally in Supabase.
@Composable
internal fun AdminSubscribersScreen(
    adminAccessToken: String?,
    onSyncCatalog: suspend () -> Result<String>
) {
    val repository = remember { SubscriberAdminRepository() }
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf<List<SubscriberAccount>>(emptyList()) }
    var catalog by remember { mutableStateOf(SubscriberCatalog(emptyList(), emptyList())) }
    var isLoading by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isSyncingCatalog by remember { mutableStateOf(false) }
    var isCatalogLoaded by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    var editingUserId by remember { mutableStateOf<String?>(null) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf("month_1") }
    var status by remember { mutableStateOf("active") }
    var planMenuExpanded by remember { mutableStateOf(false) }
    var selectedContentTypes by remember { mutableStateOf(setOf("live_tv", "movie", "series")) }
    var pendingDelete by remember { mutableStateOf<SubscriberAccount?>(null) }
    var isDeleting by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    suspend fun reloadData() {
        val token = adminAccessToken.orEmpty()
        if (token.isBlank()) {
            message = "جلسة المدير غير متاحة. أعد تسجيل الدخول."
            return
        }
        isLoading = true
        val errors = mutableListOf<String>()
        try {
            // Load the account list independently: a catalog failure must never hide existing subscriptions.
            try {
                accounts = repository.loadAccounts(token)
            } catch (error: Exception) {
                errors += error.message ?: "تعذر تحميل قائمة الاشتراكات."
            }
            try {
                catalog = repository.loadCatalog(token)
                isCatalogLoaded = true
            } catch (error: Exception) {
                isCatalogLoaded = false
                errors += error.message ?: "تعذر تحميل كتالوج المحتوى."
            }
            message = if (errors.isEmpty()) {
                "تم تحديث الحسابات وكتالوج المحتوى."
            } else {
                errors.joinToString(" • ")
            }
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(adminAccessToken) {
        reloadData()
    }

    val visibleItems = remember(catalog, selectedContentTypes, search) {
        val source = buildList {
            if ("live_tv" in selectedContentTypes) addAll(catalog.liveChannels)
            if ("movie" in selectedContentTypes) addAll(catalog.mediaItems.filter { it.type == "movie" })
            if ("series" in selectedContentTypes) addAll(catalog.mediaItems.filter { it.type == "series" })
        }
        source.filter { search.isBlank() || it.title.contains(search.trim(), ignoreCase = true) }
            .take(750)
    }

    fun resetForm() {
        editingUserId = null
        username = ""
        password = ""
        plan = "month_1"
        status = "active"
        selectedIds = emptySet()
        search = ""
        message = "نموذج إنشاء حساب جديد جاهز."
    }

    fun saveAccount() {
        val token = adminAccessToken.orEmpty()
        if (token.isBlank()) {
            message = "جلسة المدير غير متاحة."
            return
        }
        scope.launch {
            isSaving = true
            try {
                val currentId = editingUserId
                if (currentId == null) {
                    if (!isCatalogLoaded) {
                        message = "حدّث كتالوج المحتوى أولاً قبل إنشاء حساب جديد."
                        isSaving = false
                        return@launch
                    }
                    if (password.length < 8) {
                        message = "أدخل كلمة مرور لا تقل عن 8 أحرف."
                        isSaving = false
                        return@launch
                    }
                    repository.createAccount(
                        accessToken = token,
                        username = username,
                        password = password,
                        plan = plan,
                        liveIds = selectedIds.intersect(catalog.liveChannels.map { it.id }.toSet()),
                        mediaIds = selectedIds.intersect(catalog.mediaItems.map { it.id }.toSet())
                    )
                    accounts = repository.loadAccounts(token)
                    password = ""
                    resetForm()
                    message = "تم إنشاء الحساب وحفظ المحتوى المسموح به."
                } else {
                    repository.updateAccount(token, currentId, plan, status)
                    if (isCatalogLoaded) {
                        repository.setContent(
                            token,
                            currentId,
                            selectedIds.intersect(catalog.liveChannels.map { it.id }.toSet()),
                            selectedIds.intersect(catalog.mediaItems.map { it.id }.toSet())
                        )
                    }
                    if (password.isNotBlank()) repository.resetPassword(token, currentId, password)
                    password = ""
                    accounts = repository.loadAccounts(token)
                    message = if (isCatalogLoaded) {
                        "تم تحديث الاشتراك والمحتوى للحساب."
                    } else {
                        "تم تحديث بيانات الاشتراك. لم تتغير صلاحيات المحتوى لأن الكتالوج غير محمّل."
                    }
                }
            } catch (error: Exception) {
                message = error.message ?: "تعذر حفظ الحساب."
            } finally {
                isSaving = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = SubscriberGold, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Text("حسابات المشتركين", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("إنشاء حسابات الدخول وتحديد مدة الاشتراك والمحتوى المسموح", color = SubscriberMuted, fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        isSyncingCatalog = true
                        val result = onSyncCatalog()
                        result.onSuccess { success ->
                            message = success
                            reloadData()
                        }.onFailure { error ->
                            message = error.message ?: "تعذرت مزامنة محتوى CS3."
                        }
                        isSyncingCatalog = false
                    }
                },
                enabled = !isSyncingCatalog && !isSaving,
                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                border = BorderStroke(1.dp, SubscriberGold.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SubscriberGold)
            ) {
                if (isSyncingCatalog) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = SubscriberGold, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(5.dp))
                Text("مزامنة المحتوى")
            }
            OutlinedButton(
                onClick = { scope.launch { reloadData() } },
                enabled = !isLoading && !isSyncingCatalog,
                modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                border = BorderStroke(1.dp, SubscriberMuted.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SubscriberMuted)
            ) {
                Text("تحديث")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Card(
                modifier = Modifier.adminSectionMotion().weight(0.95f),
                colors = CardDefaults.cardColors(containerColor = SubscriberSurface),
                border = BorderStroke(1.dp, SubscriberGold.copy(alpha = 0.25f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        if (editingUserId == null) "إنشاء حساب جديد" else "تعديل حساب المشترك",
                        color = SubscriberGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase().filter { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '.' || ch == '_' || ch == '-' }.take(32) },
                        enabled = editingUserId == null,
                        label = { Text("اسم المستخدم") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = adminTextFieldColors()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(128) },
                        label = { Text(if (editingUserId == null) "كلمة المرور (8 أحرف على الأقل)" else "كلمة مرور جديدة (اختياري)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        colors = adminTextFieldColors()
                    )
                    Box {
                        OutlinedButton(
                            onClick = { planMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth().tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                            border = BorderStroke(1.dp, SubscriberGold.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text("مدة الاشتراك: ${subscriptionPlans.firstOrNull { it.first == plan }?.second ?: "شهر واحد"}")
                        }
                        DropdownMenu(
                            expanded = planMenuExpanded,
                            onDismissRequest = { planMenuExpanded = false },
                            modifier = Modifier.background(SubscriberElevated)
                        ) {
                            subscriptionPlans.forEach { (value, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, color = Color.White) },
                                    onClick = { plan = value; planMenuExpanded = false }
                                )
                            }
                        }
                    }
                    if (editingUserId != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = status == "active",
                                onClick = { status = "active" },
                                label = { Text("نشط") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF24533A), selectedLabelColor = Color.White)
                            )
                            FilterChip(
                                selected = status == "suspended",
                                onClick = { status = "suspended" },
                                label = { Text("موقوف") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF5B302A), selectedLabelColor = Color.White)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { saveAccount() },
                            enabled = !isSaving && !isLoading && username.isNotBlank(),
                            modifier = Modifier.weight(1f).tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                            colors = ButtonDefaults.buttonColors(containerColor = SubscriberGold, contentColor = Color.Black),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isSaving) CircularProgressIndicator(Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                            else {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (editingUserId == null) "إنشاء الحساب" else "حفظ التعديلات", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = { resetForm() },
                            modifier = Modifier.tvDashboardFocus(shape = RoundedCornerShape(10.dp)),
                            border = BorderStroke(1.dp, SubscriberMuted.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text("جديد", fontSize = 11.sp)
                        }
                    }
                    Text(
                        "تُحفظ كلمة المرور كقيمة مشتقة ومملحة PBKDF2؛ ولا تُخزّن كلمة المرور الأصلية.",
                        color = SubscriberMuted,
                        fontSize = 10.sp
                    )
                }
            }

            Card(
                modifier = Modifier.adminSectionMotion().weight(1.35f),
                colors = CardDefaults.cardColors(containerColor = SubscriberSurface),
                border = BorderStroke(1.dp, SubscriberGold.copy(alpha = 0.25f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("اختر محتوى هذا الاشتراك", color = SubscriberGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "لن يظهر للمشترك إلا المحتوى المحدد هنا، حتى لو كان التطبيق الأساسي يحتوي على عناصر أخرى.",
                        color = SubscriberMuted,
                        fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("live_tv" to "البث", "movie" to "الأفلام", "series" to "المسلسلات").forEach { (value, label) ->
                            FilterChip(
                                selected = value in selectedContentTypes,
                                onClick = {
                                    selectedContentTypes = if (value in selectedContentTypes) {
                                        selectedContentTypes - value
                                    } else {
                                        selectedContentTypes + value
                                    }
                                },
                                label = { Text(label, fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SubscriberGold.copy(alpha = 0.22f),
                                    selectedLabelColor = SubscriberGold,
                                    labelColor = SubscriberMuted
                                )
                            )
                        }
                    }
                    Text("يمكن اختيار نوع واحد أو أكثر في الاشتراك نفسه.", color = SubscriberMuted, fontSize = 10.sp)
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("بحث في المحتوى") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = adminTextFieldColors()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("العناصر: ${visibleItems.size}  •  المحدد: ${visibleItems.count { it.id in selectedIds }}", color = SubscriberMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { selectedIds = selectedIds + visibleItems.map { it.id } }) {
                            Text("تحديد الظاهر", color = SubscriberGold, fontSize = 10.sp)
                        }
                        TextButton(onClick = { selectedIds = selectedIds - visibleItems.map { it.id }.toSet() }) {
                            Text("إلغاء الظاهر", color = SubscriberMuted, fontSize = 10.sp)
                        }
                    }
                    if (visibleItems.isEmpty()) {
                        Text(
                            if (isLoading) "جاري تحميل الكتالوج..." else "لا توجد عناصر في هذا القسم داخل كتالوج Supabase. نفّذ مزامنة المحتوى من غرفة المدير أولاً.",
                            color = SubscriberMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        visibleItems.forEach { item ->
                            SubscriberContentRow(
                                item = item,
                                checked = item.id in selectedIds,
                                onChecked = { checked ->
                                    selectedIds = if (checked) selectedIds + item.id else selectedIds - item.id
                                }
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.adminSectionMotion().fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SubscriberSurface),
            border = BorderStroke(1.dp, SubscriberGold.copy(alpha = 0.2f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الحسابات المنشأة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("${accounts.size} حساب", color = SubscriberGold, fontSize = 11.sp)
                    TextButton(
                        enabled = !isLoading,
                        onClick = { scope.launch { reloadData() } }
                    ) {
                        Text(if (isLoading) "جارٍ التحديث..." else "تحديث", color = SubscriberGold, fontSize = 10.sp)
                    }
                }
                if (accounts.isEmpty()) {
                    Text("لا توجد حسابات مشترِكين بعد.", color = SubscriberMuted, fontSize = 11.sp)
                } else {
                    accounts.forEach { account ->
                        SubscriberAccountRow(
                            account = account,
                            onEdit = {
                                val token = adminAccessToken.orEmpty()
                                scope.launch {
                                    try {
                                        val detail = repository.loadAccountContent(token, account.userId)
                                        editingUserId = account.userId
                                        username = account.username
                                        plan = account.plan
                                        status = account.status
                                        password = ""
                                        selectedIds = detail.liveChannelIds + detail.mediaContentIds
                                        message = "تم تحميل صلاحيات ${account.username}. عدّل المحتوى ثم احفظ."
                                    } catch (error: Exception) {
                                        message = error.message ?: "تعذر تحميل صلاحيات الحساب."
                                    }
                                }
                            },
                            onToggleStatus = {
                                val token = adminAccessToken.orEmpty()
                                scope.launch {
                                    try {
                                        repository.updateAccount(
                                            token, account.userId, account.plan,
                                            if (account.status == "active") "suspended" else "active"
                                        )
                                        accounts = repository.loadAccounts(token)
                                        message = if (account.status == "active") "تم إيقاف الحساب." else "تم تفعيل الحساب."
                                    } catch (error: Exception) {
                                        message = error.message ?: "تعذر تغيير حالة الحساب."
                                    }
                                }
                            },
                            onDelete = { pendingDelete = account }
                        )
                    }
                }
            }
        }

        if (message.isNotBlank()) {
            Surface(
                color = SubscriberElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, SubscriberGold.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(message, color = SubscriberMuted, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
            }
        }
    }

    pendingDelete?.let { account ->
        AlertDialog(
            onDismissRequest = { if (!isDeleting) pendingDelete = null },
            title = { Text("حذف اشتراك المشترك؟", color = Color.White) },
            text = { Text("سيتم حذف حساب ${account.username} وصلاحيات المحتوى المرتبطة به، ولن يتمكن من تسجيل الدخول مجدداً.", color = SubscriberMuted) },
            confirmButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = {
                        val token = adminAccessToken.orEmpty()
                        scope.launch {
                            isDeleting = true
                            try {
                                repository.deleteAccount(token, account.userId)
                                accounts = repository.loadAccounts(token)
                                if (editingUserId == account.userId) resetForm()
                                message = "تم حذف اشتراك ${account.username}."
                                pendingDelete = null
                            } catch (error: Exception) {
                                message = error.message ?: "تعذر حذف الاشتراك."
                            } finally {
                                isDeleting = false
                            }
                        }
                    }
                ) { Text(if (isDeleting) "جارٍ الحذف..." else "حذف نهائي", color = Color(0xFFFF8A80)) }
            },
            dismissButton = {
                TextButton(enabled = !isDeleting, onClick = { pendingDelete = null }) {
                    Text("إلغاء", color = Color.White)
                }
            },
            containerColor = SubscriberSurface
        )
    }
}

@Composable
private fun SubscriberContentRow(
    item: SubscriberCatalogItem,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(SubscriberElevated)
            .tvDashboardFocus(shape = RoundedCornerShape(9.dp), scaleFactor = 1.01f)
            .clickable { onChecked(!checked) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChecked,
            colors = CheckboxDefaults.colors(
                checkedColor = SubscriberGold,
                uncheckedColor = SubscriberMuted,
                checkmarkColor = Color.Black
            )
        )
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) Text(item.subtitle, color = SubscriberMuted, fontSize = 9.sp)
        }
        Text(
            when (item.type) {
                "live_tv" -> "بث"
                "movie" -> "فيلم"
                "series" -> "مسلسل"
                else -> ""
            },
            color = SubscriberGold,
            fontSize = 9.sp
        )
    }
}

@Composable
private fun SubscriberAccountRow(
    account: SubscriberAccount,
    onEdit: () -> Unit,
    onToggleStatus: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SubscriberElevated, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(account.username, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(
                if (account.plan == "lifetime") "مدى الحياة" else "${planLabel(account.plan)} • ${account.expiresAt?.substringBefore("T") ?: "—"}",
                color = SubscriberMuted,
                fontSize = 10.sp
            )
        }
        Surface(
            color = if (account.status == "active") Color(0xFF1E4A32) else Color(0xFF4C2B27),
            shape = RoundedCornerShape(20.dp)
        ) {
            Text(
                if (account.status == "active") "نشط" else "موقوف",
                color = if (account.status == "active") Color(0xFF9BE0B2) else Color(0xFFFFB6A7),
                fontSize = 9.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
        TextButton(onClick = onEdit) { Text("تعديل", color = SubscriberGold, fontSize = 10.sp) }
        TextButton(onClick = onToggleStatus) {
            Text(if (account.status == "active") "إيقاف" else "تفعيل", color = SubscriberMuted, fontSize = 10.sp)
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "حذف الاشتراك", tint = Color(0xFFFF8A80), modifier = Modifier.size(17.dp))
        }
    }
}

private fun planLabel(plan: String): String =
    subscriptionPlans.firstOrNull { it.first == plan }?.second ?: "اشتراك"
