package ci.kalyno.app.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kalyno.app.ui.theme.kc
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Couleurs de l'écran Profil (clair, sombre). */
internal object AccountColors {
    val Background: Color get() = kc(0xFFF6F7FB, 0xFF0B0A10)
    val Card: Color get() = kc(0xFFFFFFFF, 0xFF1A1A26)
    val Line: Color get() = kc(0xFFE2E5EE, 0xFF2D2D3A)
    val Text: Color get() = kc(0xFF15151F, 0xFFF2F2F5)
    val Muted: Color get() = kc(0xFF6B6B78, 0xFF9B9BA6)
    val Blue: Color get() = kc(0xFF1976D2, 0xFF2196F3)
    val BlueSoft: Color get() = kc(0xFFE3F0FD, 0xFF1B2D47)
    val Join: Color get() = kc(0xFFEAF2FD, 0xFF1B203A)
    val Red: Color get() = kc(0xFFD32F2F, 0xFFF44336)
    val RedSoft: Color get() = kc(0xFFFDEAEA, 0xFF2D1B25)
}

private const val PHOTO_FILE = "profile_photo.jpg"

private fun loadPhoto(context: Context): Bitmap? =
    File(context.filesDir, PHOTO_FILE).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

/** Réduit la photo choisie à 512 px et la garde sur le téléphone uniquement. */
private fun savePhoto(context: Context, uri: Uri): Boolean = runCatching {
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            if (largest > 512) decoder.setTargetSampleSize((largest + 511) / 512)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 512)
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }!!
    }
    File(context.filesDir, PHOTO_FILE).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
}.getOrDefault(false)

@Composable
internal fun AccountHeader(nickname: String, classLabel: String, onEditNickname: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(Unit) { photo = withContext(Dispatchers.IO) { loadPhoto(context) } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val loaded = withContext(Dispatchers.IO) { if (savePhoto(context, uri)) loadPhoto(context) else null }
            if (loaded != null) photo = loaded
            else Toast.makeText(context, "Impossible de lire cette photo", Toast.LENGTH_SHORT).show()
        }
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
        Box(modifier = Modifier.size(72.dp).clickable(onClickLabel = "Changer ma photo", onClick = pick)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.dp, AccountColors.BlueSoft, CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF004D40)),
                contentAlignment = Alignment.Center
            ) {
                val current = photo
                if (current != null) {
                    Image(current.asImageBitmap(), "Ma photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Text(nickname.trim().take(1).uppercase().ifEmpty { "K" }, color = Color.White, fontSize = 32.sp)
                }
            }
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(AccountColors.Blue),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PhotoCamera, null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(18.dp))
        Column {
            Text(
                nickname.ifBlank { "Élève" },
                color = AccountColors.Text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClickLabel = "Modifier mon pseudo", onClick = onEditNickname)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clip(CircleShape).background(AccountColors.BlueSoft).padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(AccountColors.Blue))
                Spacer(Modifier.width(7.dp))
                Text(classLabel, color = AccountColors.Blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun JoinClassCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AccountColors.Join)
            .border(1.dp, AccountColors.BlueSoft, shape)
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(AccountColors.BlueSoft),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.GridView, null, tint = AccountColors.Blue) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Rejoindre une classe", color = AccountColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Accédez à davantage de ressources et bénéficiez de l'accompagnement d'encadreurs professionnels.",
                color = AccountColors.Muted,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(38.dp).clip(CircleShape).background(AccountColors.Blue), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Color.White)
        }
    }
}

@Composable
internal fun AccountSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = AccountColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(shape).background(AccountColors.Card).border(1.dp, AccountColors.Line, shape),
            content = content
        )
    }
}

@Composable
internal fun AccountRow(
    icon: ImageVector,
    title: String,
    onClick: (() -> Unit)?,
    danger: Boolean = false,
    divider: Boolean = true,
    badge: Int = 0
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .heightIn(min = 65.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (danger) AccountColors.RedSoft else AccountColors.BlueSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = if (danger) AccountColors.Red else AccountColors.Blue, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(16.dp))
            Text(
                title,
                color = if (danger) AccountColors.Red else AccountColors.Text,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            if (badge > 0) {
                Text("$badge", color = AccountColors.Blue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
            }
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = AccountColors.Muted)
            }
        }
        if (divider) {
            Box(Modifier.padding(start = 66.dp).fillMaxWidth().height(1.dp).background(AccountColors.Line))
        }
    }
}

@Composable
internal fun PageHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour", tint = AccountColors.Text)
        }
        Text(title, color = AccountColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
