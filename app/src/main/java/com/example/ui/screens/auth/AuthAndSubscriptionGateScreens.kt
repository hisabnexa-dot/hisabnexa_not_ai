package com.example.ui.screens.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.util.CurrencyFormatter
import com.example.core.util.L10n
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.HisabNexaCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.SupabaseSetupBanner
import com.example.ui.theme.*
import com.example.ui.viewmodel.HisabNexaUiState

@Composable
fun SplashLoadingScreen(languageCode: String = "bn") {
    val t = L10n.of(languageCode)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_splash_screen),
            contentDescription = "HisabNexa Splash Screen",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.42f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            DeepNavy.copy(alpha = 0.78f),
                            DeepNavy.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                contentDescription = "HisabNexa Logo",
                modifier = Modifier
                    .size(74.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(4.dp),
                contentScale = ContentScale.Fit
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                t.appName,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Text(
                t.tagline,
                style = MaterialTheme.typography.titleMedium,
                color = CyanAccent,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator(
                color = CyanAccent,
                modifier = Modifier.size(30.dp),
                strokeWidth = 3.dp
            )
        }
    }
}

@Composable
fun AuthScreen(
    state: HisabNexaUiState,
    languageCode: String,
    onToggleLanguage: (String) -> Unit,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String) -> Unit,
    onOpenAdminLogin: () -> Unit
) {
    val t = L10n.of(languageCode)
    var isRegisterMode by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .systemBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 72.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilterChip(
                    selected = languageCode == "bn",
                    onClick = { onToggleLanguage(if (languageCode == "bn") "en" else "bn") },
                    label = { Text(if (languageCode == "bn") "বাংলা (English)" else "English (বাংলা)") },
                    leadingIcon = { Icon(Icons.Rounded.Translate, contentDescription = t.languageLabel, modifier = Modifier.size(16.dp)) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hisabnexa_logo),
                        contentDescription = "HisabNexa Brand Logo",
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        t.appName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = PrimaryBlue,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        t.taglineMarket,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!state.isSupabaseConfigured) {
                        Spacer(modifier = Modifier.height(16.dp))
                        SupabaseSetupBanner()
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(4.dp)
                        ) {
                            listOf(
                                false to t.login,
                                true to t.signUp
                            ).forEach { (reg, label) ->
                                val active = isRegisterMode == reg
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) PrimaryBlue else Color.Transparent)
                                        .clickable { isRegisterMode = reg },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        if (isRegisterMode) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text(t.fullNameRequired) },
                                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("register_name_input")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = {
                                Text("${t.phoneLabel}${if (isRegisterMode) " *" else ""}")
                            },
                            leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth_phone_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = {
                                Text("${t.passwordLabel}${if (isRegisterMode) " *" else ""}")
                            },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth_password_input")
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        GradientPrimaryButton(
                            text = when {
                                state.isBusy -> t.pleaseWait
                                isRegisterMode -> t.createAccountBtn
                                else -> t.signInBtn
                            },
                            onClick = {
                                if (isRegisterMode) onSignUp(fullName, phone, password)
                                else onSignIn(phone, password)
                            },
                            enabled = !state.isBusy && state.isSupabaseConfigured,
                            icon = if (isRegisterMode) Icons.Rounded.PersonAdd else Icons.Rounded.Login,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "auth_submit_button"
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        t.annualPlanFooter,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Discreet hidden Admin Login entry point in the bottom-right corner
        IconButton(
            onClick = onOpenAdminLogin,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(12.dp)
                .testTag("admin_login_corner_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.AdminPanelSettings,
                contentDescription = t.adminTitle,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun AdminLoginSetupScreen(
    state: HisabNexaUiState,
    languageCode: String = "bn",
    onAdminSetup: (String, String, String) -> Unit,
    onAdminSignIn: (String, String) -> Unit,
    onRetryStatusCheck: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val t = L10n.of(languageCode)

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("admin_portal_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = t.back
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                t.back,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(DeepNavy, PrimaryBlue))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = t.superAdmin,
                        tint = CyanAccent,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    t.adminTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = PrimaryBlue,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    t.adminSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                HisabNexaCard(modifier = Modifier.fillMaxWidth()) {
                    when {
                        !state.isSupabaseConfigured -> {
                            SupabaseSetupBanner()
                        }

                        state.isCheckingAdminStatus -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = PrimaryBlue)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    t.pleaseWait,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        state.isAdminInitialized == null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = ErrorRed,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    if (languageCode == "bn") "অ্যাডমিন স্ট্যাটাস যাচাই করা যাচ্ছে না। ইন্টারনেট সংযোগ পরীক্ষা করুন।" else "Unable to verify admin setup status. Check your connection.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                GradientPrimaryButton(
                                    text = t.retry,
                                    onClick = onRetryStatusCheck,
                                    icon = Icons.Rounded.Refresh,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "admin_status_retry_button"
                                )
                            }
                        }

                        state.isAdminInitialized == false -> {
                            Text(
                                t.firstTimeAdminSetup,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                t.firstTimeAdminDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text(t.adminEmailRequired) },
                                leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_setup_email_input")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(t.adminPasswordRequired) },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_setup_password_input")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text(t.confirmPasswordRequired) },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_setup_confirm_input")
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            GradientPrimaryButton(
                                text = if (state.isBusy) t.pleaseWait else t.createAdminBtn,
                                onClick = { onAdminSetup(email, password, confirmPassword) },
                                enabled = !state.isBusy,
                                icon = Icons.Rounded.VerifiedUser,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "admin_setup_submit_button"
                            )
                        }

                        else -> {
                            Text(
                                t.adminSignIn,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                t.adminSignInDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text(t.adminEmailRequired) },
                                leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_login_email_input")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(t.passwordLabel) },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_login_password_input")
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            GradientPrimaryButton(
                                text = if (state.isBusy) t.pleaseWait else t.signInAdminBtn,
                                onClick = { onAdminSignIn(email, password) },
                                enabled = !state.isBusy,
                                icon = Icons.Rounded.Login,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "admin_login_submit_button"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BusinessOnboardingScreen(
    state: HisabNexaUiState,
    languageCode: String = "bn",
    onToggleLanguage: (String) -> Unit = {},
    onCreateBusiness: (String, String, String) -> Unit,
    onLogout: () -> Unit
) {
    val t = L10n.of(languageCode)
    var bizName by remember { mutableStateOf("") }
    var bizPhone by remember { mutableStateOf(state.profile?.mobileNumber.orEmpty()) }
    var bizAddress by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${t.welcomeUser}, ${state.profile?.fullName.orEmpty()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onToggleLanguage(if (languageCode == "bn") "en" else "bn") }) {
                    Icon(Icons.Rounded.Translate, contentDescription = t.languageLabel, tint = PrimaryBlue)
                }
                TextButton(onClick = onLogout) { Text(t.logout, color = ErrorRed) }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        HisabNexaCard(modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp)) {
            Text(t.createBusinessTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = PrimaryBlue)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                t.createBusinessDesc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = bizName,
                onValueChange = { bizName = it },
                label = { Text(t.businessNameReq) },
                leadingIcon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("business_name_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = bizPhone,
                onValueChange = { bizPhone = it },
                label = { Text(t.businessPhoneReq) },
                leadingIcon = { Icon(Icons.Rounded.Call, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("business_phone_input")
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = bizAddress,
                onValueChange = { bizAddress = it },
                label = { Text(t.businessAddress) },
                leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null) },
                modifier = Modifier.fillMaxWidth().testTag("business_address_input")
            )
            Spacer(modifier = Modifier.height(20.dp))
            GradientPrimaryButton(
                text = if (state.isBusy) t.pleaseWait else t.createBusinessBtn,
                onClick = { onCreateBusiness(bizName, bizPhone, bizAddress) },
                enabled = !state.isBusy,
                icon = Icons.Rounded.ArrowForward,
                modifier = Modifier.fillMaxWidth(),
                testTag = "create_business_button"
            )
        }
    }
}

@Composable
fun SubscriptionGateScreen(
    state: HisabNexaUiState,
    languageCode: String = "bn",
    onToggleLanguage: (String) -> Unit = {},
    onSubmitPayment: (String, String, String, String) -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit
) {
    val t = L10n.of(languageCode)
    val biz = state.activeBusiness
    val settings = state.appSettings
    val status = biz?.subscriptionStatus ?: "pending"

    var method by remember { mutableStateOf("bkash") }
    var senderNumber by remember { mutableStateOf("") }
    var trxId by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(biz?.name.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                StatusPillBadge(
                    label = status,
                    color = when (status) {
                        "processing" -> RoyalBlue
                        "rejected", "expired", "suspended" -> ErrorRed
                        else -> WarningAmber
                    }
                )
            }
            Row {
                IconButton(onClick = { onToggleLanguage(if (languageCode == "bn") "en" else "bn") }) {
                    Icon(Icons.Rounded.Translate, contentDescription = t.languageLabel, tint = PrimaryBlue)
                }
                IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = null) }
                IconButton(onClick = onLogout) { Icon(Icons.Rounded.Logout, contentDescription = t.logout, tint = ErrorRed) }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        HisabNexaCard(modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = PrimaryBlue)
                Text(
                    "${t.annualSubscription} — ${CurrencyFormatter.bdt(settings.subscriptionPrice)} / ${settings.subscriptionDurationMonths}m",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrimaryBlue.copy(alpha = 0.08f))
                    .padding(14.dp)
            ) {
                Text(
                    text = t.pendingSubscriptionNotice,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(t.officialPaymentNumbers, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            val notSet = if (languageCode == "bn") "এখনো যুক্ত করা হয়নি" else "Not configured yet"
            val bkash = settings.bkashNumber.ifBlank { notSet }
            val nagad = settings.nagadNumber.ifBlank { notSet }
            val rocket = settings.rocketNumber.ifBlank { notSet }
            Text("bKash: $bkash", style = MaterialTheme.typography.bodyMedium)
            Text("Nagad: $nagad", style = MaterialTheme.typography.bodyMedium)
            Text("Rocket: $rocket", style = MaterialTheme.typography.bodyMedium)
            if (settings.paymentInstructions.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(settings.paymentInstructions, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            Text(t.submitPaymentRef, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bkash" to "bKash", "nagad" to "Nagad", "rocket" to "Rocket").forEach { (key, label) ->
                    FilterChip(
                        selected = method == key,
                        onClick = { method = key },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = senderNumber,
                onValueChange = { senderNumber = it },
                label = { Text(t.senderMobile) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sub_sender_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = trxId,
                onValueChange = { trxId = it },
                label = { Text(t.trxId) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("sub_trx_input")
            )
            Spacer(modifier = Modifier.height(14.dp))
            GradientPrimaryButton(
                text = if (state.isBusy) t.pleaseWait else t.submitForReview,
                onClick = {
                    val reqType = if (status == "expired") "renewal" else "new"
                    onSubmitPayment(method, senderNumber, trxId, reqType)
                },
                enabled = !state.isBusy,
                icon = Icons.Rounded.Send,
                modifier = Modifier.fillMaxWidth(),
                testTag = "sub_submit_button"
            )
        }

        if (state.subscriptionRequests.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            HisabNexaCard(modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                Text(t.submittedRequests, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                state.subscriptionRequests.forEach { req ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${req.paymentMethod.uppercase()} • ${req.transactionId}", fontWeight = FontWeight.SemiBold)
                            Text("${req.senderNumber} • ${CurrencyFormatter.bdt(req.amount)}", style = MaterialTheme.typography.bodySmall)
                            if (req.rejectionReason.isNotBlank()) {
                                Text("${req.rejectionReason}", style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                            }
                        }
                        StatusPillBadge(
                            label = req.status,
                            color = when (req.status) {
                                "approved" -> SuccessGreen
                                "rejected" -> ErrorRed
                                else -> WarningAmber
                            }
                        )
                    }
                }
            }
        }
    }
}
