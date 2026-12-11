package com.example.exifphotoframer

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                    ExifFramerScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExifFramerScreen() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var exifData by remember { mutableStateOf(PhotoExifData()) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var selectedStyle by remember { mutableStateOf(FrameStyle.CLASSIC_WHITE) }
    var borderScale by remember { mutableFloatStateOf(1.0f) }
    var customCameraOverride by remember { mutableStateOf("") }
    var selection by remember { mutableStateOf(WatermarkFieldSelection()) }
    var selectedBrand by remember { mutableStateOf(CameraBrand.GENERIC) }
    var brandDropdownExpanded by remember { mutableStateOf(false) }

    var isProcessing by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    // Extract EXIF and auto-detect phone/lens brand when a new photo is picked
    LaunchedEffect(selectedUri) {
        val uri = selectedUri ?: return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            ExifExtractor.extract(context, uri)
        }
        exifData = extracted
        customCameraOverride = extracted.cameraModel
        selectedBrand = extracted.detectedBrand
    }

    // Generate fast downsampled preview whenever parameters or toggles change
    LaunchedEffect(selectedUri, exifData, selection, selectedBrand, selectedStyle, borderScale, customCameraOverride) {
        val uri = selectedUri ?: return@LaunchedEffect
        isProcessing = true
        previewBitmap = withContext(Dispatchers.IO) {
            ImageFrameProcessor.generateFramedBitmap(
                context = context,
                sourceUri = uri,
                exifData = exifData,
                selection = selection,
                selectedBrand = selectedBrand,
                style = selectedStyle,
                borderScale = borderScale,
                customCameraOverride = customCameraOverride,
                maxDimension = 1600
            )
        }
        isProcessing = false
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedUri = uri
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "EXIF Photo Framer",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Preview Card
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
                            contentDescription = "Framed Photo Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                        )
                        if (isProcessing) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        }
                    }
                    isProcessing -> CircularProgressIndicator()
                    else -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "No Photo Selected",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Tap 'Pick Photo' to detect camera brand & EXIF",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }
                    }
                }
            }

            // Customization Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 310.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Frame Theme Selector & Border Thickness
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Frame", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FrameStyle.entries.forEach { style ->
                            val isSelected = style == selectedStyle
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(style.bgColor))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedStyle = style }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Border", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = borderScale,
                        onValueChange = { borderScale = it },
                        valueRange = 0.6f..1.6f,
                        modifier = Modifier.width(110.dp)
                    )
                }

                // Detected Brand Logo Selector + Parameter Chips
                if (selectedUri != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Brand Emblem (Auto: ${exifData.detectedBrand.displayName})",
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

                    // Selectable EXIF Parameter Filter Chips
                    Text(
                        "Parameters to Include",
                        style = MaterialTheme.typography.labelLarge
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selection.showBrandLogo,
                            onClick = { selection = selection.copy(showBrandLogo = !selection.showBrandLogo) },
                            label = { Text("Brand Logo") }
                        )
                        FilterChip(
                            selected = selection.showCameraModel,
                            onClick = { selection = selection.copy(showCameraModel = !selection.showCameraModel) },
                            label = { Text("Device") }
                        )
                        if (exifData.lensModel.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showLensModel,
                                onClick = { selection = selection.copy(showLensModel = !selection.showLensModel) },
                                label = { Text("Lens") }
                            )
                        }
                        if (exifData.focalLength.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showFocalLength,
                                onClick = { selection = selection.copy(showFocalLength = !selection.showFocalLength) },
                                label = { Text(exifData.focalLength) }
                            )
                        }
                        if (exifData.aperture.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showAperture,
                                onClick = { selection = selection.copy(showAperture = !selection.showAperture) },
                                label = { Text(exifData.aperture) }
                            )
                        }
                        if (exifData.shutterSpeed.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showShutterSpeed,
                                onClick = { selection = selection.copy(showShutterSpeed = !selection.showShutterSpeed) },
                                label = { Text(exifData.shutterSpeed) }
                            )
                        }
                        if (exifData.iso.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showIso,
                                onClick = { selection = selection.copy(showIso = !selection.showIso) },
                                label = { Text(exifData.iso) }
                            )
                        }
                        if (exifData.dateTaken.isNotEmpty()) {
                            FilterChip(
                                selected = selection.showDate,
                                onClick = { selection = selection.copy(showDate = !selection.showDate) },
                                label = { Text(exifData.dateTaken) }
                            )
                        }
                    }

                    if (selection.showCameraModel) {
                        OutlinedTextField(
                            value = customCameraOverride,
                            onValueChange = { customCameraOverride = it },
                            label = { Text("Device / Camera Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Bottom Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pick Photo")
                }

                Button(
                    onClick = {
                        val uri = selectedUri ?: return@Button
                        isSaving = true
                        coroutineScope.launch(Dispatchers.IO) {
                            val fullResBitmap = ImageFrameProcessor.generateFramedBitmap(
                                context = context,
                                sourceUri = uri,
                                exifData = exifData,
                                selection = selection,
                                selectedBrand = selectedBrand,
                                style = selectedStyle,
                                borderScale = borderScale,
                                customCameraOverride = customCameraOverride,
                                maxDimension = null
                            )
                            val savedUri = fullResBitmap?.let {
                                val res = ImageFrameProcessor.saveBitmapToGallery(context, it)
                                it.recycle()
                                res
                            }
                            withContext(Dispatchers.Main) {
                                isSaving = false
                                val msg = if (savedUri != null) {
                                    "Saved high-res image to Pictures/ExifFrames!"
                                } else {
                                    "Failed to save image"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = selectedUri != null && !isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isSaving) "Saving..." else "Save Full-Res")
                }
            }
        }
    }
}
