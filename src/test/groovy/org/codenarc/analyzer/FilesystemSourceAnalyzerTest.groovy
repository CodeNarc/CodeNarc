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
package org.codenarc.analyzer

import static org.codenarc.test.TestUtil.assertEqualSets
import static org.codenarc.test.TestUtil.shouldFail
import static org.codenarc.test.TestUtil.shouldFailWithMessageContaining
import static org.junit.jupiter.api.Assumptions.assumeTrue

import org.codenarc.results.DirectoryResults
import org.codenarc.results.FileResults
import org.codenarc.results.Results
import org.codenarc.rule.FakeCountRule
import org.codenarc.rule.FakePathRule
import org.codenarc.rule.StubRule
import org.codenarc.ruleset.ListRuleSet
import org.codenarc.source.SourceCode
import org.codenarc.source.SourceString
import org.codenarc.test.AbstractTestCase
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

import java.nio.file.Files

/**
 * Tests for FilesystemSourceAnalyzer.
 *
 * @author Chris Mair
 * @author Steven Hartland
 */
class FilesystemSourceAnalyzerTest extends AbstractTestCase {

    private static final BASE_DIR = 'src/test/resources/sourcewithdirs'

    private analyzer = new FilesystemSourceAnalyzer()
    private testCountRule = new FakeCountRule()
    private ruleSet = new ListRuleSet([new FakePathRule(), testCountRule])

    @Test
    void test_analyze_NullRuleSet() {
        analyzer.baseDirectory = BASE_DIR
        shouldFailWithMessageContaining('ruleSet') { analyzer.analyze(null) }
    }

    @Test
    void test_analyze_BaseDirectoryNull() {
        shouldFailWithMessageContaining('baseDirectory') { analyzer.analyze(ruleSet) }
    }

    @Test
    void test_analyze_BaseDirectoryEmpty() {
        analyzer.baseDirectory = ''
        shouldFailWithMessageContaining('baseDirectory') { analyzer.analyze(ruleSet) }
    }

    @Test
    void test_analyze_FilesOnly() {
        final DIR = 'src/test/resources/source'
        analyzer.baseDirectory = DIR
        ruleSet = new ListRuleSet([new FakePathRule()])     // override
        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def paths = resultsPaths(results)
        log("paths=$paths")
        assertEqualSets(paths, ['SourceFile1.groovy', 'SourceFile2.groovy'])

        def fullPaths = results.violations*.message
        assertEqualSets(fullPaths, [
                'src/test/resources/source/SourceFile1.groovy',
                'src/test/resources/source/SourceFile2.groovy'
        ])
        assert results.getNumberOfFilesWithViolations(3) == 2
        assert results.totalNumberOfFiles == 2
    }

    @Test
    void test_analyze() {
        analyzer.baseDirectory = BASE_DIR
        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def fullPaths = results.violations*.message
        assertEqualSets(fullPaths, [
                'src/test/resources/sourcewithdirs/SourceFile1.groovy',
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File1.groovy',
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File2.groovy',
                'src/test/resources/sourcewithdirs/subdir2/subdir2a/Subdir2aFile1.groovy',
                'src/test/resources/sourcewithdirs/subdir2/Subdir2File1.groovy'
        ])
        assert testCountRule.count == 5
        assert results.getNumberOfFilesWithViolations(3) == 5
        assert results.totalNumberOfFiles == 5

        // Verify that the directory structure is properly reflected within the results
        assert childResultsClasses(results) == [DirectoryResults]
        def top = results.children[0]
        assertEqualSets(childResultsClasses(top), [FileResults, DirectoryResults, DirectoryResults])
    }

    @Test
    void test_analyze_ResultsAreSortedByName(@TempDir File tempDir) {
        ['c/Z.groovy', 'c/A.groovy', 'D.groovy', 'a/M.groovy', 'B.groovy', 'E.groovy', 'A.groovy'].each { path ->
            def file = new File(tempDir, path)
            file.parentFile.mkdirs()
            file.text = 'def x'
        }
        analyzer.baseDirectory = tempDir.path
        def results = analyzer.analyze(ruleSet)
        assert resultsPaths(results) ==
            ['A.groovy', 'B.groovy', 'D.groovy', 'E.groovy', 'a', 'a/M.groovy', 'c', 'c/A.groovy', 'c/Z.groovy']
    }

    @Test
    void test_analyze_NoViolations() {
        analyzer.baseDirectory = BASE_DIR
        ruleSet = new ListRuleSet([testCountRule])
        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def paths = resultsPaths(results)
        assertEqualSets(paths, ['SourceFile1.groovy', 'subdir1', 'subdir1/Subdir1File2.groovy', 'subdir1/Subdir1File1.groovy', 'subdir2', 'subdir2/subdir2a', 'subdir2/subdir2a/Subdir2aFile1.groovy', 'subdir2/Subdir2File1.groovy'])

        assert testCountRule.count == 5
        assert results.getNumberOfFilesWithViolations(3) == 0
        assert results.totalNumberOfFiles == 5
    }

    @Test
    void test_analyze_RuleThrowsNullPointerException() {
        def rule = new StubRule(applyToClosure:{ sourceCode, violations -> throw new NullPointerException() })
        ruleSet = new ListRuleSet([rule])

        analyzer.baseDirectory = BASE_DIR
        def results = analyzer.analyze(ruleSet)
        assert results.totalNumberOfFiles == 0
    }

    @Test
    void test_analyze_IncludesAndExcludes() {
        analyzer.baseDirectory = BASE_DIR
        analyzer.includes = '**ubdir*.groovy'
        analyzer.excludes = '**/*File2*'

        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def fullPaths = results.violations*.message
        assertEqualSets(fullPaths, [
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File1.groovy',
                'src/test/resources/sourcewithdirs/subdir2/subdir2a/Subdir2aFile1.groovy',
                'src/test/resources/sourcewithdirs/subdir2/Subdir2File1.groovy'
        ])

        assert testCountRule.count == 3
        assert results.getNumberOfFilesWithViolations(3) == 3
        assert results.totalNumberOfFiles == 3
    }

    @Test
    void test_analyze_IncludesAndExcludes_Lists() {
        analyzer.baseDirectory = BASE_DIR
        analyzer.includes = '**/Subdir1File1.groovy,**/Subdir2a*1.groovy,**/Sub?ir2File1.groovy'
        analyzer.excludes = '**/Subdir2aFile1.groovy,**/DoesNotExist.*'

        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def fullPaths = results.violations*.message
        assert fullPaths.containsAll([
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File1.groovy',
                'src/test/resources/sourcewithdirs/subdir2/Subdir2File1.groovy'
        ])
        assert fullPaths.size() == 2

        assert testCountRule.count == 2
        assert results.getNumberOfFilesWithViolations(3) == 2
        assert results.totalNumberOfFiles == 2
    }

    @Test
    void test_analyze_IncludesExactRelative() {
        analyzer.baseDirectory = BASE_DIR
        analyzer.includes = 'subdir2/*.groovy'

        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def fullPaths = results.violations*.message
        assert fullPaths.containsAll([
                'src/test/resources/sourcewithdirs/subdir2/Subdir2File1.groovy'
        ])
        assert fullPaths.size() == 1

        assert testCountRule.count == 1
        assert results.getNumberOfFilesWithViolations(1) == 1
        assert results.totalNumberOfFiles == 1
    }

    @Test
    void test_analyze_ExcludesBaseRelative() {
        analyzer.baseDirectory = BASE_DIR
        analyzer.includes = '**/*.groovy'
        analyzer.excludes = '**/subdir2/**'

        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def fullPaths = results.violations*.message
        assert fullPaths.containsAll([
                'src/test/resources/sourcewithdirs/SourceFile1.groovy',
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File1.groovy',
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File2.groovy'
        ])
        assert fullPaths.size() == 3

        assert testCountRule.count == 3
        assert results.getNumberOfFilesWithViolations(1) == 3
        assert results.totalNumberOfFiles == 3
    }

    @Test
    void test_analyze_ExcludesBaseRelativeWindows() {
        analyzer.baseDirectory = BASE_DIR.replace('/', '\\')
        analyzer.includes = '**/*.groovy'
        analyzer.excludes = '**/subdir2/**'

        def results = analyzer.analyze(ruleSet)
        log("results=$results")

        def fullPaths = results.violations*.message
        assert fullPaths.containsAll([
                'src/test/resources/sourcewithdirs/SourceFile1.groovy',
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File1.groovy',
                'src/test/resources/sourcewithdirs/subdir1/Subdir1File2.groovy'
        ])
        assert fullPaths.size() == 3

        assert testCountRule.count == 3
        assert results.getNumberOfFilesWithViolations(1) == 3
        assert results.totalNumberOfFiles == 3
    }

    @Test
    void test_analyze_failOnError_True_RuleThrowsException() {
        def rule = new StubRule(applyToClosure:{ sourceCode, violations -> throw new Exception() })
        ruleSet = new ListRuleSet([rule])

        analyzer.failOnError = true
        analyzer.baseDirectory = BASE_DIR
        shouldFail(AnalyzerException) { analyzer.analyze(ruleSet) }
    }

    @Test
    void test_threads_DefaultsToOneLessThanTheNumberOfAvailableProcessors() {
        assert analyzer.threads == Math.max(1, Runtime.runtime.availableProcessors() - 1)
    }

    @Test
    void test_analyze_ResultsAreTheSameWithAnyNumberOfThreads(@TempDir File tempDir) {
        List<String> paths = ['Top.groovy', 'notes.txt', 'onlytext/readme.txt']
        ('a'..'e').each { dir ->
            (1..8).each { n -> paths << "$dir/File${n}.groovy".toString() << "$dir/sub/Nested${n}.groovy".toString() }
        }
        createFiles(tempDir, paths)
        new File(tempDir, 'empty').mkdirs()
        analyzer.baseDirectory = tempDir.path

        def expected = analyzeWithThreads(1)
        assert expected.paths.size() == 1 + 5 + 5 + 80     // Top.groovy, 5 dirs, 5 subdirs, 80 files
        assert !expected.paths.contains('empty') && !expected.paths.contains('onlytext')
        assert expected.violations.size() == 81

        [2, 4, 16].each { threads ->
            assert analyzeWithThreads(threads) == expected
        }
    }

    @Test
    void test_analyze_OneThread_AnalyzesOnTheCallingThread() {
        Set<String> threadNames = Collections.synchronizedSet([] as Set)
        ruleSet = new ListRuleSet([new StubRule(applyToClosure: { sourceCode, violations -> threadNames << Thread.currentThread().name })])
        analyzer.baseDirectory = BASE_DIR
        analyzer.threads = 1

        analyzer.analyze(ruleSet)
        assert threadNames == [Thread.currentThread().name] as Set
    }

    @Test
    void test_analyze_MultipleThreads_AnalyzesOnPoolThreads() {
        Set<String> threadNames = Collections.synchronizedSet([] as Set)
        ruleSet = new ListRuleSet([new StubRule(applyToClosure: { sourceCode, violations -> threadNames << Thread.currentThread().name })])
        analyzer.baseDirectory = BASE_DIR
        analyzer.threads = 4

        analyzer.analyze(ruleSet)
        assert threadNames && threadNames.every { name -> name.startsWith('CodeNarc-analyzer-') }
        assertNoAnalyzerThreadsRemain()
    }

    @Test
    void test_analyze_MultipleThreads_RuleThrowsForOneFile_OnlyThatFileIsSkipped(@TempDir File tempDir) {
        createFiles(tempDir, ['A.groovy', 'B.groovy', 'Bad.groovy', 'sub/C.groovy', 'sub/D.groovy', 'other/Bad.groovy'])
        ruleSet = new ListRuleSet([new StubRule(applyToClosure: { sourceCode, violations ->
            if (sourceCode.name == 'Bad.groovy') {
                throw new IllegalStateException('bad file')
            }
        })])
        analyzer.baseDirectory = tempDir.path
        analyzer.threads = 4

        def results = analyzer.analyze(ruleSet)
        assert resultsPaths(results) == ['A.groovy', 'B.groovy', 'sub', 'sub/C.groovy', 'sub/D.groovy']
        assertNoAnalyzerThreadsRemain()
    }

    @Test
    void test_analyze_MultipleThreads_failOnError_ReportsTheFirstFailingFileInOrder(@TempDir File tempDir) {
        createFiles(tempDir, (1..20).collect { n -> "File${String.format('%02d', n)}.groovy".toString() })
        ruleSet = new ListRuleSet([new StubRule(applyToClosure: { sourceCode, violations ->
            if (sourceCode.name == 'File05.groovy') {
                sleep(200)      // File15.groovy fails first
                throw new IllegalStateException('first')
            }
            if (sourceCode.name == 'File15.groovy') {
                throw new IllegalStateException('second')
            }
        })])
        analyzer.baseDirectory = tempDir.path
        analyzer.threads = 8
        analyzer.failOnError = true

        def message = shouldFail(AnalyzerException) { analyzer.analyze(ruleSet) }
        assert message.contains('File05.groovy') && message.contains('first')
        assertNoAnalyzerThreadsRemain()
    }

    @Test
    void test_analyze_BrokenSymbolicLink_NotMatchingIncludes_IsIgnored(@TempDir File tempDir) {
        createFiles(tempDir, ['A.groovy', 'sub/B.groovy'])
        createBrokenSymbolicLink(tempDir, 'bin/python3.12')
        analyzer.baseDirectory = tempDir.path
        analyzer.failOnError = true

        def results = analyzer.analyze(ruleSet)
        assert resultsPaths(results) == ['A.groovy', 'sub', 'sub/B.groovy']
    }

    @Test
    void test_analyze_BrokenSymbolicLink_MatchingIncludes_OnlyThatFileIsSkipped(@TempDir File tempDir) {
        createFiles(tempDir, ['A.groovy', 'sub/B.groovy'])
        createBrokenSymbolicLink(tempDir, 'Broken.groovy')
        analyzer.baseDirectory = tempDir.path

        def results = analyzer.analyze(ruleSet)
        assert resultsPaths(results) == ['A.groovy', 'sub', 'sub/B.groovy']
    }

    @Test
    void test_analyze_BrokenSymbolicLink_MatchingIncludes_failOnError_ThrowsException(@TempDir File tempDir) {
        createFiles(tempDir, ['A.groovy'])
        createBrokenSymbolicLink(tempDir, 'Broken.groovy')
        analyzer.baseDirectory = tempDir.path
        analyzer.failOnError = true

        def message = shouldFail(AnalyzerException) { analyzer.analyze(ruleSet) }
        assert message.contains('Broken.groovy')
    }

    @Test
    void test_getSourceDirectories_ReturnsListWithBaseDirectory() {
        analyzer.baseDirectory = BASE_DIR
        assert analyzer.sourceDirectories == [BASE_DIR]
    }

    @Test
    void test_matches() {
        def source = new SourceString('def x', 'dir/file.txt')
        assertMatches(source, null, null, true)
        assertMatches(source, '', null, true)
        assertMatches(source, '**/file.txt', null, true)
        assertMatches(source, '**/file.txt', 'other', true)
        assertMatches(source, null, 'other', true)

        assertMatches(source, '**/file.txt', '**/file.txt', false)
        assertMatches(source, null, '**/file.txt', false)
        assertMatches(source, '**/OTHER.*', '', false)
    }

    private void assertMatches(SourceCode source, String includes, String excludes, boolean shouldMatch) {
        analyzer.includes = includes
        analyzer.excludes = excludes
        analyzer.initializeWildcardPatterns()
        assert analyzer.matches(source) == shouldMatch
    }

    private List resultsPaths(Results results, List paths=[]) {
        if (results.path) {
            paths << results.path
        }
        if (results instanceof FileResults) {
            assert results.sourceCode
        }
        results.children.each { child -> resultsPaths(child, paths) }
        log("resultsPaths=$paths")
        paths
    }

    private List childResultsClasses(Results results) {
        results.children*.getClass()
    }

    private Map analyzeWithThreads(int threads) {
        analyzer.threads = threads
        def results = analyzer.analyze(new ListRuleSet([new FakePathRule()]))
        [paths: resultsPaths(results), violations: results.violations*.message]
    }

    private static void createFiles(File baseDir, List<String> paths) {
        paths.each { path ->
            def file = new File(baseDir, path)
            file.parentFile.mkdirs()
            file.text = 'def x'
        }
    }

    private static void createBrokenSymbolicLink(File baseDir, String path) {
        def link = new File(baseDir, path)
        link.parentFile.mkdirs()
        try {
            Files.createSymbolicLink(link.toPath(), new File(baseDir, 'DoesNotExist').toPath())
        }
        catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "Symbolic links are not supported: $e")     // e.g. Windows without the required privilege
        }
    }

    // The pool's threads end asynchronously after shutdown, so allow them a moment
    private static void assertNoAnalyzerThreadsRemain() {
        long deadline = System.currentTimeMillis() + 5000
        while (analyzerThreads() && System.currentTimeMillis() < deadline) {
            sleep(10)
        }
        assert analyzerThreads() == []
    }

    private static List<Thread> analyzerThreads() {
        Thread.allStackTraces.keySet().findAll { thread -> thread.name.startsWith('CodeNarc-analyzer-') && thread.alive } as List
    }
}
