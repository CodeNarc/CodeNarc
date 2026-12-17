/*
 * Copyright 2009 the original author or authors.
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
package org.codenarc.analyzer

import org.codenarc.results.DirectoryResults
import org.codenarc.results.FileResults
import org.codenarc.results.Results
import org.codenarc.ruleset.RuleSet
import org.codenarc.source.SourceCode
import org.codenarc.source.SourceFile
import org.codenarc.util.PathUtil
import org.codenarc.util.WildcardPattern
import org.slf4j.Logger
import org.slf4j.LoggerFactory

import java.util.concurrent.Callable

/**
 * SourceAnalyzer implementation that recursively processes files from the file system.
 * The files are analyzed using up to <code>threads</code> threads.
 *
 * @author Chris Mair
 */
class FilesystemSourceAnalyzer extends AbstractSourceAnalyzer {

    private static final String SEP = '/'
    private static final String DEFAULT_INCLUDES = '**/*.groovy'
    private static final Logger LOG = LoggerFactory.getLogger(FilesystemSourceAnalyzer)

    /**
     * The base (root) directory. Must not be null or empty.
     */
    String baseDirectory

    /**
     * The ant-style pattern of files to include in the analysis. Defaults to match all
     * files with names ending with '.groovy'. If null, match all
     * files/directories. This pattern can optionally contain wildcards: '**', '*' and '?'.
     * All file separators within paths are normalized to the standard '/' separator,
     * so use the '/' separator within this pattern where necessary. Example:
     * "&#42;&#42;/*.groovy". If both <code>includes</code> and <code>excludes</code>
     * are specified, then only files/directories that match at least one of the
     * <code>includes</code> and none of the <code>excludes</code> are analyzed.
     */
    String includes = DEFAULT_INCLUDES

    /**
     * The ant-style pattern of files to exclude from the analysis. If null, exclude no
     * files/directories. This pattern can optionally contain wildcards: '**', '*' and '?'.
     * All file separators within paths are normalized to the standard '/' separator,
     * so use the '/' separator within this pattern where necessary. Example:
     * "&#42;&#42;/*.groovy". If both <code>includes</code> and <code>excludes</code>
     * are specified, then only files/directories that match at least one of the
     * <code>includes</code> and none of the <code>excludes</code> are analyzed.
     */
    String excludes

    private WildcardPattern includesPattern
    private WildcardPattern excludesPattern

    /**
     * Whether to throw an exception if errors occur parsing source files (true), or just log the errors (false)
     */
    boolean failOnError = false

    /**
     * The number of threads used to analyze the source files. Defaults to one less than the number of available
     * processors (at least 1). Set to 1 to analyze the files one at a time, on the calling thread.
     * The results are the same either way.
     */
    int threads = defaultThreads()

    /**
     * Analyze the source with the configured directory tree(s) using the specified RuleSet and return the report results.
     * @param ruleset - the RuleSet to apply to each of the (applicable) files in the source directories
     * @return the results from applying the RuleSet to all of the files in the source directories
     */
    @Override
    Results analyze(RuleSet ruleSet) {
        assert baseDirectory
        assert ruleSet

        baseDirectory = PathUtil.normalizePath(baseDirectory)

        initializeWildcardPatterns()
        List<MatchingFile> matchingFiles = []
        def topDirectory = collectDirectory('', matchingFiles)
        def fileResults = analyzeFiles(matchingFiles, ruleSet)

        def reportResults = new DirectoryResults()
        reportResults.addChild(buildDirectoryResults(topDirectory, fileResults))
        reportResults
    }

    @Override
    List getSourceDirectories() {
        [baseDirectory]
    }

    // Walk the directory tree in name order, recording each matching file. The order of the files and
    // subdirectories within each directory is kept, so that the results are the same with any number of threads.
    private CollectedDirectory collectDirectory(String dir, List<MatchingFile> matchingFiles) {
        def collectedDirectory = new CollectedDirectory(path: dir)
        def dirFile = new File(baseDirectory, dir)
        listFilesSortedByName(dirFile).each { file ->
            def dirPrefix = dir ? dir + SEP : dir
            def filePath = dirPrefix + file.name
            if (file.directory) {
                collectedDirectory.children << collectDirectory(filePath, matchingFiles)
            }
            else {
                def sourceFile = new SourceFile(file)
                if (matches(sourceFile)) {
                    collectedDirectory.children << matchingFiles.size()
                    matchingFiles << new MatchingFile(path: filePath, sourceFile: sourceFile)
                }
            }
        }
        collectedDirectory
    }

    private List<FileResults> analyzeFiles(List<MatchingFile> matchingFiles, RuleSet ruleSet) {
        def fileResults = new FileResults[matchingFiles.size()] as List<FileResults>
        List<Callable<FileResults>> tasks = matchingFiles.collect { matchingFile ->
            return { ->
                new FileResults(matchingFile.path, collectViolations(matchingFile.sourceFile, ruleSet), matchingFile.sourceFile)
            } as Callable<FileResults>
        }
        def onResult = { int index, FileResults results -> fileResults[index] = results }
        def onError = { int index, Throwable t ->
            def filePath = matchingFiles[index].path
            LOG.warn("Error processing file: '" + filePath + "'; " + t)
            if (failOnError) {
                throw new AnalyzerException("Error analyzing source file: $filePath; $t")
            }
        }
        runInOrder(threads, tasks, onResult, onError)
        fileResults
    }

    private DirectoryResults buildDirectoryResults(CollectedDirectory collectedDirectory, List<FileResults> fileResults) {
        def dirResults = new DirectoryResults(collectedDirectory.path)
        collectedDirectory.children.each { child ->
            if (child instanceof CollectedDirectory) {
                def subdirResults = buildDirectoryResults(child, fileResults)
                // If any of the descendent directories have matching files, then include in final results
                if (subdirResults.getTotalNumberOfFiles(true)) {
                    dirResults.addChild(subdirResults)
                }
            }
            else {
                def results = fileResults[(int) child]
                if (results != null) {      // null if analyzing the file failed
                    dirResults.addChild(results)
                }
            }
        }
        dirResults
    }

    private static class CollectedDirectory {
        String path
        List children = []      // CollectedDirectory, or the Integer index of a MatchingFile
    }

    private static class MatchingFile {
        String path
        SourceFile sourceFile
    }

    // The order of files returned by the file system is unspecified, so sort them to keep the results deterministic
    private List<File> listFilesSortedByName(File dir) {
        List<File> files = []
        dir.eachFile { file -> files << file }
        return files.sort { file -> file.name }
    }

    protected boolean matches(SourceCode sourceFile) {
        String path = sourceFile.path
        String pathWithoutBaseDir = PathUtil.removeLeadingSlash(path - baseDirectory)

        boolean matchesIncludes = includesPattern.matches(path) || includesPattern.matches(pathWithoutBaseDir)
        boolean matchesExcludes = excludesPattern.matches(path) || excludesPattern.matches(pathWithoutBaseDir)
        return matchesIncludes && !matchesExcludes
    }

    protected void initializeWildcardPatterns() {
        includesPattern = new WildcardPattern(includes)
        excludesPattern = new WildcardPattern(excludes, false)  // do not match by default
    }
}
