package com.linbo.androidassistant.tools

import com.linbo.androidassistant.data.WorkspaceService

data class ExactTextEdit(
    val oldText: String,
    val newText: String,
    val replaceAll: Boolean = false,
    val expectedReplacements: Int? = null,
)

data class AppliedExactTextEdit(
    val index: Int,
    val replacements: Int,
)

data class ExactTextEditBatchResult(
    val updatedText: String,
    val appliedEdits: List<AppliedExactTextEdit>,
    val totalReplacements: Int,
)

object ExactTextEditor {
    fun apply(originalText: String, edits: List<ExactTextEdit>): ExactTextEditBatchResult {
        require(edits.isNotEmpty()) { "At least one edit is required." }

        var current = originalText
        val applied = mutableListOf<AppliedExactTextEdit>()

        edits.forEachIndexed { index, edit ->
            require(edit.oldText.isNotEmpty()) { "Edit ${index + 1}: old_text cannot be empty." }

            val occurrences = countOccurrences(current, edit.oldText)
            if (occurrences == 0) {
                throw IllegalArgumentException("Edit ${index + 1}: old_text was not found.")
            }

            val replacementCount = if (edit.replaceAll) occurrences else 1
            if (edit.expectedReplacements != null && edit.expectedReplacements != replacementCount) {
                throw IllegalArgumentException(
                    "Edit ${index + 1}: expected ${edit.expectedReplacements} replacements, got $replacementCount.",
                )
            }
            if (!edit.replaceAll && occurrences > 1 && edit.expectedReplacements == null) {
                throw IllegalArgumentException(
                    "Edit ${index + 1}: old_text appears $occurrences times. Add more context or expected_replacements.",
                )
            }

            current = if (edit.replaceAll) {
                current.replace(edit.oldText, edit.newText)
            } else {
                current.replaceFirst(edit.oldText, edit.newText)
            }
            applied += AppliedExactTextEdit(index = index + 1, replacements = replacementCount)
        }

        return ExactTextEditBatchResult(
            updatedText = current,
            appliedEdits = applied,
            totalReplacements = applied.sumOf { it.replacements },
        )
    }

    private fun countOccurrences(content: String, needle: String): Int {
        if (needle.isEmpty()) return 0
        var index = 0
        var count = 0
        while (true) {
            val match = content.indexOf(needle, index)
            if (match < 0) return count
            count += 1
            index = match + needle.length
        }
    }
}

enum class StructuredPatchChangeType {
    ADD,
    UPDATE,
    DELETE,
    MOVE,
}

data class StructuredPatchFileResult(
    val sourcePath: String,
    val targetPath: String,
    val type: StructuredPatchChangeType,
    val oldText: String,
    val newText: String,
    val additions: Int,
    val deletions: Int,
)

data class StructuredPatchApplyResult(
    val files: List<StructuredPatchFileResult>,
)

object StructuredPatchApplier {
    suspend fun apply(
        workspaceService: WorkspaceService,
        workspaceUri: String,
        patchText: String,
    ): StructuredPatchApplyResult {
        val operations = parsePatch(patchText)
        if (operations.isEmpty()) {
            throw IllegalArgumentException("Patch rejected: no file operations found.")
        }

        val fileResults = mutableListOf<StructuredPatchFileResult>()
        operations.forEach { operation ->
            when (operation) {
                is PatchOperation.AddFile -> {
                    ensureFileMissing(workspaceService, workspaceUri, operation.path)
                    val content = operation.lines.joinToString("\n")
                    workspaceService.writeTextFile(workspaceUri, operation.path, content)
                    fileResults += StructuredPatchFileResult(
                        sourcePath = operation.path,
                        targetPath = operation.path,
                        type = StructuredPatchChangeType.ADD,
                        oldText = "",
                        newText = content,
                        additions = operation.lines.size,
                        deletions = 0,
                    )
                }

                is PatchOperation.DeleteFile -> {
                    val previous = workspaceService.readTextFile(workspaceUri, operation.path)
                    workspaceService.deleteEntry(workspaceUri, operation.path)
                    fileResults += StructuredPatchFileResult(
                        sourcePath = operation.path,
                        targetPath = operation.path,
                        type = StructuredPatchChangeType.DELETE,
                        oldText = previous,
                        newText = "",
                        additions = 0,
                        deletions = lineCount(previous),
                    )
                }

                is PatchOperation.UpdateFile -> {
                    val previousRaw = workspaceService.readTextFile(workspaceUri, operation.path)
                    val newline = detectNewline(previousRaw)
                    val previous = normalizeNewlines(previousRaw)
                    val updated = applyChunks(previous, operation)
                    val finalText = restoreNewlines(updated, newline)
                    val targetPath = operation.moveTo ?: operation.path

                    workspaceService.writeTextFile(workspaceUri, targetPath, finalText)
                    if (operation.moveTo != null && operation.moveTo != operation.path) {
                        workspaceService.deleteEntry(workspaceUri, operation.path)
                    }

                    fileResults += StructuredPatchFileResult(
                        sourcePath = operation.path,
                        targetPath = targetPath,
                        type = if (operation.moveTo != null && operation.moveTo != operation.path) {
                            StructuredPatchChangeType.MOVE
                        } else {
                            StructuredPatchChangeType.UPDATE
                        },
                        oldText = previousRaw,
                        newText = finalText,
                        additions = operation.additions,
                        deletions = operation.deletions,
                    )
                }
            }
        }

        return StructuredPatchApplyResult(files = fileResults)
    }

    private suspend fun ensureFileMissing(
        workspaceService: WorkspaceService,
        workspaceUri: String,
        path: String,
    ) {
        val exists = runCatching {
            workspaceService.readTextFile(workspaceUri, path)
        }.isSuccess
        if (exists) {
            throw IllegalArgumentException("Patch rejected: $path already exists. Use Update File instead.")
        }
    }

    private fun applyChunks(
        originalText: String,
        operation: PatchOperation.UpdateFile,
    ): String {
        var cursor = 0
        val result = StringBuilder()

        operation.chunks.forEachIndexed { index, chunk ->
            val source = chunk.lines
                .filter { it.kind != '+' }
                .joinToString("\n") { it.text }
            val target = chunk.lines
                .filter { it.kind != '-' }
                .joinToString("\n") { it.text }

            require(source.isNotEmpty()) {
                "Patch chunk ${index + 1} for ${operation.path} has no matching context."
            }

            val matchIndex = findChunk(originalText, source, cursor, operation.path)
            result.append(originalText.substring(cursor, matchIndex))
            result.append(target)
            cursor = matchIndex + source.length
        }

        result.append(originalText.substring(cursor))
        return result.toString()
    }

    private fun findChunk(content: String, source: String, startIndex: Int, path: String): Int {
        val forwardMatch = content.indexOf(source, startIndex)
        if (forwardMatch >= 0) {
            return forwardMatch
        }

        val firstMatch = content.indexOf(source)
        if (firstMatch < 0) {
            throw IllegalArgumentException("Patch chunk was not found in $path.")
        }

        val secondMatch = content.indexOf(source, firstMatch + 1)
        if (secondMatch >= 0) {
            throw IllegalArgumentException("Patch chunk is ambiguous in $path. Add more context.")
        }
        return firstMatch
    }

    private fun parsePatch(patchText: String): List<PatchOperation> {
        val normalized = normalizeNewlines(patchText).trim()
        require(normalized.startsWith("*** Begin Patch")) { "Patch must start with *** Begin Patch." }
        require(normalized.endsWith("*** End Patch")) { "Patch must end with *** End Patch." }

        val lines = normalized.split("\n")
        val operations = mutableListOf<PatchOperation>()
        var index = 1

        while (index < lines.lastIndex) {
            val line = lines[index]
            when {
                line.isBlank() -> {
                    index += 1
                }

                line.startsWith("*** Add File: ") -> {
                    val path = line.removePrefix("*** Add File: ").trim()
                    index += 1
                    val content = mutableListOf<String>()
                    while (index < lines.lastIndex && !lines[index].startsWith("*** ")) {
                        val bodyLine = lines[index]
                        require(bodyLine.startsWith("+")) { "Add File lines must start with '+'." }
                        content += bodyLine.removePrefix("+")
                        index += 1
                    }
                    operations += PatchOperation.AddFile(path = path, lines = content)
                }

                line.startsWith("*** Delete File: ") -> {
                    val path = line.removePrefix("*** Delete File: ").trim()
                    operations += PatchOperation.DeleteFile(path)
                    index += 1
                }

                line.startsWith("*** Update File: ") -> {
                    val path = line.removePrefix("*** Update File: ").trim()
                    index += 1
                    var moveTo: String? = null
                    if (index < lines.lastIndex && lines[index].startsWith("*** Move to: ")) {
                        moveTo = lines[index].removePrefix("*** Move to: ").trim()
                        index += 1
                    }

                    val body = mutableListOf<String>()
                    while (index < lines.lastIndex) {
                        val bodyLine = lines[index]
                        if (
                            bodyLine.startsWith("*** Update File: ") ||
                            bodyLine.startsWith("*** Add File: ") ||
                            bodyLine.startsWith("*** Delete File: ") ||
                            bodyLine == "*** End Patch"
                        ) {
                            break
                        }
                        body += bodyLine
                        index += 1
                    }

                    operations += parseUpdateFile(path, moveTo, body)
                }

                else -> {
                    throw IllegalArgumentException("Unexpected patch line: $line")
                }
            }
        }

        return operations
    }

    private fun parseUpdateFile(
        path: String,
        moveTo: String?,
        bodyLines: List<String>,
    ): PatchOperation.UpdateFile {
        val chunks = mutableListOf<MutableList<PatchLine>>()
        var currentChunk = mutableListOf<PatchLine>()
        var additions = 0
        var deletions = 0

        bodyLines.forEach { rawLine ->
            when {
                rawLine == "*** End of File" -> Unit
                rawLine.startsWith("@@") -> {
                    if (currentChunk.isNotEmpty()) {
                        chunks += currentChunk
                        currentChunk = mutableListOf()
                    }
                }

                rawLine.startsWith(" ") || rawLine.startsWith("+") || rawLine.startsWith("-") -> {
                    val kind = rawLine.first()
                    currentChunk += PatchLine(kind = kind, text = rawLine.drop(1))
                    if (kind == '+') additions += 1
                    if (kind == '-') deletions += 1
                }

                rawLine.isBlank() -> {
                    currentChunk += PatchLine(kind = ' ', text = "")
                }

                else -> {
                    throw IllegalArgumentException("Unexpected update line in $path: $rawLine")
                }
            }
        }

        if (currentChunk.isNotEmpty()) {
            chunks += currentChunk
        }
        if (chunks.isEmpty()) {
            throw IllegalArgumentException("Update File for $path did not include any chunks.")
        }

        return PatchOperation.UpdateFile(
            path = path,
            moveTo = moveTo,
            chunks = chunks.map { PatchChunk(lines = it.toList()) },
            additions = additions,
            deletions = deletions,
        )
    }

    private fun lineCount(content: String): Int =
        if (content.isEmpty()) 0 else normalizeNewlines(content).split("\n").size

    private fun normalizeNewlines(value: String): String =
        value.replace("\r\n", "\n").replace('\r', '\n')

    private fun restoreNewlines(value: String, newline: String): String =
        if (newline == "\n") value else value.replace("\n", newline)

    private fun detectNewline(value: String): String =
        if (value.contains("\r\n")) "\r\n" else "\n"

    private sealed interface PatchOperation {
        val path: String

        data class AddFile(
            override val path: String,
            val lines: List<String>,
        ) : PatchOperation

        data class DeleteFile(
            override val path: String,
        ) : PatchOperation

        data class UpdateFile(
            override val path: String,
            val moveTo: String?,
            val chunks: List<PatchChunk>,
            val additions: Int,
            val deletions: Int,
        ) : PatchOperation
    }

    private data class PatchChunk(
        val lines: List<PatchLine>,
    )

    private data class PatchLine(
        val kind: Char,
        val text: String,
    )
}
