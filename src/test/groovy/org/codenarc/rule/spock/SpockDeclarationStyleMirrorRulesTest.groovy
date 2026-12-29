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

import org.codenarc.rule.Rule
import org.codenarc.source.SourceString
import org.junit.jupiter.api.Test

/**
 * Tests that the typed/untyped Spock declaration rules are mutually exclusive: SpockUseTypedThrown /
 * SpockUseUntypedThrown and SpockUseTypedMock / SpockUseUntypedMock never both report a declaration.
 *
 * @author Leonard Bruenings
 */
class SpockDeclarationStyleMirrorRulesTest {

    private static final String THROWN_SOURCE = '''
        class MySpec extends spock.lang.Specification {
            def "feature"() {
                when:
                run()

                then:
                def a = thrown(IOException)
                IOException b = thrown()
                IOException c = thrown(IOException)
                IOException d = thrown(FileNotFoundException)
                Object e = thrown(IOException)
                def f = thrown()
                def g = thrown(type)
                thrown(IOException)
                notThrown(IOException)
            }
        }
    '''.stripIndent()

    private static final String MOCK_SOURCE = '''
        class MySpec extends spock.lang.Specification {
            def a = Mock(Subscriber)
            Subscriber b = Mock()

            def "feature"() {
                given:
                def c = Stub(Subscriber)
                Subscriber d = Spy()
                Subscriber e = Mock(Subscriber)
                Subscriber f = Mock(LoggingSubscriber)
                Object g = Mock(Subscriber)
                List<String> h = Mock()
                def i = Mock()
                def j = Mock(Subscriber) { receive(_) >> 'ok' }
                Subscriber k = Mock(name: 'k')
                Subscriber l = Mock(LoggingSubscriber) { receive(_) >> 'ok' }
                def m = Spy(subscriberInstance) { receive(_) >> 'ok' }

                expect:
                a
            }
        }
    '''.stripIndent()

    @Test
    void thrownRules_AreMutuallyExclusive() {
        assertMutuallyExclusive(new SpockUseTypedThrownRule(enabled: true), new SpockUseUntypedThrownRule(enabled: true), THROWN_SOURCE, [8], [9, 10])
    }

    @Test
    void mockRules_AreMutuallyExclusive() {
        assertMutuallyExclusive(new SpockUseTypedMockRule(enabled: true), new SpockUseUntypedMockRule(enabled: true), MOCK_SOURCE, [3, 8, 15], [4, 9, 10, 16])
    }

    private static void assertMutuallyExclusive(Rule typedRule, Rule untypedRule, String source,
            List<Integer> typedRuleLines, List<Integer> untypedRuleLines) {
        List<Integer> typedLines = violationLines(typedRule, source)
        List<Integer> untypedLines = violationLines(untypedRule, source)
        assert typedLines == typedRuleLines
        assert untypedLines == untypedRuleLines
        assert typedLines.intersect(untypedLines).empty
    }

    private static List<Integer> violationLines(Rule rule, String source) {
        rule.applyTo(new SourceString(source))*.lineNumber.sort()
    }
}
