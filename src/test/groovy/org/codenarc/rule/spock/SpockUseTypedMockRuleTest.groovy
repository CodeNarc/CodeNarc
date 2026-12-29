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
 * Tests for SpockUseTypedMockRule
 *
 * @author Leonard Bruenings
 */
class SpockUseTypedMockRuleTest extends AbstractRuleTestCase<SpockUseTypedMockRule> {

    @Test
    void ruleProperties_AreValid() {
        assert rule.priority == 3
        assert rule.name == 'SpockUseTypedMock'
        assert !new SpockUseTypedMockRule().enabled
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
                    def subscriber = ${method}(Subscriber)
                    Subscriber typed = ${method}()

                    expect:
                    subscriber
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 5, "def subscriber = ${method}(Subscriber)", message('Subscriber', 'subscriber', method))
    }

    @Test
    void fieldsAndProperties_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def subscriber = Mock(Subscriber)
                @Shared
                def publisher = Stub(Publisher)
                private final repository = Mock(com.example.Repository)
                Subscriber typed = Mock()

                def "feature"() {
                    expect:
                    subscriber
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 3, source: 'def subscriber = Mock(Subscriber)', message: message('Subscriber', 'subscriber', 'Mock')],
            [line: 5, source: 'def publisher = Stub(Publisher)', message: message('Publisher', 'publisher', 'Stub')],
            [line: 6, source: 'private final repository = Mock(com.example.Repository)',
                message: message('com.example.Repository', 'repository', 'Mock')])
    }

    @Test
    void fixtureHelperMethodAndClosure_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def setup() {
                    var subscriber = Mock(Subscriber)
                }

                def "feature"() {
                    given:
                    [1, 2].each {
                        def publisher = Stub(Publisher)
                    }

                    expect:
                    true
                }

                private createSubscriber() {
                    def subscriber = Mock(Subscriber.class)
                    subscriber
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 4, source: 'var subscriber = Mock(Subscriber)', message: message('Subscriber', 'subscriber', 'Mock')],
            [line: 10, source: 'def publisher = Stub(Publisher)', message: message('Publisher', 'publisher', 'Stub')],
            [line: 18, source: 'def subscriber = Mock(Subscriber.class)', message: message('Subscriber', 'subscriber', 'Mock')])
    }

    @Test
    void namedArgumentsAndClosure_AreReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    def a = Mock(Subscriber) { receive(_) >> 'ok' }
                    def b = Mock(Subscriber, name: 'sub')
                    def c = Spy(Subscriber, constructorArgs: ['x'])
                    def d = Mock(name: 'sub', Subscriber) { receive(_) >> 'ok' }
                    def e = Stub(Subscriber, [name: 'sub'])

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 5, source: "def a = Mock(Subscriber) { receive(_) >> 'ok' }", message: optionsMessage('Subscriber', 'a', 'Mock')],
            [line: 6, source: "def b = Mock(Subscriber, name: 'sub')", message: optionsMessage('Subscriber', 'b', 'Mock')],
            [line: 7, source: "def c = Spy(Subscriber, constructorArgs: ['x'])", message: optionsMessage('Subscriber', 'c', 'Spy')],
            [line: 8, source: "def d = Mock(name: 'sub', Subscriber) { receive(_) >> 'ok' }", message: optionsMessage('Subscriber', 'd', 'Mock')],
            [line: 9, source: "def e = Stub(Subscriber, [name: 'sub'])", message: optionsMessage('Subscriber', 'e', 'Stub')])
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
        assertSingleViolation(SOURCE, 8, 'def b = Mock(Subscriber) {', optionsMessage('Subscriber', 'b', 'Mock'))
    }

    @Test
    void typedDeclarations_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                Subscriber field = Mock()

                def "feature"() {
                    given:
                    Subscriber a = Mock()
                    Subscriber b = Mock(Subscriber)
                    Subscriber c = Mock(LoggingSubscriber)
                    Object d = Mock(Subscriber)
                    List<String> e = Mock(List)
                    Subscriber f = Mock(name: 'f') { receive(_) >> 'ok' }

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void callsThatAreNotASingleClassLiteral_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    def a = Mock()
                    def c = Mock { receive(_) >> 'ok' }
                    def e = Mock(name: 'sub')
                    def g = Spy(subscriberInstance)
                    def n = Spy(subscriberInstance) { receive(_) >> 'ok' }
                    def o = Mock(Subscriber, Publisher)
                    def p = Mock(Subscriber, [name: 'a'], [name: 'b'])
                    def h = Mock(subscriberType)
                    def i = factory.Mock(Subscriber)
                    def j = new Mock(Subscriber)
                    def m = Mock(SUBSCRIBER_TYPE)
                    def (k, l) = [Mock(Subscriber), Mock(Publisher)]

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void spyOnConstantLikeName_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    def a = Spy(INSTANCE)
                    def b = Spy(Singleton.INSTANCE)
                    def c = Spy(Color.RED) { name() >> 'red' }
                    def d = GroovySpy(Singleton.INSTANCE)
                    def e = Spy(URL)
                    def f = Spy(Outer.URL)

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void allCapsTypeThatCannotBeAConstant_IsReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def "feature"() {
                    given:
                    def a = Spy(java.net.URL)
                    def b = Spy(Outer.URL.class)
                    def c = Mock(URL)
                    def d = Stub(Outer.URL)
                    def e = Spy(X)

                    expect:
                    a
                }
            }
        '''.stripIndent()
        assertViolations(SOURCE,
            [line: 5, source: 'def a = Spy(java.net.URL)', message: message('java.net.URL', 'a', 'Spy')],
            [line: 6, source: 'def b = Spy(Outer.URL.class)', message: message('Outer.URL', 'b', 'Spy')],
            [line: 7, source: 'def c = Mock(URL)', message: message('URL', 'c', 'Mock')],
            [line: 8, source: 'def d = Stub(Outer.URL)', message: message('Outer.URL', 'd', 'Stub')],
            [line: 9, source: 'def e = Spy(X)', message: message('X', 'e', 'Spy')])
    }

    @Test
    void nestedSpecificationClass_IsChecked() {
        final SOURCE = '''
            class Outer {
                static class InnerSpec extends spock.lang.Specification {
                    def subscriber = Mock(Subscriber)
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 4, 'def subscriber = Mock(Subscriber)', message('Subscriber', 'subscriber', 'Mock'))
    }

    @Test
    void onlySpecificationClasses_AreChecked() {
        final SOURCE = '''
            class MyTest {
                def subscriber = Mock(Subscriber)
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)

        rule.specificationClassNames = 'My*'
        assertSingleViolation(SOURCE, 3, 'def subscriber = Mock(Subscriber)', message('Subscriber', 'subscriber', 'Mock'))
    }

    @Override
    protected SpockUseTypedMockRule createRule() {
        new SpockUseTypedMockRule(enabled: true)
    }

    private static String message(String type, String variable, String method) {
        "Declare the type on the variable: '${type} ${variable} = ${method}()' instead of '${method}(${type})'"
    }

    private static String optionsMessage(String type, String variable, String method) {
        "Declare the type on the variable: '${type} ${variable} = ${method}(..)' instead of '${method}(${type}, ..)'"
    }
}
