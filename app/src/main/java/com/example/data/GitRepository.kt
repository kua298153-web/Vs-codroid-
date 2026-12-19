package com.example.data

import com.example.model.GitChangeStatus
import com.example.model.GitCommit
import com.example.model.GitFileChange
import com.example.model.GitStashEntry
import com.example.model.GitState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Pure-Kotlin local Git snapshot engine stored inside `<workspace>/.vscodroid_git/`.
 * Works 100% offline without requiring an external native `git` binary.
 */
class GitRepository(private val workspaceRepo: WorkspaceRepository) {

    private fun gitDir(workspaceRoot: File) = File(workspaceRoot, ".vscodroid_git")
    private fun metaFile(workspaceRoot: File) = File(gitDir(workspaceRoot), "meta.json")
    private fun indexFile(workspaceRoot: File) = File(gitDir(workspaceRoot), "index.json")
    private fun headDir(workspaceRoot: File, branch: String) = File(gitDir(workspaceRoot), "heads/$branch")
    private fun stashesFile(workspaceRoot: File) = File(gitDir(workspaceRoot), "stashes.json")
    private fun stashDir(workspaceRoot: File, id: String) = File(gitDir(workspaceRoot), "stash_blobs/$id")

    fun isInitialized(workspaceRoot: File): Boolean = metaFile(workspaceRoot).exists()

    fun init(workspaceRoot: File): GitState {
        val dir = gitDir(workspaceRoot)
        if (!dir.exists()) dir.mkdirs()
        if (!metaFile(workspaceRoot).exists()) {
            val meta = JSONObject()
                .put("currentBranch", "main")
                .put("branches", JSONArray().put("main"))
                .put("commits", JSONArray())
            metaFile(workspaceRoot).writeText(meta.toString(2))
            indexFile(workspaceRoot).writeText("[]")
            stashesFile(workspaceRoot).writeText("[]")
            headDir(workspaceRoot, "main").mkdirs()
        }
        return loadState(workspaceRoot)
    }

    fun loadState(workspaceRoot: File): GitState {
        if (!isInitialized(workspaceRoot)) return GitState(initialized = false)
        val meta = runCatching { JSONObject(metaFile(workspaceRoot).readText()) }.getOrElse { return GitState(false) }
        val currentBranch = meta.optString("currentBranch", "main")
        val branchesArr = meta.optJSONArray("branches") ?: JSONArray()
        val branches = (0 until branchesArr.length()).map { branchesArr.getString(it) }.ifEmpty { listOf("main") }

        val stagedSet = loadStagedSet(workspaceRoot)
        val headSnapshot = readSnapshot(headDir(workspaceRoot, currentBranch))
        val workingFiles = workspaceRepo.listAllFiles(workspaceRoot).associateWith { rel ->
            workspaceRepo.readFile(workspaceRoot, rel)
        }

        val changes = mutableListOf<GitFileChange>()
        val allPaths = (headSnapshot.keys + workingFiles.keys).toSortedSet()
        for (path in allPaths) {
            val inHead = headSnapshot[path]
            val inWork = workingFiles[path]
            val status = when {
                inHead == null && inWork != null -> GitChangeStatus.UNTRACKED
                inHead != null && inWork == null -> GitChangeStatus.DELETED
                inHead != inWork -> GitChangeStatus.MODIFIED
                else -> null
            }
            if (status != null) {
                val effectiveStatus = if (status == GitChangeStatus.UNTRACKED && path in stagedSet) {
                    GitChangeStatus.ADDED
                } else status
                changes.add(GitFileChange(path, effectiveStatus, staged = path in stagedSet))
            }
        }

        val commitsArr = meta.optJSONArray("commits") ?: JSONArray()
        val commits = (0 until commitsArr.length()).map { idx ->
            val obj = commitsArr.getJSONObject(idx)
            GitCommit(
                hash = obj.getString("hash"),
                message = obj.getString("message"),
                author = obj.optString("author", "VSCodroid User"),
                timestampMs = obj.optLong("timestampMs", 0L),
                branch = obj.optString("branch", currentBranch),
                fileCount = obj.optInt("fileCount", 0),
            )
        }

        val stashesArr = runCatching { JSONArray(stashesFile(workspaceRoot).readText()) }.getOrElse { JSONArray() }
        val stashes = (0 until stashesArr.length()).map { idx ->
            val obj = stashesArr.getJSONObject(idx)
            GitStashEntry(
                id = obj.getString("id"),
                message = obj.optString("message", "WIP"),
                timestampMs = obj.optLong("timestampMs", 0L),
            )
        }

        return GitState(
            initialized = true,
            currentBranch = currentBranch,
            branches = branches,
            changes = changes,
            commits = commits.reversed(),
            stashes = stashes.reversed(),
        )
    }

    fun stageFile(workspaceRoot: File, relativePath: String) {
        if (!isInitialized(workspaceRoot)) init(workspaceRoot)
        val set = loadStagedSet(workspaceRoot).toMutableSet()
        set.add(relativePath)
        saveStagedSet(workspaceRoot, set)
    }

    fun unstageFile(workspaceRoot: File, relativePath: String) {
        val set = loadStagedSet(workspaceRoot).toMutableSet()
        set.remove(relativePath)
        saveStagedSet(workspaceRoot, set)
    }

    fun stageAll(workspaceRoot: File) {
        val state = loadState(workspaceRoot)
        saveStagedSet(workspaceRoot, state.changes.map { it.relativePath }.toSet())
    }

    fun unstageAll(workspaceRoot: File) {
        saveStagedSet(workspaceRoot, emptySet())
    }

    fun commit(workspaceRoot: File, message: String): GitCommit? {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return null
        if (!isInitialized(workspaceRoot)) init(workspaceRoot)
        val state = loadState(workspaceRoot)
        val stagedPaths = loadStagedSet(workspaceRoot)
        if (stagedPaths.isEmpty()) return null

        val branchHead = headDir(workspaceRoot, state.currentBranch)
        if (!branchHead.exists()) branchHead.mkdirs()

        for (rel in stagedPaths) {
            val workingFile = workspaceRepo.resolveSafe(workspaceRoot, rel)
            val snapFile = File(branchHead, rel)
            if (workingFile.exists() && workingFile.isFile) {
                snapFile.parentFile?.mkdirs()
                snapFile.writeText(workingFile.readText(Charsets.UTF_8), Charsets.UTF_8)
            } else if (snapFile.exists()) {
                snapFile.delete()
            }
        }

        val now = System.currentTimeMillis()
        val hash = sha1Short("$trimmed:$now:${state.currentBranch}:${stagedPaths.size}")
        val commitObj = JSONObject()
            .put("hash", hash)
            .put("message", trimmed)
            .put("author", "VSCodroid User")
            .put("timestampMs", now)
            .put("branch", state.currentBranch)
            .put("fileCount", stagedPaths.size)

        val meta = JSONObject(metaFile(workspaceRoot).readText())
        val commitsArr = meta.optJSONArray("commits") ?: JSONArray()
        commitsArr.put(commitObj)
        meta.put("commits", commitsArr)
        metaFile(workspaceRoot).writeText(meta.toString(2))
        saveStagedSet(workspaceRoot, emptySet())

        return GitCommit(hash, trimmed, "VSCodroid User", now, state.currentBranch, stagedPaths.size)
    }

    fun createBranch(workspaceRoot: File, branchName: String): Boolean {
        val safe = branchName.trim().replace(Regex("[^a-zA-Z0-9._/-]"), "-")
        if (safe.isBlank()) return false
        if (!isInitialized(workspaceRoot)) init(workspaceRoot)
        val meta = JSONObject(metaFile(workspaceRoot).readText())
        val currentBranch = meta.optString("currentBranch", "main")
        val branchesArr = meta.optJSONArray("branches") ?: JSONArray()
        val existing = (0 until branchesArr.length()).map { branchesArr.getString(it) }
        if (safe in existing) return false

        // Copy current HEAD snapshot to new branch
        val src = headDir(workspaceRoot, currentBranch)
        val dst = headDir(workspaceRoot, safe)
        dst.mkdirs()
        if (src.exists()) src.copyRecursively(dst, overwrite = true)

        branchesArr.put(safe)
        meta.put("branches", branchesArr)
        meta.put("currentBranch", safe)
        metaFile(workspaceRoot).writeText(meta.toString(2))
        return true
    }

    fun checkoutBranch(workspaceRoot: File, branchName: String): Boolean {
        if (!isInitialized(workspaceRoot)) return false
        val meta = JSONObject(metaFile(workspaceRoot).readText())
        val branchesArr = meta.optJSONArray("branches") ?: JSONArray()
        val existing = (0 until branchesArr.length()).map { branchesArr.getString(it) }
        if (branchName !in existing) return false
        meta.put("currentBranch", branchName)
        metaFile(workspaceRoot).writeText(meta.toString(2))
        saveStagedSet(workspaceRoot, emptySet())
        return true
    }

    fun stash(workspaceRoot: File, message: String = "WIP"): Boolean {
        val state = loadState(workspaceRoot)
        if (state.changes.isEmpty()) return false
        val id = "stash_${System.currentTimeMillis()}"
        val targetDir = stashDir(workspaceRoot, id)
        targetDir.mkdirs()
        val headSnapshot = readSnapshot(headDir(workspaceRoot, state.currentBranch))

        for (change in state.changes) {
            val working = workspaceRepo.resolveSafe(workspaceRoot, change.relativePath)
            if (working.exists() && working.isFile) {
                val backup = File(targetDir, change.relativePath)
                backup.parentFile?.mkdirs()
                backup.writeText(working.readText(Charsets.UTF_8), Charsets.UTF_8)
            }
            val orig = headSnapshot[change.relativePath]
            if (orig != null) {
                workspaceRepo.writeFile(workspaceRoot, change.relativePath, orig)
            } else if (working.exists()) {
                working.delete()
            }
        }
        val stashesArr = runCatching { JSONArray(stashesFile(workspaceRoot).readText()) }.getOrElse { JSONArray() }
        stashesArr.put(JSONObject().put("id", id).put("message", message).put("timestampMs", System.currentTimeMillis()))
        stashesFile(workspaceRoot).writeText(stashesArr.toString(2))
        saveStagedSet(workspaceRoot, emptySet())
        return true
    }

    fun popStash(workspaceRoot: File): Boolean {
        if (!isInitialized(workspaceRoot)) return false
        val stashesArr = runCatching { JSONArray(stashesFile(workspaceRoot).readText()) }.getOrElse { return false }
        if (stashesArr.length() == 0) return false
        val lastIdx = stashesArr.length() - 1
        val entry = stashesArr.getJSONObject(lastIdx)
        val id = entry.getString("id")
        val source = stashDir(workspaceRoot, id)
        if (source.exists()) {
            source.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(source).invariantSeparatorsPath
                workspaceRepo.writeFile(workspaceRoot, rel, f.readText(Charsets.UTF_8))
            }
            source.deleteRecursively()
        }
        stashesArr.remove(lastIdx)
        stashesFile(workspaceRoot).writeText(stashesArr.toString(2))
        return true
    }

    fun restoreFile(workspaceRoot: File, relativePath: String): Boolean {
        if (!isInitialized(workspaceRoot)) return false
        val orig = headContent(workspaceRoot, relativePath)
        if (orig.isEmpty()) return false
        workspaceRepo.writeFile(workspaceRoot, relativePath, orig)
        unstageFile(workspaceRoot, relativePath)
        return true
    }

    data class MergeResult(val updatedFiles: Int, val conflicts: Int, val summary: String)

    fun mergeBranch(workspaceRoot: File, sourceBranch: String): MergeResult {
        if (!isInitialized(workspaceRoot)) return MergeResult(0, 0, "Not a Git repository.")
        val meta = JSONObject(metaFile(workspaceRoot).readText())
        val currentBranch = meta.optString("currentBranch", "main")
        val branchesArr = meta.optJSONArray("branches") ?: JSONArray()
        val existing = (0 until branchesArr.length()).map { branchesArr.getString(it) }
        if (sourceBranch !in existing) return MergeResult(0, 0, "Branch '$sourceBranch' not found.")
        if (sourceBranch == currentBranch) return MergeResult(0, 0, "Already on '$sourceBranch'.")

        val oursSnap = readSnapshot(headDir(workspaceRoot, currentBranch))
        val theirsSnap = readSnapshot(headDir(workspaceRoot, sourceBranch))
        var updated = 0
        var conflicts = 0
        for ((rel, theirsText) in theirsSnap) {
            val working = runCatching { workspaceRepo.readFile(workspaceRoot, rel) }.getOrDefault("")
            val oursText = oursSnap[rel]
            when {
                oursText == null -> {
                    workspaceRepo.writeFile(workspaceRoot, rel, theirsText)
                    updated++
                }
                oursText == theirsText -> Unit
                working == oursText -> {
                    workspaceRepo.writeFile(workspaceRoot, rel, theirsText)
                    updated++
                }
                else -> {
                    val conflicted = "<<<<<<< $currentBranch\n$working\n=======\n$theirsText\n>>>>>>> $sourceBranch"
                    workspaceRepo.writeFile(workspaceRoot, rel, conflicted)
                    conflicts++
                }
            }
        }
        val summary = if (conflicts > 0) {
            "Merged '$sourceBranch' into '$currentBranch' with $conflicts conflict(s) marked."
        } else {
            "Merged '$sourceBranch' into '$currentBranch': $updated file(s) updated."
        }
        return MergeResult(updated, conflicts, summary)
    }

    fun headContent(workspaceRoot: File, relativePath: String): String {
        if (!isInitialized(workspaceRoot)) return ""
        val meta = runCatching { JSONObject(metaFile(workspaceRoot).readText()) }.getOrNull() ?: return ""
        val branch = meta.optString("currentBranch", "main")
        val snapFile = File(headDir(workspaceRoot, branch), relativePath)
        return if (snapFile.exists() && snapFile.isFile) snapFile.readText(Charsets.UTF_8) else ""
    }

    private fun readSnapshot(dir: File): Map<String, String> {
        if (!dir.exists()) return emptyMap()
        val map = mutableMapOf<String, String>()
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            map[file.relativeTo(dir).invariantSeparatorsPath] = file.readText(Charsets.UTF_8)
        }
        return map
    }

    private fun loadStagedSet(workspaceRoot: File): Set<String> {
        val file = indexFile(workspaceRoot)
        if (!file.exists()) return emptySet()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun saveStagedSet(workspaceRoot: File, staged: Set<String>) {
        val arr = JSONArray()
        staged.sorted().forEach { arr.put(it) }
        indexFile(workspaceRoot).writeText(arr.toString(2))
    }

    private fun sha1Short(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(7)
    }
}
