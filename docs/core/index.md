# Core API

The core API defines the stages, the stage functions and the objects which register and execute them. It has no
runtime dependencies. The [Spring Integration](../spring/index.md) builds on the same types, so the concepts described
in this section apply to both parts of the library.

## Concepts

Every type of the core API is parameterized with the stage enum type `S`. A factory, its runners, their stage contexts
and callbacks therefore all operate on the same stages, and the compiler rejects a stage function registered for a
stage of a different enum.

/// define
Stage

- A constant of the stage enum. The declaration order of the constants defines the execution order of the stages.

Stage function

- A unit of work executed in a specific stage, implemented as a
  [`StageFunction`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageFunction.html).
  Besides its stage, each stage function has an order within the stage and an optional description.

Named stage function

- A stage function registered with the factory under a unique name. It is only executed in runs which enable it.

Stage function configurer

- The interface for registering stage functions,
  [`StageFunctionConfigurer`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageFunctionConfigurer.html).
  It is implemented by the stage runner factory, where stage functions apply to all runs, and by the stage context,
  where they apply to the current run only. Its nested interface `StageFunctionConfigurer.Named` registers named stage
  functions.

Stage runner factory

- Holds the registered stage functions and creates stage runners, see
  [`StageRunnerFactory`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageRunnerFactory.html).
  [`DefaultStageRunnerFactory`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/DefaultStageRunnerFactory.html)
  is the ready-to-use implementation.

Stage runner

- Executes the stage functions of its factory, see
  [`StageRunner`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageRunner.html).
  A stage runner can be run any number of times.

Run

- A single execution of a stage runner. It receives the data and, optionally, a callback.

Data entry

- An entry of the `Map<String,Object>` passed to a run, identified by its name. All stage functions of the run can
  read it.

Stage context

- The state of a single run, see
  [`StageContext`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageContext.html).
  It is passed to every stage function and gives access to the data entries, the progress of the run and the stage
  functions of the run. It is also the stage function configurer for the current run.

Stage runner callback

- Receives notifications at stage and stage function boundaries and handles exceptions thrown by stage functions, see
  [`StageRunnerCallback`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageRunnerCallback.html).
  A run without an explicit callback uses the default callback.
///

The following diagram shows how these types relate to each other:

```mermaid
classDiagram
  direction LR
  class StageRunnerFactory {
    <<interface>>
    createRunner() StageRunner
  }
  class StageFunctionConfigurer {
    <<interface>>
    addStageFunction(...)
  }
  class Named["StageFunctionConfigurer.Named"] {
    <<interface>>
    namedStageFunction(...)
  }
  class StageRunner {
    <<interface>>
    run(data, callback) boolean
  }
  class StageContext {
    <<interface>>
  }
  class StageFunction {
    <<interface>>
    process(StageContext)
  }
  class StageRunnerCallback {
    <<interface>>
  }
  StageRunnerFactory <|.. DefaultStageRunnerFactory
  StageFunctionConfigurer <|.. DefaultStageRunnerFactory
  Named <|.. DefaultStageRunnerFactory
  StageFunctionConfigurer <|-- StageContext
  StageRunnerFactory ..> StageRunner : creates
  StageRunner ..> StageContext : creates one per run
  StageRunner ..> StageRunnerCallback : notifies
  StageFunctionConfigurer o-- StageFunction : registers
  StageFunction ..> StageContext : receives
```

## Lifecycle of a Run

Using the core API involves three phases: configuring a factory, creating a runner and running it.

The application first creates a factory for its stage enum and registers the stage functions which apply to every run.
Regular stage functions are executed in every run, while named stage functions are only executed in runs which enable
them. A factory can be configured at any time, also while runs are in progress. See
[Thread Safety](thread-safety.md) for the exact rules.

`createRunner()` then returns a new stage runner. A runner keeps no state between runs, so a single runner can be
used for any number of runs.

Each invocation of `run` starts a run on the calling thread. The run takes a snapshot of the regular stage functions
registered with the factory at that moment, and creates a new stage context. It then executes the stage functions in
stage order, notifies the callback and passes exceptions thrown by stage functions to the callback's exception
handlers. During the run, stage functions can add further stage functions or enable named stage functions. Both only
affect the current run. Once all stage functions have been executed, `run` returns `true`. If a stage function or a
callback has aborted the run, `run` returns `false`. An exception which is not handled by the callback ends the run and
is thrown by `run`.

The following example shows the phases. The factory is configured once and the runner is used for two runs. The
second run enables the named stage function `gift-wrap`, so only this run executes the `PACK` stage. The types
`DeliveryStage`, `Delivery`, `Bag` and `DispatchReport` are defined in the [Example Project](../example-project.md).

```java title="LifecycleExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunner;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.PACK;
import static com.example.roastery.delivery.DeliveryStage.SHIP;
import static com.example.roastery.delivery.DeliveryStage.VALIDATE;


public class LifecycleExample
{
  public static void main(String[] args)
  {
    // phase 1: configure the factory
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(VALIDATE, "check gift wrapping", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      if (delivery.giftWrap())
        ctx.enableNamedStageFunction("gift-wrap");
    });

    factory.namedStageFunction("gift-wrap", PACK, "wrap bags",
        ctx -> System.out.println("  wrapping bags"));

    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      DispatchReport report = ctx.getData("report");
      report.setTrackingNumber("CL-" + delivery.id());
    });

    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void preStageCallback(StageContext<DeliveryStage> ctx) {
        System.out.println("  stage " + ctx.getCurrentStage());
      }
    };

    // phase 2: create a runner
    StageRunner<DeliveryStage> runner = factory.createRunner();

    // phase 3: run it, once for each delivery
    var bags = List.of(new Bag("Ethiopia Guji", 250));

    for(var delivery: List.of(new Delivery("D-1042", bags, false),
                              new Delivery("D-1043", bags, true)))
    {
      var report = new DispatchReport();

      System.out.println("Dispatching " + delivery.id());
      boolean completed = runner.run(
          Map.of("delivery", delivery, "report", report), callback);
      System.out.println("  completed: " + completed +
          ", tracking number " + report.getTrackingNumber());
    }
  }
}

// Output:
// Dispatching D-1042
//   stage VALIDATE
//   stage SHIP
//   completed: true, tracking number CL-D-1042
// Dispatching D-1043
//   stage VALIDATE
//   stage PACK
//   wrapping bags
//   stage SHIP
//   completed: true, tracking number CL-D-1043
```

The callback in this example is stateless, so both runs share one instance. The stage context, in contrast, belongs
to a single run: enabling `gift-wrap` in the second run has no effect on the first one, nor on any later run.

## Packages

The core API is located in the following packages of the module `de.sayayi.lib.stagerunner`:

/// define
[`de.sayayi.lib.stagerunner`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/package-summary.html)

- The API used by applications: stage function, stage function configurer, stage runner factory, stage runner,
  stage context and stage runner callback.

[`de.sayayi.lib.stagerunner.exception`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/exception/package-summary.html)

- The unchecked exceptions thrown by the library: `StageRunnerException` and its subclass
  `StageRunnerConfigurationException`. See [Error Handling](error-handling.md).

[`de.sayayi.lib.stagerunner.spi`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/package-summary.html)

- The implementations: `DefaultStageRunnerFactory`, and the base classes `AbstractStageRunnerFactory` and
  `AbstractStageRunner` for [custom factories and runners](custom-factories.md).
///

Applications usually only refer to `DefaultStageRunnerFactory` from the `spi` package, when creating the factory.
Everything else is done through the interfaces of `de.sayayi.lib.stagerunner`.
