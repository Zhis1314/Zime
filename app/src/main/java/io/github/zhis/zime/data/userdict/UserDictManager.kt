/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.zhis.zime.data.userdict

import io.github.zhis.zime.core.RimeApi
import io.github.zhis.zime.util.appContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

object UserDictManager {
    suspend fun backupUserDict(rime: RimeApi, dictName: String): Boolean =
        rime.withSessionsReleased { backupUserDict(dictName) }

    suspend fun restoreUserDict(rime: RimeApi, stream: InputStream, snapshotFile: String): Result<Unit> {
        val tempFile = File(appContext.cacheDir, snapshotFile)
        try {
            withContext(Dispatchers.IO) {
                tempFile.outputStream().use {
                    stream.copyTo(it)
                }
            }
            val success = rime.withSessionsReleased { restoreUserDict(tempFile.absolutePath) }
            return if (success) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Failed to restore"))
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    suspend fun importUserDict(rime: RimeApi, stream: InputStream, dictName: String, textFile: String): Result<Int> {
        val tempFile = File(appContext.cacheDir, textFile)
        try {
            withContext(Dispatchers.IO) {
                tempFile.outputStream().use {
                    stream.copyTo(it)
                }
            }
            val count = rime.withSessionsReleased { importUserDict(dictName, tempFile.absolutePath) }
            return if (count >= 0) {
                Result.success(count)
            } else {
                Result.failure(
                    Exception("Failed to import from '$textFile' to '$dictName'"),
                )
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    suspend fun exportUserDict(rime: RimeApi, dest: OutputStream, dictName: String, textFile: String): Result<Int> {
        val tempFile = File(appContext.cacheDir, textFile)
        try {
            val count = rime.withSessionsReleased { exportUserDict(dictName, tempFile.absolutePath) }
            if (count >= 0 && tempFile.exists()) {
                withContext(Dispatchers.IO) {
                    tempFile.inputStream().use {
                        it.copyTo(dest)
                    }
                }
                return Result.success(count)
            } else {
                return Result.failure(
                    Exception("Failed to export '$dictName' to '$textFile'"),
                )
            }
        } catch (e: Exception) {
            return Result.failure(e)
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    suspend fun loadUserDictEntries(rime: RimeApi, dictName: String): Result<List<UserDictEntry>> {
        val tempFile = File(appContext.cacheDir, "$dictName.txt")
        try {
            val count = rime.withSessionsReleased { exportUserDict(dictName, tempFile.absolutePath) }
            if (count < 0 || !tempFile.exists()) {
                return Result.failure(
                    Exception("Failed to export '$dictName' to '${tempFile.name}'"),
                )
            }
            val entries =
                withContext(Dispatchers.IO) {
                    tempFile.useLines { lines ->
                        lines.mapNotNull { line ->
                            if (line.isEmpty() || line.startsWith("#")) return@mapNotNull null
                            val parts = line.split('\t')
                            if (parts.size < 3 || parts[0].isEmpty()) return@mapNotNull null
                            UserDictEntry(
                                phrase = parts[0],
                                code = parts[1],
                                commits = parts[2].toIntOrNull() ?: 0,
                            )
                        }.toList()
                    }
                }
            return Result.success(entries)
        } catch (e: Exception) {
            return Result.failure(e)
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    @JvmStatic
    external fun getUserDictList(): Array<String>

    @JvmStatic
    external fun backupUserDict(dictName: String): Boolean

    @JvmStatic
    external fun restoreUserDict(snapshotFile: String): Boolean

    @JvmStatic
    external fun exportUserDict(dictName: String, textFile: String): Int

    @JvmStatic
    external fun importUserDict(dictName: String, textFile: String): Int
}
