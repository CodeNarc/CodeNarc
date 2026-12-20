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

/**
 * Tests for SpockUseTypedThrownRule
 *
 * @author Leonard Bruenings
 */
class SpockUseTypedThrownRuleTest extends AbstractRuleTestCase<SpockUseTypedThrownRule> {

    @Test
    void ruleProperties_AreValid() {
        assert rule.priority == 3
        assert rule.name == 'SpockUseTypedThrown'
        assert !new SpockUseTypedThrownRule().enabled
        assert rule.specificationSuperclassNames == '*Specification'
        assert rule.specificationClassNames == null
    }

    @Test
    void untypedDeclarations_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    def e = thrown(IOException)
                    var v = thrown(IllegalStateException)
                    final f = thrown(ClassCastException)
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 8, source: 'def e = thrown(IOException)', message: message('IOException', 'e')],
            [line: 9, source: 'var v = thrown(IllegalStateException)', message: message('IllegalStateException', 'v')],
            [line: 10, source: 'final f = thrown(ClassCastException)', message: message('ClassCastException', 'f')])
    }

    @Test
    void qualifiedNestedAndDotClassArguments_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    def e = thrown(java.io.IOException)
                    def f = thrown(ClassCastException.class)
                    def g = thrown(Outer.Inner)
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 8, source: 'def e = thrown(java.io.IOException)', message: message('java.io.IOException', 'e')],
            [line: 9, source: 'def f = thrown(ClassCastException.class)', message: message('ClassCastException', 'f')],
            [line: 10, source: 'def g = thrown(Outer.Inner)', message: message('Outer.Inner', 'g')])
    }

    @Test
    void typedDeclarations_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    IOException e = thrown()
                    IOException f = thrown(IOException)
                    IOException g = thrown(FileNotFoundException)
                    Object h = thrown(IOException)
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void otherThrownForms_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    thrown(IOException)
                    def a = thrown()
                    def b = thrown(exceptionType)
                    def c = helper.thrown(IOException)
                    def d = thrown(IOException, ClassCastException)
                    def m = thrown(IOException, message: 'x')
                    def n = thrown(IOException) { it }
                    def (x, y) = [thrown(IOException), 1]
                    notThrown(IOException)
                    noExceptionThrown()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void thrownAfterAndLabel_IsReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    noOtherInteractions()

                    and:
                    def e = thrown(IOException)
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 11, 'def e = thrown(IOException)', message('IOException', 'e'))
    }

    @Test
    void constantArguments_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    def e = thrown(EXPECTED_TYPE)
                    def f = thrown(Types.EXPECTED_TYPE)
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void onlySpecificationClasses_AreChecked() {
        final SOURCE = '''
            class MyTest {
                void test() {
                    def e = thrown(IOException)
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)

        rule.specificationClassNames = 'My*'
        assertSingleViolation(SOURCE, 4, 'def e = thrown(IOException)', message('IOException', 'e'))
    }

    @Override
    protected SpockUseTypedThrownRule createRule() {
        new SpockUseTypedThrownRule(enabled: true)
    }

    private static String message(String type, String variable) {
        "Declare the type on the variable: '${type} ${variable} = thrown()' instead of 'thrown(${type})'"
    }
}
