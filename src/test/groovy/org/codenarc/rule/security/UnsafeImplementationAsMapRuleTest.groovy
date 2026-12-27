/*
 * Copyright 2013 the original author or authors.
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
package org.codenarc.rule.security

import org.codenarc.rule.AbstractRuleTestCase
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * Tests for UnsafeImplementationAsMapRule
 *
 * @author Artur Gajowy
 */
class UnsafeImplementationAsMapRuleTest extends AbstractRuleTestCase<UnsafeImplementationAsMapRule> {

    private static final SOURCE_WITH_SINGLE_VIOLATION = """
        [nextElement: {}] as Enumeration      ${violation('java.util.Enumeration', 'hasMoreElements')}
    """

    @BeforeEach
    void setup() {
        sourceCodePath = '/src/main/where/ever/Whatever.groovy'
    }

    @Test
    void testRuleProperties() {
        assert rule.priority == 2
        assert rule.name == 'UnsafeImplementationAsMap'
    }

    @Test
    void testNoViolations() {
        assertNoViolations('''
            [run: {}] as Runnable
        ''')
    }

    @Test
    void testMapLiteralCastToMap_NoViolations() {
        assertNoViolations('''
            def groups = [groups: groupIds] as Map
            def empty = [:] as Map
            def typed = [a: 1] as Map<String, Integer>
            def alsoTyped = [a: 1] as java.util.Map
            def javaStyleCast = (Map) [a: 1]
        ''')
    }

    @Test
    void testMapLiteralCastToOtherInterfaceImplementedByLinkedHashMap_NoViolations() {
        assertNoViolations('''
            def serializable = [a: 1] as Serializable
            def cloneable = [a: 1] as Cloneable
        ''')
    }

    @Test
    void testMapLiteralCastToInterfaceNotImplementedByLinkedHashMap_Violation() {
        assertInlineViolations("""
            interface Stoppable extends Serializable {
                void stop()
            }

            [:] as Stoppable      ${violation('Stoppable', 'stop')}
        """)
    }

    @Test
    void testMapLiteralCastToSubInterfaceOfMap_Violations() {
        // The full list of missing methods depends on the JDK version, so only check for the interface name
        assertInlineViolations('''
            def sorted = [a: 1] as SortedMap                                    #java.util.SortedMap are not implemented
            def concurrent = [a: 1] as java.util.concurrent.ConcurrentMap       #java.util.concurrent.ConcurrentMap are not implemented
        ''')
    }

    @Test
    void testNestedWithinAnotherCast_Violations() {
        assertInlineViolations("""
            def withinMap = [x: [:] as Runnable] as Map                     ${violation('java.lang.Runnable', 'run')}
            def withinObject = ([:] as Runnable) as Object                  ${violation('java.lang.Runnable', 'run')}
            def withinClosure = [run: { [:] as Runnable }] as Runnable      ${violation('java.lang.Runnable', 'run')}
            def withinIncompleteCoercion = [                                ${violation('java.util.Enumeration', 'hasMoreElements')}
                nextElement: { [:] as Runnable }                            ${violation('java.lang.Runnable', 'run')}
            ] as Enumeration
        """)
    }

    @Test
    void testNestedWithinAnotherCast_NoViolations() {
        assertNoViolations('''
            def withinMap = [x: [run: { }] as Runnable] as Map
            def nestedMaps = [x: [a: 1] as Map] as Map
        ''')
    }

    @Test
    void testTestSourcesNotCheckedByDefault() {
        sourceCodePath = '/where/ever/WhateverTest.groovy'
        assertNoViolations(removeInlineViolations(SOURCE_WITH_SINGLE_VIOLATION))
    }

    @Test
    void testSingleViolation() {
        assertInlineViolations(SOURCE_WITH_SINGLE_VIOLATION)
    }

    @Test
    void testMultipleViolations() {
        assertInlineViolations("""
            [:] as Runnable                     ${violation('java.lang.Runnable', 'run')}
            [noSuchMethod: {}] as Enumeration   ${violation('java.util.Enumeration', 'hasMoreElements, nextElement')}
        """)
    }

    @Test
    void testMethodsMissingFromInheritedInterfaceViolate() {
        assertInlineViolations("""
            interface FunnyEnumeration extends Enumeration {
                void makeFun()
                void makeLotsOfFun()
            }

            [nextElement: {}, makeFun: {}] as FunnyEnumeration    ${violation(
                'FunnyEnumeration', 'hasMoreElements, makeLotsOfFun'
            )}
        """)
    }

    @Test
    void testViolation_WithinClass() {
        assertInlineViolations('''
            class ValueClass {
                def listener = [mouseClicked: { }] as java.awt.event.MouseListener      #java.awt.event.MouseListener
            }
        ''')
    }

    private static String violation(String implementedInterface, String missingMethods) {
        inlineViolation(
            "Incomplete interface implementation. The following methods of $implementedInterface are not implemented" +
            " by this map-to-interface coercion: [$missingMethods]. Please note that calling any of these methods" +
            ' on this implementation will cause an UnsupportedOperationException, which is likely not intended.'
        )
    }

    @Override
    protected UnsafeImplementationAsMapRule createRule() {
        new UnsafeImplementationAsMapRule()
    }
}
