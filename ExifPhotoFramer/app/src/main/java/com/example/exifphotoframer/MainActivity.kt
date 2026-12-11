package com.example.exifphotoframer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_MEDIA_LOCATION)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(Manifest.permission.ACCESS_MEDIA_LOCATION), 101)
            }
        }

        val sharedUris: List<Uri> = when {
            intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true -> {
                val u = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(u)
            }
            intent?.action == Intent.ACTION_SEND_MULTIPLE && intent.type?.startsWith("image/") == true -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM) ?: emptyList()
                }
            }
            else -> emptyList()
        }

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1C1C1E),
                    onPrimary = Color.White,
                    surface = Color(0xFFF9F9FB),
                    surfaceVariant = Color(0xFFEAEAEF)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ExifFramerScreen(initialUris = sharedUris)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExifFramerScreen(initialUris: List<Uri> = emptyList()) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var uriQueue by remember { mutableStateOf(initialUris) }
    var activeIndex by remember { mutableIntStateOf(0) }
    val selectedUri: Uri? = uriQueue.getOrNull(activeIndex)

    var exifData by remember { mutableStateOf(PhotoExifData()) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var selectedStyle by remember { mutableStateOf(FrameStyle.CLASSIC_WHITE) }
    var selectedLayout by remember { mutableStateOf(WatermarkLayout.SPLIT_BAR) }
    var aspectPreset by remember { mutableStateOf(InstagramAspectPreset.AUTO_IG) }
    var borderScale by remember { mutableFloatStateOf(1.0f) }
    var showDropShadow by remember { mutableStateOf(true) }

    var customCameraOverride by remember { mutableStateOf("") }
    var customHandle by remember { mutableStateOf("") }
    var customLocation by remember { mutableStateOf("") }
    var manualFocalOverride by remember { mutableStateOf("") }
    var manualApertureOverride by remember { mutableStateOf("") }
    var manualShutterOverride by remember { mutableStateOf("") }
    var manualIsoOverride by remember { mutableStateOf("") }
    var showManualExifEditor by remember { mutableStateOf(false) }

    var selection by remember { mutableStateOf(WatermarkFieldSelection()) }
    var selectedBrand by remember { mutableStateOf(CameraBrand.GENERIC) }
    var brandDropdownExpanded by remember { mutableStateOf(false) }

    var isProcessing by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var batchProgressText by remember { mutableStateOf("") }

    // Extract EXIF whenever the active photo changes
    LaunchedEffect(selectedUri) {
        val uri = selectedUri ?: return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            ExifExtractor.extract(context, uri)
        }
        exifData = extracted
        customCameraOverride = extracted.cameraModel
        customLocation = extracted.locationLabel
        manualFocalOverride = extracted.focalLength35mm.ifEmpty { extracted.focalLength }
        manualApertureOverride = extracted.aperture
        manualShutterOverride = extracted.shutterSpeed
        manualIsoOverride = extracted.iso
        selectedBrand = extracted.detectedBrand
        showManualExifEditor = !extracted.hasAnyExif
    }

    val effectiveExif = remember(
        exifData,
        manualFocalOverride,
        manualApertureOverride,
        manualShutterOverride,
        manualIsoOverride
    ) {
        exifData.copy(
            focalLength = manualFocalOverride.trim(),
            focalLength35mm = manualFocalOverride.trim(),
            aperture = manualApertureOverride.trim(),
            shutterSpeed = manualShutterOverride.trim(),
            iso = manualIsoOverride.trim()
        )
    }

    // Render live preview
    LaunchedEffect(
        selectedUri,
        effectiveExif,
        selection,
        selectedBrand,
        selectedStyle,
        selectedLayout,
        aspectPreset,
        borderScale,
        showDropShadow,
        customCameraOverride,
        customHandle,
        customLocation
    ) {
        val uri = selectedUri ?: return@LaunchedEffect
        isProcessing = true
        previewBitmap = withContext(Dispatchers.IO) {
            ImageFrameProcessor.generateFramedBitmap(
                context = context,
                sourceUri = uri,
                exifData = effectiveExif,
                selection = selection,
                selectedBrand = selectedBrand,
                style = selectedStyle,
                layout = selectedLayout,
                aspectPreset = aspectPreset,
                borderScale = borderScale,
                showDropShadow = showDropShadow,
                customCameraOverride = customCameraOverride,
                customHandle = customHandle,
                customLocation = customLocation,
                maxDimension = 1600
            )
        }
        isProcessing = false
    }

    // Multi-select image picker for single photos or Instagram carousels
    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            uriQueue = uris
            activeIndex = 0
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("EXIF Photo Framer", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (uriQueue.size > 1) {
                                "Carousel Slide ${activeIndex + 1} of ${uriQueue.size} • ${aspectPreset.label}"
                            } else {
                                "${aspectPreset.label} • ${aspectPreset.description}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Preview Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                when {
                    previewBitmap != null -> {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Zero-Crop Framed Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        )
                        if (isProcessing) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        }
                    }
                    isProcessing -> CircularProgressIndicator()
                    else -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "Zero-Crop Instagram EXIF Framer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Pick 1 photo or multiple carousel slides at full sensor resolution",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }
                    }
                }
            }

            // Carousel Slide Switcher if multiple images were selected
            if (uriQueue.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { if (activeIndex > 0) activeIndex-- },
                        enabled = activeIndex > 0
                    ) {
                        Text("< Prev Slide")
                    }
                    Text(
                        "Slide ${activeIndex + 1} / ${uriQueue.size}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(
                        onClick = { if (activeIndex < uriQueue.size - 1) activeIndex++ },
                        enabled = activeIndex < uriQueue.size - 1
                    ) {
                        Text("Next Slide >")
                    }
                }
            }

            // Scrollable Customization Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 335.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Zero-Crop Instagram Canvas Presets
                Text("Instagram Zero-Crop Ratio", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InstagramAspectPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = aspectPreset == preset,
                            onClick = { aspectPreset = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }

                // 2. Watermark Bar Layout Switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Layout", style = MaterialTheme.typography.labelLarge)
                    WatermarkLayout.entries.forEach { l ->
                        FilterChip(
                            selected = selectedLayout == l,
                            onClick = { selectedLayout = l },
                            label = { Text(l.label) }
                        )
                    }
                }

                // 3. Frame Style Swatches + Border Size + Shadow Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrameStyle.entries.forEach { style ->
                            val isSelected = style == selectedStyle
                            val swatchColor = when (style) {
                                FrameStyle.CLASSIC_WHITE -> Color.White
                                FrameStyle.GALLERY_CREAM -> Color(0xFFF7F5F0)
                                FrameStyle.STUDIO_DARK -> Color(0xFF161618)
                                FrameStyle.ADAPTIVE_MATTE -> Color(0xFFB8C9D9)
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedStyle = style }
                            )
                        }
                    }

                    FilterChip(
                        selected = showDropShadow,
                        onClick = { showDropShadow = !showDropShadow },
                        label = { Text("Shadow") }
                    )

                    Slider(
                        value = borderScale,
                        onValueChange = { borderScale = it },
                        valueRange = 0.6f..1.5f,
                        modifier = Modifier.width(105.dp)
                    )
                }

                if (selectedUri != null) {
                    // 4. Brand Emblem Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Brand Emblem (${exifData.detectedBrand.displayName})",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Box {
                            OutlinedButton(
                                onClick = { brandDropdownExpanded = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(selectedBrand.displayName)
                            }
                            DropdownMenu(
                                expanded = brandDropdownExpanded,
                                onDismissRequest = { brandDropdownExpanded = false }
                            ) {
                                CameraBrand.entries.forEach { brand ->
                                    DropdownMenuItem(
                                        text = { Text(brand.displayName) },
                                        onClick = {
                                            selectedBrand = brand
                                            brandDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 5. Selectable Parameter Chips + Edit EXIF Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Watermark Fields", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { showManualExifEditor = !showManualExifEditor }) {
                            Text(if (showManualExifEditor) "Hide Fields" else "Edit / Add Handle & Location")
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selection.showBrandLogo,
                            onClick = { selection = selection.copy(showBrandLogo = !selection.showBrandLogo) },
                            label = { Text("Logo") }
                        )
                        FilterChip(
                            selected = selection.showCameraModel,
                            onClick = { selection = selection.copy(showCameraModel = !selection.showCameraModel) },
                            label = { Text("Device") }
                        )
                        if (effectiveExif.lensModel.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showLensModel,
                                onClick = { selection = selection.copy(showLensModel = !selection.showLensModel) },
                                label = { Text("Lens") }
                            )
                        }
                        if (effectiveExif.focalLength.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showFocalLength,
                                onClick = { selection = selection.copy(showFocalLength = !selection.showFocalLength) },
                                label = { Text(effectiveExif.focalLength) }
                            )
                        }
                        if (effectiveExif.aperture.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showAperture,
                                onClick = { selection = selection.copy(showAperture = !selection.showAperture) },
                                label = { Text(effectiveExif.aperture) }
                            )
                        }
                        if (effectiveExif.shutterSpeed.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showShutterSpeed,
                                onClick = { selection = selection.copy(showShutterSpeed = !selection.showShutterSpeed) },
                                label = { Text(effectiveExif.shutterSpeed) }
                            )
                        }
                        if (effectiveExif.iso.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showIso,
                                onClick = { selection = selection.copy(showIso = !selection.showIso) },
                                label = { Text(effectiveExif.iso) }
                            )
                        }
                        if (effectiveExif.dateTaken.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showDate,
                                onClick = { selection = selection.copy(showDate = !selection.showDate) },
                                label = { Text(effectiveExif.dateTaken) }
                            )
                        }
                        if (customLocation.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showLocation,
                                onClick = { selection = selection.copy(showLocation = !selection.showLocation) },
                                label = { Text(customLocation) }
                            )
                        }
                        if (customHandle.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showHandle,
                                onClick = { selection = selection.copy(showHandle = !selection.showHandle) },
                                label = { Text("@Handle") }
                            )
                        }
                    }

                    if (showManualExifEditor) {
                        OutlinedTextField(
                            value = customCameraOverride,
                            onValueChange = { customCameraOverride = it },
                            label = { Text("Device / Camera Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customHandle,
                                onValueChange = { customHandle = it },
                                label = { Text("IG Handle (@name)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customLocation,
                                onValueChange = { customLocation = it },
                                label = { Text("Location / City") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = manualFocalOverride,
                                onValueChange = { manualFocalOverride = it },
                                label = { Text("Focal (24mm)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = manualApertureOverride,
                                onValueChange = { manualApertureOverride = it },
                                label = { Text("Aperture (f/1.8)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = manualShutterOverride,
                                onValueChange = { manualShutterOverride = it },
                                label = { Text("Shutter (1/500s)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = manualIsoOverride,
                                onValueChange = { manualIsoOverride = it },
                                label = { Text("ISO (ISO 100)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Bottom Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { multiPhotoPicker.launch("image/*") },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pick")
                }

                OutlinedButton(
                    onClick = {
                        val uri = selectedUri ?: return@OutlinedButton
                        isSaving = true
                        coroutineScope.launch(Dispatchers.IO) {
                            val fullRes = ImageFrameProcessor.generateFramedBitmap(
                                context = context,
                                sourceUri = uri,
                                exifData = effectiveExif,
                                selection = selection,
                                selectedBrand = selectedBrand,
                                style = selectedStyle,
                                layout = selectedLayout,
                                aspectPreset = aspectPreset,
                                borderScale = borderScale,
                                showDropShadow = showDropShadow,
                                customCameraOverride = customCameraOverride,
                                customHandle = customHandle,
                                customLocation = customLocation,
                                maxDimension = null
                            )
                            val shareUri = fullRes?.let {
                                val u = ImageFrameProcessor.createShareableUri(context, it, effectiveExif, customCameraOverride)
                                it.recycle()
                                u
                            }
                            withContext(Dispatchers.Main) {
                                isSaving = false
                                if (shareUri != null) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/jpeg"
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share to Instagram"))
                                }
                            }
                        }
                    },
                    enabled = selectedUri != null && !isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Share")
                }

                Button(
                    onClick = {
                        if (uriQueue.isEmpty()) return@Button
                        isSaving = true
                        coroutineScope.launch(Dispatchers.IO) {
                            var savedCount = 0
                            uriQueue.forEachIndexed { idx, itemUri ->
                                withContext(Dispatchers.Main) {
                                    batchProgressText = if (uriQueue.size > 1) "${idx + 1}/${uriQueue.size}" else "Saving..."
                                }
                                val itemExif = if (idx == activeIndex) effectiveExif else ExifExtractor.extract(context, itemUri)
                                val itemBrand = if (idx == activeIndex) selectedBrand else itemExif.detectedBrand
                                val itemCam = if (idx == activeIndex) customCameraOverride else itemExif.cameraModel
                                val itemLoc = if (idx == activeIndex) customLocation else itemExif.locationLabel

                                val fullRes = ImageFrameProcessor.generateFramedBitmap(
                                    context = context,
                                    sourceUri = itemUri,
                                    exifData = itemExif,
                                    selection = selection,
                                    selectedBrand = itemBrand,
                                    style = selectedStyle,
                                    layout = selectedLayout,
                                    aspectPreset = aspectPreset,
                                    borderScale = borderScale,
                                    showDropShadow = showDropShadow,
                                    customCameraOverride = itemCam,
                                    customHandle = customHandle,
                                    customLocation = itemLoc,
                                    maxDimension = null
                                )
                                val savedUri = fullRes?.let {
                                    val res = ImageFrameProcessor.saveBitmapToGallery(context, it, itemExif, itemCam)
                                    it.recycle()
                                    res
                                }
                                if (savedUri != null) savedCount++
                            }
                            withContext(Dispatchers.Main) {
                                isSaving = false
                                batchProgressText = ""
                                val msg = if (savedCount > 1) {
                                    "Saved $savedCount zero-crop IG slides to Pictures/ExifFrames!"
                                } else if (savedCount == 1) {
                                    "Saved zero-crop max-res image to Pictures/ExifFrames!"
                                } else {
                                    "Failed to save image"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = selectedUri != null && !isSaving,
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text(if (isSaving) batchProgressText.ifEmpty { "Saving..." } else if (uriQueue.size > 1) "Save All (${uriQueue.size})" else "Save Max-Res")
                }
            }
        }
    }
}
