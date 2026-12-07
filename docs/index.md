# Stage Runner

<!--
Audience (all pages): experienced Java and Spring developers. Cover only what is specific to this library; do not
explain Java, JPMS, build tool or Spring concepts such as bean scopes, post processors, AOP proxies or
ConversionService. Mention them only where the library depends on or deviates from them.
-->

Stage Runner is a Java library for executing a workflow as an ordered sequence of stages. The stages are the
constants of an enum defined by the application. Each stage holds any number of stage functions, small units of work
which the library executes in stage order. A run passes the same data to every stage function, tracks the progress
and handles failures in a single, configurable place.

## When to Use Stage Runner

Many workflows consist of fixed steps whose order matters, while the work done in each step is contributed by
different parts of an application. Dispatching a delivery, importing a data file or provisioning an account are
typical examples. Implementing such a workflow as one method couples all contributors to each other. Stage Runner
decouples them: each part of the application registers stage functions for the stages it is responsible for, and the
stage enum alone defines the order.

The library fits workflows which run in a single thread, from start to end, within one invocation. It does not
persist the state of a run, schedule runs or distribute stage functions across threads or machines.

## Core API and Spring Integration

The library consists of two parts, which are documented separately.

The [Core API](core/index.md) has no runtime dependencies. Stage functions are registered with a stage runner factory,
usually as lambdas, and executed by the stage runners it creates. Within a run, stage functions read data entries,
inspect the progress, add further stage functions for the current run, enable named stage functions or abort the run.
Callbacks observe a run at stage and stage function boundaries and decide how failures are handled.

The [Spring Integration](spring/index.md) declares stage functions as methods of Spring beans, annotated with a stage
function annotation defined by the application. The application also defines a stage runner interface. The library
implements this interface, passes its arguments to the run as data entries and binds the data entries to the
parameters of the stage function methods.

## Features

/// define
Ordered execution

- Stage functions are executed in the declaration order of the stage enum. Within a stage, an order value and the
  registration order determine the sequence. See [Stages and Stage Functions](core/stage-functions.md).

Run-specific stage functions

- A run can add stage functions for itself and enable named stage functions registered with the factory. See
  [Adding Stage Functions During a Run](core/dynamic-stage-functions.md) and
  [Named Stage Functions](core/named-stage-functions.md).

Progress and control

- The [stage context](core/stage-context.md) reports the current, processed and remaining stages and the state of
  each stage function, and allows aborting the run.

Callbacks

- [Callbacks](core/callbacks.md) are notified at stage and stage function boundaries and decide whether a run
  continues after a failure. See [Error Handling](core/error-handling.md).

Concurrent runs

- A factory can be configured while runs are executed, and runners can be executed concurrently. See
  [Thread Safety](core/thread-safety.md).

Extensibility

- Custom factories and runners expose application-specific APIs on top of the core API. See
  [Custom Factories and Runners](core/custom-factories.md). The Spring integration provides its own extension points,
  described in [Extending the Integration](spring/extending.md).

Module system support

- The core API is the named module `de.sayayi.lib.stagerunner`, the Spring integration the named module
  `de.sayayi.lib.stagerunner.spring`. Both work for applications on the module path.
///

## Requirements

The library requires Java 21 or newer. The core API has no further runtime dependencies. The Spring integration
supports Spring Framework 5.3 up to 7.1, with a separate artifact for each major version, and uses Byte Buddy 1.15 up
to 1.18. Both are dependencies of the Spring integration artifacts, as described in
[Spring Integration Setup](spring/setup.md).

## About This Manual

The manual is divided into the following parts:

/// define
[Getting Started](getting-started/index.md)

- Installation and a first stage runner using the core API.

[Core API](core/index.md)

- The concepts of the core API in depth, including error handling, thread safety and extension points.

[Spring Integration](spring/index.md)

- Setup, configuration and extension of the Spring integration.

[Reference](reference/index.md)

- An overview of the API with links to the Javadoc, a glossary and the changelog.
///

The examples throughout the manual build on a single fictional application, the delivery workflow of a coffee
roaster. It is introduced in [Example Project](example-project.md).
