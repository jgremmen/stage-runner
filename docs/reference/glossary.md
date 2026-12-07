# Glossary

This glossary defines the terms the manual uses for the concepts of the library. Each term matches the name used in
the API, where one exists. General Java and Spring terms are not included.

/// define
Abort

- Ending a run early without an exception, by invoking `StageContext.abort()`. No further stage function is executed,
  and `run` returns `false`. See [Aborting a Run](../core/stage-context.md#aborting-a-run).

Callback

- Short for stage runner callback.

Callback parameter

- The parameter of the functional method of a stage runner interface whose type is `StageRunnerCallback`. Its value
  is used as callback of the run instead of becoming a data entry. See
  [Parameters](../spring/runner-interface.md#parameters).

Composed annotation

- An annotation which is meta-annotated with the stage function annotation. A method carrying it is a stage function
  method. See [Composed Annotations](../spring/stage-function-annotation.md#composed-annotations).

Current stage

- The stage of the stage function whose execution, or whose callback methods, the run is currently processing. See
  [Progress of a Run](../core/stage-context.md#progress-of-a-run).

Data

- The `Map<String,Object>` passed to a run, consisting of data entries. See [Data](../core/running.md#data).

Data entry

- An entry of the data of a run, identified by its name. Stage functions read it through `StageContext.getData`; stage
  function methods receive it as parameter.

Data parameter

- A parameter of the functional method of a stage runner interface which becomes a data entry of the run. See
  [Parameters](../spring/runner-interface.md#parameters).

Default builders

- The stage function builder and the stage runner proxy builder which the processor uses unless replaced. Both
  generate classes with Byte Buddy. See [Replacing the Builders](../spring/extending.md#replacing-the-builders).

Default callback

- The stateless callback returned by `StageRunnerCallback.defaultCallback()`. It ignores all notifications and ends
  the run on the first exception of a stage function. See
  [Passing a Callback to a Run](../core/callbacks.md#passing-a-callback-to-a-run).

Default order

- The order used for a stage function registered without an explicit order: `StageFunctionConfigurer.DEFAULT_ORDER`,
  which is `1000`.

Description

- An optional text registered with a stage function and passed to callbacks. It has no influence on the execution.
  See [Descriptions](../core/stage-functions.md#descriptions).

Discovery

- The search of the processor for stage function methods in the beans of the application context, performed once
  after all non-lazy singletons have been instantiated. See [Stage Function Discovery](../spring/discovery.md).

Enabling

- Adding a named stage function to the current run, through `enableNamedStageFunction` or
  `enableNamedStageFunctions` of the stage context. See
  [Enabling Named Stage Functions](../core/named-stage-functions.md#enabling-named-stage-functions).

Function state

- The execution state of a stage function within a run: `WAITING`, `EXECUTING`, `PROCESSED` or `FAILED`. See
  [Stage Functions of a Run](../core/stage-context.md#stage-functions-of-a-run).

Functional method

- The single abstract method of a stage runner interface. Invoking it starts a run. See
  [Declaring the Interface](../spring/runner-interface.md#declaring-the-interface).

Name generator

- A function which determines the name of a discovered stage function, replacing the name provided by the stage
  function annotation. See [Naming Stage Functions](../spring/extending.md#naming-stage-functions).

Named stage function

- A stage function registered with the factory under a unique name. It is only executed in runs which enable it. See
  [Named Stage Functions](../core/named-stage-functions.md).

Order

- An `int` which positions a stage function within its stage. Lower orders are executed first. See
  [Execution Order](../core/stage-functions.md#execution-order).

Position

- The place of a stage function in a run, given by its stage and order. Stage functions added during a run must be
  positioned after the current stage function. See
  [Position Rules](../core/dynamic-stage-functions.md#position-rules).

Processed stages

- The stages whose stage functions have all been executed in the current run. See
  [Progress of a Run](../core/stage-context.md#progress-of-a-run).

Processor

- Short for the `StageRunnerFactoryProcessor`, the bean which connects a stage function annotation with a stage
  runner interface. See [Registering the Processor](../spring/processor.md).

Regular stage function

- A stage function without a name. It is executed in every run of the runners of its factory.

Remaining stages

- The stages which still have at least one stage function waiting for execution in the current run. The current
  stage is never included. See [Progress of a Run](../core/stage-context.md#progress-of-a-run).

Run

- A single execution of a stage runner, started by `StageRunner.run` or by invoking the functional method of a stage
  runner interface. Each run has its own stage context.

Snapshot

- The copy of the regular stage functions of the factory which a run takes when it starts. Later registrations with
  the factory do not affect the run. See
  [Changing the Factory While Runs are in Progress](../core/running.md#changing-the-factory-while-runs-are-in-progress).

Stage

- A constant of the stage enum. All stage functions of a stage are executed before those of the next stage. See
  [Stages](../core/stage-functions.md#stages).

Stage context

- The state of a single run, implemented by `StageContext`. It is passed to every stage function and callback method
  of the run. See [Stage Context](../core/stage-context.md).

Stage enum

- The enum defined by the application whose constants are the stages of a workflow. Its declaration order is the
  execution order of the stages.

Stage function

- A unit of work executed in a specific stage, implemented by `StageFunction`. See
  [Stages and Stage Functions](../core/stage-functions.md).

Stage function annotation

- The annotation defined by the application which marks bean methods as stage functions. Its properties are marked
  with the meta-annotations of `StageDefinition`. See
  [Stage Function Annotation](../spring/stage-function-annotation.md).

Stage function builder

- The `StageFunctionBuilder` which turns a stage function method into a stage function. See
  [Replacing the Builders](../spring/extending.md#replacing-the-builders).

Stage function configurer

- The interface `StageFunctionConfigurer` for registering stage functions. It is implemented by the factory and by
  the stage context.

Stage function filter

- A `StageFunctionFilter`, which decides for each discovered stage function method whether it is registered. See
  [Filtering Stage Functions](../spring/extending.md#filtering-stage-functions).

Stage function method

- A public bean method carrying the stage function annotation. See
  [Stage Function Methods](../spring/stage-function-methods.md).

Stage runner

- The object which executes the stage functions of its factory, implemented by `StageRunner`. See
  [Factories and Runners](../core/running.md).

Stage runner bean

- The bean which the processor registers for the stage runner interface. Its implementation is generated by the
  stage runner proxy builder. See [The Stage Runner Bean](../spring/processor.md#the-stage-runner-bean).

Stage runner callback

- An implementation of `StageRunnerCallback`, which is notified at the boundaries of stages and stage functions and
  handles the exceptions of stage functions. See [Callbacks](../core/callbacks.md).

Stage runner factory

- The object which holds the registered stage functions and creates stage runners, implemented by
  `StageRunnerFactory`. See [Factories and Runners](../core/running.md).

Stage runner interface

- The interface defined by the application whose functional method starts a run. The processor provides its
  implementation as stage runner bean. See [Stage Runner Interface](../spring/runner-interface.md).

Stage runner proxy builder

- The `StageRunnerProxyBuilder` which generates the implementation of the stage runner interface. See
  [Replacing the Builders](../spring/extending.md#replacing-the-builders).
///
