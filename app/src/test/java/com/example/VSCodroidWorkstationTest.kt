package com.example

import com.example.data.ColabGitHubRef
import com.example.data.ColabIntegration
import com.example.data.DatasetEngine
import com.example.data.DevUtilities
import com.example.data.LspClient
import com.example.data.NotebookCellType
import com.example.data.NotebookEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VSCodroidWorkstationTest {

    @Test
    fun notebookEnginePreservesRoundTripMetadataAttachmentsOutputsAndUnknownFields() {
        val raw = """
            {
              "nbformat": 4,
              "nbformat_minor": 5,
              "custom_top_key": {"preserved": true},
              "metadata": {
                "kernelspec": {"display_name": "Python 3", "language": "python", "name": "python3"},
                "colab": {"name": "demo.ipynb", "provenance": []}
              },
              "cells": [
                {
                  "id": "md-cell-1",
                  "cell_type": "markdown",
                  "metadata": {"tags": ["intro"]},
                  "source": ["# Hello\n", "World"],
                  "attachments": {"img.png": {"image/png": "AAAA"}},
                  "custom_cell_ext": "keep-me"
                },
                {
                  "id": "code-cell-2",
                  "cell_type": "code",
                  "metadata": {},
                  "execution_count": 7,
                  "source": ["print(42)\n"],
                  "outputs": [
                    {"output_type": "stream", "name": "stdout", "text": ["42\n"]},
                    {"output_type": "display_data", "data": {"text/html": ["<b>hi</b>"]}, "metadata": {}}
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = NotebookEngine.parse(raw).getOrThrow()
        assertEquals(2, parsed.cells.size)
        assertEquals("md-cell-1", parsed.cells[0].id)
        assertEquals(7, parsed.cells[1].executionCount)
        assertEquals(2, parsed.cells[1].outputs.size)
        assertTrue(parsed.cells[1].outputs[1].htmlPresent)

        val reserialized = NotebookEngine.serialize(parsed)
        val json = JSONObject(reserialized)
        assertTrue(json.has("custom_top_key"))
        assertEquals("keep-me", json.getJSONArray("cells").getJSONObject(0).getString("custom_cell_ext"))
        assertTrue(json.getJSONArray("cells").getJSONObject(0).has("attachments"))
        assertEquals(7, json.getJSONArray("cells").getJSONObject(1).getInt("execution_count"))
        assertEquals("colab", json.getJSONObject("metadata").keys().asSequence().firstOrNull { it == "colab" })
    }

    @Test
    fun notebookEngineSupportsCrudConversionDiffAndRejectsInvalidJson() {
        assertTrue(NotebookEngine.parse("{not valid json").isFailure)

        val base = NotebookEngine.createDefaultNotebook()
        val withRaw = NotebookEngine.addCell(base, NotebookCellType.RAW, "raw notes")
        assertEquals(base.cells.size + 1, withRaw.cells.size)
        val duped = NotebookEngine.duplicateCell(withRaw, withRaw.cells.last().id)
        assertEquals(withRaw.cells.size + 1, duped.cells.size)
        val moved = NotebookEngine.moveCell(duped, duped.cells.last().id, -1)
        assertEquals(duped.cells.last().id, moved.cells[moved.cells.size - 2].id)
        val deleted = NotebookEngine.deleteCell(moved, moved.cells.last().id)
        assertEquals(withRaw.cells.size, deleted.cells.size)

        val diffs = NotebookEngine.diffNotebooks(base, deleted)
        assertTrue(diffs.any { it.status == "ADDED" })

        val script = "# %%\nx = 1\n# %%\nprint(x)\n"
        val fromPy = NotebookEngine.fromPythonScript(script)
        assertEquals(2, fromPy.cells.size)
        val backToPy = NotebookEngine.toPythonScript(fromPy)
        assertTrue(backToPy.contains("x = 1"))
        assertTrue(backToPy.contains("print(x)"))
    }

    @Test
    fun colabIntegrationValidatesGitHubUrlsAndRejectsTraversal() {
        val valid = ColabGitHubRef("googlecolab", "colabtools", "main", "notebooks/intro.ipynb")
        val colabUrl = ColabIntegration.buildColabGitHubUrl(valid).getOrThrow()
        assertEquals("https://colab.research.google.com/github/googlecolab/colabtools/blob/main/notebooks/intro.ipynb", colabUrl)

        val rawUrl = ColabIntegration.buildRawGitHubUrl(valid).getOrThrow()
        assertEquals("https://raw.githubusercontent.com/googlecolab/colabtools/main/notebooks/intro.ipynb", rawUrl)

        assertTrue(ColabIntegration.buildColabGitHubUrl(ColabGitHubRef("bad/owner", "repo", "main", "a.ipynb")).isFailure)
        assertTrue(ColabIntegration.buildColabGitHubUrl(ColabGitHubRef("owner", "repo", "main", "../secret.ipynb")).isFailure)
        assertTrue(ColabIntegration.buildColabGitHubUrl(ColabGitHubRef("owner", "repo", "main", "script.py")).isFailure)
    }

    @Test
    fun datasetEngineParsesProfilesSortsFiltersAndReadsPythonDeps() {
        val csv = """
            id,name,score,active
            1,"Alpha, Inc.",10.5,true
            2,Beta,20.5,false
            3,Gamma,,true
        """.trimIndent()
        val preview = DatasetEngine.parseAuto("metrics.csv", csv)
        assertEquals(4, preview.columns.size)
        assertEquals(3, preview.rows.size)
        assertEquals("Alpha, Inc.", preview.rows[0][1])

        val scoreProfile = preview.profiles.first { it.name == "score" }
        assertEquals("float", scoreProfile.inferredType)
        assertEquals(1, scoreProfile.missingCount)
        assertEquals(10.5, scoreProfile.minValue!!, 0.001)
        assertEquals(20.5, scoreProfile.maxValue!!, 0.001)
        assertEquals(15.5, scoreProfile.meanValue!!, 0.001)

        val sortedDesc = DatasetEngine.filterAndSort(preview, "", sortColumnIndex = 0, ascending = false)
        assertEquals("3", sortedDesc.first()[0])
        val filtered = DatasetEngine.filterAndSort(preview, "alpha", null, true)
        assertEquals(1, filtered.size)

        val jsonl = """
            {"model":"a","acc":0.8}
            {"model":"b","acc":0.95}
        """.trimIndent()
        val jlPreview = DatasetEngine.parseAuto("runs.jsonl", jsonl)
        assertEquals(2, jlPreview.rows.size)
        assertEquals("JSONL", jlPreview.format)

        val temp = Files.createTempDirectory("vscodroid_ds_deps").toFile()
        try {
            temp.resolve("requirements.txt").writeText("numpy>=1.26\npandas==2.2.0 # data\n")
            temp.resolve("pyproject.toml").writeText("[project]\ndependencies = [\"scikit-learn>=1.4\"]\n")
            val deps = DatasetEngine.parsePythonDependencies(temp)
            assertEquals(3, deps.size)
            assertTrue(deps.any { it.name == "numpy" && it.sourceFile == "requirements.txt" })
            assertTrue(deps.any { it.name == "scikit-learn" && it.sourceFile == "pyproject.toml" })
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun lspClientFramesAndDecodesMultipleAndPartialPayloads() {
        val m1 = """{"jsonrpc":"2.0","id":1,"method":"initialize"}"""
        val m2 = """{"jsonrpc":"2.0","id":2,"result":{"ok":true}}"""
        val combined = LspClient.encodeFrame(m1) + LspClient.encodeFrame(m2)
        val (decoded, rest) = LspClient.decodeFrames(combined)
        assertEquals(listOf(m1, m2), decoded)
        assertEquals(0, rest.size)

        val partial = combined.copyOfRange(0, combined.size - 5)
        val (decodedPartial, remPartial) = LspClient.decodeFrames(partial)
        assertEquals(listOf(m1), decodedPartial)
        assertTrue(remPartial.isNotEmpty())

        val probed = LspClient.probeInstalledServers()
        assertTrue(probed.any { it.binary == "pyright-langserver" })
    }

    @Test
    fun devUtilitiesHandleRegexBase64UrlHashAndYaml() {
        val rx = DevUtilities.testRegex("(\\w+)=(\\d+)", "a=12 b=34")
        assertTrue(rx.error == null)
        assertEquals(2, rx.matches.size)
        assertTrue(rx.matches[0].contains("groups: a, 12"))

        val badRx = DevUtilities.testRegex("[unclosed", "abc")
        assertTrue(badRx.error != null)

        val b64 = DevUtilities.encodeBase64("vscodroid-ide")
        assertEquals("vscodroid-ide", DevUtilities.decodeBase64(b64).getOrThrow())

        val urlEnc = DevUtilities.encodeUrl("a=1&b=hello world")
        assertEquals("a=1&b=hello world", DevUtilities.decodeUrl(urlEnc).getOrThrow())

        val sha = DevUtilities.hashDigest("abc", "SHA-256")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha)

        val yamlIssues = DevUtilities.validateYamlBasic("name: demo\n\tbad: indent")
        assertFalse(yamlIssues.isEmpty())
    }
}
