package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object WorkspaceExporter {

    suspend fun exportToZip(context: Context, workspaceRoot: File, destinationUri: Uri): Int =
        withContext(Dispatchers.IO) {
            var count = 0
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                ZipOutputStream(out).use { zos ->
                    workspaceRoot.walkTopDown()
                        .onEnter { it.name != ".vscodroid_git" && it.name != "build" }
                        .filter { it.isFile }
                        .forEach { file ->
                            val rel = file.relativeTo(workspaceRoot).invariantSeparatorsPath
                            zos.putNextEntry(ZipEntry(rel))
                            file.inputStream().use { input -> input.copyTo(zos) }
                            zos.closeEntry()
                            count++
                        }
                }
            }
            count
        }
}
