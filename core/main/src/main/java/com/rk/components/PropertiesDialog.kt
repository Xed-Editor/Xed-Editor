package com.rk.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rk.file.FileObject
import com.rk.file.FileOperations
import com.rk.file.FilePropertiesRegistry
import com.rk.file.FileSnapshot
import com.rk.file.FileWrapper
import com.rk.file.ZipCompressionMethod
import com.rk.file.ZipFileObject
import com.rk.file.onIo
import com.rk.file.snapshot
import com.rk.resources.fillPlaceholders
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.utils.formatFileSize
import com.rk.utils.rememberNumberFormatter
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ContentProgress(val totalSize: Long, val totalItems: Long)

enum class PropertyRoutes(val label: String, val route: String) {
    GENERAL(strings.general.getString(), "general"),
    ADVANCED(strings.advanced.getString(), "advanced"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertiesDialog(file: FileObject, onDismiss: () -> Unit) {
    val pagerState = rememberPagerState(initialPage = 0) { PropertyRoutes.entries.size }
    val scope = rememberCoroutineScope()
    val snapshot by
        produceState<FileSnapshot?>(initialValue = null, key1 = file) {
            value = runCatching { file.snapshot() }.getOrNull()
        }

    val scrollStates = PropertyRoutes.entries.map { rememberScrollState() }
    val currentScrollState = scrollStates[pagerState.currentPage]
    val showHorizontalDivider by
        remember(pagerState.currentPage) { derivedStateOf { currentScrollState.canScrollForward } }

    XedDialog(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            Text(
                text = stringResource(strings.properties),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 16.dp),
            )

            PrimaryScrollableTabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                PropertyRoutes.entries.forEachIndexed { index, destination ->
                    XedTab(
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        text = { Text(text = destination.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = PropertyRoutes.entries.size,
                pageSpacing = 16.dp,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { page ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().verticalScroll(scrollStates[page]).padding(all = 24.dp),
                ) {
                    val current = snapshot
                    if (current == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        when (PropertyRoutes.entries[page]) {
                            PropertyRoutes.GENERAL -> GeneralProperties(current)
                            PropertyRoutes.ADVANCED -> AdvancedProperties(current)
                        }
                    }
                }
            }

            if (showHorizontalDivider) HorizontalDivider()

            Box(modifier = Modifier.padding(start = 24.dp, bottom = 24.dp, end = 24.dp).align(Alignment.End)) {
                TextButton(onClick = onDismiss) { Text(text = stringResource(strings.close)) }
            }
        }
    }
}

@Composable
fun GeneralProperties(snapshot: FileSnapshot) {
    val file = snapshot.file
    var size by remember { mutableStateOf(strings.calculating.getString()) }
    var itemsCount by remember { mutableStateOf("0") }
    val numberFormatter = rememberNumberFormatter()

    val lastModified by
        produceState(stringResource(strings.loading), snapshot) {
            val lastModified = snapshot.lastModified

            if (lastModified == null) {
                value = strings.unknown.getString()
                return@produceState
            }

            value =
                DateFormat.getDateTimeInstance(
                        DateFormat.MEDIUM,
                        DateFormat.MEDIUM,
                        Locale.getDefault(),
                    )
                    .format(Date(lastModified))
        }

    LaunchedEffect(snapshot) {
        if (snapshot.isFile) {
            size =
                formatFileSize(
                    (withContext(Dispatchers.IO) {
                        val f = file
                        if (f.isDirectory()) null else runCatching { f.length() }.getOrNull()
                    }) ?: 0L
                )
        } else {
            val progress = file.onIo { FileOperations.calculateContent(this) }
            size = formatFileSize(progress.totalSize)
            itemsCount = numberFormatter.format(progress.totalItems)
        }
    }

    InfoRow(stringResource(strings.name), snapshot.name)
    InfoRow(stringResource(strings.path), snapshot.path)
    InfoRow(
        label = stringResource(strings.type),
        value =
            if (snapshot.isDirectory) {
                stringResource(strings.folder)
            } else {
                stringResource(strings.file)
            },
    )
    if (snapshot.isDirectory) {
        InfoRow(
            label = stringResource(strings.content),
            value = stringResource(strings.content_property).fillPlaceholders(itemsCount, size),
        )
    } else {
        InfoRow(label = stringResource(strings.size), value = size)
    }
    InfoRow(stringResource(strings.last_modified), lastModified)
}

@Composable
fun AdvancedProperties(snapshot: FileSnapshot) {
    val file = snapshot.file
    InfoRow(stringResource(strings.permissions), getPseudoPermissions(snapshot))
    InfoRow(stringResource(strings.wrapper_type), file.javaClass.simpleName)

    if (file is ZipFileObject) {
        ZipProperties(snapshot)
    }

    FilePropertiesRegistry.getProperties(snapshot).forEach { property ->
        InfoRow(
            label = property.label,
            value = property.value,
            customTextColor = property.valueColor,
        )
    }

    if (file is FileWrapper && snapshot.isFile) {
        var fileInfo by remember { mutableStateOf(strings.loading.getString()) }
        InfoRow(label = stringResource(strings.file_type), fileInfo)

        LaunchedEffect(snapshot) {
            fileInfo =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val process = ProcessBuilder("file", file.getAbsolutePath()).start()
                        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                        val error = process.errorStream.bufferedReader().use { it.readText() }.trim()
                        val code = process.waitFor()
                        if (code == 0) {
                            output
                                .removePrefix(file.getAbsolutePath())
                                .removePrefix(file.getCanonicalPath())
                                .removePrefix(":")
                        } else {
                            error
                        }
                    }
                        .getOrElse { it.message.orEmpty() }
                }
        }
    }
}

private data class ZipInfo(
    val comment: String?,
    val compressedSize: Long,
    val size: Long,
    val crc: Long,
    val compressionMethod: ZipCompressionMethod?,
)

@Composable
private fun ZipProperties(snapshot: FileSnapshot) {
    val file = snapshot.file as ZipFileObject
    var comment by remember(snapshot) { mutableStateOf<String?>(null) }
    var compressedSize by remember(snapshot) { mutableLongStateOf(0L) }
    var size by remember(snapshot) { mutableLongStateOf(0L) }
    var crc by remember(snapshot) { mutableLongStateOf(0L) }
    var compressionMethod by remember(snapshot) { mutableStateOf<ZipCompressionMethod?>(null) }

    LaunchedEffect(snapshot) {
        val zip =
            withContext(Dispatchers.IO) {
                ZipInfo(
                    comment = file.getComment(),
                    compressedSize = file.getCompressedSize(),
                    size = file.length(),
                    crc = file.getCrc(),
                    compressionMethod = file.getCompressionMethod(),
                )
            }
        comment = zip.comment
        compressedSize = zip.compressedSize
        size = zip.size
        crc = zip.crc
        compressionMethod = zip.compressionMethod
    }

    val compressionRatio =
        if (size > 0L) {
            compressedSize.toDouble() / size.toDouble() * 100
        } else 0.0

    if (snapshot.isFile) {
        InfoRow(stringResource(strings.compressed_size), formatFileSize(compressedSize))
        InfoRow(stringResource(strings.compression_ratio), "%.1f%%".format(compressionRatio))
    }
    InfoRow(stringResource(strings.compression_method), compressionMethod?.label ?: ZipCompressionMethod.UNKNOWN.label)
    if (snapshot.isFile) {
        InfoRow(stringResource(strings.crc_32), crc.toString(16).uppercase())
    }
    comment?.let { InfoRow(stringResource(strings.comment), it) }
}

@Composable
fun InfoRow(label: String, value: String, customTextColor: Color? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        label = { Text(label) },
        readOnly = true,
        colors =
            OutlinedTextFieldDefaults.colors().run {
                customTextColor?.let { copy(focusedTextColor = it, unfocusedTextColor = it) } ?: this
            },
    )
}

private fun getPseudoPermissions(snapshot: FileSnapshot): String {
    val type =
        when {
            snapshot.isDirectory -> "d"
            snapshot.isSymlink -> "l"
            else -> "-"
        }

    val r = if (snapshot.canRead) "r" else "-"
    val w = if (snapshot.canWrite) "w" else "-"
    val x = if (snapshot.canExecute) "x" else "-"
    return "$type$r$w$x"
}
