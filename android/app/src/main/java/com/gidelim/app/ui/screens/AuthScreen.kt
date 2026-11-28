package com.gidelim.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.gidelim.app.R
import com.gidelim.app.data.AuthRepository
import com.gidelim.app.data.ProfileRepository
import java.util.Locale

// Giriş / Kayıt ekranı. Giriş yapılmamışsa uygulama bununla açılır.
// İki görünüm arasında alttaki bağlantıyla geçilir.
@Composable
fun AuthScreen(modifier: Modifier = Modifier) {
    var registering by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Gidelim",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        if (registering) {
            RegisterForm(onGoToLogin = { registering = false })
        } else {
            LoginForm(onGoToRegister = { registering = true })
        }
    }
}

// ---------------- Giriş ----------------

@Composable
private fun LoginForm(onGoToRegister: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var email by rememberSaveable { mutableStateOf(AuthRepository.email.takeIf { it.contains("@") } ?: "") }
    var password by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var showForgot by rememberSaveable { mutableStateOf(false) }

    Text("Hoş geldin, giriş yap", style = MaterialTheme.typography.titleLarge)
    Text(
        text = "Sana uygun etkinlikleri bulmak için hesabına giriş yap.",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant
    )

    EmailField(email, onChange = { email = it; error = null })
    PasswordField(password, label = "Şifre", onChange = { password = it; error = null }, imeAction = ImeAction.Done)

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        TextButton(onClick = { showForgot = true }) { Text("Şifremi unuttum", color = colors.tertiary) }
    }

    error?.let { ErrorText(it) }

    Button(
        onClick = { error = AuthRepository.login(email, password) },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Giriş yap") }

    OrDivider()

    OutlinedButton(
        onClick = { AuthRepository.loginWithGoogle() },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Google ile devam et", color = colors.onSurface) }

    SwitchLink(text = "Hesabın yok mu?", action = "Kayıt ol", onClick = onGoToRegister)

    if (showForgot) {
        AlertDialog(
            onDismissRequest = { showForgot = false },
            confirmButton = { TextButton(onClick = { showForgot = false }) { Text("Tamam") } },
            title = { Text("Şifreni mi unuttun?") },
            text = {
                Text("E-posta adresine şifre sıfırlama bağlantısı gönderilecek. Bu özellik sunucu bağlanınca çalışacak.")
            }
        )
    }
}

// ---------------- Kayıt ----------------

@Composable
private fun RegisterForm(onGoToLogin: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var name by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    var kvkk by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) } // hatalar ilk denemeden sonra gösterilir
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var showKvkk by rememberSaveable { mutableStateOf(false) }

    // Alan altı hata mesajları (sadece "Kayıt ol"a basıldıktan sonra)
    fun fieldError(message: String?): String? = if (submitted) message else null

    Text("Hesap oluştur", style = MaterialTheme.typography.titleLarge)

    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(ProfileRepository.NAME_MAX); error = null },
        label = { Text("Ad Soyad") },
        singleLine = true,
        isError = fieldError(ProfileRepository.validateName(name)) != null,
        supportingText = supportText(fieldError(ProfileRepository.validateName(name))),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = username,
        onValueChange = { username = it.lowercase(Locale.ROOT).replace(" ", "").take(20); error = null },
        label = { Text("Kullanıcı adı") },
        prefix = { Text("@") },
        singleLine = true,
        isError = fieldError(ProfileRepository.validateUsername(username)) != null,
        supportingText = supportText(fieldError(ProfileRepository.validateUsername(username))),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
    EmailField(email, onChange = { email = it; error = null }, error = fieldError(AuthRepository.validateEmail(email)))
    PasswordField(
        password,
        label = "Şifre",
        onChange = { password = it; error = null },
        error = fieldError(AuthRepository.validatePassword(password)),
        hint = "En az ${AuthRepository.PASSWORD_MIN} karakter, harf ve rakam"
    )
    PasswordField(
        repeat,
        label = "Şifre tekrar",
        onChange = { repeat = it; error = null },
        error = fieldError(AuthRepository.validatePasswordRepeat(password, repeat)),
        imeAction = ImeAction.Done
    )

    // KVKK onayı
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = kvkk, onCheckedChange = { kvkk = it; error = null })
        Text(
            // "Kabul ediyorum" değil: aydınlatma metni onaylanmaz, okunur (KVKK 2026/347 ilke kararı)
            text = "Aydınlatma metnini okudum ve anladım.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
    }
    TextButton(onClick = { showKvkk = true }) { Text("Aydınlatma metnini oku", color = colors.tertiary) }

    error?.let { ErrorText(it) }

    Button(
        onClick = {
            submitted = true
            error = AuthRepository.register(name, username, email, password, repeat, kvkk)
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Kayıt ol") }

    OrDivider()

    OutlinedButton(
        onClick = { AuthRepository.loginWithGoogle() },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Google ile devam et", color = colors.onSurface) }

    SwitchLink(text = "Zaten hesabın var mı?", action = "Giriş yap", onClick = onGoToLogin)

    if (showKvkk) {
        KvkkDialog(onClose = { showKvkk = false })
    }
}

// ---------------- Ortak parçalar ----------------

@Composable
private fun EmailField(value: String, onChange: (String) -> Unit, error: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.trim()) },
        label = { Text("E-posta") },
        singleLine = true,
        isError = error != null,
        supportingText = supportText(error),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth()
    )
}

// Şifre alanı: sağdaki göz ikonuyla şifre gösterilir/gizlenir.
@Composable
private fun PasswordField(
    value: String,
    label: String,
    onChange: (String) -> Unit,
    error: String? = null,
    hint: String? = null,
    imeAction: ImeAction = ImeAction.Next
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val support = error ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = supportText(support),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    painter = painterResource(if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                    contentDescription = if (visible) "Şifreyi gizle" else "Şifreyi göster"
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        modifier = Modifier.fillMaxWidth()
    )
}

// Alanın altındaki küçük yazı (hata ya da ipucu); yoksa hiç yer kaplamaz.
private fun supportText(message: String?): (@Composable () -> Unit)? =
    message?.let { m -> @Composable { Text(m) } }

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

// ──── ya da ────
@Composable
private fun OrDivider() {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.outline)
        Text(
            text = "ya da",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.outline)
    }
}

// "Hesabın yok mu? Kayıt ol"
@Composable
private fun SwitchLink(text: String, action: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = " $action",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp)
        )
    }
}
