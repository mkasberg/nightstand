package com.mkasberg.nightstand.background

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile

/** Finds the picture to show from a folder chosen with the system folder picker. Blocking; call off the main thread. */
object DeviceFolderImages {
    fun pick(context: Context, treeUri: String, slot: Long?, shift: Int = 0): Uri? = runCatching {
        val dir = DocumentFile.fromTreeUri(context, treeUri.toUri()) ?: return null
        val images = dir.listFiles().filter { it.isFile && it.type?.startsWith("image/") == true && it.name != null }
        if (images.isEmpty()) return null
        val byName = images.associateBy { it.name!! }
        val names = byName.keys.toList()
        val base = slot?.let { pickRotatingImage(names, it) }
        byName[shiftImage(names, base, shift)]?.uri
    }.getOrNull()
}
