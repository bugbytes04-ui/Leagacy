package com.example.secureapp.presentation.ui

import androidx.compose.foundation.layout.heightIn
import android.content.Context
import com.example.secureapp.data.StoreProfile
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.domain.model.LineCodec
import com.example.secureapp.utils.EncryptionUtil
import com.example.secureapp.utils.InvoiceHtml

/**
 * A4 tax-invoice preview in a WebView (reference style) with a
 * "Print / Save as PDF" action — the Android print dialog offers
 * real printers AND the built-in "Save as PDF" destination.
 */
@Composable
fun InvoicePrintScreen(
    invoice: Invoice,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val invoiceNo = remember(invoice) { InvoiceHtml.invoiceNumber(invoice) }
    val html = remember(invoice) {
        val payload = runCatching { EncryptionUtil.decrypt(invoice.linesEncrypted) }.getOrDefault("")
        val store = LineCodec.storeJson(payload)?.let { StoreProfile.parse(org.json.JSONObject(it)) }
            ?: StoreProfile.load(context)
        InvoiceHtml.build(invoice, LineCodec.decode(payload), store)
    }

    var pageLoaded by remember { mutableStateOf(false) }

    val webView = remember {
        WebView(context).apply {
            settings.apply {
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    pageLoaded = true
                }
            }
            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        }
    }

    DisposableEffect(Unit) {
        onDispose { webView.destroy() }
    }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Invoice Preview",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "$invoiceNo · A4",
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Button(
                    onClick = { printWebView(context, webView, invoiceNo) },
                    enabled = pageLoaded
                ) {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = null,
                        modifier = Modifier.width(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pageLoaded) "Print / PDF" else "Loading…")
                }
            }
        }
    ) { padding ->
        AndroidView(
            factory = { webView },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}

private fun printWebView(context: Context, webView: WebView, jobName: String) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val adapter = webView.createPrintDocumentAdapter(jobName)
    printManager.print(
        jobName,
        adapter,
        PrintAttributes.Builder().build()
    )
}
