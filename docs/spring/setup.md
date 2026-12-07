# Setup

The Spring integration is published separately from the core API, as one artifact for each supported Spring
Framework major version. This page describes the dependencies, the compiler setting and the module declaration the
integration requires. A complete application is shown in [Minimal Application](index.md#minimal-application).
## Dependencies

The application declares the artifact matching its Spring Framework version. All artifacts provide the same API:

/// define
`stage-runner-spring5`

- Spring Framework 5.3.

`stage-runner-spring6`

- Spring Framework 6.

`stage-runner-spring7`

- Spring Framework 7.0 and 7.1.
///

Each artifact adds its dependencies to the application transitively:

/// define
Stage Runner

- The core API, artifact `stage-runner`.

Spring Framework

- `spring-context` in the version range of the artifact. The integration uses `spring-core`, `spring-beans` and
  `spring-aop`, all of which `spring-context` includes.

Byte Buddy

- Versions 1.15 up to 1.18. The integration generates a class for each stage function method and the
  implementation of the stage runner interface with Byte Buddy.
///

=== "Gradle (Groovy)"

    ```groovy title="build.gradle"
    dependencies {
      // Stage Runner with its Spring integration for Spring Framework 7
      implementation 'de.sayayi.lib:stage-runner-spring7:0.5.0'
    }
    ```

=== "Gradle (Kotlin)"

    ```kotlin title="build.gradle.kts"
    dependencies {
      // Stage Runner with its Spring integration for Spring Framework 7
      implementation("de.sayayi.lib:stage-runner-spring7:0.5.0")
    }
    ```

=== "Maven"

    ```xml title="pom.xml"
    <!-- Stage Runner with its Spring integration for Spring Framework 7 -->
    <dependency>
      <groupId>de.sayayi.lib</groupId>
      <artifactId>stage-runner-spring7</artifactId>
      <version>0.5.0</version>
    </dependency>
    ```

Applications whose build manages the versions of Spring and Byte Buddy, for example through a BOM, keep control over
the exact versions; the artifact only declares the supported version ranges.

## Parameter Names

The integration matches data entries to parameters by name in two places. The parameters of the stage runner interface
method define the names of the data entries. The parameters of a stage function method are bound to the data entries
with the same names. Both require the parameter names in the class files, which the compiler only includes with the
option `-parameters`.

Without parameter names, the integration behaves as follows:

/// define
Stage runner interface

- A parameter without a name given by `@Data` cannot be mapped to a data entry. Creating the
  `StageRunnerFactoryProcessor` fails with a `StageRunnerConfigurationException` stating that the data name cannot be
  detected.

Stage function methods

- A parameter without `@Data` is bound by type only. This works as long as each parameter type matches a single data
  entry. Two data entries of the same type, or a type matching several entries, make the binding ambiguous, and
  startup fails with a `StageRunnerConfigurationException` which suggests compiling with `-parameters`.
///

Annotating every parameter with `@Data` and a name removes the dependency on parameter names, but makes the code
more verbose. Compiling with `-parameters` is the recommended setup. The build plugins of Spring Boot enable it by
default. Other builds enable it as follows:

=== "Gradle (Groovy)"

    ```groovy title="build.gradle"
    // includes parameter names in the class files
    tasks.withType(JavaCompile).configureEach {
      options.compilerArgs.add '-parameters'
    }
    ```

=== "Gradle (Kotlin)"

    ```kotlin title="build.gradle.kts"
    // includes parameter names in the class files
    tasks.withType<JavaCompile>().configureEach {
      options.compilerArgs.add("-parameters")
    }
    ```

=== "Maven"

    ```xml title="pom.xml"
    <!-- includes parameter names in the class files -->
    <plugin>
      <groupId>org.apache.maven.plugins</groupId>
      <artifactId>maven-compiler-plugin</artifactId>
      <configuration>
        <parameters>true</parameters>
      </configuration>
    </plugin>
    ```

## Module Declaration

The Spring integration is the module `de.sayayi.lib.stagerunner.spring`. It requires the core module
`de.sayayi.lib.stagerunner` transitively, so an application module which requires the integration module can use the
core API without a further `requires` clause. The Spring modules and Byte Buddy are not required transitively. An
application module declares `requires` clauses for the Spring modules it uses itself, such as `spring.context` in the
example below. The logging module required by the integration depends on the Spring Framework version: `spring.jcl`
for Spring Framework 5 and 6, and `org.apache.commons.logging` for Spring Framework 7.

The packages of the application must be open to the integration module, because the integration defines its generated
classes in the packages of the classes they belong to. The implementation of the stage runner interface is defined in
the package of the interface. Each generated stage function is defined in the package of the class declaring the
stage function method. For an inherited method, this is the superclass or interface declaring it. For a bean exposed
as JDK dynamic proxy, it is the interface through which the method is invoked. These packages must be open to
`de.sayayi.lib.stagerunner.spring`. Otherwise, startup fails with a `StageRunnerConfigurationException` which names
the package.

Defining the generated classes in these packages allows stage runner interfaces, bean classes and parameter types to be
package-private. The following module declaration fits the [Minimal Application](index.md#minimal-application) example.
The stage runner interface is located in `com.example.roastery.delivery`, the beans in
`com.example.roastery.delivery.steps`. The packages are also opened to the Spring modules which access the beans and the
configuration class reflectively.

```java title="module-info.java"
// application module using the Spring integration
module com.example.roastery {
  requires de.sayayi.lib.stagerunner.spring;
  requires spring.context;

  opens com.example.roastery.delivery to  // (1)!
      de.sayayi.lib.stagerunner.spring;

  opens com.example.roastery.delivery.steps to  // (2)!
      de.sayayi.lib.stagerunner.spring, spring.core, spring.beans;

  opens com.example.roastery.config to  // (3)!
      spring.core, spring.beans, spring.context;
}
```

1.  The package of the stage runner interface `DeliveryPipeline`. The integration defines the implementation of the
    interface in this package.
2.  The package of the beans `ShippingService` and `CustomerNotifier`. The integration defines the generated stage
    functions of their methods in this package, while the Spring modules create the beans.
3.  The package of the configuration class. It is only accessed by Spring, not by the integration.

## Class Loaders

The integration defines each generated class in the class loader of the class it belongs to: the implementation of
the stage runner interface in the class loader of the interface, and each stage function in the class loader of the
class declaring the stage function method. The generated classes refer to the library and to Spring, so these class
loaders must be able to load both.

In a flat class path, this is always the case. In hierarchical class loader setups, such as application servers or
plugin systems, the library and Spring must be visible to the class loaders of the application classes. A class loader
which cannot load them makes startup fail with a `StageRunnerConfigurationException` which names the class loader and
the affected class.
