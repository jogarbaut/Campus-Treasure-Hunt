package com.example.campustreasurehunt

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.location.Priority

class MainActivity : ComponentActivity() {
    // Variable to hold the FusedLocationProviderClient instance and initialize
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize the FusedLocationProviderClient before setting the content
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        setContent {
            MaterialTheme {
                val viewModel: CampusTreasureHuntViewModel = viewModel()
                var currentScreen by remember { mutableStateOf("permissions") }

                var permissionGranted by remember { mutableStateOf(false) }

                val locationPermissionRequest = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { permissions ->
                    val allGranted = permissions.values.all { it }
                    permissionGranted = allGranted
                    if (allGranted) {
                        viewModel.initializeSensors(applicationContext)
                        currentScreen = "start"
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.initializeData(applicationContext)

                    when {
                        checkAllPermissions() -> {
                            permissionGranted = true
                            viewModel.initializeSensors(applicationContext)
                            currentScreen = "start"
                        }
                        else -> {
                            currentScreen = "permissions"
                        }
                    }
                }

                when (currentScreen) {
                    "permissions" -> PermissionsScreen {
                        locationPermissionRequest.launch(arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACTIVITY_RECOGNITION
                        ))
                    }
                    "start" -> StartScreen(viewModel) {
                        viewModel.startHunt()
                        currentScreen = "clue"
                    }
                    "clue" -> ClueScreen(viewModel,
                        onFound = {
                            if (viewModel.isCurrentClueFinal()) {
                                viewModel.stopHunt()
                                currentScreen = "completion"
                            } else {
                                currentScreen = "solved"
                            }
                        },
                        onQuit = { currentScreen = "start"; viewModel.resetHunt() }
                    )
                    "solved" -> ClueSolvedScreen(viewModel) {
                        viewModel.nextClue()
                        currentScreen = "clue"
                    }
                    "completion" -> CompletionScreen(viewModel) {
                        viewModel.resetHunt()
                        currentScreen = "start"
                    }
                }
            }
        }
    }
    private fun checkAllPermissions(): Boolean {
        return arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACTIVITY_RECOGNITION
        ).all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}

@Composable
fun PermissionsScreen(onGrant: () -> Unit) {
    Column (
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Permissions Required", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(32.dp))
        Text("This app needs location and activity recognition permissions.")
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = onGrant) { Text("Grant Permissions") }
    }
}

@Composable
fun StartScreen(viewModel: CampusTreasureHuntViewModel, onStart: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text(uiState.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            uiState.rules.forEach { rule ->
                Text(rule, fontSize = 14.sp)
                if (rule.isEmpty()) Spacer(modifier = Modifier.height(8.dp))
            }
        }

        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
            Text("Start Hunt")
        }
    }
}

@Composable
fun ClueScreen(viewModel: CampusTreasureHuntViewModel, onFound: () -> Unit, onQuit: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()
    var showError by remember { mutableStateOf(false) }
    var currentLocation by remember { mutableStateOf<Location?>(null) }

    // Get the fusedLocationClient from the activity
    val context = LocalContext.current
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Row - Timer and Clue Number
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Timer Box
            Card (
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Timer",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatTime(uiState.elapsedTime),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Clue Number Box
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Clue #",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.currentClueNumber}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Clue Text
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Clue:",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    text = uiState.currentClue?.clueText ?: "",
                    fontSize = 14.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compass Box
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Compass",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        text = uiState.compassDirection,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Current location display and button
            Card(
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Current Location: ${
                            currentLocation?.let {
                                "Lat: ${String.format("%.4f", it.latitude)}, Lon: ${String.format("%.4f", it.longitude)}"
                            } ?: "Unknown"
                        }",
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                                fusedLocationClient.getCurrentLocation(
                                    Priority.PRIORITY_HIGH_ACCURACY,
                                    null
                                ).addOnSuccessListener { loc: Location? ->
                                    currentLocation = loc
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Get Current Location")
                    }
                }
            }
        }

        // Found It Button
        Button(
            onClick = {
                if (viewModel.checkLocation()) onFound() else showError = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text(
                text = "Found It!",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { viewModel.showHint() },
                modifier = Modifier.weight(1f)
            ) {
                Text("Hint")
            }

            OutlinedButton(
                onClick = onQuit,
                modifier = Modifier.weight(1f)
            ) {
                Text("Quit Hunt")
            }
        }
    }

    if (uiState.showHint) {
        AlertDialog(
            onDismissRequest = { viewModel.hideHint() },
            title = { Text("Hint") },
            text = { Text(uiState.currentClue?.hintText ?: "") },
            confirmButton = { TextButton(onClick = { viewModel.hideHint() }) { Text("OK") } }
        )
    }

    if (showError) {
        AlertDialog(
            onDismissRequest = { showError = false },
            title = { Text("Not There Yet") },
            text = { Text("You're not close enough. Keep looking!") },
            confirmButton = { TextButton(onClick = { showError = false }) { Text("OK") } }
        )
    }
}

@Composable
fun ClueSolvedScreen(viewModel: CampusTreasureHuntViewModel, onContinue: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text("Clue Solved!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))

        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(uiState.currentClue?.locationInfo ?: "")
        }

        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text("Continue")
        }
    }
}

@Composable
fun CompletionScreen(viewModel: CampusTreasureHuntViewModel, onHome: () -> Unit) {
    val uiState by viewModel.uiState.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Congratulations!", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))
        Text("Total Time: ${formatTime(uiState.elapsedTime)}", fontSize = 20.sp)
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = onHome) { Text("Home") }
    }
}

private fun formatTime(millis: Long): String {
    val seconds = (millis / 1000) % 60
    val minutes = (millis / (1000 * 60)) % 60
    return String.format("%d:%02d", minutes, seconds)
}