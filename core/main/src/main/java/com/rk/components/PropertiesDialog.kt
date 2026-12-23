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
import com.rk.file.FileEntry
import com.rk.file.FileOperations
import com.rk.file.FilePropertiesRegistry
import com.rk.file.FileSnapshot
import com.rk.file.FileWrapper
import com.rk.file.ZipCompressionMethod
import com.rk.file.ZipFileObject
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

@Composable
fun PropertiesDialog(fileEntry: FileEntry, onDismiss: () -> Unit) {
    val pagerState = rememberPagerState(initialPage = 0) { PropertyRoutes.entries.size }
    val scope = rememberCoroutineScope()

    XedDialog(onDismissRequest = onDismiss) {
        val scrollStates = PropertyRoutes.entries.map { rememberScrollState() }
        val currentScrollState = scrollStates[pagerState.currentPage]
        val showHorizontalDivider by
            remember(pagerState.currentPage) { derivedStateOf { currentScrollState.canScrollForward } }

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
                        text = {
                            Text(
                                text = destination.label,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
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
                    when (PropertyRoutes.entries[page]) {
                        PropertyRoutes.GENERAL -> GeneralProperties(fileEntry)
                        PropertyRoutes.ADVANCED -> AdvancedProperties(fileEntry)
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
fun GeneralProperties(fileEntry: FileEntry) {
    var size by remember { mutableStateOf(strings.calculating.getString()) }
    var itemsCount by remember { mutableStateOf("0") }
    val numberFormatter = rememberNumberFormatter()

    val lastModified by
        produceState(stringResource(strings.loading), fileEntry) {
            val lastModified = fileEntry.snapshot.lastModified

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

    LaunchedEffect(fileEntry) {
        if (fileEntry.snapshot.isFile) {
            size = formatFileSize(fileEntry.snapshot.length)
        } else {
            FileOperations.calculateContent(fileEntry.file) {
                size = formatFileSize(it.totalSize)
                itemsCount = numberFormatter.format(it.totalItems)
            }
        }
    }

    InfoRow(stringResource(strings.name), fileEntry.snapshot.name)
    InfoRow(stringResource(strings.path), fileEntry.snapshot.canonicalPath ?: fileEntry.snapshot.absolutePath)
    InfoRow(
        label = stringResource(strings.type),
        value =
            if (fileEntry.snapshot.isDirectory) {
                stringResource(strings.folder)
            } else {
                stringResource(strings.file)
            },
    )
    if (fileEntry.snapshot.isDirectory) {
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
fun AdvancedProperties(fileEntry: FileEntry) {
    InfoRow(stringResource(strings.permissions), getPseudoPermissions(fileEntry.snapshot))
    InfoRow(stringResource(strings.wrapper_type), fileEntry.file.javaClass.simpleName)

    if (fileEntry.file is ZipFileObject) {
        ZipProperties(fileEntry.file, fileEntry.snapshot)
    }

    FilePropertiesRegistry.getProperties(fileEntry.file).forEach { property ->
        InfoRow(
            label = property.label,
            value = property.value,
            customTextColor = property.valueColor,
        )
    }

    if (fileEntry.file is FileWrapper && fileEntry.snapshot.isFile) {
        var fileInfo by remember { mutableStateOf(strings.loading.getString()) }
        InfoRow(label = stringResource(strings.file_type), fileInfo)

        LaunchedEffect(fileEntry) {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val process = ProcessBuilder("file", fileEntry.snapshot.absolutePath).start()
                        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                        val error = process.errorStream.bufferedReader().use { it.readText() }.trim()
                        val code = process.waitFor()
                        Triple(code, output, error)
                    }
                        .getOrElse { Triple(-1, "", it.message.orEmpty()) }
                }

            fileInfo =
                if (result.first == 0) {
                    result.second
                        .removePrefix(fileEntry.snapshot.absolutePath)
                        .removePrefix(fileEntry.snapshot.canonicalPath.orEmpty())
                        .removePrefix(":")
                } else {
                    result.third
                }
        }
    }
}

@Composable
private fun ZipProperties(file: ZipFileObject, snapshot: FileSnapshot?) {
    var comment by remember(file) { mutableStateOf<String?>(null) }
    var compressedSize by remember(file) { mutableLongStateOf(0L) }
    var size by remember(file) { mutableLongStateOf(0L) }
    var crc by remember(file) { mutableLongStateOf(0L) }
    var compressionMethod by remember(file) { mutableStateOf<ZipCompressionMethod?>(null) }

    LaunchedEffect(file) {
        comment = file.getComment()
        compressedSize = file.getCompressedSize()
        size = file.length()
        crc = file.getCrc()
        compressionMethod = file.getCompressionMethod()
    }

    val compressionRatio =
        if (size > 0L) {
            compressedSize.toDouble() / size.toDouble() * 100
        } else 0.0

    if (snapshot?.isFile == true) {
        InfoRow(stringResource(strings.compressed_size), formatFileSize(compressedSize))
        InfoRow(stringResource(strings.compression_ratio), "%.1f%%".format(compressionRatio))
    }
    InfoRow(stringResource(strings.compression_method), compressionMethod?.label ?: ZipCompressionMethod.UNKNOWN.label)
    if (snapshot?.isFile == true) {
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

private fun getPseudoPermissions(file: FileSnapshot): String {
    val type =
        when {
            file.isDirectory -> "d"
            file.isSymlink -> "l"
            else -> "-"
        }

    val r = if (file.canRead) "r" else "-"
    val w = if (file.canWrite) "w" else "-"
    val x = if (file.canExecute) "x" else "-"
    return "$type$r$w$x"
}
