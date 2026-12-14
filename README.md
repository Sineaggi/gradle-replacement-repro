# `replacedBy` NPE in Gradle 9.10.0-milestone-1

Dependency resolution fails with a `NullPointerException` in
`ModuleResolveState.markInModuleConflict` when a module replacement (`replacedBy`) pairs
these two modules:

- a module that has a dependency constraint and is reached transitively
- a replacement module that is declared directly

Gradle 9.9.4 resolves the same build without error.

## Reproduce

```bash
./gradlew dependencies --configuration compileClasspath --stacktrace
```

The wrapper uses 9.10.0-milestone-1. The bundled `repo/` directory is a local Maven
repository with three POM-only modules, so the build does not need network access
beyond downloading the Gradle distribution.

| Module | Dependencies |
|---|---|
| `org.example:runtime:1.0` | `org.example:core:1.0` |
| `org.example:core:1.0` | none |
| `org.legacy:core:1.0` | none |

`build.gradle.kts` declares a constraint on `org.example:core`, depends on
`org.example:runtime` and `org.legacy:core`, and declares `org.example:core` as
`replacedBy("org.legacy:core")`.

## Expected

Resolution succeeds, as on 9.9.4. `org.example:core` is replaced by `org.legacy:core:1.0`.

To compare, run the build with 9.9.4:

```bash
./gradlew wrapper --gradle-version 9.9.4 && ./gradlew dependencies --configuration compileClasspath
```

## Actual

```
> Could not resolve all dependencies for configuration ':compileClasspath'.
Caused by: java.lang.NullPointerException: Cannot invoke "org.gradle.api.internal.artifacts.ivyservice.resolveengine.graph.builder.ComponentState.getNodes()" because "this.selected" is null
	at org.gradle.api.internal.artifacts.ivyservice.resolveengine.graph.builder.ModuleResolveState.markInModuleConflict(ModuleResolveState.java:223)
	at org.gradle.api.internal.artifacts.ivyservice.resolveengine.graph.conflicts.DefaultModuleConflictHandler.registerCandidate(DefaultModuleConflictHandler.java:55)
	at org.gradle.api.internal.artifacts.ivyservice.resolveengine.graph.builder.DependencyGraphBuilder.performSelection(DependencyGraphBuilder.java:259)
```

## What is required

Removing any of these makes resolution succeed on 9.10.0-milestone-1:

- the constraint on `org.example:core`
- the transitive path: declaring `org.example:core` directly instead of through
  `org.example:runtime` resolves fine
- the `replacedBy` rule

A platform is not required, and the order of the two `implementation` declarations
does not matter.

## Likely cause

In 9.9.4, `ConflictContainer.newElement` returned early for a module with no candidate
versions:

```java
if (candidates.isEmpty()) {
    return null;
}
```

The 9.10 rewrite ("Resolve module conflicts from the replacing module", `9776eac1c7`)
records every module in `seen` whether or not it has a selection. A module whose
selection is still pending can therefore become a conflict participant.
`DefaultModuleConflictHandler.registerCandidate` then calls `markInModuleConflict()` on
every participant, and that method dereferences `selected`. Its only guard is an
`assert`, which is disabled at runtime.

This analysis comes from reading the source, not from a debugger. The same code is on
`master` as of 2026-12-11.
