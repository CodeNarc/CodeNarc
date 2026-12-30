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
 * Tests for SpockUseUntypedThrownRule
 *
 * @author Leonard Bruenings
 */
class SpockUseUntypedThrownRuleTest extends AbstractRuleTestCase<SpockUseUntypedThrownRule> {

    @Test
    void ruleProperties_AreValid() {
        assert rule.priority == 3
        assert rule.name == 'SpockUseUntypedThrown'
        assert !new SpockUseUntypedThrownRule().enabled
        assert rule.specificationSuperclassNames == '*Specification'
        assert rule.specificationClassNames == null
    }

    @Test
    void typedDeclarations_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    IOException e = thrown()
                    java.io.IOException f = thrown()
                    final ClassCastException g = thrown()
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 8, source: 'IOException e = thrown()', message: message('IOException', 'e')],
            [line: 9, source: 'java.io.IOException f = thrown()', message: message('java.io.IOException', 'f')],
            [line: 10, source: 'final ClassCastException g = thrown()', message: message('ClassCastException', 'g')])
    }

    @Test
    void typedDeclarationWithRedundantArgument_IsReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    IOException e = thrown(IOException)
                    IOException f = thrown(java.io.IOException)
                    IOException g = thrown(FileNotFoundException)
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 8, source: 'IOException e = thrown(IOException)', message: message('IOException', 'e')],
            [line: 9, source: 'IOException f = thrown(java.io.IOException)', message: message('java.io.IOException', 'f')])
    }

    @Test
    void untypedDeclarations_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    when:
                    run()

                    then:
                    def e = thrown(IOException)
                    var f = thrown(IOException)
                    def g = thrown()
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
                    Object a = thrown()
                    IOException b = thrown(exceptionType)
                    IOException c = helper.thrown()
                    IOException d = thrown(IOException, ClassCastException)
                    notThrown(IOException)
                    noExceptionThrown()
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
                    IOException e = thrown()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)

        rule.specificationClassNames = 'My*'
        assertSingleViolation(SOURCE, 4, 'IOException e = thrown()', message('IOException', 'e'))
    }

    @Override
    protected SpockUseUntypedThrownRule createRule() {
        new SpockUseUntypedThrownRule(enabled: true)
    }

    private static String message(String type, String variable) {
        "Pass the type to the method: 'def ${variable} = thrown(${type})' instead of declaring it on the variable"
    }
}
