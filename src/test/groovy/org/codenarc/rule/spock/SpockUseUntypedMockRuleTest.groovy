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
 * Tests for SpockUseUntypedMockRule
 *
 * @author Leonard Bruenings
 */
class SpockUseUntypedMockRuleTest extends AbstractRuleTestCase<SpockUseUntypedMockRule> {

    @Test
    void ruleProperties_AreValid() {
        assert rule.priority == 3
        assert rule.name == 'SpockUseUntypedMock'
        assert !new SpockUseUntypedMockRule().enabled
        assert rule.specificationSuperclassNames == '*Specification'
        assert rule.specificationClassNames == null
    }

    @ParameterizedTest
    @ValueSource(strings = ['Mock', 'Stub', 'Spy', 'GroovyMock', 'GroovyStub', 'GroovySpy'])
    void everyFactoryMethod_IsReported(String method) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    Subscriber subscriber = ${method}()
                    def untyped = ${method}(Subscriber)

                    expect:
                    subscriber
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 5, "Subscriber subscriber = ${method}()", message('Subscriber', 'subscriber', method))
    }

    @Test
    void fieldsAndProperties_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                Subscriber subscriber = Mock()
                @Shared
                Publisher publisher = Stub()
                private final com.example.Repository repository = Mock()
                def untyped = Mock(Subscriber)

                def "feature"() {
                    expect:
                    subscriber
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 3, source: 'Subscriber subscriber = Mock()', message: message('Subscriber', 'subscriber', 'Mock')],
            [line: 5, source: 'Publisher publisher = Stub()', message: message('Publisher', 'publisher', 'Stub')],
            [line: 6, source: 'private final com.example.Repository repository = Mock()',
                message: message('com.example.Repository', 'repository', 'Mock')])
    }

    @Test
    void typedDeclarationWithRedundantArgument_IsReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    Subscriber a = Mock(Subscriber)
                    Subscriber b = Spy(Subscriber.class)
                    Subscriber c = Mock(LoggingSubscriber)

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 5, source: 'Subscriber a = Mock(Subscriber)', message: message('Subscriber', 'a', 'Mock')],
            [line: 6, source: 'Subscriber b = Spy(Subscriber.class)', message: message('Subscriber', 'b', 'Spy')])
    }

    @Test
    void namedArgumentsAndClosure_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    Subscriber a = Mock { receive(_) >> 'ok' }
                    Subscriber b = Mock(name: 'sub')
                    Subscriber c = Spy(constructorArgs: ['x'])
                    Subscriber d = Mock(name: 'sub') { receive(_) >> 'ok' }
                    Subscriber e = Mock(Subscriber, name: 'sub')

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 5, source: "Subscriber a = Mock { receive(_) >> 'ok' }", message: optionsMessage('Subscriber', 'a', 'Mock')],
            [line: 6, source: "Subscriber b = Mock(name: 'sub')", message: optionsMessage('Subscriber', 'b', 'Mock')],
            [line: 7, source: "Subscriber c = Spy(constructorArgs: ['x'])", message: optionsMessage('Subscriber', 'c', 'Spy')],
            [line: 8, source: "Subscriber d = Mock(name: 'sub') { receive(_) >> 'ok' }", message: optionsMessage('Subscriber', 'd', 'Mock')],
            [line: 9, source: "Subscriber e = Mock(Subscriber, name: 'sub')", message: optionsMessage('Subscriber', 'e', 'Mock')])
    }

    @Test
    void mockCreatedInsideInitializerClosure_OnlyTheDeclarationIsReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    Subscriber a = Mock {
                        onNext(_) >> { Mock(Promise) }
                    }
                    def b = Mock(Subscriber) {
                        onNext(_) >> { Mock(Promise) }
                    }

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 5, 'Subscriber a = Mock {', optionsMessage('Subscriber', 'a', 'Mock'))
    }

    @Test
    void fixtureHelperMethodAndClosure_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def setup() {
                    Subscriber subscriber = Mock()
                }

                def "feature"() {
                    given:
                    [1, 2].each {
                        Publisher publisher = Stub()
                    }

                    expect:
                    true
                }

                private createSubscriber() {
                    Subscriber subscriber = Mock()
                    subscriber
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 4, source: 'Subscriber subscriber = Mock()', message: message('Subscriber', 'subscriber', 'Mock')],
            [line: 10, source: 'Publisher publisher = Stub()', message: message('Publisher', 'publisher', 'Stub')],
            [line: 18, source: 'Subscriber subscriber = Mock()', message: message('Subscriber', 'subscriber', 'Mock')])
    }

    @Test
    void declarationsThatCannotBeRewritten_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    def a = Mock(Subscriber)
                    List<String> b = Mock()
                    Object c = Mock()
                    Subscriber d = Mock(LoggingSubscriber) { receive(_) >> 'ok' }
                    Subscriber g = Spy(subscriberInstance)
                    Subscriber i = Spy(subscriberInstance) { receive(_) >> 'ok' }
                    Subscriber j = Mock(name: 'j') { receive(_) >> 'ok' } { other(_) >> 'ok' }
                    Subscriber h = factory.Mock()

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void multipleVariablesInOneDeclaration_AreEachReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    Subscriber a = Mock(), b = Mock()

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 5, source: 'Subscriber a = Mock(), b = Mock()', message: message('Subscriber', 'a', 'Mock')],
            [line: 5, source: 'Subscriber a = Mock(), b = Mock()', message: message('Subscriber', 'b', 'Mock')])
    }

    @Test
    void onlySpecificationClasses_AreChecked() {
        final SOURCE = '''
            class MyTest {
                Subscriber subscriber = Mock()
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)

        rule.specificationClassNames = 'My*'
        assertSingleViolation(SOURCE, 3, 'Subscriber subscriber = Mock()', message('Subscriber', 'subscriber', 'Mock'))
    }

    @Override
    protected SpockUseUntypedMockRule createRule() {
        new SpockUseUntypedMockRule(enabled: true)
    }

    private static String message(String type, String variable, String method) {
        "Pass the type to the method: 'def ${variable} = ${method}(${type})' instead of declaring it on the variable"
    }

    private static String optionsMessage(String type, String variable, String method) {
        "Pass the type to the method: 'def ${variable} = ${method}(${type}, ..)' instead of declaring it on the variable"
    }
}
