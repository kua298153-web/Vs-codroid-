package com.example.data

import com.example.model.TerminalLine
import com.example.model.TerminalLineKind
import com.example.model.TerminalSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class TerminalCommandResult(
    val lines: List<TerminalLine>,
    val updatedCwd: String? = null,
    val updatedEnv: Map<String, String>? = null,
    val clearScreen: Boolean = false,
    val workspaceMutated: Boolean = false,
    val gitMutated: Boolean = false,
)

class TerminalEngine(
    private val workspaceRepo: WorkspaceRepository,
    private val gitRepo: GitRepository,
) {
    suspend fun execute(
        session: TerminalSession,
        workspaceRoot: File,
        rawInput: String,
    ): TerminalCommandResult {
        val command = rawInput.trim()
        if (command.isEmpty()) return TerminalCommandResult(emptyList())

        val tokens = tokenize(command)
        val cmd = tokens.firstOrNull().orEmpty()
        val args = tokens.drop(1)
        val cwdFile = resolveCwd(workspaceRoot, session.cwdRelative)

        return when (cmd) {
            "clear" -> TerminalCommandResult(emptyList(), clearScreen = true)
            "help" -> TerminalCommandResult(
                listOf(
                    output("VSCodroid Shell Built-ins:"),
                    output("  ls [path]        List directory contents"),
                    output("  cd <path>        Change directory inside workspace"),
                    output("  pwd              Print current workspace path"),
                    output("  cat <file>       Display file contents"),
                    output("  touch <file>     Create empty file"),
                    output("  mkdir <dir>      Create directory"),
                    output("  rm <path>        Delete file or directory"),
                    output("  cp <src> <dst>   Copy file or directory inside workspace"),
                    output("  mv <src> <dst>   Move or rename inside workspace"),
                    output("  which <bin>      Probe whether a native binary exists"),
                    output("  runtimes         Probe device ABIs, memory, and CLI tools"),
                    output("  echo <text>      Print text or expand \$VAR"),
                    output("  grep <pat> [dir] Search text across workspace files"),
                    output("  find [pattern]   List matching workspace files"),
                    output("  wc <file>        Count lines, words, and chars"),
                    output("  head <file>      Show first 10 lines"),
                    output("  tail <file>      Show last 10 lines"),
                    output("  env / export     View or set environment variables"),
                    output("  git <cmd>        init, status, add, commit, branch, checkout, merge, restore, log, stash, pop"),
                    output("  history          Show command history"),
                    output("  date / whoami    Basic utilities"),
                    output("  clear            Clear terminal output"),
                    output("Other commands execute via Android /system/bin/sh (10s timeout)."),
                )
            )
            "pwd" -> TerminalCommandResult(
                listOf(output("/${workspaceRoot.name}" + if (session.cwdRelative.isBlank()) "" else "/${session.cwdRelative}"))
            )
            "whoami" -> TerminalCommandResult(listOf(output("vscodroid")))
            "date" -> TerminalCommandResult(
                listOf(output(SimpleDateFormat("EEE MMM dd HH:mm:ss zzz yyyy", Locale.US).format(Date())))
            )
            "history" -> TerminalCommandResult(
                session.history.mapIndexed { i, h -> output("${(i + 1).toString().padStart(3)}  $h") }
            )
            "echo" -> {
                val expanded = args.joinToString(" ").replace(Regex("\\$([A-Za-z_][A-Za-z0-9_]*)")) { m ->
                    session.envVars[m.groupValues[1]] ?: ""
                }
                TerminalCommandResult(listOf(output(expanded)))
            }
            "env" -> TerminalCommandResult(
                session.envVars.entries.sortedBy { it.key }.map { output("${it.key}=${it.value}") }
            )
            "export" -> {
                val pair = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: export KEY=VALUE")))
                val idx = pair.indexOf('=')
                if (idx <= 0) return TerminalCommandResult(listOf(error("Usage: export KEY=VALUE")))
                val key = pair.substring(0, idx)
                val value = pair.substring(idx + 1)
                TerminalCommandResult(
                    lines = listOf(output("Set $key=$value")),
                    updatedEnv = session.envVars + (key to value),
                )
            }
            "cd" -> {
                val target = args.firstOrNull() ?: ""
                val next = if (target.isEmpty() || target == "~" || target == "/") {
                    workspaceRoot
                } else {
                    runCatching {
                        val rel = if (session.cwdRelative.isBlank()) target else "${session.cwdRelative}/$target"
                        File(workspaceRoot, rel).canonicalFile
                    }.getOrElse { cwdFile }
                }
                val rootCanon = workspaceRoot.canonicalFile
                if (!next.exists() || !next.isDirectory || !(next.path == rootCanon.path || next.path.startsWith(rootCanon.path + File.separator))) {
                    TerminalCommandResult(listOf(error("cd: $target: No such directory in workspace")))
                } else {
                    val rel = if (next.path == rootCanon.path) "" else next.relativeTo(rootCanon).invariantSeparatorsPath
                    TerminalCommandResult(emptyList(), updatedCwd = rel)
                }
            }
            "ls" -> {
                val targetRel = args.firstOrNull()?.takeIf { !it.startsWith("-") }
                val target = if (targetRel == null) cwdFile else runCatching {
                    workspaceRepo.resolveSafe(workspaceRoot, joinRel(session.cwdRelative, targetRel))
                }.getOrNull()
                if (target == null || !target.exists()) {
                    TerminalCommandResult(listOf(error("ls: cannot access '${targetRel ?: "."}': No such file or directory")))
                } else if (target.isFile) {
                    TerminalCommandResult(listOf(output(target.name)))
                } else {
                    val entries = target.listFiles()
                        ?.filter { it.name != ".vscodroid_git" }
                        ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                        ?.map { if (it.isDirectory) "${it.name}/" else it.name }
                        .orEmpty()
                    TerminalCommandResult(
                        if (entries.isEmpty()) listOf(output("(empty)")) else entries.map { output(it) }
                    )
                }
            }
            "cat" -> {
                val target = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: cat <file>")))
                val rel = joinRel(session.cwdRelative, target)
                val file = runCatching { workspaceRepo.resolveSafe(workspaceRoot, rel) }.getOrNull()
                if (file == null || !file.isFile) {
                    TerminalCommandResult(listOf(error("cat: $target: No such file")))
                } else {
                    TerminalCommandResult(file.readText(Charsets.UTF_8).split('\n').take(120).map { output(it) })
                }
            }
            "touch" -> {
                val target = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: touch <file>")))
                val rel = joinRel(session.cwdRelative, target)
                val ok = runCatching { workspaceRepo.createFile(workspaceRoot, rel, "") }.getOrDefault(false)
                TerminalCommandResult(
                    if (ok) listOf(output("Created $rel")) else listOf(output("File already exists: $rel")),
                    workspaceMutated = ok,
                    gitMutated = ok,
                )
            }
            "mkdir" -> {
                val target = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: mkdir <dir>")))
                val rel = joinRel(session.cwdRelative, target)
                val ok = runCatching { workspaceRepo.createDirectory(workspaceRoot, rel) }.getOrDefault(false)
                TerminalCommandResult(
                    if (ok) listOf(output("Created directory $rel/")) else listOf(error("mkdir: cannot create '$target'")),
                    workspaceMutated = ok,
                )
            }
            "rm" -> {
                val target = args.firstOrNull { !it.startsWith("-") } ?: return TerminalCommandResult(listOf(error("Usage: rm <path>")))
                val rel = joinRel(session.cwdRelative, target)
                val ok = runCatching { workspaceRepo.deletePath(workspaceRoot, rel) }.getOrDefault(false)
                TerminalCommandResult(
                    if (ok) listOf(output("Removed $rel")) else listOf(error("rm: cannot remove '$target'")),
                    workspaceMutated = ok,
                    gitMutated = ok,
                )
            }
            "cp" -> {
                val srcArg = args.getOrNull(0)
                val dstArg = args.getOrNull(1)
                if (srcArg == null || dstArg == null) {
                    return TerminalCommandResult(listOf(error("Usage: cp <src> <dst>")))
                }
                val ok = runCatching {
                    val src = workspaceRepo.resolveSafe(workspaceRoot, joinRel(session.cwdRelative, srcArg))
                    val dst = workspaceRepo.resolveSafe(workspaceRoot, joinRel(session.cwdRelative, dstArg))
                    if (!src.exists()) return@runCatching false
                    dst.parentFile?.mkdirs()
                    if (src.isDirectory) src.copyRecursively(dst, overwrite = true) else src.copyTo(dst, overwrite = true)
                    true
                }.getOrDefault(false)
                TerminalCommandResult(
                    if (ok) listOf(output("Copied $srcArg -> $dstArg")) else listOf(error("cp: failed for '$srcArg' -> '$dstArg'")),
                    workspaceMutated = ok,
                    gitMutated = ok,
                )
            }
            "mv" -> {
                val srcArg = args.getOrNull(0)
                val dstArg = args.getOrNull(1)
                if (srcArg == null || dstArg == null) {
                    return TerminalCommandResult(listOf(error("Usage: mv <src> <dst>")))
                }
                val ok = runCatching {
                    val src = workspaceRepo.resolveSafe(workspaceRoot, joinRel(session.cwdRelative, srcArg))
                    val dst = workspaceRepo.resolveSafe(workspaceRoot, joinRel(session.cwdRelative, dstArg))
                    if (!src.exists()) return@runCatching false
                    dst.parentFile?.mkdirs()
                    src.renameTo(dst)
                }.getOrDefault(false)
                TerminalCommandResult(
                    if (ok) listOf(output("Moved $srcArg -> $dstArg")) else listOf(error("mv: failed for '$srcArg' -> '$dstArg'")),
                    workspaceMutated = ok,
                    gitMutated = ok,
                )
            }
            "which" -> {
                val bin = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: which <binary>")))
                val found = ToolchainManager.findBinary(bin)
                TerminalCommandResult(
                    if (found != null) listOf(output(found)) else listOf(error("which: no '$bin' in device PATH"))
                )
            }
            "runtimes" -> {
                val report = ToolchainManager.probe(workspaceRoot.parentFile)
                val header = listOf(
                    system("ABI: ${report.abis} | API ${report.androidApi} | Heap: ${report.maxHeapMb} MB | Free: ${report.freeStorageMb} MB"),
                )
                val toolLines = report.tools.map { t ->
                    val status = if (t.installed) "[OK]" else "[--]"
                    if (t.installed) output("  $status ${t.name.padEnd(14)} ${t.path}")
                    else system("  $status ${t.name.padEnd(14)} ${t.detail}")
                }
                TerminalCommandResult(header + toolLines)
            }
            "grep" -> {
                val pat = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: grep <pattern>")))
                val hits = workspaceRepo.searchInWorkspace(workspaceRoot, pat, caseSensitive = false, maxHits = 60)
                TerminalCommandResult(
                    if (hits.isEmpty()) listOf(output("(no matches)"))
                    else hits.map { output("${it.relativePath}:${it.line}: ${it.preview}") }
                )
            }
            "find" -> {
                val pat = args.firstOrNull()?.lowercase().orEmpty()
                val files = workspaceRepo.listAllFiles(workspaceRoot).filter { pat.isEmpty() || it.lowercase().contains(pat) }
                TerminalCommandResult(files.ifEmpty { listOf("(no files)") }.map { output(it) })
            }
            "wc" -> {
                val target = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: wc <file>")))
                val rel = joinRel(session.cwdRelative, target)
                val file = runCatching { workspaceRepo.resolveSafe(workspaceRoot, rel) }.getOrNull()
                if (file == null || !file.isFile) {
                    TerminalCommandResult(listOf(error("wc: $target: No such file")))
                } else {
                    val text = file.readText()
                    val lines = text.split('\n').size
                    val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
                    TerminalCommandResult(listOf(output("  $lines  $words  ${text.length} $rel")))
                }
            }
            "head", "tail" -> {
                val target = args.firstOrNull() ?: return TerminalCommandResult(listOf(error("Usage: $cmd <file>")))
                val rel = joinRel(session.cwdRelative, target)
                val file = runCatching { workspaceRepo.resolveSafe(workspaceRoot, rel) }.getOrNull()
                if (file == null || !file.isFile) {
                    TerminalCommandResult(listOf(error("$cmd: $target: No such file")))
                } else {
                    val all = file.readText().split('\n')
                    val slice = if (cmd == "head") all.take(10) else all.takeLast(10)
                    TerminalCommandResult(slice.map { output(it) })
                }
            }
            "git" -> runGitCommand(workspaceRoot, args)
            else -> runAndroidShell(cwdFile, command, session.envVars)
        }
    }

    @Volatile
    private var activeProcess: Process? = null

    fun cancelActiveProcess(): Boolean {
        val proc = activeProcess ?: return false
        ProcessCompat.destroyForcibly(proc)
        activeProcess = null
        return true
    }

    private fun runGitCommand(workspaceRoot: File, args: List<String>): TerminalCommandResult {
        val sub = args.firstOrNull() ?: return TerminalCommandResult(
            listOf(output("usage: git <init|status|add .|commit -m \"msg\"|branch [name]|checkout <name>|merge <branch>|restore <file>|log|stash|pop>"))
        )
        return when (sub) {
            "init" -> {
                gitRepo.init(workspaceRoot)
                TerminalCommandResult(listOf(output("Initialized VSCodroid local Git snapshot store (.vscodroid_git/).")), gitMutated = true)
            }
            "status" -> {
                val state = gitRepo.loadState(workspaceRoot)
                if (!state.initialized) {
                    TerminalCommandResult(listOf(error("fatal: not a git repository. Run 'git init'.")))
                } else {
                    val lines = mutableListOf(output("On branch ${state.currentBranch} [local snapshot engine]"))
                    if (state.changes.isEmpty()) {
                        lines.add(output("nothing to commit, working tree clean"))
                    } else {
                        state.changes.forEach {
                            val stageFlag = if (it.staged) "[staged]" else "[unstaged]"
                            lines.add(output("  ${it.status.badge} $stageFlag ${it.relativePath}"))
                        }
                    }
                    TerminalCommandResult(lines)
                }
            }
            "add" -> {
                val target = args.getOrNull(1) ?: "."
                if (target == "." || target == "-A") {
                    gitRepo.stageAll(workspaceRoot)
                    TerminalCommandResult(listOf(output("Staged all changes.")), gitMutated = true)
                } else {
                    gitRepo.stageFile(workspaceRoot, target)
                    TerminalCommandResult(listOf(output("Staged $target")), gitMutated = true)
                }
            }
            "commit" -> {
                val mIdx = args.indexOf("-m")
                val msg = if (mIdx >= 0 && mIdx + 1 < args.size) args.drop(mIdx + 1).joinToString(" ") else ""
                val commit = gitRepo.commit(workspaceRoot, msg)
                if (commit == null) {
                    TerminalCommandResult(listOf(error("Commit failed: stage files and pass -m \"message\".")))
                } else {
                    TerminalCommandResult(
                        listOf(output("[${commit.branch} ${commit.hash}] ${commit.message} (${commit.fileCount} files)")),
                        gitMutated = true,
                    )
                }
            }
            "branch" -> {
                val newName = args.getOrNull(1)
                if (newName == null) {
                    val state = gitRepo.loadState(workspaceRoot)
                    TerminalCommandResult(
                        state.branches.map { output(if (it == state.currentBranch) "* $it" else "  $it") }
                    )
                } else {
                    val ok = gitRepo.createBranch(workspaceRoot, newName)
                    TerminalCommandResult(
                        if (ok) listOf(output("Switched to a new branch '$newName'")) else listOf(error("Could not create branch '$newName'")),
                        gitMutated = ok,
                    )
                }
            }
            "checkout" -> {
                val target = args.getOrNull(1) ?: return TerminalCommandResult(listOf(error("Usage: git checkout <branch>")))
                val ok = gitRepo.checkoutBranch(workspaceRoot, target)
                TerminalCommandResult(
                    if (ok) listOf(output("Switched to branch '$target'")) else listOf(error("Branch '$target' not found")),
                    gitMutated = ok,
                )
            }
            "merge" -> {
                val source = args.getOrNull(1) ?: return TerminalCommandResult(listOf(error("Usage: git merge <branch>")))
                val result = gitRepo.mergeBranch(workspaceRoot, source)
                TerminalCommandResult(
                    lines = listOf(if (result.conflicts > 0) error(result.summary) else output(result.summary)),
                    workspaceMutated = result.updatedFiles > 0 || result.conflicts > 0,
                    gitMutated = true,
                )
            }
            "restore" -> {
                val target = args.getOrNull(1) ?: return TerminalCommandResult(listOf(error("Usage: git restore <file>")))
                val ok = gitRepo.restoreFile(workspaceRoot, target)
                TerminalCommandResult(
                    if (ok) listOf(output("Restored $target from HEAD")) else listOf(error("No HEAD snapshot for '$target'")),
                    workspaceMutated = ok,
                    gitMutated = ok,
                )
            }
            "log" -> {
                val state = gitRepo.loadState(workspaceRoot)
                if (state.commits.isEmpty()) {
                    TerminalCommandResult(listOf(output("No commits yet.")))
                } else {
                    TerminalCommandResult(state.commits.map { output("${it.hash} (${it.branch}) ${it.message}") })
                }
            }
            "stash" -> {
                val ok = gitRepo.stash(workspaceRoot, args.drop(1).joinToString(" ").ifBlank { "WIP" })
                TerminalCommandResult(
                    if (ok) listOf(output("Saved working directory state.")) else listOf(output("No local changes to save.")),
                    workspaceMutated = ok,
                    gitMutated = ok,
                )
            }
            "pop" -> {
                val ok = gitRepo.popStash(workspaceRoot)
                TerminalCommandResult(
                    if (ok) listOf(output("Restored latest stash.")) else listOf(error("No stash entries found.")),
                    workspaceMutated = ok,
                    gitMutated = ok,
                )
            }
            else -> TerminalCommandResult(listOf(error("git: unsupported subcommand '$sub'")))
        }
    }

    private suspend fun runAndroidShell(
        cwd: File,
        command: String,
        envVars: Map<String, String>,
    ): TerminalCommandResult = withContext(Dispatchers.IO) {
        try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", command)
                .directory(cwd)
                .redirectErrorStream(false)
            pb.environment().putAll(envVars)
            val process = pb.start()
            activeProcess = process

            val stdoutBuf = StringBuilder()
            val stderrBuf = StringBuilder()
            val outThread = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { r ->
                        val c = CharArray(32_768)
                        val n = r.read(c)
                        if (n > 0) stdoutBuf.append(c, 0, n)
                    }
                }
            }
            val errThread = Thread {
                runCatching {
                    process.errorStream.bufferedReader().use { r ->
                        val c = CharArray(16_384)
                        val n = r.read(c)
                        if (n > 0) stderrBuf.append(c, 0, n)
                    }
                }
            }
            outThread.start()
            errThread.start()

            val finished = ProcessCompat.waitFor(process, 10, TimeUnit.SECONDS)
            if (!finished) {
                ProcessCompat.destroyForcibly(process)
                activeProcess = null
                return@withContext TerminalCommandResult(listOf(error("Command timed out after 10s.")))
            }
            outThread.join(1000)
            errThread.join(1000)
            activeProcess = null

            val resultLines = mutableListOf<TerminalLine>()
            val outText = SecurityGuards.redactSecrets(stdoutBuf.toString().trimEnd())
            val errText = SecurityGuards.redactSecrets(stderrBuf.toString().trimEnd())
            if (outText.isNotEmpty()) {
                outText.split('\n').take(100).forEach { resultLines.add(output(it)) }
            }
            if (errText.isNotEmpty()) {
                errText.split('\n').take(60).forEach { resultLines.add(error(it)) }
            }
            val exitCode = process.exitValue()
            resultLines.add(system("[exit $exitCode]"))
            TerminalCommandResult(resultLines)
        } catch (e: Exception) {
            activeProcess = null
            TerminalCommandResult(listOf(error("Shell error: ${e.message ?: "unavailable"}")))
        }
    }

    private fun resolveCwd(root: File, cwdRel: String): File {
        if (cwdRel.isBlank()) return root
        return runCatching { workspaceRepo.resolveSafe(root, cwdRel) }.getOrDefault(root)
    }

    private fun joinRel(cwdRel: String, target: String): String =
        if (cwdRel.isBlank()) target else "$cwdRel/$target"

    private fun tokenize(input: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuote: Char? = null
        for (ch in input) {
            when {
                inQuote != null -> if (ch == inQuote) inQuote = null else current.append(ch)
                ch == '"' || ch == '\'' -> inQuote = ch
                ch.isWhitespace() -> if (current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    private fun output(text: String) = TerminalLine(text, TerminalLineKind.OUTPUT)
    private fun error(text: String) = TerminalLine(text, TerminalLineKind.ERROR)
    private fun system(text: String) = TerminalLine(text, TerminalLineKind.SYSTEM)
}
