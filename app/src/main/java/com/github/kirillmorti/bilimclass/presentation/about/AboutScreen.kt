/*
 * BilimClass Unofficial Android Client
 * Developer: Кирилл (121kirillmorti) — https://github.com/121kirillmorti
 * "О разработчике / О приложении" screen. Official APK is not modified or decompiled.
 */
package com.github.kirillmorti.bilimclass.presentation.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.github.kirillmorti.bilimclass.AppMetadata
import com.github.kirillmorti.bilimclass.R
import com.github.kirillmorti.bilimclass.core.designsystem.ExpressiveShapes
import com.github.kirillmorti.bilimclass.core.designsystem.SectionTitle
import com.github.kirillmorti.bilimclass.core.designsystem.appShape

@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .size(120.dp)
                .clip(appShape(ExpressiveShapes.Clover))
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Spacer(Modifier.height(12.dp))
        Text(AppMetadata.APP_NAME, style = MaterialTheme.typography.headlineLarge)
        Text(
            text = stringResource(R.string.app_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.about_version, AppMetadata.VERSION_NAME, AppMetadata.VERSION_CODE),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(24.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Column(Modifier.padding(20.dp)) {
                SectionTitle(
                    title = stringResource(R.string.about_developer_title),
                    subtitle = stringResource(R.string.about_developer_hint),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "${AppMetadata.DEVELOPER_NAME} · ${AppMetadata.DEVELOPER_GITHUB_LOGIN}",
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    AppMetadata.DEVELOPER_GITHUB_URL,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                    ),
                    modifier = Modifier.clickable { uriHandler.openUri(AppMetadata.DEVELOPER_GITHUB_URL) },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    AppMetadata.REPOSITORY_URL,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                    ),
                    modifier = Modifier.clickable { uriHandler.openUri(AppMetadata.REPOSITORY_URL) },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    stringResource(R.string.about_disclaimer_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.about_disclaimer), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(AppMetadata.DEVELOPER_CREDIT_LINE, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
