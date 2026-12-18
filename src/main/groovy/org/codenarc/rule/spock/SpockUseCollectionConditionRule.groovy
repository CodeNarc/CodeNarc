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
import org.codehaus.groovy.ast.expr.BinaryExpression
import org.codehaus.groovy.ast.expr.CastExpression
import org.codehaus.groovy.ast.expr.ConstructorCallExpression
import org.codehaus.groovy.ast.expr.Expression
import org.codehaus.groovy.ast.stmt.ExpressionStatement
import org.codenarc.util.AstUtil

/**
 * Comparing two <code>Set</code> coercions - <code>result as Set == expected as Set</code> - is the plain Groovy way
 * to compare two collections order-independently, but the coercion on both sides is noise. Spock's collection conditions
 * (<code>=~</code> and <code>==~</code>, Spock 2.1+) state the order-independent comparison directly, with less syntax.
 *
 * The rule only reports the syntactic conversion forms - <code>as Set</code>, <code>(Set)</code>, <code>toSet()</code> and
 * <code>new HashSet(...)</code> - where the intent to compare order-independently is positively visible in the source.
 * One conversion on either side of the <code>==</code> is enough: <code>=~</code> converts both sides to a
 * <code>Set</code> before comparing them, so it is the same check.
 * A comparison of two values that are simply named like sets is never reported, because without a classpath there is no
 * way to tell a genuine <code>Set</code> from any other value.
 *
 * @author Leonard Bruenings
 */
class SpockUseCollectionConditionRule extends AbstractSpockRule {

    String name = 'SpockUseCollectionCondition'
    int priority = 3
    Class astVisitorClass = SpockUseCollectionConditionAstVisitor
}

class SpockUseCollectionConditionAstVisitor extends AbstractSpockAstVisitor<SpockUseCollectionConditionRule> {

    private static final String MESSAGE =
        "Use Spock's collection condition 'x =~ y' instead of comparing Set coercions"

    private static final List<String> SET_TYPE_NAMES = ['Set', 'HashSet', 'LinkedHashSet', 'TreeSet', 'SortedSet']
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

    private static boolean isSetCoercionComparison(Expression expression) {
        // One visible Set conversion is enough: '=~' converts both sides to a Set itself
        SpockUtil.isEqualityExpression(expression) &&
            (isSetConversion((expression as BinaryExpression).leftExpression) ||
             isSetConversion((expression as BinaryExpression).rightExpression))
    }

    /**
     * @param expression - the operand to inspect
     * @return true if the expression syntactically converts something into a Set: <code>x as Set</code>,
     *         <code>(Set) x</code>, <code>x.toSet()</code> or <code>new HashSet(x)</code>
     */
    private static boolean isSetConversion(Expression expression) {
        isSetCoercion(expression) || isSetConstruction(expression) || isToSetCall(expression)
    }

    private static boolean isSetCoercion(Expression expression) {
        // Both 'x as Set' and '(Set) x' - Groovy converts a collection when casting it to a Set
        expression instanceof CastExpression && isSetType(expression.type)
    }

    private static boolean isSetConstruction(Expression expression) {
        // 'new HashSet()' creates an empty Set, it does not convert anything
        expression instanceof ConstructorCallExpression && isSetType(expression.type) &&
            AstUtil.getMethodArguments(expression).size() == 1
    }

    private static boolean isToSetCall(Expression expression) {
        AstUtil.isMethodCall(expression, TO_SET_METHOD_NAME, 0)
    }

    private static boolean isSetType(ClassNode type) {
        type != null && type.nameWithoutPackage in SET_TYPE_NAMES
    }
}
