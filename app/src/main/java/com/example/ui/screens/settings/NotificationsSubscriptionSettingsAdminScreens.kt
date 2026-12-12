package com.example.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.config.UserPreferences
import com.example.core.util.CurrencyFormatter
import com.example.core.util.DateUtils
import com.example.core.util.L10n
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState
import com.example.ui.viewmodel.HisabNexaViewModel

@Composable
fun NotificationsScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val t = L10n.of(languageCode)
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "${t.notifications} (${state.notifications.count { !it.isRead }})",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (state.notifications.isEmpty()) {
            EmptyStateView(
                t.notifications,
                if (languageCode == "bn") "নতুন বিক্রি, কম স্টক, পেমেন্ট ও সাবস্ক্রিপশনের নোটিফিকেশন এখানে দেখা যাবে।"
                else "Notifications for sales, low stock, payments, and subscriptions appear here."
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.notifications) { n ->
                    HisabNexaCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { if (!n.isRead) vm.markNotificationRead(n.id) }
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(n.title, fontWeight = FontWeight.Bold, color = if (n.isRead) MaterialTheme.colorScheme.onSurface else PrimaryBlue)
                                Text(n.message, style = MaterialTheme.typography.bodySmall)
                                Text(DateUtils.shortDate(n.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!n.isRead) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(RoyalBlue))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn"
) {
    val t = L10n.of(languageCode)
    val biz = state.activeBusiness
    val daysLeft = DateUtils.remainingDays(biz?.subscriptionExpiresAt)
    var method by remember { mutableStateOf("bkash") }
    var sender by remember { mutableStateOf("") }
    var trxId by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(t.subscription, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("${t.annualSubscription} — ${CurrencyFormatter.bdt(state.appSettings.subscriptionPrice)} / ${state.appSettings.subscriptionDurationMonths}m", fontWeight = FontWeight.Bold)
                        Text("${DateUtils.shortDate(biz?.subscriptionExpiresAt)} (${daysLeft ?: 0} days)", style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPillBadge(biz?.subscriptionStatus ?: "pending", SuccessGreen)
                }
            }
        }
        item {
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Text(t.submitPaymentRef, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text("bKash: ${state.appSettings.bkashNumber.ifBlank { "-" }} | Nagad: ${state.appSettings.nagadNumber.ifBlank { "-" }} | Rocket: ${state.appSettings.rocketNumber.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("bkash", "nagad", "rocket").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.uppercase(), fontWeight = FontWeight.SemiBold) },
                            colors = hisabBlueChipColors()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = sender, onValueChange = { sender = it }, label = { Text(t.senderMobile) }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = trxId, onValueChange = { trxId = it }, label = { Text(t.trxId) }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(10.dp))
                GradientPrimaryButton(t.submitForReview, onClick = { vm.submitSubscriptionPayment(method, sender, trxId, "renewal") }, modifier = Modifier.fillMaxWidth())
            }
        }
        items(state.subscriptionHistory) { h ->
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("${CurrencyFormatter.bdt(h.planPrice)} • ${h.durationMonths}m", fontWeight = FontWeight.Bold)
                        Text("${DateUtils.shortDate(h.startDate)} → ${DateUtils.shortDate(h.expiryDate)}", style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPillBadge(h.status, RoyalBlue)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    userPrefs: UserPreferences,
    onLogout: () -> Unit
) {
    val t = L10n.of(userPrefs.languageCode)
    var bizName by remember(state.activeBusiness) { mutableStateOf(state.activeBusiness?.name.orEmpty()) }
    var bizPhone by remember(state.activeBusiness) { mutableStateOf(state.activeBusiness?.phone.orEmpty()) }
    var bizAddress by remember(state.activeBusiness) { mutableStateOf(state.activeBusiness?.address.orEmpty()) }
    var pickedLogoUri by remember(state.activeBusiness?.id, state.activeBusiness?.logoUrl) { mutableStateOf<Uri?>(null) }
    var showAddSalesmanDialog by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedLogoUri = uri
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(t.settingsTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                Text(t.themeAndLanguage, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(t.darkModeLabel, style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = userPrefs.isDarkMode, onCheckedChange = { vm.toggleDarkMode(it) })
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(t.languageLabel, style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = userPrefs.languageCode == "bn",
                        onClick = { vm.setLanguage("bn") },
                        label = { Text("বাংলা (Bangla)", fontWeight = FontWeight.SemiBold) },
                        colors = hisabBlueChipColors()
                    )
                    FilterChip(
                        selected = userPrefs.languageCode == "en",
                        onClick = { vm.setLanguage("en") },
                        label = { Text("English", fontWeight = FontWeight.SemiBold) },
                        colors = hisabBlueChipColors()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(t.accentColorLabel, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                    AccentPreset.entries.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(preset.primary)
                                .border(
                                    width = if (userPrefs.accentPreset == preset) 3.dp else 1.dp,
                                    color = if (userPrefs.accentPreset == preset) CyanAccent else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { vm.setAccentPreset(preset) }
                        )
                    }
                }
            }
        }

        if (state.capabilities.canManageSettings) {
            item {
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Text(t.businessProfileLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .clickable {
                                logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val logoModel: Any? = pickedLogoUri ?: state.activeBusiness?.logoUrl?.takeIf { it.isNotBlank() }
                        if (logoModel != null) {
                            AsyncImage(
                                model = logoModel,
                                contentDescription = t.shopLogoLabel,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.5.dp, PrimaryBlue.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                                contentDescription = t.shopLogoLabel,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.5.dp, PrimaryBlue.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.shopLogoLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = {
                                    logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.testTag("upload_shop_logo_btn")
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (logoModel != null) t.changeShopLogoBtn else t.uploadShopLogoBtn,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text(t.businessNameReq) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = bizPhone, onValueChange = { bizPhone = it }, label = { Text(t.businessPhoneReq) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = bizAddress, onValueChange = { bizAddress = it }, label = { Text(t.businessAddress) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(10.dp))
                    GradientPrimaryButton(
                        t.saveBusinessInfo,
                        onClick = { vm.updateBusinessProfile(bizName, bizPhone, bizAddress, pickedLogoUri) },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "save_business_profile_btn"
                    )
                }
            }
        }

        if (state.capabilities.canManageStaff) {
            item {
                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t.staffPermissionsLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Button(
                            onClick = { showAddSalesmanDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White),
                            modifier = Modifier.testTag("settings_add_salesman_btn")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = t.addSalesman, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t.addSalesman, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val staffList = state.members.filter { it.roleId != "business_owner" }
                    if (staffList.isEmpty()) {
                        Text(
                            t.noSalesmenYet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        staffList.forEach { m ->
                            var canCost by remember(m.id) { mutableStateOf(m.customPermissions["view_purchase_price"] ?: false) }
                            var canEditPrice by remember(m.id) { mutableStateOf(m.customPermissions["edit_sale_price"] ?: true) }
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                m.staffName.ifBlank { m.userId.take(8) },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (m.staffPhone.isNotBlank()) {
                                                Text(
                                                    m.staffPhone,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = PrimaryBlue,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            StatusPillBadge(m.roleId.replace("_", " ").uppercase(), PrimaryBlue)
                                            IconButton(onClick = { vm.removeSalesmanMember(m.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = t.removeSalesman, tint = ErrorRed)
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                        Checkbox(checked = canCost, onCheckedChange = {
                                            canCost = it
                                            vm.updateMemberPermissions(m.id, m.roleId, m.customPermissions + ("view_purchase_price" to it))
                                        })
                                        Text(t.purchasePriceLabel, style = MaterialTheme.typography.bodySmall)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Checkbox(checked = canEditPrice, onCheckedChange = {
                                            canEditPrice = it
                                            vm.updateMemberPermissions(m.id, m.roleId, m.customPermissions + ("edit_sale_price" to it))
                                        })
                                        Text(t.customSellingPrice, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed)
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("${t.logout} (${state.profile?.mobileNumber ?: userPrefs.phone.ifBlank { "" }})", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showAddSalesmanDialog) {
        AddSalesmanDialog(
            vm = vm,
            state = state,
            languageCode = userPrefs.languageCode,
            onDismiss = { showAddSalesmanDialog = false }
        )
    }
}

@Composable
fun AddSalesmanDialog(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String,
    onDismiss: () -> Unit
) {
    val t = L10n.of(languageCode)
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(t.addSalesman, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = t.close)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (languageCode == "bn")
                        "সেলসম্যানের নাম, মোবাইল নম্বর ও পাসওয়ার্ড দিন। সেলসম্যান এই নম্বর ও পাসওয়ার্ড দিয়ে লগইন করে বিক্রি, কাস্টমার ও পণ্য দেখতে পারবে (লাভ বা ক্রয়মূল্য দেখবে না)।"
                    else
                        "Enter salesman's name, mobile number & password. They can log in to sell, manage customers & stock (profit & purchase costs stay hidden).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; localError = null },
                    label = { Text(t.salesmanNameReq) },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("salesman_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; localError = null },
                    label = { Text(t.salesmanPhoneReq) },
                    leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("salesman_phone_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; localError = null },
                    label = { Text(t.salesmanPassReq) },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = t.passwordLabel
                            )
                        }
                    },
                    visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("salesman_password_input")
                )
                if (!localError.isNullOrBlank()) {
                    Text(localError.orEmpty(), color = ErrorRed, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        fullName.isBlank() -> localError = if (languageCode == "bn") "সেলসম্যানের নাম লিখুন" else "Please enter salesman name"
                        !com.example.core.util.PhoneUtils.isValid(phone) -> localError = if (languageCode == "bn") "সঠিক ১১ ডিজিটের মোবাইল নম্বর দিন" else "Enter valid mobile number"
                        password.length < 6 -> localError = if (languageCode == "bn") "পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে" else "Password must be at least 6 characters"
                        else -> vm.createSalesmanAccount(fullName, phone, password, onSuccess = onDismiss)
                    }
                },
                enabled = !state.isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue, contentColor = Color.White),
                modifier = Modifier.testTag("save_salesman_btn")
            ) {
                if (state.isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(t.createSalesmanBtn, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(t.cancel)
            }
        }
    )
}

@Composable
fun SuperAdminScreen(
    vm: HisabNexaViewModel,
    state: HisabNexaUiState,
    languageCode: String = "bn",
    onLogout: () -> Unit = { vm.logout() }
) {
    val t = L10n.of(languageCode)
    if (state.profile?.systemRole != "super_admin") {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Access denied: authorized Super Admin required.", color = ErrorRed, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onLogout) {
                    Text(t.logout)
                }
            }
        }
        return
    }

    var adminTab by remember { mutableIntStateOf(0) }
    val businesses = state.adminBusinesses
    val activeCount = businesses.count { it.subscriptionStatus == "active" }
    val pendingCount = businesses.count { it.subscriptionStatus == "pending" }
    val processingCount = businesses.count { it.subscriptionStatus == "processing" }
    val rejectedCount = businesses.count { it.subscriptionStatus == "rejected" }
    val expiredCount = businesses.count { it.subscriptionStatus == "expired" }
    val suspendedCount = businesses.count { it.subscriptionStatus == "suspended" }
    val verifiedRevenue = state.subscriptionRequests.filter { it.status == "approved" }.sumOf { it.amount }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(t.superAdmin, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                val adminEmail = state.profile?.email.orEmpty()
                if (adminEmail.isNotBlank()) {
                    Text(adminEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.refreshSuperAdminData() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh admin")
                }
                TextButton(
                    onClick = onLogout,
                    modifier = Modifier.testTag("admin_panel_logout_button")
                ) {
                    Icon(Icons.Rounded.Logout, contentDescription = t.logout, tint = ErrorRed, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(t.logout, color = ErrorRed)
                }
            }
        }
        TabRow(selectedTabIndex = adminTab) {
            Tab(selected = adminTab == 0, onClick = { adminTab = 0 }, text = { Text("Overview") })
            Tab(selected = adminTab == 1, onClick = { adminTab = 1 }, text = { Text("Requests (${state.subscriptionRequests.size})") })
            Tab(selected = adminTab == 2, onClick = { adminTab = 2 }, text = { Text(t.settings) })
            Tab(selected = adminTab == 3, onClick = { adminTab = 3 }, text = { Text("Logs") })
        }
        Spacer(modifier = Modifier.height(12.dp))

        when (adminTab) {
            0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard("Registered Users", "${state.adminProfiles.size}", Icons.Rounded.People, PrimaryBlue, modifier = Modifier.weight(1f))
                        KpiStatCard("Verified Revenue", CurrencyFormatter.bdt(verifiedRevenue), Icons.Rounded.Verified, SuccessGreen, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard("Active", "$activeCount", Icons.Rounded.CheckCircle, SuccessGreen, modifier = Modifier.weight(1f))
                        KpiStatCard("Pending / Proc", "${pendingCount + processingCount}", Icons.Rounded.HourglassTop, WarningAmber, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiStatCard("Rejected / Exp", "${rejectedCount + expiredCount}", Icons.Rounded.Cancel, ErrorRed, modifier = Modifier.weight(1f))
                        KpiStatCard("Suspended", "$suspendedCount", Icons.Rounded.Block, ErrorRed, modifier = Modifier.weight(1f))
                    }
                }
                items(businesses) { biz ->
                    val remDays = DateUtils.remainingDays(biz.subscriptionExpiresAt)
                    HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(biz.name, fontWeight = FontWeight.Bold)
                                Text("${biz.phone} • ${DateUtils.shortDate(biz.createdAt)}", style = MaterialTheme.typography.bodySmall)
                                if (remDays != null) Text("$remDays days left", style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
                            }
                            StatusPillBadge(biz.subscriptionStatus, if (biz.subscriptionStatus == "active") SuccessGreen else WarningAmber)
                        }
                    }
                }
            }

            1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.subscriptionRequests) { req ->
                    HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${req.paymentMethod.uppercase()} • ${req.transactionId}", fontWeight = FontWeight.Bold)
                                Text("${req.senderNumber} • ${CurrencyFormatter.bdt(req.amount)} (${req.requestType})", style = MaterialTheme.typography.bodySmall)
                            }
                            StatusPillBadge(req.status, if (req.status == "approved") SuccessGreen else WarningAmber)
                        }
                        if (req.status != "approved") {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { vm.adminReviewSubscription(req.id, "approve") },
                                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                                ) { Text("Approve 12M") }
                                OutlinedButton(onClick = { vm.adminReviewSubscription(req.id, "processing") }) { Text("Processing") }
                                OutlinedButton(onClick = { vm.adminReviewSubscription(req.id, "reject", "Invalid payment reference") }) { Text("Reject", color = ErrorRed) }
                                OutlinedButton(onClick = { vm.adminReviewSubscription(req.id, "suspend") }) { Text("Suspend", color = ErrorRed) }
                            }
                        }
                    }
                }
            }

            2 -> {
                var bkash by remember(state.appSettings) { mutableStateOf(state.appSettings.bkashNumber) }
                var nagad by remember(state.appSettings) { mutableStateOf(state.appSettings.nagadNumber) }
                var rocket by remember(state.appSettings) { mutableStateOf(state.appSettings.rocketNumber) }
                var price by remember(state.appSettings) { mutableStateOf(state.appSettings.subscriptionPrice.toString()) }
                var months by remember(state.appSettings) { mutableStateOf(state.appSettings.subscriptionDurationMonths.toString()) }
                var instructions by remember(state.appSettings) { mutableStateOf(state.appSettings.paymentInstructions) }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().imePadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                            Text(t.officialPaymentNumbers, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = bkash, onValueChange = { bkash = it }, label = { Text("bKash Number") }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = nagad, onValueChange = { nagad = it }, label = { Text("Nagad Number") }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = rocket, onValueChange = { rocket = it }, label = { Text("Rocket Number") }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price (BDT)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = months, onValueChange = { months = it }, label = { Text("Months") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Payment Instructions") }, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(12.dp))
                            GradientPrimaryButton(t.save, onClick = {
                                vm.adminSaveAppSettings(bkash, nagad, rocket, price.toDoubleOrNull() ?: 1000.0, months.toIntOrNull() ?: 12, instructions)
                            }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            3 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.adminAuditLogs) { log ->
                    HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                        Text(log.action, fontWeight = FontWeight.Bold, color = PrimaryBlue)
                        Text("Admin: ${log.adminId.take(8)} • ${DateUtils.shortDate(log.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
