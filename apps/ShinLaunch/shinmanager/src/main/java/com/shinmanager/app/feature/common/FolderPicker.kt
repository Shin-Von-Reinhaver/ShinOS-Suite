package com.shinmanager.app.feature.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R
import com.shinmanager.app.feature.files.rememberStorageAccessRequest
import java.io.File

@Composable
fun FolderRow(folder: File, onOpen: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onOpen),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
        headlineContent = { Text(folder.name) },
    )
}

@Composable
fun NeedAccess(onChanged: () -> Unit, modifier: Modifier = Modifier) {
    val request = rememberStorageAccessRequest(onChanged)
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.files_perm_body))
        Button(onClick = request) { Text(stringResource(R.string.files_perm_enable)) }
    }
}

/** Subfolder yang terlihat, urut nama. */
fun visibleFolders(dir: File): List<File> =
    dir.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }

/** Folder awal: Download bila ada, selain itu akar penyimpanan. */
fun defaultFolder(root: File): File = File(root, "Download").takeIf { it.isDirectory } ?: root
