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

import org.codenarc.rule.AbstractRuleTestCase
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * Tests for SpockUseCollectionConditionRule
 *
 * @author Leonard Bruenings
 */
class SpockUseCollectionConditionRuleTest extends AbstractRuleTestCase<SpockUseCollectionConditionRule> {

    private static final String MESSAGE =
        "Use Spock's collection condition 'x =~ y' instead of comparing Set coercions"

    @Test
    void ruleProperties_AreValid() {
        assert rule.priority == 3
        assert rule.name == 'SpockUseCollectionCondition'
        assert rule.specificationSuperclassNames == '*Specification'
        assert rule.specificationClassNames == null
        assert rule.checkOneSidedConversion
    }

    //--------------------------------------------------------------------------
    // Violations
    //--------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = ['then', 'expect', 'filter'])
    void asSetOnBothSides_ImplicitAssertBlock_SingleViolation(String label) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    ${label}:
                    result as Set == expected as Set
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 5, 'result as Set == expected as Set', MESSAGE)
    }

    @ParameterizedTest
    @ValueSource(strings = ['Set', 'HashSet', 'LinkedHashSet', 'TreeSet', 'SortedSet'])
    void asSetOnBothSides_EverySetType_SingleViolation(String type) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    result as ${type} == expected as ${type}
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 5, "result as ${type} == expected as ${type}", MESSAGE)
    }

    @ParameterizedTest
    @ValueSource(strings = [
        'result.toSet() == expected.toSet()',
        'new HashSet(result) == new HashSet(expected)',
        'result as Set == [1, 2, 3] as Set',
        'result as Set == [1, 2, 3]',
        '[1, 2, 3] == result as Set',
        'result.toSet() == new HashSet(expected)',
        'actual == expected as Set',
        "result.keySet() == ['a', 'b'] as Set",
        '((Set) result) == ((Set) expected)',
        'actual == (HashSet) expected',
        'result?.toSet() == expected?.toSet()',
        'result as Set<String> == expected as Set<String>',
        'new HashSet<>(result) == new LinkedHashSet<>(expected)',
    ])
    void setConversionOnEitherSide_SingleViolation(String condition) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    ${condition}
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 5, condition, MESSAGE)
    }

    @Test
    void conversionOnLeftSideOnly_Violations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    result as Set == expected
                    result.toSet() == EXPECTED_KEYS
                    new HashSet(result) == expected.keys
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line:5, source:'result as Set == expected', message:MESSAGE],
            [line:6, source:'result.toSet() == EXPECTED_KEYS', message:MESSAGE],
            [line:7, source:'new HashSet(result) == expected.keys', message:MESSAGE])
    }

    @ParameterizedTest
    @ValueSource(strings = ['with', 'verifyAll', 'verifyEach'])
    void asSetOnBothSides_ImplicitAssertionClosure_SingleViolation(String method) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    ${method}(ship) {
                        crew as Set == expectedCrew as Set
                    }
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 6, 'crew as Set == expectedCrew as Set', MESSAGE)
    }

    @ParameterizedTest
    @ValueSource(strings = ['with', 'verifyAll', 'verifyEach'])
    void asSetNestedInsideIfOfImplicitAssertionClosure_SingleViolation(String method) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    then:
                    ${method}(ship) {
                        if (detailed) {
                            crew as Set == expectedCrew as Set
                        }
                    }
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 7, 'crew as Set == expectedCrew as Set', MESSAGE)
    }

    @Test
    void withClosureInGivenBlockOrHelperMethod_Violations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    with(ship) {
                        crew as Set == expectedCrew as Set
                    }

                    expect:
                    true
                }

                private void checkShip(ship) {
                    verifyAll(ship) {
                        crew as Set == expectedCrew as Set
                    }
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line:6, source:'crew as Set == expectedCrew as Set', message:MESSAGE],
            [line:15, source:'crew as Set == expectedCrew as Set', message:MESSAGE])
    }

    @Test
    void asSetNestedInsideSwitchOrTryOfImplicitAssertionClosure_Violations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    with(ship) {
                        switch (kind) {
                            case 'a':
                                crew as Set == expectedCrew as Set
                        }
                        try {
                            cargo as Set == expectedCargo as Set
                        } finally {
                            done()
                        }
                    }
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line:8, source:'crew as Set == expectedCrew as Set', message:MESSAGE],
            [line:11, source:'cargo as Set == expectedCargo as Set', message:MESSAGE])
    }

    @Test
    void checkOneSidedConversionDisabled_OnlyBothSidesConverted_SingleViolation() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    actual == expected as Set
                    result.toSet() == expected
                    new HashSet(result) == expected
                    result as Set == expected.toSet()
                }
            }
        '''.stripIndent()
        rule.checkOneSidedConversion = false
        assertSingleViolation(SOURCE, 8, 'result as Set == expected.toSet()', MESSAGE)
    }

    //--------------------------------------------------------------------------
    // Do not flag
    //--------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = [
        'new HashSet(16) == expected',
        'actual == new LinkedHashSet(16)',
        'result == new TreeSet(String.CASE_INSENSITIVE_ORDER)',
        'new TreeSet(result) == new TreeSet(expected)',
        '(result as Set) == null',
        'null == result.toSet()',
    ])
    void constructorArgumentOrNullOperand_NoViolations(String condition) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    ${condition}
                }
            }
        """.stripIndent()
        assertNoViolations(SOURCE)
    }

    @ParameterizedTest
    @ValueSource(strings = [
        'list.stream().filter { it > 1 }.toSet() == expected',
        'list.parallelStream().toSet() == expected.toSet()',
        'java.util.stream.Stream.of(1, 2).toSet() == expected',
        'actual == IntStream.range(0, 3).boxed().toSet()',
        'stream.toSet() == expected.toSet()',
        "'abc'.toSet() == expected",
        "'abc' as Set == expected as Set",
        '"$prefix-abc".toSet() == expected',
        'new int[2] as Set == expected as Set',
        'values as int[] as Set == expected as Set',
        "actual as Set == 'abc'",
    ])
    void operandVisiblyNotIterable_NoViolations(String condition) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    ${condition}
                }
            }
        """.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void asSetNestedInsideSwitchOrTryOfBlock_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    switch (kind) {
                        case 'a':
                            crew as Set == expectedCrew as Set
                    }
                    try {
                        cargo as Set == expectedCargo as Set
                    } finally {
                        done()
                    }
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void plainSetVariables_NoCoercion_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                Set<String> expectedKeys = ['a'] as Set

                def "feature"() {
                    expect:
                    actualKeys == expectedKeys
                    result.keySet() == expected.keySet()
                    result.entrySet() == expected.entrySet()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void operatorOtherThanEquals_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    result as Set != expected as Set
                    (result as Set) > (expected as Set)
                    (result as Set).containsAll(expected as Set)
                    (result as Set).intersect(expected as Set).isEmpty()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @ParameterizedTest
    @ValueSource(strings = ['given', 'when', 'cleanup', 'setup', 'where'])
    void asSetOutsideImplicitAssertBlock_NoViolations(String label) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    ${label}:
                    result as Set == expected as Set

                    expect:
                    true
                }
            }
        """.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void asSetInHelperOrFixtureMethod_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def setup() {
                    keys as Set == expected as Set
                }

                private boolean sameElements(a, b) {
                    a as Set == b as Set
                }

                def "feature"() {
                    expect:
                    sameElements(result, expected)
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void setCoercionAsMethodArgument_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    then:
                    assertThat(result as Set, equalTo(expected as Set))
                    foo(result as Set)
                    check(result as Set == expected as Set)
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void nestedInsideIfOrLoop_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    if (detailed) {
                        result as Set == expected as Set
                    }
                    for (item in items) {
                        item.keys as Set == expected as Set
                    }
                    while (more) {
                        next() as Set == expected as Set
                    }
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void setConstructionWithoutConversion_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    result == new HashSet()
                    result == new TreeSet()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void coercionToNonSetType_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    result as List == expected as List
                    result.toList() == expected.toList()
                    result as String == expected as String
                    ((List) result) == ((List) expected)
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void setCoercionInDeclarationOrAssignment_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    def actual = result as Set
                    actual == expected
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void setCoercionInNonAssertingClosure_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    def service = Mock(Service)

                    when:
                    run(service)

                    then:
                    1 * service.handle(_) >> { args -> args[0] as Set == expected as Set }
                    items.every { it.keys as Set == expected as Set }
                    result.with { keys as Set == expected as Set }
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void explicitAssertStatement_ReportedBySpockUnnecessaryAssertOnly_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    expect:
                    assert result as Set == expected as Set
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void nonSpecification_NoViolations() {
        final SOURCE = '''
            class MyThing {
                def doIt() {
                    expect:
                    result as Set == expected as Set
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void specificationClassNames_SpecSuffix() {
        final SOURCE = '''
            class MySpec {
                def "feature"() {
                    expect:
                    result as Set == expected as Set
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)

        rule.specificationClassNames = '*Spec'
        assertSingleViolation(SOURCE, 5, 'result as Set == expected as Set', MESSAGE)
    }

    @Override
    protected SpockUseCollectionConditionRule createRule() {
        new SpockUseCollectionConditionRule()
    }
}
