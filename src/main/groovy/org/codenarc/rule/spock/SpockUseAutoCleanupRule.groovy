/*
 * Copyright 2026 the original author or authors.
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
package org.codenarc.rule.spock

import org.codehaus.groovy.ast.CodeVisitorSupport
import org.codehaus.groovy.ast.FieldNode
import org.codehaus.groovy.ast.MethodNode
import org.codehaus.groovy.ast.PropertyNode
import org.codehaus.groovy.ast.expr.BinaryExpression
import org.codehaus.groovy.ast.expr.Expression
import org.codehaus.groovy.ast.expr.MethodCallExpression
import org.codehaus.groovy.ast.expr.PropertyExpression
import org.codehaus.groovy.ast.expr.TupleExpression
import org.codehaus.groovy.ast.expr.VariableExpression
import org.codehaus.groovy.ast.stmt.BlockStatement
import org.codehaus.groovy.ast.stmt.ExpressionStatement
import org.codehaus.groovy.ast.stmt.Statement
import org.codehaus.groovy.syntax.Types
import org.codenarc.util.AstUtil

/**
 * A cleanup method that closes a resource held in a field can be replaced by Spock's
 * <code>@AutoCleanup</code> annotation on that field. The annotation is null-safe, it closes
 * the resource even when an earlier statement of the cleanup method fails, and it is declared right
 * next to the resource.
 *
 * Because moving a close call out of a cleanup method changes the order in which the remaining
 * teardown runs, the rule only reports when the whole class' cleanup method contains a single
 * close-like call, unless <code>checkMultipleStatements</code> is enabled.
 *
 * The rule is a heuristic: it recognizes a resource only by the name of the method being called. It
 * reports only on positively identified evidence - the receiver must be a field of the same class that is
 * initialized at its declaration, is not already annotated with <code>@AutoCleanup</code>, is not
 * reassigned by the cleanup method, and whose <code>@Shared</code>-ness matches the cleanup method.
 * Anything it cannot see - a field inherited from a specification in another file, a local variable, a
 * call with arguments - is left alone.
 *
 * @author Leonard Bruenings
 */
class SpockUseAutoCleanupRule extends AbstractSpockRule {

    String name = 'SpockUseAutoCleanup'
    int priority = 3
    Class astVisitorClass = SpockUseAutoCleanupAstVisitor

    /**
     * The (comma-separated) names of the no-argument methods that are considered to close a resource.
     * Setting this property replaces the default list rather than adding to it, so a team adding its own
     * names must repeat the default names it still wants reported.
     */
    String closeMethodNames = 'close,stop,shutdown,shutdownNow,dispose,destroy,disconnect,release,quit,terminate,delete,deleteDir'

    /**
     * Set to true to also report when the cleanup method contains more than one close-like call,
     * accepting that <code>@AutoCleanup</code> cleans up in reverse field declaration order.
     */
    boolean checkMultipleStatements = false
}

class SpockUseAutoCleanupAstVisitor extends AbstractSpockAstVisitor<SpockUseAutoCleanupRule> {

    private static final List<String> CLEANUP_METHOD_NAMES = ['cleanup', 'cleanupSpec']

    @Override
    protected void visitMethodEx(MethodNode node) {
        super.visitMethodEx(node)
        // Fixture methods carry no Spock block labels, so isSpockFeatureMethod() is false for them
        if (SpockUtil.isFixtureMethod(node) && node.name in CLEANUP_METHOD_NAMES && node.code instanceof BlockStatement) {
            checkCleanupMethod(node, node.code as BlockStatement)
        }
    }

    private void checkCleanupMethod(MethodNode node, BlockStatement body) {
        Set<String> closeMethods = parseCloseMethodNames(rule.closeMethodNames)
        // Counted across the whole method body and whatever the receiver or arguments, so that a close call
        // that is never reported itself still suppresses the single-statement case: its relative order
        // matters just as much
        int closeCallCount = countCloseLikeCalls(body, closeMethods)
        if (closeCallCount == 0 || (closeCallCount > 1 && !rule.checkMultipleStatements)) {
            return
        }
        Set<String> assignedNames = collectAssignedNames(body)
        body.statements.each { Statement statement ->
            MethodCallExpression call = asCloseLikeCall(statement, closeMethods)
            if (call == null) {
                return
            }
            String receiverName = (call.objectExpression as VariableExpression).name
            // An assigned name is either a local variable, or a field that no longer holds the closed
            // resource when @AutoCleanup runs
            if (!(receiverName in assignedNames) && isCandidateField(node.declaringClass.getDeclaredField(receiverName), node)) {
                addViolation(call, buildMessage(call, receiverName))
            }
        }
    }

    private static boolean isCandidateField(FieldNode field, MethodNode cleanupMethod) {
        // A static field is not part of Spock's specification model, so @AutoCleanup does not apply
        if (field == null || field.static || !isInitializedAtDeclaration(field)) {
            return false
        }
        boolean sharedExpected = cleanupMethod.name == 'cleanupSpec'
        !hasAnnotation(field, 'AutoCleanup') && hasAnnotation(field, 'Shared') == sharedExpected
    }

    private static String buildMessage(MethodCallExpression call, String receiverName) {
        String methodName = SpockUtil.getMethodName(call)
        String annotation = methodName == 'close' ? '@AutoCleanup' : "@AutoCleanup(\"${methodName}\")"
        String callText = "${receiverName}${call.safe ? '?.' : '.'}${methodName}()"
        "'${callText}' can be replaced by ${annotation} on the declaration of field '${receiverName}'"
    }

    /**
     * @return true if the initializer positively identifies a resource. An explicit
     *         <code>= null</code> is treated like a missing initializer: the real value is assigned
     *         somewhere else, so the declaration alone does not establish the equivalence.
     */
    private static boolean isInitializedAtDeclaration(FieldNode field) {
        field.initialExpression != null && !AstUtil.isNull(field.initialExpression)
    }

    /**
     * The annotations of a Groovy property are looked up on the property as well as on its backing field.
     */
    private static boolean hasAnnotation(FieldNode field, String simpleName) {
        PropertyNode property = field.owner.properties.find { PropertyNode candidate -> candidate.name == field.name }
        SpockUtil.hasAnnotation(field, simpleName) || SpockUtil.hasAnnotation(property, simpleName)
    }

    /**
     * @return the close-like call, or null if the statement is not a no-argument call of one of the
     *         close method names on a plain variable
     */
    private static MethodCallExpression asCloseLikeCall(Statement statement, Set<String> closeMethods) {
        Expression expression = statement instanceof ExpressionStatement ? (statement as ExpressionStatement).expression : null
        if (!(expression instanceof MethodCallExpression)) {
            return null
        }
        MethodCallExpression call = expression as MethodCallExpression
        boolean closeLike = !call.spreadSafe &&
            call.objectExpression instanceof VariableExpression &&
            SpockUtil.getMethodName(call) in closeMethods &&
            // @AutoCleanup can only call a no-argument method
            AstUtil.getMethodArguments(call).empty
        closeLike ? call : null
    }

    private static Set<String> parseCloseMethodNames(String names) {
        names ? names.tokenize(',')*.trim().findAll { String name -> name } as Set : [] as Set
    }

    private static int countCloseLikeCalls(BlockStatement body, Set<String> closeMethods) {
        CloseLikeCallCounter counter = new CloseLikeCallCounter(closeMethods)
        body.visit(counter)
        counter.count
    }

    private static Set<String> collectAssignedNames(BlockStatement body) {
        AssignedNameCollector collector = new AssignedNameCollector()
        body.visit(collector)
        collector.names
    }

    private static class CloseLikeCallCounter extends CodeVisitorSupport {

        private final Set<String> closeMethodNames
        int count = 0

        CloseLikeCallCounter(Set<String> closeMethodNames) {
            this.closeMethodNames = closeMethodNames
        }

        @Override
        void visitMethodCallExpression(MethodCallExpression call) {
            if (SpockUtil.getMethodName(call) in closeMethodNames) {
                count++
            }
            super.visitMethodCallExpression(call)
        }
    }

    /**
     * Collects the names of the local variables that are declared, and of the variables and fields that
     * are assigned. A declaration is a BinaryExpression as well, so both end up in visitBinaryExpression().
     */
    private static class AssignedNameCollector extends CodeVisitorSupport {

        final Set<String> names = [] as Set

        @Override
        void visitBinaryExpression(BinaryExpression expression) {
            if (expression.operation.type == Types.ASSIGN) {
                addNames(expression.leftExpression)
            }
            super.visitBinaryExpression(expression)
        }

        private void addNames(Expression target) {
            if (target instanceof TupleExpression) {
                (target as TupleExpression).expressions.each { Expression element -> addNames(element) }
            } else if (target instanceof VariableExpression) {
                names.add((target as VariableExpression).name)
            } else if (target instanceof PropertyExpression && AstUtil.isThisReference((target as PropertyExpression).objectExpression)) {
                names.add((target as PropertyExpression).propertyAsString)
            }
        }
    }
}
