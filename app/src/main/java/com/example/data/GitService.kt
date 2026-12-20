package com.example.data

import com.example.model.GitChangeStatus
import com.example.model.GitCommit
import com.example.model.GitFileChange
import com.example.model.GitState
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.MergeResult as JGitMergeResult
import org.eclipse.jgit.api.errors.GitAPIException
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.eclipse.jgit.treewalk.CanonicalTreeParser
import org.eclipse.jgit.treewalk.TreeWalk
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

enum class GitBackendKind(val label: String) {
    JGIT("Eclipse JGit (real .git)"),
    SNAPSHOT_FALLBACK("Local Snapshot & Recovery (.vscodroid_git)"),
}

data class GitOperationResult(
    val ok: Boolean,
    val summary: String,
    val conflicts: Int = 0,
)

/**
 * Pure-Java real Git implementation backed by Eclipse JGit (EDL-1.0 / BSD-3-Clause).
 * Operates directly on standard `.git/` repositories interoperable with desktop Git, GitHub,
 * and GitLab — no native `git` binary required.
 *
 * The legacy `.vscodroid_git/` snapshot engine in [GitRepository] remains available and clearly
 * labeled as a Local Snapshot & Recovery store for workspaces without `.git/`.
 */
class GitService {

    fun isRealGitRepo(workspaceRoot: File): Boolean =
        File(workspaceRoot, ".git").isDirectory

    fun activeBackend(workspaceRoot: File): GitBackendKind =
        if (isRealGitRepo(workspaceRoot)) GitBackendKind.JGIT else GitBackendKind.SNAPSHOT_FALLBACK

    fun init(workspaceRoot: File): GitOperationResult = runCatching {
        Git.init().setDirectory(workspaceRoot).setInitialBranch("main").call().use {
            GitOperationResult(true, "Initialized standard Git repository (.git/) via Eclipse JGit.")
        }
    }.getOrElse { err ->
        GitOperationResult(false, "JGit init failed: ${err.message ?: "unknown"}")
    }

    fun cloneRepo(
        remoteUrl: String,
        targetDir: File,
        username: String = "",
        tokenOrPassword: String = "",
    ): GitOperationResult {
        if (!remoteUrl.startsWith("https://", ignoreCase = true) &&
            !remoteUrl.startsWith("file://", ignoreCase = true)
        ) {
            return GitOperationResult(false, "Clone blocked: only HTTPS (or local file://) URLs are allowed.")
        }
        return runCatching {
            val cmd = Git.cloneRepository()
                .setURI(remoteUrl)
                .setDirectory(targetDir)
            if (tokenOrPassword.isNotBlank()) {
                cmd.setCredentialsProvider(
                    UsernamePasswordCredentialsProvider(username.ifBlank { "token" }, tokenOrPassword)
                )
            }
            cmd.call().use {
                GitOperationResult(true, "Cloned repository into ${targetDir.name}")
            }
        }.getOrElse { err ->
            GitOperationResult(false, SecurityGuards.redactSecrets("Clone failed: ${err.message ?: "unknown"}"))
        }
    }

    fun loadState(workspaceRoot: File): GitState {
        if (!isRealGitRepo(workspaceRoot)) return GitState(initialized = false)
        return runCatching {
            openGit(workspaceRoot).use { git ->
                val repo = git.repository
                val currentBranch = repo.branch ?: "HEAD"
                val branches = git.branchList().call().map { ref ->
                    ref.name.removePrefix("refs/heads/")
                }.ifEmpty { listOf(currentBranch) }

                val status = git.status().call()
                val changes = mutableListOf<GitFileChange>()
                status.added.forEach { changes.add(GitFileChange(it, GitChangeStatus.ADDED, staged = true)) }
                status.changed.forEach { changes.add(GitFileChange(it, GitChangeStatus.MODIFIED, staged = true)) }
                status.removed.forEach { changes.add(GitFileChange(it, GitChangeStatus.DELETED, staged = true)) }
                status.modified.forEach { changes.add(GitFileChange(it, GitChangeStatus.MODIFIED, staged = false)) }
                status.missing.forEach { changes.add(GitFileChange(it, GitChangeStatus.DELETED, staged = false)) }
                status.untracked.forEach { changes.add(GitFileChange(it, GitChangeStatus.UNTRACKED, staged = false)) }
                status.conflicting.forEach { changes.add(GitFileChange(it, GitChangeStatus.MODIFIED, staged = false)) }

                val commits = runCatching {
                    git.log().setMaxCount(50).call().map { rev ->
                        GitCommit(
                            hash = rev.name.take(7),
                            message = rev.shortMessage,
                            author = rev.authorIdent?.name ?: "Unknown",
                            timestampMs = rev.commitTime.toLong() * 1000L,
                            branch = currentBranch,
                            fileCount = 0,
                        )
                    }
                }.getOrDefault(emptyList())

                GitState(
                    initialized = true,
                    currentBranch = currentBranch,
                    branches = branches,
                    changes = changes.sortedBy { it.relativePath },
                    commits = commits,
                    stashes = emptyList(),
                )
            }
        }.getOrElse { GitState(initialized = false) }
    }

    fun stage(workspaceRoot: File, pathPattern: String): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            git.add().addFilepattern(pathPattern).call()
            GitOperationResult(true, "Staged '$pathPattern'")
        }
    }.getOrElse { GitOperationResult(false, "Stage failed: ${it.message}") }

    fun stageAll(workspaceRoot: File): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            git.add().addFilepattern(".").call()
            git.add().setUpdate(true).addFilepattern(".").call()
            GitOperationResult(true, "Staged all changes.")
        }
    }.getOrElse { GitOperationResult(false, "Stage all failed: ${it.message}") }

    fun unstage(workspaceRoot: File, relativePath: String): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            git.reset().addPath(relativePath).call()
            GitOperationResult(true, "Unstaged '$relativePath'")
        }
    }.getOrElse { GitOperationResult(false, "Unstage failed: ${it.message}") }

    fun commit(
        workspaceRoot: File,
        message: String,
        authorName: String = "VSCodroid Developer",
        authorEmail: String = "developer@vscodroid.local",
    ): GitCommit? {
        val trimmed = message.trim()
        if (trimmed.isEmpty() || !isRealGitRepo(workspaceRoot)) return null
        return runCatching {
            openGit(workspaceRoot).use { git ->
                val ident = PersonIdent(authorName, authorEmail)
                val rev = git.commit()
                    .setMessage(trimmed)
                    .setAuthor(ident)
                    .setCommitter(ident)
                    .call()
                GitCommit(
                    hash = rev.name.take(7),
                    message = rev.shortMessage,
                    author = authorName,
                    timestampMs = rev.commitTime.toLong() * 1000L,
                    branch = git.repository.branch ?: "main",
                    fileCount = 0,
                )
            }
        }.getOrNull()
    }

    fun createBranch(workspaceRoot: File, branchName: String, checkout: Boolean = true): GitOperationResult {
        val safe = branchName.trim()
        if (safe.isEmpty()) return GitOperationResult(false, "Branch name cannot be empty.")
        return runCatching {
            openGit(workspaceRoot).use { git ->
                git.branchCreate().setName(safe).call()
                if (checkout) git.checkout().setName(safe).call()
                GitOperationResult(true, "Created branch '$safe'" + if (checkout) " and switched to it." else ".")
            }
        }.getOrElse { GitOperationResult(false, "Branch create failed: ${it.message}") }
    }

    fun checkout(workspaceRoot: File, branchName: String): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            git.checkout().setName(branchName).call()
            GitOperationResult(true, "Switched to branch '$branchName'")
        }
    }.getOrElse { GitOperationResult(false, "Checkout failed: ${it.message}") }

    fun merge(workspaceRoot: File, sourceBranch: String): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            val targetId: ObjectId = git.repository.resolve(sourceBranch)
                ?: return@runCatching GitOperationResult(false, "Branch '$sourceBranch' not found.")
            val res: JGitMergeResult = git.merge().include(targetId).call()
            val conflicts = res.conflicts?.size ?: 0
            GitOperationResult(
                ok = res.mergeStatus.isSuccessful || conflicts > 0,
                summary = when {
                    conflicts > 0 -> "Merge conflict in $conflicts file(s) merging '$sourceBranch'."
                    res.mergeStatus.isSuccessful -> "Merged '$sourceBranch' (${res.mergeStatus})."
                    else -> "Merge status: ${res.mergeStatus}"
                },
                conflicts = conflicts,
            )
        }
    }.getOrElse { GitOperationResult(false, "Merge failed: ${it.message}") }

    fun unifiedDiff(workspaceRoot: File): String {
        if (!isRealGitRepo(workspaceRoot)) return ""
        return runCatching {
            openGit(workspaceRoot).use { git ->
                val out = ByteArrayOutputStream()
                DiffFormatter(out).use { df ->
                    df.setRepository(git.repository)
                    val entries = git.diff().setOutputStream(out).call()
                    if (entries.isEmpty()) return@runCatching ""
                }
                out.toString(StandardCharsets.UTF_8.name())
            }
        }.getOrDefault("")
    }

    fun headContent(workspaceRoot: File, relativePath: String): String {
        if (!isRealGitRepo(workspaceRoot)) return ""
        return runCatching {
            openGit(workspaceRoot).use { git ->
                val repo: Repository = git.repository
                val headId = repo.resolve("HEAD") ?: return@runCatching ""
                RevWalk(repo).use { revWalk ->
                    val commit = revWalk.parseCommit(headId)
                    TreeWalk.forPath(repo, relativePath, commit.tree)?.use { tw ->
                        val loader = repo.open(tw.getObjectId(0))
                        String(loader.bytes, StandardCharsets.UTF_8)
                    } ?: ""
                }
            }
        }.getOrDefault("")
    }

    fun fetch(
        workspaceRoot: File,
        remote: String = "origin",
        username: String = "",
        tokenOrPassword: String = "",
    ): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            val cmd = git.fetch().setRemote(remote)
            if (tokenOrPassword.isNotBlank()) {
                cmd.setCredentialsProvider(
                    UsernamePasswordCredentialsProvider(username.ifBlank { "token" }, tokenOrPassword)
                )
            }
            cmd.call()
            GitOperationResult(true, "Fetched from '$remote'.")
        }
    }.getOrElse { err ->
        GitOperationResult(false, SecurityGuards.redactSecrets("Fetch failed: ${err.message ?: "unknown"}"))
    }

    fun pull(
        workspaceRoot: File,
        remote: String = "origin",
        username: String = "",
        tokenOrPassword: String = "",
    ): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            val cmd = git.pull().setRemote(remote)
            if (tokenOrPassword.isNotBlank()) {
                cmd.setCredentialsProvider(
                    UsernamePasswordCredentialsProvider(username.ifBlank { "token" }, tokenOrPassword)
                )
            }
            val res = cmd.call()
            GitOperationResult(res.isSuccessful, "Pull ${if (res.isSuccessful) "succeeded" else "finished with conflicts/errors"}.")
        }
    }.getOrElse { err ->
        GitOperationResult(false, SecurityGuards.redactSecrets("Pull failed: ${err.message ?: "unknown"}"))
    }

    fun push(
        workspaceRoot: File,
        remote: String = "origin",
        username: String = "",
        tokenOrPassword: String = "",
    ): GitOperationResult = runCatching {
        openGit(workspaceRoot).use { git ->
            val cmd = git.push().setRemote(remote)
            if (tokenOrPassword.isNotBlank()) {
                cmd.setCredentialsProvider(
                    UsernamePasswordCredentialsProvider(username.ifBlank { "token" }, tokenOrPassword)
                )
            }
            cmd.call()
            GitOperationResult(true, "Pushed to '$remote'.")
        }
    }.getOrElse { err ->
        GitOperationResult(false, SecurityGuards.redactSecrets("Push failed: ${err.message ?: "unknown"}"))
    }

    private fun openGit(workspaceRoot: File): Git {
        val repo = FileRepositoryBuilder()
            .setGitDir(File(workspaceRoot, ".git"))
            .readEnvironment()
            .findGitDir()
            .build()
        return Git(repo)
    }
}
