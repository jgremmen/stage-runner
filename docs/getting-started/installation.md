# Installation

The library is published to Maven Central with the group id `de.sayayi.lib` and the artifact id `stage-runner`. It
requires Java 21 or newer.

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

The same artifact contains the Spring integration. Its dependencies, Spring Framework and Byte Buddy, are declared as
optional and are therefore not added to the application. Applications using only the core API do not need them. The
dependencies required for the Spring integration are listed in [Spring Integration Setup](../spring/setup.md).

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
`de.sayayi.lib.stagerunner.spi` for the core API, as well as two packages for the Spring integration. All exported
packages are described in the [Javadoc](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/module-summary.html).
The Spring integration requires additional `opens` and `requires` clauses, which are described in
[Spring Integration Setup](../spring/setup.md).
