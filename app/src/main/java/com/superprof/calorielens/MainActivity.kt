package com.superprof.calorielens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.superprof.calorielens.data.CalorieEstimatorRepository
import com.superprof.calorielens.data.CalorieTotals
import com.superprof.calorielens.data.DailyCaloriesStore
import com.superprof.calorielens.domain.CalorieResult
import com.superprof.calorielens.ui.CalorieLensTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

class MainActivity : ComponentActivity() {

    private val cameraPermission = Manifest.permission.CAMERA
    private var hasCameraPermission = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasCameraPermission = granted
            recreate()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            cameraPermission
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCameraPermission) {
            permissionLauncher.launch(cameraPermission)
        }

        setContent {
            CalorieLensTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (hasCameraPermission) {
                        CalorieCameraScreen()
                    } else {
                        PermissionRequiredScreen()
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRequiredScreen() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Se necesita permiso de camara para usar CalorieLens")
    }
}

@Composable
private fun CalorieCameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repository = remember { CalorieEstimatorRepository() }
    val dailyCaloriesStore = remember { DailyCaloriesStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var frozenImage by remember { mutableStateOf<Bitmap?>(null) }
    var uiState by remember { mutableStateOf(UiState()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build()
                        preview.setSurfaceProvider(previewView.getSurfaceProvider())
                        val capture = ImageCapture.Builder().build()
                        imageCapture = capture

                        val selector = CameraSelector.DEFAULT_BACK_CAMERA
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            capture
                        )
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )

            if (uiState.isLoading && frozenImage != null) {
                Image(
                    bitmap = frozenImage!!.asImageBitmap(),
                    contentDescription = "Foto capturada",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        val capture = imageCapture ?: return@Button
                        val photoFile = File.createTempFile("food_", ".jpg", context.cacheDir)
                        val output = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                        uiState = uiState.copy(isLoading = true, error = null)

                        capture.takePicture(
                            output,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    scope.launch {
                                        val bitmap = withContext(Dispatchers.IO) {
                                            decodeScaledBitmap(
                                                photoFile = photoFile,
                                                reqWidth = 1080,
                                                reqHeight = 1080
                                            )
                                        }
                                        frozenImage = bitmap

                                        val result = withContext(Dispatchers.IO) {
                                            repository.estimateCalories(photoFile)
                                        }

                                        uiState = when (result) {
                                            is Result.Success -> {
                                                val totals = dailyCaloriesStore.addCalories(
                                                    result.value.totalCalories
                                                )
                                                uiState.copy(
                                                    isLoading = false,
                                                    analysis = result.value,
                                                    error = null,
                                                    totals = totals
                                                )
                                            }

                                            is Result.Error -> uiState.copy(
                                                isLoading = false,
                                                error = result.message
                                            )
                                        }

                                        frozenImage = null
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    uiState = uiState.copy(
                                        isLoading = false,
                                        error = "Error al capturar imagen: ${exception.message}"
                                    )
                                    frozenImage = null
                                }
                            }
                        )
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Analizar plato")
                }
            }

            TotalsCard(
                totals = uiState.totals,
                onResetDay = {
                    val totals = dailyCaloriesStore.resetToday()
                    uiState = uiState.copy(totals = totals)
                }
            )

            uiState.analysis?.let {
                AnalysisCard(it)
            }

            uiState.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }

    LaunchedEffect(Unit) {
        val totals = dailyCaloriesStore.getTotals()
        uiState = uiState.copy(totals = totals)

        if (BuildConfig.GEMINI_API_KEY.isBlank()) {
            uiState = uiState.copy(
                error = "Falta GEMINI_API_KEY en local.properties"
            )
        }
    }
}

private fun decodeScaledBitmap(
    photoFile: File,
    reqWidth: Int,
    reqHeight: Int
): Bitmap? {
    val boundsOptions = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeFile(photoFile.absolutePath, boundsOptions)

    val photoWidth = boundsOptions.outWidth
    val photoHeight = boundsOptions.outHeight
    if (photoWidth <= 0 || photoHeight <= 0) return null

    var inSampleSize = 1
    if (photoHeight > reqHeight || photoWidth > reqWidth) {
        val heightRatio = photoHeight / reqHeight
        val widthRatio = photoWidth / reqWidth
        inSampleSize = max(1, minOf(heightRatio, widthRatio))
    }

    val decodeOptions = BitmapFactory.Options().apply {
        this.inSampleSize = inSampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(photoFile.absolutePath, decodeOptions)
}

@Composable
private fun TotalsCard(
    totals: CalorieTotals,
    onResetDay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Calorias hoy: ${totals.daily} kcal", style = MaterialTheme.typography.titleMedium)
        Text("Calorias semana: ${totals.weekly} kcal")
        Text("Calorias mes: ${totals.monthly} kcal")
        Text("Calorias anio: ${totals.yearly} kcal")
        Button(onClick = onResetDay, shape = RoundedCornerShape(10.dp)) {
            Text("Reiniciar hoy")
        }
    }
}

@Composable
private fun AnalysisCard(result: CalorieResult) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("Estimado total: ${result.totalCalories} kcal", style = MaterialTheme.typography.titleMedium)
        Text("Confianza: ${result.confidence}%")
        Text("Resumen: ${result.summary}")
    }
}

data class UiState(
    val isLoading: Boolean = false,
    val analysis: CalorieResult? = null,
    val error: String? = null,
    val totals: CalorieTotals = CalorieTotals(0, 0, 0, 0)
)

sealed class Result {
    data class Success(val value: CalorieResult) : Result()
    data class Error(val message: String) : Result()
}
