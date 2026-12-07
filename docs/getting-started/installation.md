# Installation

The library is published to Maven Central with the group id `de.sayayi.lib`. The core API is the artifact
`stage-runner`; the Spring integration is published as a separate artifact for each supported Spring Framework major
version. The library requires Java 21 or newer.

## Dependency

The core API has no runtime dependencies, so a single dependency declaration is sufficient.

=== "Gradle (Groovy)"

    ```groovy title="build.gradle"
    dependencies {
      // adds the Stage Runner core API to the application
      implementation 'de.sayayi.lib:stage-runner:0.4.2'
    }
    ```

=== "Gradle (Kotlin)"

    ```kotlin title="build.gradle.kts"
    dependencies {
      // adds the Stage Runner core API to the application
      implementation("de.sayayi.lib:stage-runner:0.4.2")
    }
    ```

=== "Maven"

    ```xml title="pom.xml"
    <!-- adds the Stage Runner core API to the application -->
    <dependency>
      <groupId>de.sayayi.lib</groupId>
      <artifactId>stage-runner</artifactId>
      <version>0.4.2</version>
    </dependency>
    ```

The Spring integration is contained in the artifacts `stage-runner-spring5`, `stage-runner-spring6` and
`stage-runner-spring7`, which add the core API transitively. They are described in
[Spring Integration Setup](../spring/setup.md).

## Module Declaration

The library is the named module `de.sayayi.lib.stagerunner`. A modular application requires it in its module
declaration. The core API needs no further module settings: stage functions are plain lambdas or classes of the
application, and the library does not access them reflectively.

```java title="module-info.java"
// grants the application module access to the Stage Runner API
module com.example.roastery {
  requires de.sayayi.lib.stagerunner;
}
```

The module exports the packages `de.sayayi.lib.stagerunner`, `de.sayayi.lib.stagerunner.exception` and
`de.sayayi.lib.stagerunner.spi`, which are described in the
[Javadoc](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/module-summary.html).
The Spring integration is the separate module `de.sayayi.lib.stagerunner.spring`, whose module settings are described
in [Spring Integration Setup](../spring/setup.md#module-declaration).
