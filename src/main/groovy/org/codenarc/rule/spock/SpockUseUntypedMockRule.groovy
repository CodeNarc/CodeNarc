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

/**
 * Prefer passing the type of a mock to the mock factory method, <code>def foo = Mock(Foo)</code>, over
 * declaring it on the variable, <code>Foo foo = Mock()</code>. Applies to <code>Mock</code>,
 * <code>Stub</code>, <code>Spy</code>, <code>GroovyMock</code>, <code>GroovyStub</code> and
 * <code>GroovySpy</code>, in fields and local variables. A declaration that names the type in both places,
 * <code>Foo foo = Mock(Foo)</code>, is reported as well.
 *
 * This is a code style rule, not a correctness rule: both forms create the same mock; a typed variable only
 * additionally restricts later reassignment.
 *
 * This rule is the mirror of {@link SpockUseTypedMockRule}; enable only one of them. See
 * {@link AbstractSpockDeclarationStyleAstVisitor} for which declarations neither rule reports.
 *
 * NOTE: This rule is disabled by default (i.e., by setting its enabled property to false), because it
 * enforces one of two equivalent styles.
 *
 * @author Leonard Bruenings
 */
class SpockUseUntypedMockRule extends AbstractSpockRule {

    String name = 'SpockUseUntypedMock'
    int priority = 3
    Class astVisitorClass = SpockUseUntypedMockAstVisitor

    SpockUseUntypedMockRule() {
        this.enabled = false        // disabled by default
    }
}

class SpockUseUntypedMockAstVisitor extends AbstractSpockDeclarationStyleAstVisitor<SpockUseUntypedMockRule> {

    @Override
    protected List<String> getFactoryMethodNames() {
        SpockUtil.MOCK_FACTORY_METHODS
    }

    @Override
    protected boolean isAcceptingOptions() {
        true
    }

    @Override
    protected List<String> getInstanceAcceptingMethodNames() {
        SpockUtil.INSTANCE_ACCEPTING_SPY_METHODS
    }

    @Override
    protected DeclarationStyle getViolatingStyle() {
        DeclarationStyle.TYPED
    }
}
