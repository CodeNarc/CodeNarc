---
layout: default
title: CodeNarc - Spock Rules
---

# Spock Rules  ("*rulesets/spock.xml*")

*This rule set was introduced in CodeNarc 4.1.0.* The **SpockIgnoreRestUsed**, **SpockMissingAssert** and
**SpockUseVerifyEach** rules moved here from the [JUnit](./codenarc-rules-junit.html) rule set; their entries in
*rulesets/junit.xml* are disabled by default and will be removed in a future release.


## SpockIgnoreRestUsed Rule

*Since CodeNarc 0.14*

If Spock's `@IgnoreRest` annotation appears on any method, all non-annotated test methods are not executed.
This behaviour is almost always unintended. It's fine to use @IgnoreRest locally during development, but when
committing code, it should be removed.

The *specificationClassNames* and *specificationSuperclassNames* properties determine which classes are considered
Spock *Specification* classes.

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |

Example of violations:

```
    public class MySpec extends spock.lang.Specification {
        @spock.lang.IgnoreRest
        def "my first feature"() {
            expect: false
        }

        def "my second feature"() {
            given: def a = 2

            when: a *= 2

            then: a == 4
        }
    }
```


## SpockMissingAssert Rule

*Since CodeNarc 3.3.0*

Spock treats all expressions on the first level of a then or expect block as an implicit assertion.
However, everything inside if/for/switch/... blocks is not an implicit assert, just a useless comparison - unless it is
inside a `with`, `verifyAll` or `verifyEach` closure, which turns *every* expression of its closure into a condition,
nested ones included.

This rule finds such expressions, where an explicit call to `assert` would be required. Please note that the rule might
produce false positives, as it relies on method names to determine whether an expression has a boolean type or not.

Example of violations:

```
    public class MySpec extends spock.lang.Specification {
        def "test passes - does not behave as expected"() {
            expect:
            if (true) {
                true == false // violation - is inside an if block, and therefore not treated as an implicit assertion by spock
            }
        }

        def "test fails - behaves as expected"() {
            expect:
            if (true) {
                with(new Object()) {
                    true == false // no violation - expressions in with are treated as implicit assertions by spock
                }
            }
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockMissingReason Rule

*Since CodeNarc 4.1.0*

Always document why a test is disabled. Without a clear reason, developers will leave an `@Ignore` in place rather than risk breaking something, permanently losing that test coverage.
Spock makes this easy by accepting a reason string on every skip annotation.

The rule reports the following annotations - on a feature method or on the specification class - when they state no
reason:

| Annotation          | Reason member |
|---------------------|---------------|
| `@Ignore`           | `value`       |
| `@PendingFeature`   | `reason`      |
| `@Isolated`         | `value`       |

A reason that is not a `String` literal - a GString, a constant reference, any other expression - always counts as
present; only a missing or blank literal is reported.
`@Retry` is not handled here, as it has no reason member.

`@Requires`, `@IgnoreIf` and `@PendingFeatureIf` accept a `reason` too, but a self-explanatory condition such as
`@IgnoreIf({ os.windows })` does not need one, and that is not a judgement CodeNarc can make.
These three are therefore only
checked when the *checkConditionalAnnotations* property is enabled, and listing them in *annotationNames* has no effect.

The advice in the message follows what the annotation actually means: `@Isolated` asks why the specification
must run in isolation rather than why it is disabled, and `@PendingFeature` asks why the feature is expected
to fail rather than treating it as skipped.

The *reasonRegex* property additionally requires the reason to match a pattern - set it to `SPOCK-\d+` to
require an issue id, or to `https?://` to require a link.
The reason has to *contain* a match, so `@Ignore("flaky on Windows, see SPOCK-1234")` satisfies `SPOCK-\d+`.
It applies only to the annotations named in *reasonRegexAnnotationNames*, and only to a reason that is a `String`
literal - the content of a GString or a constant reference cannot be inspected, so it always passes.
An annotation with no reason at all is reported for the missing reason alone, never twice.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        @Ignore                                             // violation - no reason given
        def "first feature"() {
            expect: false
        }

        @PendingFeature                                     // violation - no reason given
        def "second feature"() {
            expect: false
        }

        @Ignore("")                                         // violation - a blank reason is not a reason
        def "third feature"() {
            expect: false
        }

        @Ignore("flaky on Windows, see #1790")              // no violation
        def "fourth feature"() {
            expect: false
        }

        @PendingFeature(reason = "coalescing not implemented yet")   // no violation
        def "fifth feature"() {
            expect: false
        }

        @IgnoreIf({ os.windows })                           // no violation - unless checkConditionalAnnotations is enabled
        def "sixth feature"() {
            expect: false
        }
    }
```

Example of violations with *reasonRegex* set to `SPOCK-\d+`:

```
    @Isolated("needs the shared port")                      // no violation - not in reasonRegexAnnotationNames
    class MySpec extends spock.lang.Specification {
        @Ignore("flaky on Windows")                         // violation - the reason states no issue id
        def "first feature"() {
            expect: false
        }

        @Ignore("flaky on Windows, see SPOCK-1234")         // no violation
        def "second feature"() {
            expect: false
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| annotationNames             | Specifies one or more (comma-separated) simple annotation names that must state a reason. Teams can add their own project-specific skip annotations here. For an annotation that is not one of the built-in Spock ones, a value in either the `value` or the `reason` member counts as a reason. Has no effect on the conditional annotations, which *checkConditionalAnnotations* governs on its own. Setting this property replaces the default list, so a team adding its own names must specify the full list, including `Ignore, PendingFeature, Isolated`, if those should still be checked. | "Ignore, PendingFeature, Isolated" |
| checkConditionalAnnotations | If `true`, the conditional annotations - `@Requires`, `@IgnoreIf` and `@PendingFeatureIf` - must state a `reason` as well. | `false` |
| reasonRegex                 | If set, a stated reason must contain a match for this regular expression - use it to require an issue id (`SPOCK-\d+`) or a link (`https?://`). Unset by default, which leaves the content of a reason unchecked. Only a reason that is a `String` literal is matched. | `null` |
| reasonRegexAnnotationNames  | Specifies one or more (comma-separated) simple annotation names that *reasonRegex* applies to; only relevant when that property is set. The conditional annotations and `@Isolated` are excluded by default: their reason explains a standing condition (`@IgnoreIf(value = { os.windows }, reason = "no native lib on Windows")`) or an execution constraint (`@Isolated("needs the shared port")`), which is not work to be tracked. Setting this property replaces the default list, so a team adding its own names must specify the full list, including `Ignore, PendingFeature`, if those should still be checked. | "Ignore, PendingFeature" |
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUnnecessaryAssert Rule

*Since CodeNarc 4.1.0*

Spock treats every top-level expression of a `then:`, `expect:` or `filter:` block - and *every* expression of a
`with`, `verifyAll` or `verifyEach` closure, including the ones nested inside `if`/`for`/`while`/`switch`/`try` - as an
implicit condition. An explicit `assert` there is redundant: it compiles to the same condition and it obscures the fact
that the surrounding block is an assertion block.

This rule is the exact inverse of [SpockMissingAssert](#spockmissingassert-rule): it reports only where that rule stays
silent, and it never reports where that rule demands an explicit `assert`. In particular, an `assert` is *not* reported
when it

* carries a message (`assert result.valid : "after $stimulus"`, or Groovy's comma form
  `assert result.valid, "after $stimulus"`) - an implicit condition cannot carry one, so this is the documented way to
  add context,
* is in a block without implicit conditions (`given:`, `when:`, `cleanup:`, `where:`),
* is nested inside an `if`/`for`/`while`/`switch`/`try` statement of a `then:`/`expect:`/`filter:` block, where Spock
  does *not* add implicit conditions. Note that inside a `with`/`verifyAll`/`verifyEach` closure the same nesting *is*
  reported, because there Spock asserts every expression, not just the top-level ones,
* is inside a plain helper method,
* or is inside a closure that is not a `with`/`verifyAll`/`verifyEach` body - such as a stub or callback closure
  (`>> { assert ... }`) or an `each { assert ... }` closure, where the `assert` is what makes the check run at all.
  Only the unqualified Spock methods count here; `obj.with { }` is Groovy's `Object.with`, which does not add
  implicit conditions.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        def "test"() {
            expect:
            assert result == 42                       // violation - 'expect:' conditions are implicit

            when:
            def ship = launch()

            then:
            assert ship.launched                      // violation - 'then:' conditions are implicit
            with(ship) {
                assert registry == 'NCC 1701'         // violation - 'with' conditions are implicit
                if (warpCapable) {
                    assert warpFactor > 1             // violation - 'with' asserts nested expressions as well
                }
            }
            assert ship.crew : "after $stimulus"      // no violation - an implicit condition cannot carry a message
            if (ship.warpCapable) {
                assert ship.warpFactor > 1            // no violation - nested conditions of 'then:' are not implicit
            }
            ship.crew.each {
                assert it.certified                   // no violation - closure is not a 'with'/'verifyAll'/'verifyEach' body
            }
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUnnecessaryUnroll Rule

*Since CodeNarc 4.1.0*

Spock 2 unrolls data-driven features by default, so an `@Unroll` without a value is a no-op left over from
Spock 1.x. It is common in migrated code bases, where it is both noise and misleading to the next reader.

This rule reports an `@Unroll` with no member value, on a feature method or on a *Specification* class. An
`@Unroll("...")` or `@Unroll(value = "...")` carries the iteration-name template and is never reported.
`@Unroll("")` is *not* such a template: `Unroll.value()` already defaults to the empty String and Spock only uses a
pattern when it is non-empty, so that form is reported like the bare one. A member value that cannot be evaluated
from the source, such as a reference to a constant, is not reported.

The rule stays silent wherever a bare `@Unroll` still has an effect, that is when the *Specification* class that
declares the feature carries `@Rollup` - the bare `@Unroll` then re-enables unrolling for that one feature.

A `@Rollup` on a *superclass* does not count. Spock applies `@Unroll` and `@Rollup` per declaring class - neither is
inheritable - so a base specification's `@Rollup` covers only the features that base specification declares itself.

A `@Rollup` next to the `@Unroll` it would cancel out does not count either. Spock rejects that combination with an
`InvalidSpecException`, on a feature method as well as on a class, so such a specification cannot run in the first
place.

`@Rollup` on its own, and an `@Unroll` on anything that is not a feature method (a helper method, for example),
are never reported either.

Example of violations:

```
    @Unroll                                                      // violation - redundant on the class as well
    class MySpec extends spock.lang.Specification {
        @Unroll                                                  // violation - Spock 2 unrolls by default
        def "node version #version parses"() {
            expect: parse(version)
            where: version << ['1.0', '2.0']
        }

        @Unroll()                                                // violation - an empty member list is still bare
        def "another #version parses"() {
            expect: parse(version)
            where: version << ['1.0', '2.0']
        }

        @Unroll("")                                              // violation - the empty String is not a template
        def "yet another #version parses"() {
            expect: parse(version)
            where: version << ['1.0', '2.0']
        }

        @Unroll("#operator on #a and #b yields #expected")       // no violation - carries the iteration name
        def "arithmetic operators evaluate their operands"() {
            expect: evaluate(operator, a, b) == expected
            where: operator | a | b | expected
                   '+'      | 1 | 2 | 3
        }
    }

    @Rollup
    class RolledUpSpec extends spock.lang.Specification {
        @Unroll                                                  // no violation - re-enables unrolling for this feature
        def "node version #version parses"() {
            expect: parse(version)
            where: version << ['1.0', '2.0']
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |

**NOTE:** This rule assumes Spock 2 or later, where data-driven features are unrolled by default. On Spock 1.x every
bare `@Unroll` has an effect, so disable this rule there. A project can also flip the default the other way round,
with `unroll { ... }` / `runner { rollup ... }` in *SpockConfig.groovy*, which CodeNarc does not see; disable this
rule there too.


## SpockUseAutoCleanup Rule

*Since CodeNarc 4.1.0*

A `cleanup()` or `cleanupSpec()` method that closes a resource held in a field can be replaced by
Spock's `@AutoCleanup` annotation on that field. Unlike the hand-written fixture method, `@AutoCleanup` is null-safe,
it still closes the resource when an earlier statement of the cleanup method fails, and it is declared right next to
the resource.

The annotation calls `close()` by default; the named-method variant `@AutoCleanup("stop")` covers everything else:

```
    class MySpec extends spock.lang.Specification {
        @Shared
        @AutoCleanup("stop")
        WireMockServer server = new WireMockServer(options().dynamicPort())
    }
```

This rule is a heuristic - it recognizes a resource only by the name of the method being called. It reports only on
positively identified evidence, and stays silent whenever it cannot see the whole picture. In particular it does
*not* report

* a call on a field that is **not initialized at its declaration** (assigned in `setup()`, or declared `= null`),
  because the reader cannot verify from the declaration alone that the annotation is equivalent, nor a call on a
  field that this file does not declare - such as one inherited from a base specification in another file, which
  CodeNarc cannot resolve,
* a call on a **local variable** - a local cannot carry an annotation; a `cleanup:` block is the fix there,
* a call that is not a statement of the cleanup method itself - one guarded by an `if`, wrapped in a `try` or made
  from inside a closure is conditional or repeated, which `@AutoCleanup` is not,
* a call on a field that is already annotated with `@AutoCleanup`, or on a `static` field, which is not part of
  Spock's specification model,
* a call whose `@Shared`-ness does not match the fixture method: `cleanup()` corresponds to a plain field and
  `cleanupSpec()` to a `@Shared` field, since `@AutoCleanup` follows the lifecycle of the field it annotates,
* a call on a field that the cleanup method also **assigns** (`server.stop(); server = null`) - `@AutoCleanup` runs
  after the cleanup method and would no longer see the resource,
* a call **with arguments** (`server.stop(true)`) - `@AutoCleanup` can only call a no-argument method,
* anything inside a `cleanup:` **block** of a feature method - that is a different construct,
* a cleanup method containing **more than one** close-like call - whatever its receiver or arguments - because
  `@AutoCleanup` cleans up in reverse field declaration order and the equivalence of the two orders cannot be
  established automatically. Set `checkMultipleStatements` to `true` to report those as well.

A cleanup method that does other things besides closing - restoring state, deleting a file by path, resetting a
static, logging - is only reported for its single close-like call, never for the other statements. Note that
`@AutoCleanup` runs *after* the cleanup method, so review the resulting order before applying the fix.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        WireMockServer server = new WireMockServer(options().dynamicPort())
        Connection connection

        @Shared
        Cluster cluster = Cluster.start()

        def setup() {
            connection = DriverManager.getConnection(url)
        }

        def cleanup() {
            server.stop()                 // violation - use @AutoCleanup("stop") on the 'server' field
        }

        def cleanupSpec() {
            cluster.close()               // violation - use @AutoCleanup on the 'cluster' field
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| closeMethodNames            | Specifies one or more (comma-separated) names of no-argument methods that are considered to close a resource. Setting this property replaces the default list rather than adding to it, so a team adding its own names must repeat the default names it still wants reported. | "close,stop,shutdown,shutdownNow,dispose,destroy,disconnect,release,quit,terminate,delete,deleteDir" |
| checkMultipleStatements     | If `true`, also reports when the cleanup method contains more than one close-like call, accepting that `@AutoCleanup` cleans up in reverse field declaration order. | `false` |
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUseCollectionCondition Rule

*Since CodeNarc 4.1.0*

Comparing two `Set` coercions - `result as Set == expected as Set` - is the plain Groovy way to compare two collections
order-independently, but the coercion on both sides is noise. Spock's collection conditions state the
order-independent comparison directly, with less syntax: `result =~ expected` instead of `result as Set == expected as Set`.

Spock has two collection conditions, and they are *not* the same:

* `x =~ y` - lenient: converts both sides to a `Set` and compares them - exactly what `x as Set == y as Set` does.
* `x ==~ y` - strict: `x` holds exactly the elements of `y`, in any order, including how often each one occurs.

The violation message recommends `=~`, which preserves the semantics of the original comparison. Use `==~` instead where
duplicates should count.

This rule reports only the *syntactic* conversion forms, where the intent to compare order-independently is positively
visible in the source: `as Set` (also `HashSet`, `LinkedHashSet`, `TreeSet` and `SortedSet`), a `(Set) x` cast,
`toSet()` and `new HashSet(x)` / `new LinkedHashSet(x)`. A comparison of two values that merely *are* sets, such as
`expectedKeys == actualKeys`, is never reported - CodeNarc runs without a classpath and cannot tell a genuine `Set` from
any other value.

By default a violation is reported when either side of a `==` is such a conversion, e.g. `actual == expected as Set`.
Rewriting such a comparison to `=~` is the same check only if the other side already is a `Set`: `=~` converts both
sides, while in Groovy a `Set` never equals a `List`. `result as Set == [1, 2, 3]` is always false, whereas
`result =~ [1, 2, 3]` holds when `result` contains exactly those elements - such a comparison is most likely a bug that
`=~` fixes, but check what the original comparison was meant to do. Set `checkOneSidedConversion` to `false` to only
report comparisons that convert both sides.

**WARNING:** Spock only compares as sets when *both* operands are `Iterable` (on Spock 2.4+ also arrays). For any other
value `x =~ y` is a regular expression find of `y.toString()` in `x.toString()`, which may pass on wrong data. The rule
skips operands that are visibly not `Iterable` - a literal, `null`, a `GString`, an array, or a stream such as
`list.stream().toSet()` - but it cannot see the type of a variable. Only rewrite a comparison to `=~` when both sides are
collections.

The rule stays silent when

* the comparison is not at the top level of a `then:`, `expect:` or `filter:` block, nor anywhere inside a `with`,
  `verifyAll` or `verifyEach` closure - a coercion in `given:`, in a helper method, in a stub closure or nested inside
  an `if`/`for`/`while`/`switch`/`try` statement of a block is data preparation, not a condition. A `with`,
  `verifyAll` or `verifyEach` closure is checked wherever it appears - also in `given:` or in a helper method - and the
  nesting inside it still counts, because Spock treats every statement of the closure as a condition,
* the operator is anything other than `==` - `!=`, subset checks and `containsAll` have no `=~` equivalent,
* the `Set` conversion is only an argument, as in `assertThat(x as Set, ...)` or `foo(x as Set)`,
* a `Set` is constructed without converting anything, as in `result == new HashSet()` or `new HashSet(16)`, or with a
  `TreeSet` constructor, whose single argument may be a `Comparator`,
* either operand is visibly not `Iterable` (see the warning above), including a comparison with `null`.

An explicit `assert result as Set == expected as Set` is reported by
[SpockUnnecessaryAssert](#spockunnecessaryassert-rule) instead, so that no two rules report on the same line.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        def "test"() {
            given:
            def expected = [1, 2, 3] as Set          // no violation - data preparation, not a condition

            expect:
            result as Set == expected as Set         // violation - use result =~ expected
            result as Set == expected                // violation - use result =~ expected
            actual == expected as Set                // violation - use actual =~ expected
            ((Set) result) == ((Set) expected)       // violation - use result =~ expected
            result.toSet() == expected.toSet()       // violation - use result =~ expected
            new HashSet(result) == new HashSet(exp)  // violation - use result =~ exp
            result as Set == [1, 2, 3]               // violation - never true as written; result =~ [1, 2, 3]

            actualKeys == expectedKeys               // no violation - no visible coercion
            result as Set != expected as Set         // no violation - '=~' is not the inverse of '!='
            assertThat(result as Set, notNullValue()) // no violation - the coercion is an argument
            (result as Set) == null                  // no violation - 'result =~ null' throws
            'abc'.toSet() == expected                // no violation - '=~' on a String is a regex find
            list.stream().toSet() == expected        // no violation - '=~' on a Stream is a regex find
            if (detailed) {
                result as Set == expected as Set     // no violation - not an implicit condition
            }
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| checkOneSidedConversion     | If `true`, also reports a comparison that converts only one side, e.g. `actual == expected as Set`. If `false`, both sides must be converted. | `true` |
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |

**NOTE:** This rule requires Spock 2.1+, which introduces the `=~` and `==~` collection conditions. If you are using an older version of Spock, disable this rule.


## SpockUseRestoreSystemProperties Rule

*Since CodeNarc 4.1.0*

A specification that mutates system properties and does not restore them leaks that state into every specification
that runs after it, in a way that depends on the execution order and on whether the suite runs in parallel. The
failure that results shows up in a *different* specification, which is the most expensive kind of test failure to
diagnose.

Spock ships `@RestoreSystemProperties` for exactly this: it snapshots the system properties before and restores
them after the annotated feature - or, applied to the class, around every feature. This rule reports a mutation of
the system properties in a Spock specification - in a feature method, a fixture method or a helper method alike -
when neither the enclosing feature method, nor the specification class, nor a superclass declared in the same source
file carries that annotation. Spock ignores the annotation on a helper method and rejects it on a fixture method, so
it does not count there.

The annotation only wraps the iterations of a feature, which include `setup()` and `cleanup()`. Spock runs
`setupSpec()`, `cleanupSpec()`, `@Shared` field initializers, and the constructor and instance field initializers of
the specification outside of those iterations, so the annotation restores nothing they change. A mutation in
`setupSpec()`, `cleanupSpec()` or a constructor is therefore reported regardless of any annotation; move it into
`setup()` / `cleanup()` or into the feature itself, and annotate the feature or the class.

Reported mutations, all of which have to name the receiver `System` or `java.lang.System`:

* `System.setProperty(..)`, `System.clearProperty(..)`, `System.setProperties(..)`,
* an assignment whose target is rooted at `System.properties` / `System.getProperties()`, e.g.
  `System.properties['foo'] = 'bar'`, `System.properties.foo = 'bar'` or `System.properties = props`,
* a mutating call on `System.properties` / `System.getProperties()`, i.e. `setProperty`, `put`, `putAll`,
  `putIfAbsent`, `remove`, `clear`, `replace`, `replaceAll`, `merge`, `compute`, `computeIfAbsent`,
  `computeIfPresent`, `load`, `loadFromXML`, `putAt` or `leftShift`, including `System.properties << [foo: 'bar']`.

The rule reports only positively identified mutations, so it stays silent for reads (`System.getProperty('x')`,
`System.properties['x']`, `System.getenv(..)`), for anything that is not spelled out on `System` (a local alias such
as `def props = System.properties; props.put(..)`, a call with an implicit receiver such as
`System.properties.with { put(..) }`, or an unrelated object that happens to have a `properties` property), and for a
mutation outside any method, such as a field initializer - even though, as described above, no annotation restores
what a field initializer changes.

CodeNarc runs without a classpath, so a base specification declared in *another* file cannot be resolved and its
`@RestoreSystemProperties` cannot be seen; a subclass of such a base specification is reported. Suppress those with
`@SuppressWarnings('SpockUseRestoreSystemProperties')` on the method or class, or with the rule's `doNotApplyToClassNames`
/ `doNotApplyToFileNames` properties.

A specification that saves and restores the properties by hand in `setup()` / `cleanup()` is reported as well, since
the rule cannot distinguish that from an unrestored mutation. Prefer replacing such custom handling with
`@RestoreSystemProperties`: it is shorter, it also restores properties the test did not expect to change, and Spock
takes it into account when running specifications in parallel.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        def "leaks the property"() {
            given:
            System.setProperty('user.language', 'de')      // violation
            System.properties['user.region'] = 'DE'        // violation

            expect:
            System.getProperty('user.language') == 'de'    // no violation - a read

            cleanup:
            System.clearProperty('user.language')          // violation - restoring by hand is still a mutation
        }

        @spock.util.environment.RestoreSystemProperties
        def "restores the property"() {
            given:
            System.setProperty('user.language', 'de')      // no violation - the annotation restores it

            expect:
            Locale.default != null
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUseTempDir Rule

*Since CodeNarc 4.1.0*

Spock's own `@TempDir` is the lifecycle-correct temporary directory: one per iteration by default, one per
specification when combined with `@Shared`, and always deleted afterwards. The alternatives leak.
`@Rule TemporaryFolder` is a JUnit 4 carry-over that only works through Spock's JUnit rule interop, and
`File.createTempDir()` / `Files.createTempDirectory(..)` are never cleaned up at all unless somebody
hand-writes a `cleanup:` block for them.

The rule reports two distinct shapes, with distinct messages, because the fixes differ in effort:

1. a `@Rule` or `@ClassRule` field whose type - or whose initializer - is `TemporaryFolder`, and
2. a call that creates a file or directory in the JVM-wide default temporary directory:
   `File.createTempDir(..)`, `File.createTempFile(prefix, suffix)`,
   `Files.createTempDirectory(prefix)`, `Files.createTempFile(prefix, suffix)`, and
   `new File(System.getProperty('java.io.tmpdir'), ..)`.

The second shape can be switched off with *checkAdHocCreation*, which leaves only the `TemporaryFolder`
fields reported.

Because CodeNarc runs without a classpath, the receiver of an ad-hoc creation call is matched textually
against `File` and `Files`, and only calls that positively select the default temporary directory are
reported. A call that is handed an explicit target directory - most importantly a `@TempDir` field or
parameter, such as `Files.createTempFile(tempDir, 'a', 'b')` - is left alone. The overloads are told
apart by their argument count, except where `Files` takes trailing `FileAttribute` varargs: there a call
with extra arguments is only reported when its first argument is a String literal, as in
`Files.createTempDirectory('x', attribute)`. This is a heuristic rule: it cannot tell whether a variable
in that first position holds a prefix or a directory, which is why it stays silent whenever the evidence
is not positively there.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        @Rule
        TemporaryFolder tempFolder = new TemporaryFolder()      // violation - use a '@TempDir' field

        @TempDir
        File tempDir                                            // no violation - this is the fix

        def "test"() {
            given:
            def a = File.createTempDir()                        // violation - not cleaned up automatically
            def b = Files.createTempDirectory('x')              // violation - not cleaned up automatically
            def c = new File(System.getProperty('java.io.tmpdir'), 'x')  // violation - not cleaned up automatically
            def d = new File(tempDir, 'sub')                    // no violation - inside the '@TempDir'
            def e = Files.createTempFile(tempDir.toPath(), 'a', 'b')     // no violation - inside the '@TempDir'

            expect:
            a != null
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| checkAdHocCreation          | If `true`, also report calls that create a file or directory in the JVM-wide default temporary directory, such as `File.createTempDir()` or `Files.createTempDirectory('x')`. If `false`, only `@Rule`/`@ClassRule` `TemporaryFolder` fields are reported. | `true` |
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUseTypedMock Rule (disabled)

*Since CodeNarc 4.1.0*

**NOTE:** This rule is disabled by default (i.e., by setting its *enabled* property to *false*), because it enforces one of two equivalent styles.
To use it, enable either this rule or [SpockUseUntypedMock](#spockuseuntypedmock-rule-disabled), but not both.

Spock takes the type of a mock either from a class argument, `def subscriber = Mock(Subscriber)`, or from the declared type of the variable it is assigned to, `Subscriber subscriber = Mock()`.
This rule enforces the second, typed form, which gives the IDE and the static type checker the type of the variable.
This is a code style rule, not a correctness rule: both forms create the same mock, and the rule only makes a code base consistent.
The only difference is that a typed variable restricts what can later be assigned to it.
It applies to `Mock`, `Stub`, `Spy`, `GroovyMock`, `GroovyStub` and `GroovySpy`, in fields and local variables alike.

This rule conflicts with [SpockUseUntypedMock](#spockuseuntypedmock-rule-disabled), which enforces the opposite form.
Enable only one of them: the two rules are mutually exclusive, so a declaration is never reported by both.

A declaration is only reported when it can be rewritten without changing its meaning, that is when it is declared without a type (`def`, `var` or a bare `final`) and the factory method is called without a receiver and with exactly one class argument.
Named arguments such as `name:` or `constructorArgs:` and an initializer closure do not matter, because Spock has a typed overload for each of them: `def logger = Mock(Logger) { info(_) >> null }` becomes `Logger logger = Mock { info(_) >> null }`.
A call with an argument that is not a class literal, such as `Spy(instance)`, is not reported.
A declaration that already has a type, such as `Subscriber subscriber = Mock(Subscriber)`, is not reported by this rule, even though it names the type twice; [SpockUseUntypedMock](#spockuseuntypedmock-rule-disabled) reports it.
Because CodeNarc runs without a classpath, an argument counts as a class literal when it is a name, optionally qualified or followed by `.class`, that starts with an upper-case letter and contains no underscore; `Mock(SUBSCRIBER_TYPE)` is taken to be a constant and is not reported.
Because `Spy` and `GroovySpy` also take an instance, their argument is taken to be a constant when its last part is all upper-case, as in `Spy(INSTANCE)`, `Spy(Singleton.INSTANCE)` or `Spy(Color.RED)`, unless it is qualified by a package, as in `Spy(java.net.URL)`.
So a bare or nested all upper-case type, such as `Spy(URL)` or `Spy(Outer.URL)`, is not reported.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        def subscriber = Mock(Subscriber)                   // violation
        Publisher publisher = Stub()                        // no violation

        def "feature"() {
            given:
            def repository = Spy(Repository)                // violation
            def logger = Mock(Logger) { info(_) >> null }   // violation
            def named = Mock(Subscriber, name: 'named')     // violation
            def spy = Spy(subscriber) { receive(_) >> 1 }   // no violation - spies on an instance
            expect:
            subscriber
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUseTypedThrown Rule (disabled)

*Since CodeNarc 4.1.0*

**NOTE:** This rule is disabled by default (i.e., by setting its *enabled* property to *false*), because it enforces one of two equivalent styles.
To use it, enable either this rule or [SpockUseUntypedThrown](#spockuseuntypedthrown-rule-disabled), but not both.

Spock takes the type of an expected exception either from a class argument, `def e = thrown(IOException)`, or from the declared type of the variable it is assigned to, `IOException e = thrown()`.
This rule enforces the second, typed form, which gives the IDE and the static type checker the type of the variable.
This is a code style rule, not a correctness rule: both forms expect the same exception, and the rule only makes a code base consistent.
The only difference is that a typed variable restricts what can later be assigned to it.

This rule conflicts with [SpockUseUntypedThrown](#spockuseuntypedthrown-rule-disabled), which enforces the opposite form.
Enable only one of them: the two rules are mutually exclusive, so a declaration is never reported by both.

A declaration is only reported when it is declared without a type (`def`, `var` or a bare `final`) and `thrown()` is called without a receiver and with exactly one class argument.
A `thrown(IOException)` whose result is not assigned, `notThrown(..)` and `noExceptionThrown()` are not reported, because they have no typed form.
A declaration that already has a type, such as `IOException e = thrown(IOException)`, is not reported by this rule, even though it names the type twice; [SpockUseUntypedThrown](#spockuseuntypedthrown-rule-disabled) reports it.
Because CodeNarc runs without a classpath, an argument counts as a class literal when it is a name, optionally qualified or followed by `.class`, that starts with an upper-case letter and contains no underscore; `thrown(EXPECTED_TYPE)` is taken to be a constant and is not reported.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        def "feature"() {
            when:
            stack.pop()

            then:
            def e = thrown(EmptyStackException)             // violation
            EmptyStackException f = thrown()                // no violation
            thrown(EmptyStackException)                     // no violation - not assigned
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUseUntypedMock Rule (disabled)

*Since CodeNarc 4.1.0*

**NOTE:** This rule is disabled by default (i.e., by setting its *enabled* property to *false*), because it enforces one of two equivalent styles.
To use it, enable either this rule or [SpockUseTypedMock](#spockusetypedmock-rule-disabled), but not both.

Spock takes the type of a mock either from a class argument, `def subscriber = Mock(Subscriber)`, or from the declared type of the variable it is assigned to, `Subscriber subscriber = Mock()`.
This rule enforces the first, untyped form, which keeps the mocked type next to the factory method, where `Mock`, `Stub` and `Spy` read alike.
This is a code style rule, not a correctness rule: both forms create the same mock, and the rule only makes a code base consistent.
The only difference is that a typed variable restricts what can later be assigned to it.
It applies to `Mock`, `Stub`, `Spy`, `GroovyMock`, `GroovyStub` and `GroovySpy`, in fields and local variables alike.

This rule conflicts with [SpockUseTypedMock](#spockusetypedmock-rule-disabled), which enforces the opposite form.
Enable only one of them: the two rules are mutually exclusive, so a declaration is never reported by both.

A declaration with a type is reported when the factory method is called without a receiver and either without arguments or with exactly the declared type as its only argument; the latter, such as `Subscriber subscriber = Mock(Subscriber)`, names the type twice.
A declaration is not reported when rewriting it would change its meaning: when the argument names a different type than the declaration (`Subscriber subscriber = Mock(LoggingSubscriber)`), when the declared type has generics (`List<String> list = Mock()`), when the declared type is `Object`, or when the call has an argument that is not a class literal, such as `Spy(instance)`.
Because CodeNarc runs without a classpath, types are compared by their simple name, so `a.Subscriber subscriber = Mock(b.Subscriber)` counts as naming the type twice.
Named arguments such as `name:` or `constructorArgs:` and an initializer closure do not matter, because Spock has an untyped overload for each of them: `Logger logger = Mock { info(_) >> null }` becomes `def logger = Mock(Logger) { info(_) >> null }`.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        Subscriber subscriber = Mock()                      // violation
        def publisher = Stub(Publisher)                     // no violation

        def "feature"() {
            given:
            Repository repository = Spy(Repository)         // violation - the type is named twice
            Logger logger = Mock(name: 'log') { info(_) >> null }   // violation
            Subscriber logging = Mock(LoggingSubscriber)    // no violation - different types
            List<String> names = Mock()                     // no violation - generics
            expect:
            subscriber
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUseUntypedThrown Rule (disabled)

*Since CodeNarc 4.1.0*

**NOTE:** This rule is disabled by default (i.e., by setting its *enabled* property to *false*), because it enforces one of two equivalent styles.
To use it, enable either this rule or [SpockUseTypedThrown](#spockusetypedthrown-rule-disabled), but not both.

Spock takes the type of an expected exception either from a class argument, `def e = thrown(IOException)`, or from the declared type of the variable it is assigned to, `IOException e = thrown()`.
This rule enforces the first, untyped form, which reads the same as the unassigned `thrown(IOException)`.
This is a code style rule, not a correctness rule: both forms expect the same exception, and the rule only makes a code base consistent.
The only difference is that a typed variable restricts what can later be assigned to it.

This rule conflicts with [SpockUseTypedThrown](#spockusetypedthrown-rule-disabled), which enforces the opposite form.
Enable only one of them: the two rules are mutually exclusive, so a declaration is never reported by both.

A declaration with a type is reported when `thrown()` is called without a receiver and either without arguments or with exactly the declared type as its only argument; the latter, such as `IOException e = thrown(IOException)`, names the type twice.
A declaration whose argument names a different type than the declaration, such as `IOException e = thrown(FileNotFoundException)`, and a declaration of type `Object` are not reported.
Because CodeNarc runs without a classpath, types are compared by their simple name, so `a.MyException e = thrown(b.MyException)` counts as naming the type twice.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        def "feature"() {
            when:
            stack.pop()

            then:
            EmptyStackException e = thrown()                        // violation
            EmptyStackException f = thrown(EmptyStackException)     // violation - the type is named twice
            def g = thrown(EmptyStackException)                     // no violation
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |


## SpockUseVerifyEach Rule

*Since CodeNarc 3.7.0*

Checks for `.every`, `.each`, `.eachWithIndex`, or `.forEach` calls containing assertions in Spock specifications
that should use Spock 2.4's `verifyEach` instead. Using `verifyEach` provides better per-item failure diagnostics
by collecting all failures individually rather than failing fast on the first item.

In `then:` and `expect:` blocks, the rule detects:
- `.every { booleanExpr }` — implicit boolean assertion
- `.each`/`.eachWithIndex`/`.forEach` with closures containing `assert` statements or boolean expressions

When `checkAllBlocks` is enabled (the default), the rule also detects `.each`/`.eachWithIndex`/`.forEach` with
explicit `assert` statements in other blocks (e.g., `given:`, `when:`) and in helper methods.

Example of violations:

```
    class MySpec extends spock.lang.Specification {
        def "test"() {
            given:
            def list = [1, 2, 3]

            expect:
            list.every { it > 0 }                   // violation - use verifyEach(list) { it > 0 }
            list.each { assert it > 0 }              // violation - use verifyEach(list) { it > 0 }
            list.eachWithIndex { item, i ->
                assert item > 0                      // violation - use verifyEach(list) { item, i -> item > 0 }
            }
            list.forEach { assert it > 0 }           // violation - use verifyEach(list) { it > 0 }
        }
    }
```

| Property                    | Description            | Default Value    |
|-----------------------------|------------------------|------------------|
| checkAllBlocks              | If `true`, also checks blocks other than `then:` and `expect:` (and helper methods) for `.each`/`.eachWithIndex`/`.forEach` with explicit `assert` statements. | `true` |
| specificationClassNames     | Specifies one or more (comma-separated) class names that should be treated as Spock Specification classes. The class names may optionally contain wildcards (*,?), e.g. "*Spec". | `null` |
| specificationSuperclassNames| Specifies one or more (comma-separated) class names that should be treated as Spock Specification superclasses. In other words, a class that extends a matching class name is considered a Spock Specification . The class names may optionally contain wildcards (*,?), e.g. "*Spec". | "*Specification" |

**NOTE:** This rule requires Spock 2.4+ which introduces the `verifyEach` method. If you are using an older version of Spock, disable this rule.

