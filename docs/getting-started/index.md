# Getting Started

Stage Runner executes a workflow as a sequence of stages. The stages are the constants of an enum defined by the
application, and each stage holds any number of stage functions. A run executes all stage functions in stage order and
passes them a shared set of data. The application only declares what happens in which stage. The order of execution,
progress tracking and failure handling are provided by the library.

This section covers the core API, which has no runtime dependencies. Setting up a first stage runner takes three steps:

1. [Installation](installation.md) adds the library to the build and, for modular applications, to `module-info.java`.
2. [First Stage Runner](first-stage-runner.md) defines the stages of the [example project](../example-project.md),
   registers stage functions with a factory and runs them.
3. The [Core API](../core/index.md) section explains each concept in depth, including the stage context, named stage
   functions, callbacks and error handling.

The library requires Java 21 or newer.

/// note | Spring Integration
Applications which declare stage functions as annotated methods of Spring beans use the Spring integration instead of
registering stage functions manually. It needs additional dependencies and module settings, which are described in
[Spring Integration Setup](../spring/setup.md). The concepts introduced on the following pages apply to the Spring
integration as well.
///
