package com.turbobrowser.downloader.ui.components

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Displays the user's configured AdSense / sponsored page slot at most ONCE per app launch
 * with an immediate Close button. Does not interfere with the browser's AdBlocker.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StartupAdDialog(
    clientId: String,
    slotId: String,
    pageUrl: String,
    onDismiss: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit
) {
    val safeClient = clientId.trim().replace(Regex("[^a-zA-Z0-9-]"), "")
    val safeSlot = slotId.trim().replace(Regex("[^0-9]"), "")
    val cleanPageUrl = pageUrl.trim().takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }

    val adHtml = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <style>
            body { margin: 0; padding: 8px; display: flex; justify-content: center; align-items: center; background: #ffffff; font-family: sans-serif; }
          </style>
          <script async src="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=$safeClient" crossorigin="anonymous"></script>
        </head>
        <body>
          <ins class="adsbygoogle"
               style="display:block;width:300px;height:250px"
               data-ad-client="$safeClient"
               data-ad-slot="$safeSlot"></ins>
          <script>(adsbygoogle = window.adsbygoogle || []).push({});</script>
        </body>
        </html>
    """.trimIndent()

    AlertDialog(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sponsored Ad", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close ad", modifier = Modifier.size(18.dp))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val clicked = request?.url?.toString() ?: return false
                                        if (cleanPageUrl != null && clicked == cleanPageUrl) return false
                                        onDismiss()
                                        onOpenUrlInBrowser(clicked)
                                        return true
                                    }
                                }
                                if (cleanPageUrl != null) {
                                    loadUrl(cleanPageUrl)
                                } else {
                                    loadDataWithBaseURL(
                                        "https://localhost/",
                                        adHtml,
                                        "text/html",
                                        "UTF-8",
                                        null
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(270.dp)
                    )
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
