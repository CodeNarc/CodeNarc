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

import org.codehaus.groovy.ast.ClassNode
import org.codehaus.groovy.ast.expr.ArrayExpression
import org.codehaus.groovy.ast.expr.BinaryExpression
import org.codehaus.groovy.ast.expr.CastExpression
import org.codehaus.groovy.ast.expr.ClassExpression
import org.codehaus.groovy.ast.expr.ConstantExpression
import org.codehaus.groovy.ast.expr.ConstructorCallExpression
import org.codehaus.groovy.ast.expr.Expression
import org.codehaus.groovy.ast.expr.GStringExpression
import org.codehaus.groovy.ast.expr.MethodCallExpression
import org.codehaus.groovy.ast.expr.PropertyExpression
import org.codehaus.groovy.ast.expr.VariableExpression
import org.codehaus.groovy.ast.stmt.ExpressionStatement
import org.codenarc.util.AstUtil

/**
 * Comparing two <code>Set</code> coercions - <code>result as Set == expected as Set</code> - is the plain Groovy way
 * to compare two collections order-independently, but the coercion on both sides is noise. Spock's collection conditions
 * (<code>=~</code> and <code>==~</code>, Spock 2.1+) state the order-independent comparison directly, with less syntax.
 *
 * The rule only reports the syntactic conversion forms - <code>as Set</code>, <code>(Set)</code>, <code>toSet()</code> and
 * <code>new HashSet(...)</code> - where the intent to compare order-independently is positively visible in the source.
 * By default one conversion on either side of the <code>==</code> is enough (see <code>checkOneSidedConversion</code>).
 * <code>=~</code> converts both sides to a <code>Set</code>, so a one-sided conversion changes the meaning when the
 * other side is not a <code>Set</code>: <code>[1, 2] as Set == [1, 2]</code> is always false, while
 * <code>[1, 2] =~ [1, 2]</code> holds.
 * A comparison of two values that are simply named like sets is never reported, because without a classpath there is no
 * way to tell a genuine <code>Set</code> from any other value.
 *
 * Spock only compares as sets when both operands are <code>Iterable</code> (Spock 2.4+: or arrays); otherwise
 * <code>=~</code> is a regular expression find. Operands that are visibly not <code>Iterable</code> - literals,
 * <code>null</code>, arrays and streams - are therefore not reported.
 *
 * @author Leonard Bruenings
 */
class SpockUseCollectionConditionRule extends AbstractSpockRule {

    String name = 'SpockUseCollectionCondition'
    int priority = 3

    /**
     * If <code>true</code> (the default), a comparison with a <code>Set</code> conversion on only one side is also
     * reported, e.g. <code>actual == expected as Set</code>. If <code>false</code>, both sides must be converted.
     */
    boolean checkOneSidedConversion = true

    Class astVisitorClass = SpockUseCollectionConditionAstVisitor
}

class SpockUseCollectionConditionAstVisitor extends AbstractSpockAstVisitor<SpockUseCollectionConditionRule> {

    private static final String MESSAGE =
        "Use Spock's collection condition 'x =~ y' instead of comparing Set coercions"

    private static final List<String> SET_TYPE_NAMES = ['Set', 'HashSet', 'LinkedHashSet', 'TreeSet', 'SortedSet']
    // A one-argument TreeSet constructor may take a Comparator rather than a collection
    private static final List<String> CONSTRUCTED_SET_TYPE_NAMES = ['HashSet', 'LinkedHashSet']
    private static final List<String> STREAM_METHOD_NAMES = ['stream', 'parallelStream']
    private static final String STREAM_NAME_SUFFIX = 'stream'
    private static final String TO_SET_METHOD_NAME = 'toSet'

    @Override
    void visitExpressionStatement(ExpressionStatement statement) {
        // Updates the current label - the label may be attached to this very statement - and traverses
        super.visitExpressionStatement(statement)
        if (!inImplicitAssertionContext) {
            return
        }
        if (isSetCoercionComparison(statement.expression)) {
            addViolation(statement, MESSAGE)
        }
    }

    private boolean isSetCoercionComparison(Expression expression) {
        if (!SpockUtil.isEqualityExpression(expression)) {
            return false
        }
        Expression left = (expression as BinaryExpression).leftExpression
        Expression right = (expression as BinaryExpression).rightExpression
        if (isVisiblyNotIterable(operandSource(left)) || isVisiblyNotIterable(operandSource(right))) {
            // '=~' would not compare as sets
            return false
        }
        rule.checkOneSidedConversion ?
            isSetConversion(left) || isSetConversion(right) :
            isSetConversion(left) && isSetConversion(right)
    }

    /**
     * @param expression - the operand to inspect
     * @return true if the expression syntactically converts something into a Set: <code>x as Set</code>,
     *         <code>(Set) x</code>, <code>x.toSet()</code> or <code>new HashSet(x)</code>
     */
    private static boolean isSetConversion(Expression expression) {
        isSetCoercion(expression) || isSetConstruction(expression) || isToSetCall(expression)
    }

    /**
     * @return the value that '=~' would compare in place of the operand: the converted value of a Set conversion,
     *         otherwise the operand itself
     */
    private static Expression operandSource(Expression expression) {
        if (isSetCoercion(expression)) {
            return (expression as CastExpression).expression
        }
        if (isSetConstruction(expression)) {
            return AstUtil.getMethodArguments(expression)[0]
        }
        if (isToSetCall(expression)) {
            return (expression as MethodCallExpression).objectExpression
        }
        expression
    }

    /**
     * @return true for a value that is visibly not an Iterable, so that '=~' would not compare it as a set:
     *         a literal (including <code>null</code> and numbers), a GString, an array or a Stream
     */
    private static boolean isVisiblyNotIterable(Expression expression) {
        expression instanceof ConstantExpression ||
            expression instanceof GStringExpression ||
            expression instanceof ArrayExpression ||
            (expression instanceof CastExpression && expression.type.isArray()) ||
            isStream(expression)
    }

    private static boolean isStream(Expression expression) {
        // A Stream anywhere in a call chain: 'list.stream().filter { ... }.toSet()', 'IntStream.range(0, 3).toSet()'
        Expression current = expression
        while (current instanceof MethodCallExpression) {
            if (current.methodAsString in STREAM_METHOD_NAMES) {
                return true
            }
            current = current.objectExpression
        }
        isNamedLikeStream(current)
    }

    private static boolean isNamedLikeStream(Expression expression) {
        // A variable, property or class such as 'stream', 'IntStream' or 'java.util.stream.Stream'
        (expression instanceof VariableExpression || expression instanceof PropertyExpression ||
            expression instanceof ClassExpression) && expression.text.toLowerCase().endsWith(STREAM_NAME_SUFFIX)
    }

    private static boolean isSetCoercion(Expression expression) {
        // Both 'x as Set' and '(Set) x' - Groovy converts a collection when casting it to a Set
        expression instanceof CastExpression && isSetType(expression.type)
    }

    private static boolean isSetConstruction(Expression expression) {
        // 'new HashSet()' creates an empty Set, it does not convert anything
        expression instanceof ConstructorCallExpression &&
            expression.type?.nameWithoutPackage in CONSTRUCTED_SET_TYPE_NAMES &&
            AstUtil.getMethodArguments(expression).size() == 1
    }

    private static boolean isToSetCall(Expression expression) {
        AstUtil.isMethodCall(expression, TO_SET_METHOD_NAME, 0)
    }

    private static boolean isSetType(ClassNode type) {
        type != null && type.nameWithoutPackage in SET_TYPE_NAMES
    }
}
