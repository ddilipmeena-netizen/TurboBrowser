package com.turbobrowser.downloader.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.turbobrowser.downloader.ads.AdMobConfig
import com.turbobrowser.downloader.ads.AdMobManager

/**
 * Displays a native Google AdMob MEDIUM_RECTANGLE (300x250) ad card inside a popup dialog.
 * Shows live loading and error feedback so users never see an unexplained blank box.
 */
@Composable
fun StartupAdDialog(
    adUnitId: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isTest = AdMobConfig.isSampleUnitId(adUnitId)
    var isLoading by remember(adUnitId) { mutableStateOf(true) }
    var errorMessage by remember(adUnitId) { mutableStateOf<String?>(null) }

    val adView = remember(adUnitId) {
        AdView(context).apply {
            setAdSize(AdSize.MEDIUM_RECTANGLE)
            this.adUnitId = adUnitId
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    isLoading = false
                    errorMessage = null
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    isLoading = false
                    errorMessage = AdMobManager.friendlyLoadError(adError)
                }
            }
        }
    }

    DisposableEffect(adView) {
        AdMobManager.runWhenReady(context) {
            runCatching {
                adView.loadAd(AdRequest.Builder().build())
            }.onFailure { err ->
                isLoading = false
                errorMessage = "AdMob failed to start: ${err.message}"
            }
        }
        onDispose {
            runCatching { adView.destroy() }
        }
    }

    AlertDialog(
        containerColor = Color.White,
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sponsored Ad",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1F2329)
                    )
                    if (isTest) {
                        Surface(
                            color = Color(0xFFE0F2FE),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "TEST",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0369A1),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close ad",
                        tint = Color(0xFF1F2329),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF3F4F6),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(266.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (errorMessage == null) {
                        AndroidView(
                            factory = { adView },
                            modifier = Modifier.size(width = 300.dp, height = 250.dp)
                        )
                    }
                    if (isLoading) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Loading Google AdMob ad…",
                                fontSize = 12.sp,
                                color = Color(0xFF4B5563)
                            )
                        }
                    }
                    errorMessage?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 13.sp,
                            color = Color(0xFFB91C1C),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Continue to Browser")
            }
        }
    )
}
