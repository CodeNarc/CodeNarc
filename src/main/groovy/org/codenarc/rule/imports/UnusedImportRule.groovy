/*
 * Copyright 2008 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.codenarc.rule.imports

import static org.apache.groovy.util.BeanUtils.decapitalize

import org.codehaus.groovy.ast.ImportNode
import org.codenarc.rule.AbstractRule
import org.codenarc.rule.Violation
import org.codenarc.source.SourceCode
import org.codenarc.util.AstUtil

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Rule that checks for an unreferenced import. It searches the source code text for the imported name, ignoring
 * comments, except for references within Groovydoc tags, e.g. <code>@see</code>.
 *
 * @author Chris Mair
 */
class UnusedImportRule extends AbstractRule {

    // String literals are matched (and kept) so that comment delimiters within them, e.g. "http://abc", are not treated as comments
    private static final String STRING_LITERALS = [
        /\\./,                              // escaped character, e.g. within a slashy string
        /"""(?:\\.|(?!""").)*+"""/,
        /'''(?:\\.|(?!''').)*+'''/,
        '\\$/(?:\\$[$/]|(?!/\\$).)*+/\\$',  // dollar-slashy string
        /"(?:\\.|[^"\\\n])*+"/,
        /'(?:\\.|[^'\\\n])*+'/,
    ].join('|')

    // Only match a comment at the start of a line or after whitespace. That avoids most false matches within slashy strings
    private static final String COMMENTS = '(?<!\\S)(?:/\\*.*?\\*/|//[^\\n]*)'

    private static final Pattern STRING_OR_COMMENT_PATTERN = Pattern.compile("(?s)(?:$STRING_LITERALS)|(?<comment>$COMMENTS)")
    private static final Pattern GROOVYDOC_REFERENCE_PATTERN =
        ~/\{@(?:link|linkplain|value)\s[^}]*\}|@see\s.*|@(?:throws|exception)\s+\S+/

    String name = 'UnusedImport'
    int priority = 3

    @Override
    void applyTo(SourceCode sourceCode, List<Violation> violations) {
        def ast = sourceCode.ast
        if (ast?.imports || ast?.staticImports) {
            List<String> lines = removeComments(sourceCode.text).readLines()
            processImports(sourceCode, lines, violations)
            processStaticImports(sourceCode, lines, violations)
        }
    }

    private void processImports(SourceCode sourceCode, List<String> lines, List violations) {
        sourceCode.ast.imports.each { importNode ->
            if (!findReference(lines, importNode.alias, importNode.className) && !AstUtil.isFromGeneratedSourceCode(importNode)) {
                violations.add(createViolationForImport(sourceCode, importNode, "The [${importNode.className}] import is never referenced"))
            }
        }
    }

    private void processStaticImports(SourceCode sourceCode, List<String> lines, List violations) {
        sourceCode.ast.staticImports.each { alias, ImportNode classNode ->
            if (!findReference(lines, alias) && !findPropertyReference(lines, alias) && !AstUtil.isFromGeneratedSourceCode(classNode)) {
                violations.add(createViolationForImport(sourceCode, classNode.className, alias, "The [${classNode.className}] import is never referenced"))
            }
        }
    }

    private String findPropertyReference(List<String> lines, String alias) {
        String propertyName = null
        if (alias.startsWith('get') || alias.startsWith('set')) {
            propertyName = decapitalize(alias.substring(3))
        } else if (alias.startsWith('is')) {
            propertyName = decapitalize(alias.substring(2))
        }
        if (propertyName != null) {
            return findReference(lines, propertyName)
        }
        return null
    }

    private String findReference(List<String> lines, String alias, String className = null) {
        def aliasSameAsNonQualifiedClassName = className && className.endsWith(alias)
        // Pattern.compile is time-consuming, so we create these patterns outside of the hot loop
        Pattern aliasPattern = createUsagePattern(Pattern.quote(alias))
        Pattern importPattern = createImportPattern(Pattern.quote(alias))
        lines.find { line ->
            if (!isImportStatementForAlias(line, importPattern)) {
                // fast-path: if the line does not contain the alias, don't go down the regex path. The regex is
                // the slowest when there is no match due to having several alternatives and the need to backtrack
                def aliasCount = line.contains(alias) ? countUsage(line, aliasPattern) : 0
                return aliasSameAsNonQualifiedClassName ?
                    aliasCount && aliasCount > countUsage(line, createUsagePattern(Pattern.quote(className))) : aliasCount
            }
        }
    }

    /**
     * Return the source text with each comment replaced by a space. The references within Groovydoc tags are retained.
     */
    private String removeComments(String text) {
        Matcher matcher = STRING_OR_COMMENT_PATTERN.matcher(text)
        StringBuilder result = new StringBuilder()
        int position = 0
        while (matcher.find()) {
            String comment = matcher.group('comment')
            if (comment) {
                result.append(text, position, matcher.start()).append(' ')
                if (comment.startsWith('/**')) {
                    result.append(comment.findAll(GROOVYDOC_REFERENCE_PATTERN).join('\n')).append(' ')
                }
                position = matcher.end()
            }
        }
        return result.append(text, position, text.length()).toString()
    }

    private boolean isImportStatementForAlias(String line, Pattern regex) {
        line =~ regex
    }

    private Pattern createImportPattern(String toMatch) {
        return ~/import\s+.*$toMatch/
    }

    private Pattern createUsagePattern(String toMatch) {
        final INVALID = '[^a-zA-Z0-9_\\$]'
        // A trailing $ is allowed, because it can start the next reference within a GString, e.g. "$ONE$TWO"
        return ~/($INVALID|^|\$)${toMatch}(?![a-zA-Z0-9_])/
    }

    private int countUsage(String line, Pattern regexp) {
        return (line =~ regexp).count
    }
}
