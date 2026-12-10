/**
 * tools-for-your-hobby
 * https://www.tfyh.org
 * Copyright  2023-2027  Martin Glade
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 * https://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */

package org.tfyh.i18nBuilder

class I18nCodeParser(private val i18nBuilder: I18nBuilder,
                     override val tokensInBlock: MutableList<String>
): ParserIF {

    /**
     * The parser part will collect all code elements in a hash map per CodeElementType. The map maps the String which
     * represents the CodeElement of that type to the list of the files in which that string occurred as such type. It
     * will identify Strings that shall be translated by the fact they are of type String AND the previous CodeElement
     * of type identifier was "i" AND the previous delimiter was '('.
     */
    private enum class CodeElementType {
        IDENTIFIER, STRING_LITERAL, FORM_TEMPLATE, JS_REGEX, NUMBER_LITERAL, OPERATOR, DELIMITER, COMMENT;

        /**
         * The occurrences list all files in which the respective code element was found.
         */
        val instantiations: HashMap<String?, Int?> = HashMap()
    }

    private enum class ParseStatus {
        NO_CODE, IN_CODE_ANY, IN_IDENTIFIER, IN_STRING_SINGLE_QUOTED, IN_STRING_DOUBLE_QUOTED, IN_STRING_BACKTICKED,  //
        IN_JS_REGEX, IN_JS_REGEX_FLAGS,  //
        IN_NUMBER, IN_OPERATOR, IN_DELIMITER, IN_INLINE_COMMENT, IN_MULTILINE_COMMENT,
        NOT_INITIALISED
    }

    /**
     * The parsing rule definition, for PHP or JavaScript little differences.
     */
    private class Rule(val isPHP: Boolean) {
        val identifierFirst: String = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ_$"
        val identifierContinued: String = if (isPHP)
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ_01234567789" // in PHP without "$"
        else
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ_$01234567789"
        val regexFlags: String = "gimsuy"
        val number: String = "0123456789"
        val hexNumber: String = "0123456789abcdefABCDEF"
        // see https://www.codecademy.com/resources/docs/javascript/regexp
        val operator: String = if (isPHP)
            "+-*/&|<>=.!?:" // includes the String concatenation operator "."
        else
            "+-*/&|<>=!?:"
        val delimiter: String = if (isPHP)
            "{[(,)]};" // excludes the String concatenation operator "."
        else
            "{[(,.)]};"
    }

    /**
     * The code element definition: a simple container to link a text to a type.
     */
    private class CodeElement(val text: String, val type: CodeElementType) {
        override fun toString(): String {
            return "$type: '$text'"
        }
    }

    // Parser part. Code elements are detected while parsing the PHP file and collected in the respective enum.
    private val codeElements = ArrayList<CodeElement>()
    private val neutral = CodeElement("no effect", CodeElementType.COMMENT)
    private var collectedCode: StringBuilder? = null
    private var escapedCharactersInCollected = 0
    private var parseStatus: ParseStatus = ParseStatus.NOT_INITIALISED

    /**
     * PARSING:
     * Add a code element to both the flat codeElements list and the type hashmap. Set the parseStatus to "inCodeAny"
     *
     * @param type       type of the code element
     * @param filePath   the path of the file currently parsed.
     * @return if the text was added to the catalogue: the i18n translation set, else null.
     */
    private fun addCodeElement(type: CodeElementType, filePath: String): I18nTranslationsSet? {
        // add the element and refresh the collector.
        val text = collectedCode.toString()
        val ce = CodeElement(text, type)
        codeElements.add(ce)
        type.instantiations.merge(text, 1) { a: Int?, b: Int? -> Integer.sum(a!!, b!!) }
        parseStatus = ParseStatus.IN_CODE_ANY
        collectedCode = StringBuilder()
        escapedCharactersInCollected = 0
        // only String literals are relevant for the translations catalogue
        // NB: backticked formTemplates will be parsed by the config parser and handled there.
        if (type != CodeElementType.STRING_LITERAL) return null
        // never add empty texts to the catalogue.
        if (text.isEmpty()) return null
        // check whether a translation element shall be added and if so, do it.
        val previous = if (codeElements.size >= 2) codeElements[codeElements.size - 2] else neutral
        val prePrevious = if (codeElements.size >= 3) codeElements[codeElements.size - 3] else neutral
        val previousWasParenthesis = (previous.type == CodeElementType.DELIMITER) && (previous.text == "(")
        val beforePreviousWasI18nFunction = (prePrevious.type == CodeElementType.IDENTIFIER) && (prePrevious.text == "t")
        return if (previousWasParenthesis && beforePreviousWasI18nFunction)
            I18nTranslationsCatalogue.singleton().mergeIntoTranslationsCatalogue(text, filePath, tokensInBlock)
        else
            null
    }

    /**
     * PARSING:
     * Parse a code file into the codeElements array. The full code will end up in any of the CodeElements,
     * except the "&lt;?" and "?&gt;" separators.
     *
     * @param content the text which shall be parsed, some PHP file contents, including HTML parts.
     * @param filePath     the relative path and name of the file currently parsed. Only used for the catalogue entry.
     * @return the changed content if changes occurred, else null
     */
    override fun parseContents(content: String, filePath: String): String? {
        val rule = Rule(filePath.lowercase().endsWith(".php"))
        // padding to ensure there are always one previous and five next characters to look at.
        val toParse = " $content     "
        // PHP code must start with a code start tag, js has no 'noCode'-parts.
        parseStatus = if (rule.isPHP) ParseStatus.NO_CODE else ParseStatus.IN_CODE_ANY
        collectedCode = StringBuilder()
        tokensInBlock.clear()
        escapedCharactersInCollected = 0
        var lineNumber = 1
        val replacedI18n = StringBuilder()
        var withReplacements = false
        // parsing will only look for the original file contents, not the padding
        var i = 1
        while (i < toParse.length - 5) {
            val cm1 = toParse[i - 1]
            val c = toParse[i]
            if (c == '\n') lineNumber++
            if (c.code < 9) println("Invalid character at line " + lineNumber + ": " + (c.code))
            replacedI18n.append(c)
            val cp1 = toParse[i + 1]
            when (parseStatus) {
                ParseStatus.NOT_INITIALISED,
                ParseStatus.NO_CODE -> {
                    // Just one option: switch from HTML to php content.
                    if (c == '<') {
                        if ((toParse.substring(i, i + 5).equals("<?php", ignoreCase = true)) ||
                            (toParse.substring(i, i + 3).equals("<?=", ignoreCase = true))
                        ) {
                            parseStatus = ParseStatus.IN_CODE_ANY
                            i++
                            replacedI18n.append(toParse[i])
                        }
                    }
                }

                ParseStatus.IN_CODE_ANY -> {
                    // check: back to HTML
                    if ((c == '?') && (cp1 == '>')) {
                        parseStatus = ParseStatus.NO_CODE
                        i++
                        replacedI18n.append(toParse[i])
                    } else if (rule.identifierFirst.indexOf(c) >= 0) {
                        parseStatus = ParseStatus.IN_IDENTIFIER
                        collectedCode!!.append(c)
                    } else if (c == '"') {
                        parseStatus = ParseStatus.IN_STRING_DOUBLE_QUOTED
                    } else if (c == '\'') {
                        parseStatus = ParseStatus.IN_STRING_SINGLE_QUOTED
                    } else if (c == '`') {
                        parseStatus = ParseStatus.IN_STRING_BACKTICKED
                    } else if ((rule.number.indexOf(c) >= 0) || ((c == '-') && (rule.number.indexOf(cp1) >= 0))) {
                        parseStatus = ParseStatus.IN_NUMBER
                        collectedCode!!.append(c)
                    } else if ((c == '/') && (cp1 == '/')) {
                        parseStatus = ParseStatus.IN_INLINE_COMMENT
                        i++
                        replacedI18n.append(toParse[i])
                    } else if ((c == '/') && (cp1 == '*')) {
                        parseStatus = ParseStatus.IN_MULTILINE_COMMENT
                        i++
                        replacedI18n.append(toParse[i])
                    } else if ((c == '/') && !rule.isPHP &&
                        (codeElements[codeElements.size - 1].type == CodeElementType.DELIMITER)
                    ) {
                        parseStatus = ParseStatus.IN_JS_REGEX
                        collectedCode!!.append(c)
                        // code pieces can then be operator or delimiter characters
                    } else if (rule.operator.indexOf(c) >= 0) {
                        collectedCode!!.append(c)
                        parseStatus = ParseStatus.IN_OPERATOR
                    } else if (rule.delimiter.indexOf(c) >= 0) {
                        collectedCode!!.append(c)
                        parseStatus = ParseStatus.IN_DELIMITER
                    }
                }

                ParseStatus.IN_IDENTIFIER -> {
                    if (rule.identifierContinued.indexOf(c) < 0) {
                        addCodeElement(CodeElementType.IDENTIFIER, filePath)
                        i-- // rewind the character counter by one to now check what's next.
                        replacedI18n.deleteCharAt(replacedI18n.length - 1)
                    } else collectedCode!!.append(c)
                }

                ParseStatus.IN_STRING_DOUBLE_QUOTED, ParseStatus.IN_STRING_SINGLE_QUOTED, ParseStatus.IN_STRING_BACKTICKED -> {
                    if ((c == '\\') && (parseStatus != ParseStatus.IN_STRING_BACKTICKED)) {
                        // \n type line breaks within a PHP-String are two characters, but their value is just
                        // a single character. This results in a difference of appended characters for collected and
                        // replacedI18n. remember how much in escapedCharactersInCollected.
                        if (cp1 == 'n')  // new line escaped
                            collectedCode!!.append("\n")
                        else  // backslash or double quote escaped
                            collectedCode!!.append(cp1)
                        escapedCharactersInCollected++
                        i++
                        replacedI18n.append(toParse[i])
                    } else {
                        val endQuote =
                            if (parseStatus == ParseStatus.IN_STRING_DOUBLE_QUOTED) '"'
                            else (if (parseStatus == ParseStatus.IN_STRING_SINGLE_QUOTED) '\'' else '`')
                        if (c == endQuote) {
                            // start with special case: form definitions within the JavaScript code as
                            // csv-formatted back-ticked Strings
                            val thisStringLiteral = collectedCode.toString()
                            if ((parseStatus == ParseStatus.IN_STRING_BACKTICKED) && filePath.endsWith(".js")) {
                                if (i18nBuilder.isFormDefinitionInStringLiteral(thisStringLiteral)) {
                                    val newStringLiteral = i18nBuilder.parser.configParser
                                        .parseContents(thisStringLiteral, filePath)
                                    if (newStringLiteral != null) {
                                        // rewind the text, including the quotes.
                                        replacedI18n.delete(
                                            replacedI18n.length - thisStringLiteral.length - 2,
                                            replacedI18n.length
                                        )
                                        // append the replaced String literal with backticks.
                                        replacedI18n.append('`').append(newStringLiteral).append('`')
                                        i18nBuilder.log("An i18n embedded form layout was updated.")
                                        // add the parsed tokens to the list of tokens in this contents block
                                        tokensInBlock.addAll(i18nBuilder.parser.configParser.tokensInBlock)
                                        withReplacements = true
                                    }
                                    addCodeElement(CodeElementType.FORM_TEMPLATE, filePath)
                                }
                            } else {
                                // Backup the 'escapedCharactersInCollected' before they will be emptied
                                // by addCodeElement()
                                // val escapedCharactersInCollectedThis = escapedCharactersInCollected
                                val i18nResource = addCodeElement(CodeElementType.STRING_LITERAL, filePath)
                                if (i18nResource != null) {
                                    // the i18n resource was matched. Update the text part, if changed.
                                    // Note: the previous was already an i18n resource reference, thus without
                                    // \n and \\.
                                    val reference = i18nResource.resourceReference
                                    if (thisStringLiteral != reference) {
                                        // rewind the text, including the quotes.
                                        replacedI18n.delete(
                                            replacedI18n.length - thisStringLiteral.length - 2,
                                            replacedI18n.length
                                        )
                                        // append the replaced text. Always use a double quote for i18n resource
                                        // identifiers.
                                        replacedI18n.append('"').append(reference).append('"')
                                        i18nBuilder.log(
                                            "Updated i18n resource reference from '$thisStringLiteral' to '$reference'.")
                                    }
                                    /* this else path can actually never be reached. Commented out.
                                    else {
                                        // Delete the original String from the file, including the end quote.
                                        // Within PHP String literals escaped characters such as \n are actually stored as
                                        // two characters. 'replacedI18n' has for each two chars length, but 'collected'
                                        // only 1 char length. Therefore, the rewind length in 'replacedI18n' is a character
                                        // more per collected escaped character in String literals.
                                        val rewindPosition = replacedI18n.length -  // end position
                                                (thisStringLiteral.length + 1) - // String literal plus end quote
                                                escapedCharactersInCollectedThis // extra characters for PHP-escaping
                                        // Rewind the end pointer for 'replacedI18n'.
                                        replacedI18n.delete(rewindPosition, replacedI18n.length)
                                        // The replacedI18n-String should end with a String-literal end character
                                        val lastChar = replacedI18n[replacedI18n.length - 1]
                                        if ((lastChar != '"') && (lastChar != '\'') && (lastChar != '`'))
                                            i18nBuilder.log("\nWARNING: Last character is no quote!\n")
                                        // Delete the end quote
                                        replacedI18n.delete(replacedI18n.length - 1, replacedI18n.length)
                                        // add the resource reference. Use double quotes for i18n resource identifiers.
                                        // They will never contain one.
                                        replacedI18n.append('"').append(i18nResource.resourceReference)
                                            .append('"')
                                        i18nBuilder.log(
                                            "Replaced i18n message '" +
                                                    i18nResource.translations[I18nTranslationsCatalogue.singleton().defaultLanguage()] +
                                                    "' by resource with token " + i18nResource.token)
                                    } */

                                    withReplacements = true
                                }
                                // no rewind, skip quote / double quote
                            }
                        } else collectedCode!!.append(c)
                    }
                }

                ParseStatus.IN_JS_REGEX -> {
                    collectedCode!!.append(c)
                    if ((c == '/') && (cm1 != '\\')) {
                        if (rule.regexFlags.indexOf(cp1) >= 0) parseStatus = ParseStatus.IN_JS_REGEX_FLAGS
                        else addCodeElement(CodeElementType.JS_REGEX, filePath)
                    }
                }

                ParseStatus.IN_JS_REGEX_FLAGS -> {
                    collectedCode!!.append(c)
                    if (rule.regexFlags.indexOf(cp1) < 0) addCodeElement(CodeElementType.JS_REGEX, filePath)
                }

                ParseStatus.IN_NUMBER -> {
                    if ((rule.hexNumber.indexOf(c) < 0) && (c != '.')) {
                        // no more digit, check scientific notation
                        if (((c == 'E') || (c == 'e')) &&
                            ((cp1 == '+') || (cp1 == '-') || (rule.number.indexOf(cp1) >= 0))
                        ) {
                            collectedCode!!.append(c).append(cp1)
                            i++
                            replacedI18n.append(toParse[i])
                        } else if (((c == 'X') || (c == 'x')) && (cm1 == '0') && (rule.hexNumber.indexOf(cp1) >= 0)) {
                            collectedCode!!.append(c).append(cp1)
                            i++
                            replacedI18n.append(toParse[i])
                        } else {
                            // current character is no more part of the number, create a code element.
                            addCodeElement(CodeElementType.NUMBER_LITERAL, filePath)
                            i-- // rewind the character counter by one to now check what's next.
                            replacedI18n.deleteCharAt(replacedI18n.length - 1)
                        }
                    } else collectedCode!!.append(c)
                }

                ParseStatus.IN_OPERATOR -> {
                    if (rule.operator.indexOf(c) < 0) {
                        // current character is no more part of the operator, create a code element.
                        addCodeElement(CodeElementType.OPERATOR, filePath)
                        i-- // rewind the character counter by one to now check what's next.
                        replacedI18n.deleteCharAt(replacedI18n.length - 1)
                    } else collectedCode!!.append(c)
                }

                ParseStatus.IN_DELIMITER -> {
                    // all delimiters are single character elements, therefore once you're in you're out again.
                    addCodeElement(CodeElementType.DELIMITER, filePath)
                    i-- // rewind the character counter by one to now check what's next.
                    replacedI18n.deleteCharAt(replacedI18n.length - 1)
                }

                ParseStatus.IN_INLINE_COMMENT -> {
                    if (c == '\n') {
                        addCodeElement(CodeElementType.COMMENT, filePath)
                        // no rewind, skip line break
                    } else collectedCode!!.append(c)
                }

                ParseStatus.IN_MULTILINE_COMMENT -> {
                    if ((c == '*') && (cp1 == '/')) {
                        addCodeElement(CodeElementType.COMMENT, filePath)
                        // wind forward, skip ending */
                        i++
                        replacedI18n.append(toParse[i])
                    } else collectedCode!!.append(c)
                }
            }
            i++
        }
        return if (withReplacements) replacedI18n.toString() else null
    }

}