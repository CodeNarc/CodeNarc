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

import org.codenarc.rule.Rule
import org.codenarc.rule.Violation
import org.codenarc.ruleset.RuleSet
import org.codenarc.source.CustomCompilerPhaseSourceDecorator
import org.codenarc.source.SourceCode

import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicInteger

/**
 * Common functionality for SourceAnalyzers.
 */
@SuppressWarnings(['AbstractClassWithoutAbstractMethod', 'Println'])
abstract class AbstractSourceAnalyzer implements SourceAnalyzer {

    // One less than the number of processors (at least 1), like AntFileSetSourceAnalyzer (#231)
    protected static int defaultThreads() {
        Math.max(1, Runtime.runtime.availableProcessors() - 1)
    }

    protected Map<Rule, Long> ruleProcessingTimes = new ConcurrentHashMap<>()

    protected List<Violation> collectViolations(SourceCode sourceCode, RuleSet ruleSet) {
        def allViolations = []
        def suppressionService = sourceCode.suppressionAnalyzer

        def validRules = ruleSet.rules.findAll { !suppressionService.isRuleSuppressed(it) }
        def sourceAfterPhase = [(SourceCode.DEFAULT_COMPILER_PHASE): sourceCode].withDefault { phase ->
            new CustomCompilerPhaseSourceDecorator(sourceCode, phase)
        }

        for (Rule rule: validRules) {
            measureRuleProcessingTime(rule) {
                def sourceAfterRequiredPhase = sourceAfterPhase[rule.compilerPhase]
                def violations = rule.applyTo(sourceAfterRequiredPhase)
                violations.removeAll { suppressionService.isViolationSuppressed(it) }
                allViolations.addAll(violations)
            }
        }

        allViolations.sort { it.lineNumber }
        allViolations
    }

    protected void measureRuleProcessingTime(Rule rule, Closure closure) {
        long startTime = System.nanoTime()
        closure(rule)
        long endTime = System.nanoTime()
        long elapsedMillis = (endTime - startTime) / 1_000_000L
        ruleProcessingTimes.merge(rule, elapsedMillis, Long::sum)    // atomic; files may be analyzed concurrently
    }

    /**
     * Run the tasks, using up to the specified number of threads, and hand each outcome to the callbacks in the
     * order of the tasks, whatever order the tasks finish in. With one thread, or one task, the tasks run one at a
     * time on the calling thread. If a callback throws, the tasks that have not started are not run.
     * @param threads - the maximum number of threads to use
     * @param tasks - the tasks to run
     * @param onResult - called with (index, result) for each task that completes normally
     * @param onError - called with (index, Throwable) for each task that throws
     */
    @SuppressWarnings('CatchThrowable')
    protected <T> void runInOrder(int threads, List<Callable<T>> tasks, Closure onResult, Closure onError) {
        int numThreads = Math.min(threads, tasks.size())
        if (numThreads <= 1) {
            tasks.eachWithIndex { Callable<T> task, int index ->
                T result
                try {
                    result = task.call()
                } catch (Throwable t) {
                    onError(index, t)
                    return
                }
                onResult(index, result)
            }
            return
        }

        ExecutorService executor = Executors.newFixedThreadPool(numThreads, new AnalyzerThreadFactory())
        try {
            // Not executor.submit(task): a Closure is both a Runnable and a Callable, and Groovy 4 dispatches it to
            // submit(Runnable), whose Future returns null. The FutureTask(Callable) constructor is unambiguous.
            List<Future<T>> futures = tasks.collect { task ->
                def future = new FutureTask<T>(task)
                executor.execute(future)
                future
            }
            futures.eachWithIndex { Future<T> future, int index ->
                T result
                try {
                    result = future.get()
                } catch (ExecutionException e) {
                    onError(index, e.cause)
                    return
                }
                onResult(index, result)
            }
        } finally {
            executor.shutdownNow()
        }
    }

    private static class AnalyzerThreadFactory implements ThreadFactory {
        private static final AtomicInteger POOL_NUMBER = new AtomicInteger()
        private final int poolNumber = POOL_NUMBER.incrementAndGet()
        private final AtomicInteger threadNumber = new AtomicInteger()

        @Override
        Thread newThread(Runnable runnable) {
            def thread = new Thread(runnable, "CodeNarc-analyzer-$poolNumber-${threadNumber.incrementAndGet()}")
            thread.daemon = true
            return thread
        }
    }

    protected void printRuleProcessingTimes() {
        println 'Rule Processing Times (ms):'
        List<Rule> rules = new ArrayList<>(ruleProcessingTimes.keySet())
        Collections.sort(rules) { r1, r2 -> (ruleProcessingTimes[r2] <=> ruleProcessingTimes[r1]) }
        rules.each { rule ->
            println '  * ' + rule.name + ': ' + ruleProcessingTimes[rule]
        }
    }

}
