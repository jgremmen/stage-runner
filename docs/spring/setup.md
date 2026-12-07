# Setup

The Spring integration is part of the `stage-runner` artifact, but depends on libraries which the core API does not
need. This page describes the dependencies, the compiler setting and the module declaration the integration
requires. A complete application is shown in [Minimal Application](index.md#minimal-application).

## Dependencies

The integration requires Spring Framework at run time and, in its default configuration, Byte Buddy. The library
declares both as optional dependencies, so they are not added to the application automatically, and the application
declares them itself:

/// define
Spring Framework

- Versions 5.3 up to 7.1 are supported. The integration uses `spring-core`, `spring-beans` and `spring-aop`, all of
  which `spring-context` includes.

Byte Buddy

- Versions 1.15 up to 1.18 are supported. Byte Buddy is used by the two default builders of the integration: the
  default stage function builder generates a class for each stage function method, and the default stage runner proxy
  builder generates the implementation of the stage runner interface.
///

Byte Buddy is required as long as at least one of the default builders is used. Without it, startup fails because a
Byte Buddy class cannot be found. An application which replaces both builders, using
`setStageFunctionBuilder` and `setStageRunnerProxyBuilder` of the processor, does not need Byte Buddy, provided its own
builders do not use it either. Replacing only one builder is not sufficient. Custom builders are described in
[Extending the Integration](extending.md).

=== "Gradle (Groovy)"

    ```groovy title="build.gradle"
    dependencies {
      // Stage Runner with the dependencies of its Spring integration
      implementation 'de.sayayi.lib:stage-runner:0.4.2'
      implementation 'org.springframework:spring-context:7.1.0'
      implementation 'net.bytebuddy:byte-buddy:1.18.17'
    }
    ```

=== "Gradle (Kotlin)"

    ```kotlin title="build.gradle.kts"
    dependencies {
      // Stage Runner with the dependencies of its Spring integration
      implementation("de.sayayi.lib:stage-runner:0.4.2")
      implementation("org.springframework:spring-context:7.1.0")
      implementation("net.bytebuddy:byte-buddy:1.18.17")
    }
    ```

=== "Maven"

    ```xml title="pom.xml"
    <!-- Stage Runner with the dependencies of its Spring integration -->
    <dependency>
      <groupId>de.sayayi.lib</groupId>
      <artifactId>stage-runner</artifactId>
      <version>0.4.2</version>
    </dependency>
    <dependency>
      <groupId>org.springframework</groupId>
      <artifactId>spring-context</artifactId>
      <version>7.1.0</version>
    </dependency>
    <dependency>
      <groupId>net.bytebuddy</groupId>
      <artifactId>byte-buddy</artifactId>
      <version>1.18.17</version>
    </dependency>
    ```

Applications whose build already manages the versions of Spring and Byte Buddy declare the dependencies without a
version.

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

With the default builders, an application on the module path needs two settings beyond those of the
[core API](../getting-started/installation.md#module-declaration):

/// define
Byte Buddy must be resolved

- The library module requires Byte Buddy only statically, so the module system does not resolve it on its own. The
  application module requires `net.bytebuddy`, or the application is started with `--add-modules net.bytebuddy`.
  Otherwise, startup fails with a `NoClassDefFoundError` for a Byte Buddy class.

Packages must be open to the library

- The default builders define the generated classes in the packages of the classes they belong to. The implementation of
  the stage runner interface is defined in the package of the interface. Each generated stage function is defined in the
  package of the class declaring the stage function method. These packages must be open to `de.sayayi.lib.stagerunner`.
  Otherwise, startup fails with a `StageRunnerConfigurationException` which names the package.
///

Defining the generated classes in these packages allows stage runner interfaces, bean classes and parameter types to be
package-private. The following module declaration fits the [Minimal Application](index.md#minimal-application) example.
The stage runner interface is located in `com.example.roastery.delivery`, the beans in
`com.example.roastery.delivery.steps`. The packages are also opened to the Spring modules which access the beans and the
configuration class reflectively.

```java title="module-info.java"
// application module using the Spring integration
module com.example.roastery {
  requires de.sayayi.lib.stagerunner;
  requires net.bytebuddy;
  requires spring.context;

  // package of the stage runner interface
  opens com.example.roastery.delivery to de.sayayi.lib.stagerunner;

  // package of the beans with stage functions
  opens com.example.roastery.delivery.steps to
      de.sayayi.lib.stagerunner, spring.core, spring.beans;

  opens com.example.roastery.config to
      spring.core, spring.beans, spring.context;
}
```

/// note | Apache Commons Logging with Spring 7
Spring Framework 7 logs through Apache Commons Logging 1.3, whose jar contains an explicit module descriptor. Unlike
the Spring jars, which are automatic modules, it is not resolved automatically. An application on the module path
adds `requires org.apache.commons.logging` to its module declaration or starts with
`--add-modules org.apache.commons.logging`. This is a requirement of Spring, not of the stage runner library. Spring
Framework 5.3 and 6 log through their own `spring-jcl` jar, an automatic module, and need no such setting.
///

## Class Loaders

The default builders define each generated class in the class loader of the class it belongs to: the implementation
of the stage runner interface in the class loader of the interface, and each stage function in the class loader of the
bean class.
The generated classes refer to the library and to Spring, so these class loaders must be able to load both.

In a flat class path, this is always the case. In hierarchical class loader setups, such as application servers or
plugin systems, the library and Spring must be visible to the class loaders of the application classes. A class loader
which cannot load them makes startup fail with a `StageRunnerConfigurationException` which names the class loader and
the affected class.
