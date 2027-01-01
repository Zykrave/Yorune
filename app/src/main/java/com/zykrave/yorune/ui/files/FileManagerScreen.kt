package com.zykrave.yorune.ui.files

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.data.media.FileEntry
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.common.formatFileSize
import com.zykrave.yorune.ui.theme.CreamInkBackIconPlate
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkPlainIconButton
import com.zykrave.yorune.ui.theme.CreamInkScrollDivider
import com.zykrave.yorune.ui.theme.CreamInkSegmentedIconBar
import com.zykrave.yorune.ui.theme.CreamInkSegmentedIconItem
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.creamInkModalBorder
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneErrorButtonColors
import com.zykrave.yorune.ui.theme.yoruneEdgeFade
import com.zykrave.yorune.ui.theme.yoruneItemEntrance
import com.zykrave.yorune.ui.theme.rememberYoruneItemEntranceState
import com.zykrave.yorune.ui.theme.yoruneMenuItemColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.data.media.StorageOverview
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FileManagerScreen(
    viewModel: YoruneViewModel,
    onPickSafFolder: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var storage by remember { mutableStateOf(StorageOverview(totalBytes = 0L, freeBytes = 0L, usedBytes = 0L)) }
    var roots by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var currentDirUri by remember { mutableStateOf<Uri?>(null) }
    var dirStack by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var filterQuery by remember { mutableStateOf("") }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<FileEntry?>(null) }
    var clipboardEntry by remember { mutableStateOf<Pair<FileEntry, Boolean>?>(null) } // entry to isMove

    fun refreshDir() {
        scope.launch {
            val loadedRoots = withContext(Dispatchers.IO) { viewModel.fileManager.getPersistedTreeUris() }
            roots = loadedRoots
            val target = currentDirUri ?: loadedRoots.firstOrNull()
            currentDirUri = target
            entries = if (target != null) {
                viewModel.fileManager.listDirectory(target)
            } else {
                emptyList()
            }
        }
    }

    LaunchedEffect(Unit) {
        storage = withContext(Dispatchers.IO) { viewModel.fileManager.getInternalStorageOverview() }
    }

    LaunchedEffect(currentDirUri) { refreshDir() }

    BackHandler {
        if (dirStack.isNotEmpty()) {
            currentDirUri = dirStack.last()
            dirStack = dirStack.dropLast(1)
        } else {
            onBack()
        }
    }

    val visibleEntries = remember(entries, filterQuery) {
        if (filterQuery.isBlank()) entries
        else entries.filter { it.name.contains(filterQuery, ignoreCase = true) }
    }
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val filesListState = rememberLazyListState()
    val showTopDivider by remember(filesListState) {
        derivedStateOf { filesListState.canScrollBackward }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("file_manager_screen")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CreamInkBackIconPlate(
                    onClick = {
                        if (dirStack.isNotEmpty()) {
                            currentDirUri = dirStack.last()
                            dirStack = dirStack.dropLast(1)
                        } else onBack()
                    }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "File Manager",
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CreamInkBrushStroke(width = 36.dp, height = 4.dp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val fileBarItems = buildList {
                    if (currentDirUri != null) {
                        add(
                            CreamInkSegmentedIconItem(
                                icon = YoruneIcons.CreateNewFolder,
                                contentDescription = "New folder",
                                onClick = { showCreateFolderDialog = true },
                                motion = YoruneIconMotion.BOUNCE
                            )
                        )
                    }
                    add(
                        CreamInkSegmentedIconItem(
                            icon = YoruneIcons.Refresh,
                            contentDescription = "Refresh",
                            onClick = { refreshDir() },
                            motion = YoruneIconMotion.SPIN
                        )
                    )
                }
                CreamInkSegmentedIconBar(items = fileBarItems)
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(colors = yoruneTextButtonColors(), onClick = onPickSafFolder) {
                    CreamInkButtonLabel("+ Storage")
                }
            }
        }

        CreamInkScrollDivider(visible = showTopDivider)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp)
                .creamInkCard(RoundedCornerShape(extras.cardRadius))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(YoruneIcons.Storage, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Internal Storage · ${formatFileSize(storage.freeBytes)} free of ${formatFileSize(storage.totalBytes)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { storage.usedFraction },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(extras.smallRadius)),
                color = colors.accent,
                trackColor = colors.outlineSubtle
            )
        }

        clipboardEntry?.let { (entry, isMove) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .creamInkCard(
                        shape = RoundedCornerShape(extras.cardRadius),
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${if (isMove) "Move" else "Copy"}: ${entry.name}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(colors = yoruneTextButtonColors(), onClick = { clipboardEntry = null }) {
                        CreamInkButtonLabel("Cancel")
                    }
                    Button(
                        enabled = currentDirUri != null,
                        shape = RoundedCornerShape(999.dp),
                        colors = yoruneButtonColors(),
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            val dest = currentDirUri ?: return@Button
                            scope.launch {
                                val ok = viewModel.fileManager.copyOrMoveFile(entry.uri, entry.name, entry.mimeType, dest, isMove)
                                viewModel.showToast(if (ok) "Operation complete" else "Could not complete file operation")
                                clipboardEntry = null
                                refreshDir()
                            }
                        }
                    ) { CreamInkButtonLabel("Paste") }
                }
            }
        }

        CreamInkTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            placeholder = { Text("Filter current folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
        )

        if (roots.isEmpty()) {
            CreamInkEmptyState(
                message = "No folders connected yet",
                actionLabel = "Pick Folder",
                onAction = onPickSafFolder
            )
        } else {
            val filesEntranceState = rememberYoruneItemEntranceState(
                listKey = "files_${currentDirUri?.toString() ?: "root"}",
                isScrolling = { filesListState.isScrollInProgress }
            )
            LazyColumn(
                state = filesListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                itemsIndexed(
                    items = visibleEntries,
                    key = { _, it -> it.uri.toString() },
                    contentType = { _, it -> if (it.isDirectory) "folder_entry" else "file_entry" }
                ) { idx, entry ->
                    var menuOpen by remember { mutableStateOf(false) }
                    val rowInteraction = remember(entry.uri) { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .yoruneEdgeFade(entry.uri.toString(), filesListState)
                            .yoruneItemEntrance(filesEntranceState, entry.uri.toString(), idx)
                            .fillMaxWidth()
                            .yorunePressScale(rowInteraction, pressedScale = 0.98f)
                            .clickable(
                                interactionSource = rowInteraction,
                                indication = LocalIndication.current
                            ) {
                                if (entry.isDirectory) {
                                    currentDirUri?.let { dirStack = dirStack + it }
                                    currentDirUri = entry.uri
                                }
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (entry.isDirectory) YoruneIcons.Folder else YoruneIcons.InsertDriveFile,
                            contentDescription = null,
                            tint = if (entry.isDirectory) colors.accent else colors.mutedText,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (entry.isDirectory) "Folder" else formatFileSize(entry.sizeBytes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.mutedText
                            )
                        }
                        Box {
                            CreamInkPlainIconButton(
                                icon = YoruneIcons.MoreVert,
                                contentDescription = "File actions",
                                onClick = { menuOpen = true },
                                tint = colors.mutedText,
                                motion = YoruneIconMotion.BOUNCE
                            )
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                shape = RoundedCornerShape(extras.cardRadius),
                                containerColor = colors.cardSurface,
                                border = creamInkModalBorder()
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    leadingIcon = { Icon(YoruneIcons.Edit, contentDescription = null) },
                                    colors = yoruneMenuItemColors(),
                                    onClick = { renameTarget = entry; menuOpen = false }
                                )
                                if (!entry.isDirectory) {
                                    DropdownMenuItem(
                                        text = { Text("Copy") },
                                        leadingIcon = { Icon(YoruneIcons.ContentCopy, contentDescription = null) },
                                        colors = yoruneMenuItemColors(),
                                        onClick = { clipboardEntry = entry to false; menuOpen = false }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move") },
                                        leadingIcon = { Icon(YoruneIcons.DriveFileMove, contentDescription = null) },
                                        colors = yoruneMenuItemColors(),
                                        onClick = { clipboardEntry = entry to true; menuOpen = false }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete Permanently", color = colors.error) },
                                    leadingIcon = { Icon(YoruneIcons.Delete, contentDescription = null, tint = colors.error) },
                                    colors = yoruneMenuItemColors(),
                                    onClick = { deleteTarget = entry; menuOpen = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog && currentDirUri != null) {
        var name by remember { mutableStateOf("") }
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Create Folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                CreamInkTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        scope.launch {
                            val ok = viewModel.fileManager.createFolder(currentDirUri!!, name)
                            viewModel.showToast(if (ok) "Folder created" else "Could not create folder")
                            refreshDir()
                        }
                        showCreateFolderDialog = false
                    }
                ) { CreamInkButtonLabel("Create") }
            },
            dismissButton = {
                TextButton(
                    colors = yoruneTextButtonColors(),
                    onClick = { showCreateFolderDialog = false }
                ) { CreamInkButtonLabel("Cancel") }
            }
        )
    }

    renameTarget?.let { entry ->
        var newName by remember(entry) { mutableStateOf(entry.name) }
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Rename", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                CreamInkTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        scope.launch {
                            val ok = viewModel.fileManager.renameEntry(entry.uri, newName)
                            viewModel.showToast(if (ok) "Renamed" else "Rename failed")
                            refreshDir()
                        }
                        renameTarget = null
                    }
                ) { CreamInkButtonLabel("Save") }
            },
            dismissButton = {
                TextButton(
                    colors = yoruneTextButtonColors(),
                    onClick = { renameTarget = null }
                ) { CreamInkButtonLabel("Cancel") }
            }
        )
    }

    deleteTarget?.let { entry ->
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Permanent Deletion Warning", maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Text(
                    "\"${entry.name}\" will be permanently deleted from device storage and cannot be recovered. Continue?",
                    color = colors.mutedText
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneErrorButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        scope.launch {
                            val ok = viewModel.fileManager.deleteEntry(entry.uri)
                            viewModel.showToast(if (ok) "Permanently deleted" else "Delete failed")
                            refreshDir()
                        }
                        deleteTarget = null
                    }
                ) { CreamInkButtonLabel("Delete") }
            },
            dismissButton = {
                TextButton(
                    colors = yoruneTextButtonColors(),
                    onClick = { deleteTarget = null }
                ) { CreamInkButtonLabel("Cancel") }
            }
        )
    }
}
