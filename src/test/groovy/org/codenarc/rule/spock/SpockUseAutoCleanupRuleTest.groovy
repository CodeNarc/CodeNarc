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
 * Tests for SpockUseAutoCleanupRule
 *
 * @author Leonard Bruenings
 */
class SpockUseAutoCleanupRuleTest extends AbstractRuleTestCase<SpockUseAutoCleanupRule> {

    @Test
    void ruleProperties_AreValid() {
        assert rule.priority == 3
        assert rule.name == 'SpockUseAutoCleanup'
        assert rule.specificationSuperclassNames == '*Specification'
        assert rule.specificationClassNames == null
        assert rule.checkMultipleStatements == false
        assert rule.closeMethodNames == 'close,stop,shutdown,shutdownNow,dispose,destroy,disconnect,release,quit,terminate,delete,deleteDir'
    }

    @Test
    void cleanup_SingleCloseLikeCallOnInlineInitializedField_SingleViolation() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer(options().dynamicPort())

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 6, 'server.stop()', violationMessage('server.stop()', '@AutoCleanup("stop")', 'server'))
    }

    @Test
    void cleanupSpec_CloseCallOnInlineInitializedSharedField_SingleViolation() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                @Shared
                Cluster cluster = Cluster.start()

                def cleanupSpec() {
                    cluster.close()
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 7, 'cluster.close()', violationMessage('cluster.close()', '@AutoCleanup', 'cluster'))
    }

    @Test
    void cleanup_SafeNavigationCloseCall_SingleViolation() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def connection = DriverManager.getConnection(URL)

                def cleanup() {
                    connection?.close()
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 6, 'connection?.close()', violationMessage('connection?.close()', '@AutoCleanup', 'connection'))
    }

    @ParameterizedTest
    @ValueSource(strings = ['shutdown', 'shutdownNow', 'dispose', 'destroy', 'disconnect', 'release', 'quit', 'terminate', 'delete', 'deleteDir'])
    void cleanup_OtherCloseMethodNames_SingleViolation(String methodName) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def resource = new Resource()

                def cleanup() {
                    resource.${methodName}()
                }
            }
        """.stripIndent()
        assertSingleViolation(SOURCE, 6, "resource.${methodName}()",
                violationMessage("resource.${methodName}()", "@AutoCleanup(\"${methodName}\")", 'resource'))
    }

    @Test
    void cleanup_PrivateFieldWithInitializer_SingleViolation() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                private final WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 6, 'server.stop()', violationMessage('server.stop()', '@AutoCleanup("stop")', 'server'))
    }

    @Test
    void cleanup_FieldNamedLikeAJavaBeanProperty_SingleViolation() {
        final SOURCE = '''
            class PropertyStoreSpec extends spock.lang.Specification {
                PropertyStore properties = PropertyStore.open(new File('store.bin'))
                MetaClass metaClass = new ExpandoMetaClass(PropertyStore)

                def cleanup() {
                    properties.close()
                }

                def "reads back a stored value"() {
                    given:
                    properties.put('a', 1)

                    expect:
                    properties.get('a') == 1
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 7, 'properties.close()', violationMessage('properties.close()', '@AutoCleanup', 'properties'))
    }

    //--------------------------------------------------------------------------
    // Do not flag
    //--------------------------------------------------------------------------

    @Test
    void cleanup_FieldAlreadyAnnotatedWithAutoCleanup_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                @AutoCleanup("stop")
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_FieldWithoutInitializerAssignedInSetup_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server

                def setup() {
                    server = new WireMockServer()
                }

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_CloseCallOnLocalVariable_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def cleanup() {
                    def server = ServerRegistry.current()
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_LocalVariableShadowingAField_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    def server = ServerRegistry.current()
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_TwoCloseCalls_NoViolationsByDefault() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def writer = new Writer()
                def channel = new Channel()

                def cleanup() {
                    writer.close()
                    channel.close()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_TwoCloseCallsAndCheckMultipleStatements_TwoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def writer = new Writer()
                def channel = new Channel()

                def cleanup() {
                    writer.close()
                    channel.close()
                }
            }
        '''.stripIndent()
        rule.checkMultipleStatements = true
        assertViolations(SOURCE,
                [line: 7, source: 'writer.close()', message: violationMessage('writer.close()', '@AutoCleanup', 'writer')],
                [line: 8, source: 'channel.close()', message: violationMessage('channel.close()', '@AutoCleanup', 'channel')])
    }

    @ParameterizedTest
    @ValueSource(strings = ['channelFromBaseSpec.close()', 'this.channel.close()', 'channel.delegate.close()', 'channels*.close()', 'channel.close(true)', 'shutdown()', 'getChannel().close()'])
    void cleanup_SecondCloseCallOfAnyShape_NoViolationsByDefault(String secondCloseCall) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                def writer = new Writer()

                def cleanup() {
                    writer.close()
                    ${secondCloseCall}
                }
            }
        """.stripIndent()
        assertNoViolations(SOURCE)

        rule.checkMultipleStatements = true
        assertSingleViolation(SOURCE, 6, 'writer.close()', violationMessage('writer.close()', '@AutoCleanup', 'writer'))
    }

    @ParameterizedTest
    @ValueSource(strings = ['server = null', 'this.server = null', '(server, other) = [null, null]', 'if (true) { server = null }'])
    void cleanup_FieldReassignedInCleanup_NoViolations(String assignment) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()
                def other = new Object()

                def cleanup() {
                    server.stop()
                    ${assignment}
                }
            }
        """.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_MixedBodyResettingAStaticField_ViolationOnlyForCloseCall() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                static int counter = 0

                WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.stop()
                    counter = 0
                    log.info('done')
                }
            }
        '''.stripIndent()
        assertSingleViolation(SOURCE, 8, 'server.stop()', violationMessage('server.stop()', '@AutoCleanup("stop")', 'server'))
    }

    @Test
    void cleanup_CloseCallWithArgument_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.stop(true)
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanupBlockInsideFeatureMethod_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def "feature"() {
                    when:
                    server.start()

                    then:
                    server.running

                    cleanup:
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_SharedFieldClosedInCleanup_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                @Shared
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanupSpec_NonSharedFieldClosedInCleanupSpec_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def cleanupSpec() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_StaticField_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                static WireMockServer server = new WireMockServer()

                def cleanupSpec() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_FieldNotDeclaredInThisFile_NoViolations() {
        final SOURCE = '''
            class MySpec extends BaseSpecification {
                def cleanup() {
                    serverFromBaseSpec.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_FieldNamedLikeAJavaBeanPropertyNotDeclaredInThisFile_NoViolations() {
        final SOURCE = '''
            class PropertyStoreSpec extends BaseSpecification {
                def cleanup() {
                    properties.close()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_FieldNamedLikeAJavaBeanPropertyWithoutInitializer_NoViolations() {
        final SOURCE = '''
            class PropertyStoreSpec extends spock.lang.Specification {
                PropertyStore properties
                MetaClass metaClass = new ExpandoMetaClass(PropertyStore)

                def setup() {
                    properties = PropertyStore.open(new File('store.bin'))
                }

                def cleanup() {
                    properties.close()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_MethodNameNotCloseLike_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def registry = new Registry()

                def cleanup() {
                    registry.reset()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_CloseCallNestedInsideIf_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    if (server.running) {
                        server.stop()
                    }
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_FieldInitializedToNull_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = null

                def setup() {
                    server = new WireMockServer()
                }

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_CloseCallNestedInsideTryFinally_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    try {
                        server.stop()
                    } catch (IOException ignored) {
                    }
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_CloseCallOnAPropertyOfAField_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.client.close()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_SpreadSafeCloseCall_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def servers = [new WireMockServer()]

                def cleanup() {
                    servers*.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_CloseCallOnClosureParameter_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def server = new WireMockServer()
                def servers = [new WireMockServer()]

                def cleanup() {
                    servers.each { server -> server.stop() }
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_CloseCallOnExplicitThis_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    this.server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void cleanup_CloseCallWithoutReceiver_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def cleanup() {
                    shutdown()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @ParameterizedTest
    @ValueSource(strings = ['setup', 'setupSpec'])
    void setupMethods_CloseCall_NoViolations(String methodName) {
        final SOURCE = """
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                def ${methodName}() {
                    server.stop()
                }
            }
        """.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void helperMethod_CloseCall_NoViolations() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                WireMockServer server = new WireMockServer()

                private void stopEverything() {
                    server.stop()
                }

                def cleanup(String name) {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void closeMethodNames_Configured_OnlyConfiguredNamesReported() {
        final SOURCE = '''
            class MySpec extends spock.lang.Specification {
                def resource = new Resource()

                def cleanup() {
                    resource.stop()
                }
            }
        '''.stripIndent()
        rule.closeMethodNames = 'unwind, tearDown'
        assertNoViolations(SOURCE)

        rule.closeMethodNames = 'unwind, stop'
        assertSingleViolation(SOURCE, 6, 'resource.stop()', violationMessage('resource.stop()', '@AutoCleanup("stop")', 'resource'))
    }

    @Test
    void nonSpecification_NoViolations() {
        final SOURCE = '''
            class MyThing {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)
    }

    @Test
    void specificationClassNames_SpecSuffix() {
        final SOURCE = '''
            class MySpec {
                WireMockServer server = new WireMockServer()

                def cleanup() {
                    server.stop()
                }
            }
        '''.stripIndent()
        assertNoViolations(SOURCE)

        rule.specificationClassNames = '*Spec'
        assertSingleViolation(SOURCE, 6, 'server.stop()', violationMessage('server.stop()', '@AutoCleanup("stop")', 'server'))
    }

    @Override
    protected SpockUseAutoCleanupRule createRule() {
        new SpockUseAutoCleanupRule()
    }

    private static String violationMessage(String call, String annotation, String fieldName) {
        "'${call}' can be replaced by ${annotation} on the declaration of field '${fieldName}'"
    }
}
