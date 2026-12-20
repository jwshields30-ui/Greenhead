package app.greenhead.android.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.birdid.BirdIdResult
import app.greenhead.android.birdid.BirdIdService
import app.greenhead.android.data.Sex
import app.greenhead.core.SpeciesGuides
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PhotoIdScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val service = remember { BirdIdService(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val active by vm.activeHunt.collectAsStateWithLifecycle()

    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingCamera by rememberSaveable { mutableStateOf<Uri?>(null) }
    var result by remember { mutableStateOf<BirdIdResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var hasKey by remember { mutableStateOf(service.hasKey) }
    var logging by remember { mutableStateOf(false) }

    fun runId(uri: Uri) {
        photo = uri
        result = null
        error = null
        if (!service.hasKey) {
            showKey = true
            return
        }
        busy = true
        scope.launch {
            runCatching { service.identify(uri, hint) }
                .onSuccess { result = it }
                .onFailure { error = it.message ?: "Something went wrong." }
            busy = false
        }
    }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) pendingCamera?.let { runId(it) }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { runId(it) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard {
            SectionTitle("Identify a bird from a photo")
            Text(
                "Snap or pick a photo of a duck or goose, on the water, in the air, or in the hand. Greenhead names the species, sex, and age, lists the field marks it used, and reads a leg band if it can.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        val file = File(context.cacheDir, "birdid").apply { mkdirs() }.resolve("photo-${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        pendingCamera = uri
                        takePicture.launch(uri)
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PhotoCamera, null)
                    Text("  Camera")
                }
                FilledTonalButton(
                    onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PhotoLibrary, null)
                    Text("  Gallery")
                }
            }
            OutlinedTextField(
                hint, { hint = it },
                label = { Text("Optional note, like \"flew in with mallards\"") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (hasKey) "AI ID is set up." else "AI ID needs an Anthropic API key.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showKey = true }) { Text(if (hasKey) "Change key" else "Add key") }
            }
        }

        photo?.let { p ->
            AsyncImage(
                model = p,
                contentDescription = "Your photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(12.dp)),
            )
        }
        if (busy) {
            Text("Looking at your bird...")
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        error?.let { e ->
            SectionCard {
                Text(e, color = Palette.Cattail)
                photo?.let { p -> TextButton(onClick = { runId(p) }) { Text("Try again") } }
            }
        }
        result?.let { r -> ResultCard(r, onGuide = { vm.openGuide(it); vm.setLearnTab(1) }, onLog = { logging = true }) }
    }

    if (showKey) {
        ApiKeyDialog(
            current = service.apiKey,
            onDismiss = { showKey = false },
            onSave = {
                service.apiKey = it
                hasKey = service.hasKey
                showKey = false
                if (hasKey && result == null) photo?.let { p -> runId(p) }
            },
            onGetKey = { uriHandler.openUri("https://platform.claude.com/settings/keys") },
        )
    }

    val r = result
    if (logging && r != null) {
        LogBirdDialog(
            spotName = active?.spotName ?: "",
            huntId = active?.id,
            countAsBaggedDefault = active != null,
            initialSpecies = r.species.takeIf { SpeciesGuides.forName(it) != null },
            initialSex = when (r.sex) { "Drake" -> Sex.DRAKE; "Hen" -> Sex.HEN; else -> Sex.UNKNOWN },
            initialBand = r.bandNumber,
            onDismiss = { logging = false },
            onSave = { h, count -> vm.logHarvest(h, count); logging = false },
        )
    }
}

@Composable
internal fun ResultCard(r: BirdIdResult, onGuide: (String) -> Unit, onLog: () -> Unit) {
    val known = SpeciesGuides.forName(r.species) != null
    val title = when {
        r.species == "Other" && r.otherName.isNotBlank() -> r.otherName
        r.species == "No bird" -> "No bird found"
        else -> r.species
    }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                "${r.confidence} confidence",
                style = MaterialTheme.typography.labelLarge,
                color = when (r.confidence) { "High" -> Palette.Sedge; "Medium" -> Palette.Reed; else -> Palette.Cattail },
            )
        }
        val details = listOfNotNull(r.sex.takeIf { it != "Unknown" }, r.age.takeIf { it != "Unknown" }).joinToString(" · ")
        if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.titleSmall)
        if (r.fieldMarks.isNotEmpty()) {
            Text("What gave it away", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            r.fieldMarks.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
        if (r.lookAlikes.isNotEmpty()) {
            Text("Could be confused with", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            r.lookAlikes.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
        if (r.bandVisible) {
            Text(
                if (r.bandNumber.isNotBlank()) "Band: ${r.bandNumber}. Double-check it against the band before you report it." else "A leg band is visible but the number isn't readable in this photo.",
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (r.notes.isNotBlank()) Text(r.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "AI IDs can be wrong. Confirm the species before you count it against a species limit.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (known) OutlinedButton(onClick = { onGuide(r.species) }, modifier = Modifier.weight(1f)) { Text("Compare photos") }
            if (r.species != "No bird") Button(onClick = onLog, modifier = Modifier.weight(1f)) { Text("Log this bird") }
        }
    }
}

@Composable
private fun ApiKeyDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit, onGetKey: () -> Unit) {
    var key by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Anthropic API key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Photo ID uses Claude. Paste an API key from your Anthropic Console account. It's stored only on this phone, and each ID costs about a cent or two.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    key, { key = it },
                    label = { Text("sk-ant-...") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = onGetKey) { Text("Get a key") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
