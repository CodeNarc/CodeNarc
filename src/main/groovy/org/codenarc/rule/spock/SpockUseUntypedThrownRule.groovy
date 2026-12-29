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
 * Prefer passing the expected exception type to <code>thrown()</code>, <code>def e = thrown(IOException)</code>,
 * over declaring it on the variable, <code>IOException e = thrown()</code>. A declaration that names the
 * type in both places, <code>IOException e = thrown(IOException)</code>, is reported as well.
 *
 * This is a code style rule, not a correctness rule: both forms expect the same exception; a typed variable only
 * additionally restricts later reassignment.
 *
 * This rule is the mirror of {@link SpockUseTypedThrownRule}; enable only one of them. See
 * {@link AbstractSpockDeclarationStyleAstVisitor} for which declarations neither rule reports.
 *
 * NOTE: This rule is disabled by default (i.e., by setting its enabled property to false), because it
 * enforces one of two equivalent styles.
 *
 * @author Leonard Bruenings
 */
class SpockUseUntypedThrownRule extends AbstractSpockRule {

    String name = 'SpockUseUntypedThrown'
    int priority = 3
    Class astVisitorClass = SpockUseUntypedThrownAstVisitor

    SpockUseUntypedThrownRule() {
        this.enabled = false        // disabled by default
    }
}

class SpockUseUntypedThrownAstVisitor extends AbstractSpockDeclarationStyleAstVisitor<SpockUseUntypedThrownRule> {

    @Override
    protected List<String> getFactoryMethodNames() {
        ['thrown']
    }

    @Override
    protected DeclarationStyle getViolatingStyle() {
        DeclarationStyle.TYPED
    }
}
