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

import org.codehaus.groovy.ast.ASTNode
import org.codehaus.groovy.ast.ClassNode
import org.codehaus.groovy.ast.FieldNode
import org.codehaus.groovy.ast.expr.ClassExpression
import org.codehaus.groovy.ast.expr.ClosureExpression
import org.codehaus.groovy.ast.expr.ConstantExpression
import org.codehaus.groovy.ast.expr.DeclarationExpression
import org.codehaus.groovy.ast.expr.Expression
import org.codehaus.groovy.ast.expr.MapExpression
import org.codehaus.groovy.ast.expr.MethodCallExpression
import org.codehaus.groovy.ast.expr.PropertyExpression
import org.codehaus.groovy.ast.expr.TupleExpression
import org.codehaus.groovy.ast.expr.VariableExpression

/**
 * Abstract superclass for the AST visitors of the mirrored "typed vs. untyped declaration" Spock rules,
 * such as <code>SpockUseTypedThrown</code> / <code>SpockUseUntypedThrown</code> and
 * <code>SpockUseTypedMock</code> / <code>SpockUseUntypedMock</code>.
 *
 * Spock can take the type of an exception or a mock from either of two places: from a class literal
 * argument, <code>def e = thrown(Foo)</code>, or from the declared type of the variable the result is
 * assigned to, <code>Foo e = thrown()</code>. This visitor classifies every local variable declaration and
 * every field whose initializer is a call to one of {@link #getFactoryMethodNames()} as
 * {@link DeclarationStyle#TYPED}, {@link DeclarationStyle#UNTYPED}, or neither, and reports the
 * declarations of {@link #getViolatingStyle()}. Because the classification is shared, the two rules of a
 * pair are exact complements: a declaration is reported by at most one of them.
 *
 * A declaration is only classified when it can be rewritten into the other style without changing its
 * meaning:
 * <ul>
 *     <li>the call is unqualified, and has either no positional argument or exactly one that is a class
 *         literal. If {@link #isAcceptingOptions()}, a named-argument map and a trailing closure may come with
 *         it, because Spock has a typed and an untyped overload for each of them; any other argument makes the
 *         declaration neither</li>
 *     <li>UNTYPED: the variable is declared without a type (<code>def</code>, <code>var</code>, a bare
 *         <code>final</code>) and the call names the type</li>
 *     <li>TYPED: the variable has a declared type, and the call either names no type or names the same type
 *         as the declaration. A declared type that differs from the argument, a declared type with generics
 *         and an explicit <code>Object</code> are neither</li>
 * </ul>
 *
 * @author Leonard Bruenings
 */
abstract class AbstractSpockDeclarationStyleAstVisitor<R extends AbstractSpockRule> extends AbstractSpockAstVisitor<R> {

    protected enum DeclarationStyle {
        /** <code>Foo x = method()</code> - the type is declared on the variable */
        TYPED,
        /** <code>def x = method(Foo)</code> - the type is passed to the method */
        UNTYPED
    }

    private static final List<String> OBJECT_TYPE_NAMES = ['Object', 'java.lang.Object']

    /**
     * @return the names of the Spock methods whose declarations are classified, e.g. ['thrown']
     */
    protected abstract List<String> getFactoryMethodNames()

    /**
     * @return the declaration style that this rule reports
     */
    protected abstract DeclarationStyle getViolatingStyle()

    /**
     * @return true if the factory methods take an optional named-argument map, such as
     *         <code>name: 'x'</code>, and an optional trailing closure, both with and without the type argument
     */
    protected boolean isAcceptingOptions() {
        false
    }

    @Override
    protected void visitClassEx(ClassNode node) {
        super.visitClassEx(node)
        if (inSpecification) {
            // A property's backing field is one of the class's fields, so this covers properties exactly once.
            // A plain loop rather than a closure: Groovy 4 cannot call this class's private methods from a
            // closure when the visitor is an instance of a subclass.
            for (FieldNode field : node.fields) {
                checkDeclaration(field, field.name, field.dynamicTyped, field.originType, field.initialExpression)
            }
        }
    }

    @Override
    void visitDeclarationExpression(DeclarationExpression expression) {
        if (inSpecification && isFirstVisit(expression) && !expression.multipleAssignmentDeclaration) {
            VariableExpression variable = expression.variableExpression
            checkDeclaration(expression, variable.name, variable.dynamicTyped, variable.originType, expression.rightExpression)
        }
        super.visitDeclarationExpression(expression)
    }

    private void checkDeclaration(ASTNode node, String variableName, boolean dynamicTyped, ClassNode declaredType, Expression initializer) {
        if (!(initializer instanceof MethodCallExpression)) {
            return
        }
        MethodCallExpression call = initializer as MethodCallExpression
        String methodName = SpockUtil.getMethodName(call)
        if (!call.implicitThis || !(methodName in factoryMethodNames)) {
            return
        }
        // Named arguments alone, Mock(name: 'x'), are a TupleExpression; mixed with positional ones an ArgumentListExpression
        if (!(call.arguments instanceof TupleExpression)) {
            return
        }
        List<Expression> arguments = (call.arguments as TupleExpression).expressions
        List<Expression> positionalArguments = []
        int mapCount = 0
        boolean hasClosure = false
        for (int index = 0; index < arguments.size(); index++) {
            Expression argument = arguments[index]
            if (argument instanceof MapExpression) {
                mapCount++
            } else if (argument instanceof ClosureExpression && index == arguments.size() - 1) {
                hasClosure = true
            } else {
                positionalArguments << argument
            }
        }
        boolean hasOptions = mapCount > 0 || hasClosure
        if (positionalArguments.size() > 1 || mapCount > 1 || (hasOptions && !acceptingOptions)) {
            return
        }
        String typeArgument = positionalArguments ? classLiteralName(positionalArguments[0]) : null
        if (positionalArguments && typeArgument == null) {
            return
        }

        DeclarationStyle style = classify(dynamicTyped, declaredType, typeArgument)
        if (style != null && style == violatingStyle) {
            String typeName = typeArgument ?: declaredType.toString(false)
            addViolation(node, violationMessage(style, variableName, typeName, methodName, hasOptions))
        }
    }

    private static DeclarationStyle classify(boolean dynamicTyped, ClassNode declaredType, String typeArgument) {
        if (dynamicTyped) {
            return typeArgument != null ? DeclarationStyle.UNTYPED : null
        }
        String declaredTypeName = declaredType.toString(false)
        if (declaredType.usingGenerics || declaredTypeName in OBJECT_TYPE_NAMES) {
            return null
        }
        if (typeArgument != null && simpleName(typeArgument) != simpleName(declaredTypeName)) {
            return null
        }
        return DeclarationStyle.TYPED
    }

    private static String violationMessage(DeclarationStyle style, String variableName, String typeName, String methodName, boolean hasOptions) {
        String withoutType = hasOptions ? "${methodName}(..)" : "${methodName}()"
        String withType = hasOptions ? "${methodName}(${typeName}, ..)" : "${methodName}(${typeName})"
        return style == DeclarationStyle.UNTYPED ?
            "Declare the type on the variable: '${typeName} ${variableName} = ${withoutType}' instead of '${withType}'" :
            "Pass the type to the method: 'def ${variableName} = ${withType}' instead of declaring it on the variable"
    }

    /**
     * At the CONVERSION compiler phase a class literal is not resolved yet: a bare type name is a
     * VariableExpression, a qualified one a chain of PropertyExpressions, and <code>Foo.class</code> a
     * PropertyExpression whose property is 'class'.
     *
     * @return the class literal as written, or null if the expression is not a class literal
     */
    private static String classLiteralName(Expression expression) {
        if (expression instanceof ClassExpression) {
            return (expression as ClassExpression).type.toString(false)
        }
        if (expression instanceof PropertyExpression) {
            PropertyExpression property = expression as PropertyExpression
            if (property.propertyAsString == 'class') {
                return classLiteralName(property.objectExpression)
            }
        }
        String name = qualifiedName(expression)
        return name != null && isTypeName(simpleName(name)) ? name : null
    }

    /**
     * A type name starts with an upper-case letter; a name with an underscore, such as
     * <code>EXPECTED_TYPE</code>, is taken to be a constant that holds a class rather than a class literal.
     */
    private static boolean isTypeName(String simpleName) {
        return Character.isUpperCase(simpleName.charAt(0)) && !simpleName.contains('_')
    }

    private static String qualifiedName(Expression expression) {
        if (expression instanceof VariableExpression) {
            VariableExpression variable = expression as VariableExpression
            return variable.thisExpression || variable.superExpression ? null : variable.name
        }
        if (expression instanceof PropertyExpression) {
            PropertyExpression property = expression as PropertyExpression
            if (property.safe || property.spreadSafe || !(property.property instanceof ConstantExpression)) {
                return null
            }
            String qualifier = qualifiedName(property.objectExpression)
            return qualifier != null ? "${qualifier}.${property.propertyAsString}" : null
        }
        return null
    }

    private static String simpleName(String typeName) {
        return typeName.substring(Math.max(typeName.lastIndexOf('.'), typeName.lastIndexOf('$')) + 1)
    }
}
