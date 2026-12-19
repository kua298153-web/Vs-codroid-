package com.example.data

import com.example.model.CodeSymbol
import com.example.model.LanguageId
import com.example.model.SymbolKind

object SymbolExtractor {

    private val kotlinClass = Regex("^\\s*(?:public|private|internal|sealed|data|open|abstract|enum)?\\s*(class|interface|object)\\s+(\\w+)")
    private val kotlinFun = Regex("^\\s*(?:public|private|internal|override|suspend|inline)?\\s*fun\\s+(?:<[^>]+>\\s*)?(?:\\w+\\.)?(\\w+)\\s*\\(")
    private val kotlinProp = Regex("^\\s*(?:public|private|internal|const|lateinit)?\\s*(?:val|var)\\s+(\\w+)\\s*[:=]")
    private val pyClass = Regex("^\\s*class\\s+(\\w+)")
    private val pyDef = Regex("^\\s*(?:async\\s+)?def\\s+(\\w+)\\s*\\(")
    private val jsClass = Regex("^\\s*(?:export\\s+)?(?:default\\s+)?(class|interface|type)\\s+(\\w+)")
    private val jsFun = Regex("^\\s*(?:export\\s+)?(?:async\\s+)?function\\s+(\\w+)\\s*\\(")
    private val jsArrow = Regex("^\\s*(?:export\\s+)?(?:const|let)\\s+(\\w+)\\s*=\\s*(?:async\\s*)?\\([^)]*\\)\\s*=>")
    private val goFunc = Regex("^\\s*func\\s+(?:\\([^)]+\\)\\s*)?(\\w+)\\s*\\(")
    private val rustItem = Regex("^\\s*(?:pub\\s+)?(fn|struct|enum|trait|impl)\\s+(\\w+)")
    private val mdHeading = Regex("^(#{1,4})\\s+(.+)")
    private val jsonKey = Regex("^\\s{1,4}\"([^\"]+)\"\\s*:")

    fun extract(content: String, language: LanguageId): List<CodeSymbol> {
        val result = mutableListOf<CodeSymbol>()
        content.split('\n').forEachIndexed { idx, line ->
            val lineNo = idx + 1
            when (language) {
                LanguageId.KOTLIN, LanguageId.JAVA -> {
                    kotlinClass.find(line)?.let { m ->
                        val kind = if (m.groupValues[1] == "interface") SymbolKind.INTERFACE else SymbolKind.CLASS
                        result.add(CodeSymbol(m.groupValues[2], kind, lineNo))
                    } ?: kotlinFun.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[1], SymbolKind.FUNCTION, lineNo))
                    } ?: if (idx == 0 || !line.startsWith("        ")) {
                        kotlinProp.find(line)?.let { m ->
                            result.add(CodeSymbol(m.groupValues[1], SymbolKind.PROPERTY, lineNo))
                        }
                    } else null
                }
                LanguageId.PYTHON -> {
                    pyClass.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[1], SymbolKind.CLASS, lineNo))
                    } ?: pyDef.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[1], SymbolKind.FUNCTION, lineNo))
                    }
                }
                LanguageId.JAVASCRIPT, LanguageId.TYPESCRIPT -> {
                    jsClass.find(line)?.let { m ->
                        val kind = if (m.groupValues[1] == "interface") SymbolKind.INTERFACE else SymbolKind.CLASS
                        result.add(CodeSymbol(m.groupValues[2], kind, lineNo))
                    } ?: jsFun.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[1], SymbolKind.FUNCTION, lineNo))
                    } ?: jsArrow.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[1], SymbolKind.FUNCTION, lineNo))
                    }
                }
                LanguageId.GO -> {
                    goFunc.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[1], SymbolKind.FUNCTION, lineNo))
                    }
                }
                LanguageId.RUST -> {
                    rustItem.find(line)?.let { m ->
                        val kind = if (m.groupValues[1] == "fn") SymbolKind.FUNCTION else SymbolKind.CLASS
                        result.add(CodeSymbol(m.groupValues[2], kind, lineNo))
                    }
                }
                LanguageId.MARKDOWN -> {
                    mdHeading.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[2].trim(), SymbolKind.SECTION, lineNo))
                    }
                }
                LanguageId.JSON -> {
                    jsonKey.find(line)?.let { m ->
                        result.add(CodeSymbol(m.groupValues[1], SymbolKind.KEY, lineNo))
                    }
                }
                else -> Unit
            }
        }
        return result.take(120)
    }
}
