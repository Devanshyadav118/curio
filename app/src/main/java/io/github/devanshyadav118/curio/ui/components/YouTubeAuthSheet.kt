/*
 * Copyright (C) 2026 Devansh Yadav
 *
 * This file is part of Curio.
 *
 * Curio is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.devanshyadav118.curio.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.data.auth.CookieValidationResult
import io.github.devanshyadav118.curio.data.auth.YouTubeAccountState
import io.github.devanshyadav118.curio.data.auth.YouTubeCookieParser
import io.github.devanshyadav118.curio.data.auth.YouTubeLoginMethod
import io.github.devanshyadav118.curio.data.auth.YouTubeSessionStatus

private const val YOUTUBE_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2F%3Fapp%3Dm"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun YouTubeAuthSheet(
    accountState: YouTubeAccountState,
    onDismiss: () -> Unit,
    onStartWebViewSignIn: () -> Unit,
    onOpenCookieOverride: () -> Unit,
    onSignOutAndClear: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.yt_account_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.yt_account_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            YouTubeAccountStatusCard(accountState = accountState)

            if (accountState.needsAttention) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.yt_account_reauth_advisory),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                onClick = onStartWebViewSignIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("yt_auth_webview_button"),
            ) {
                Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    stringResource(
                        if (accountState.needsAttention) R.string.yt_account_reauth else R.string.yt_account_sign_in_webview,
                    ),
                )
            }

            OutlinedButton(
                onClick = onOpenCookieOverride,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("yt_auth_override_button"),
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.yt_account_override_cookies))
            }

            if (accountState.status != YouTubeSessionStatus.SIGNED_OUT) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(
                    onClick = onSignOutAndClear,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("yt_auth_logout_button"),
                ) {
                    Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.yt_account_logout_clear))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouTubeAccountStatusCard(
    accountState: YouTubeAccountState,
    modifier: Modifier = Modifier,
) {
    val containerColor = when (accountState.status) {
        YouTubeSessionStatus.SIGNED_IN -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        YouTubeSessionStatus.NEEDS_REAUTH,
        YouTubeSessionStatus.INVALID_COOKIES,
        -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        YouTubeSessionStatus.SIGNED_OUT -> MaterialTheme.colorScheme.surfaceContainer
    }
    val statusLabel = when (accountState.status) {
        YouTubeSessionStatus.SIGNED_IN -> stringResource(R.string.yt_account_signed_in)
        YouTubeSessionStatus.NEEDS_REAUTH -> stringResource(R.string.yt_account_needs_reauth)
        YouTubeSessionStatus.INVALID_COOKIES -> stringResource(R.string.yt_account_invalid_cookies)
        YouTubeSessionStatus.SIGNED_OUT -> stringResource(R.string.yt_account_signed_out)
    }
    val statusIcon = when (accountState.status) {
        YouTubeSessionStatus.SIGNED_IN -> Icons.Outlined.VerifiedUser
        YouTubeSessionStatus.NEEDS_REAUTH,
        YouTubeSessionStatus.INVALID_COOKIES,
        -> Icons.Outlined.WarningAmber
        YouTubeSessionStatus.SIGNED_OUT -> Icons.Outlined.AccountCircle
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("yt_account_status_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = if (accountState.needsAttention) {
                        MaterialTheme.colorScheme.error
                    } else if (accountState.isSignedIn) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    accountState.method?.let { method ->
                        Text(
                            text = stringResource(
                                if (method == YouTubeLoginMethod.WEBVIEW) {
                                    R.string.yt_account_method_webview
                                } else {
                                    R.string.yt_account_method_override
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            accountState.statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val meta = accountState.metadata
            if (meta != null && meta.cookieCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (meta.hasSapisid) {
                        AssistChip(
                            onClick = {},
                            label = { Text("SAPISID", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Cookie, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                        )
                    }
                    if (meta.has3pSapisid) {
                        AssistChip(
                            onClick = {},
                            label = { Text("3PAPISID", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                    if (meta.hasSidPair) {
                        AssistChip(
                            onClick = {},
                            label = { Text("SID", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                    Formatters.formatTimestamp(accountState.signedInAtEpochMs)?.let { ts ->
                        AssistChip(
                            onClick = {},
                            label = { Text(ts, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeWebViewLoginDialog(
    onCookiesCaptured: (String) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    var progress by remember { mutableIntStateOf(0) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var alreadyCaptured by remember { mutableStateOf(false) }

    fun collectAndSubmitCookies(silentIfMissing: Boolean) {
        if (alreadyCaptured) return
        val cm = CookieManager.getInstance()
        val combinedRaw = listOf(
            "https://www.youtube.com",
            "https://m.youtube.com",
            "https://youtube.com",
        ).mapNotNull { cm.getCookie(it)?.takeIf { c -> c.isNotBlank() } }
            .joinToString("; ")

        when (val check = YouTubeCookieParser.validateCookies(combinedRaw)) {
            is CookieValidationResult.Valid -> {
                onCookiesCaptured(check.normalizedHeader).fold(
                    onSuccess = {
                        alreadyCaptured = true
                        onDismiss()
                    },
                    onFailure = { err ->
                        feedbackMessage = err.localizedMessage ?: "Failed to save YouTube session."
                    },
                )
            }
            is CookieValidationResult.Invalid -> {
                if (!silentIfMissing) {
                    feedbackMessage = check.reason
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.clearHistory()
                wv.destroy()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("yt_webview_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                        )
                    }
                    Text(
                        text = stringResource(R.string.yt_account_webview_title),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { collectAndSubmitCookies(silentIfMissing = false) },
                        modifier = Modifier.testTag("yt_webview_capture_button"),
                    ) {
                        Text(stringResource(R.string.yt_account_webview_confirm))
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text(
                    text = feedbackMessage ?: stringResource(R.string.yt_account_webview_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (feedbackMessage != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true

                            webChromeClient = object : android.webkit.WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val uri = request?.url ?: return true
                                    if (uri.scheme != "https") return true
                                    return !YouTubeCookieParser.isAllowedLoginNavigationHost(uri.host)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    val host = url?.let { android.net.Uri.parse(it).host }?.lowercase().orEmpty()
                                    if (host == "www.youtube.com" || host == "m.youtube.com" || host == "youtube.com") {
                                        CookieManager.getInstance().flush()
                                        collectAndSubmitCookies(silentIfMissing = true)
                                    }
                                }
                            }
                            loadUrl(YOUTUBE_LOGIN_URL)
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun ManualCookieOverrideDialog(
    onSaveCookies: (String) -> Result<Unit>,
    onDismiss: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.yt_account_override_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.yt_account_override_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorMsg = null
                    },
                    placeholder = { Text(stringResource(R.string.yt_account_override_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    isError = errorMsg != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .testTag("yt_cookie_override_input"),
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveCookies(input).fold(
                        onSuccess = { onDismiss() },
                        onFailure = { err ->
                            errorMsg = err.localizedMessage ?: "Invalid YouTube cookies."
                        },
                    )
                },
                modifier = Modifier.testTag("yt_cookie_override_save_button"),
            ) {
                Text(stringResource(R.string.yt_account_save_cookies))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
