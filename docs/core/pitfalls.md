# Common Pitfalls

This page collects the mistakes and surprises most likely to occur when working with the core API. Each entry names
the symptom, explains the cause and refers to the page which describes the behavior in detail.

## A Stage Function is not Executed

/// define
The factory has only named stage functions

- A run whose factory has no regular stage functions ends immediately and returns `true`. No stage function or
  callback method is invoked, so nothing can enable the named stage functions. At least one regular stage function
  must enable them. See [Runs Without Stage Functions](stage-functions.md#runs-without-stage-functions).

The name of a named stage function is misspelled

- `enableNamedStageFunction` returns `false` for an unknown name instead of throwing an exception. Checking the
  result detects the mistake. See [Named Stage Functions](named-stage-functions.md#example).

The stage function was registered with the factory during the run

- A run uses the regular stage functions registered when it started. A later registration only applies to later runs.
  See [Changing the Factory While Runs are in Progress](running.md#changing-the-factory-while-runs-are-in-progress).

The run was aborted earlier

- After `abort()`, no further stage function is executed. A failure handled by a callback which aborts the run has
  the same effect. See [Aborting a Run](stage-context.md#aborting-a-run).
///

The first entry is the least obvious one. The following example registers a named stage function and enables it from
a callback. The callback is never invoked, because the run has nothing to execute:

```java title="OnlyNamedExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.PACK;
import static com.example.roastery.delivery.DeliveryStage.VALIDATE;


public class OnlyNamedExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.namedStageFunction("gift-wrap", PACK,
        ctx -> System.out.println("wrapping bags"));

    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void preStageCallback(StageContext<DeliveryStage> ctx) {
        ctx.enableNamedStageFunction("gift-wrap");
      }
    };

    var first = factory.createRunner().run(Map.of(), callback);  // (1)!
    System.out.println(first);

    factory.addStageFunction(VALIDATE, ctx -> {});  // (2)!
    var second = factory.createRunner().run(Map.of(), callback);
    System.out.println(second);
  }
}

// Output:
// true
// wrapping bags
// true
```

1.  The run returns `true` without printing anything. The factory has no regular stage function, so the run has no
    stage to begin and never invokes `preStageCallback`.
2.  A regular stage function gives the run a stage to begin. Its `preStageCallback` enables `gift-wrap`, which is then
    executed in `PACK`.

## A Run Fails with a `StageRunnerConfigurationException`

/// define
A stage function is added in front of the current one

- A stage function added during a run must be positioned after the current stage function. A lower order in the
  current stage is only accepted from `preStageCallback`, and only for the stage which is about to begin. See
  [Position Rules](dynamic-stage-functions.md#position-rules).

A stage function is added for a stage without stage functions which the run has passed

- A skipped stage counts as passed. Stage functions for a stage which may be needed must be added before the run
  reaches it. See [Position Rules](dynamic-stage-functions.md#position-rules).

A stage context is used after its run has ended

- Adding or enabling stage functions through a retained stage context always fails. See
  [Lifetime and Threading](stage-context.md#lifetime-and-threading).

A named stage function is registered twice

- Names must be unique within a factory, and a registration cannot be replaced. See
  [Registering Named Stage Functions](named-stage-functions.md#registering-named-stage-functions).
///

## The Result of a Run is Misleading

/// define
`run` returns `true` although a stage function has failed

- `true` only means that the run has not been aborted. A callback which handles an exception lets the run continue.
  `getFunctions()` reports failed stage functions. See [Return Value](running.md#return-value).

`run` returns `false` although all stage functions have been executed

- `abort()` invoked by the last stage function still marks the run as aborted.

Catching the `StageRunnerConfigurationException` does not save the run

- The stage context aborts the run before throwing the exception. A stage function which catches it continues, but
  the run ends after it. See [Rejected Stage Functions](dynamic-stage-functions.md#rejected-stage-functions).

A handled failure leaves no trace

- A custom `stageExceptionHandler` which returns normally without recording the failure hides it from the caller.
  See [Custom Exception Handlers](error-handling.md#custom-exception-handlers).
///

## Data Entries

/// define
`getData` assigned to `var` yields `Object`

- `getData` infers its type from the assignment target. With `var`, there is none, so the type must be given
  explicitly, as in `ctx.<Delivery>getData("delivery")`. See
  [Reading Data Entries](stage-context.md#reading-data-entries).

A `ClassCastException` occurs in a stage function

- `getData` does not check types. The exception occurs at the call site if the data entry holds a different type.

A missing data entry cannot be told apart from a `null` value

- `getData` returns `null` in both cases. A stage function which requires a data entry checks for `null`, or a
  [custom runner](custom-factories.md#a-delivery-runner) validates the data before the run starts.

Stage functions cannot add data entries

- The stage context only reads the data map. Results are passed on through a mutable object stored in a data entry.
  See [Data](running.md#data).
///

## Unexpected Order

/// define
Reordering the stage enum changes the execution order

- The declaration order of the enum constants defines the stage order. Inserting or moving a constant affects every
  factory using the enum. See [Stages](stage-functions.md#stages).

A low order does not move a stage function into an earlier stage

- The order is only compared within a stage. See [Execution Order](stage-functions.md#execution-order).

An enabled named stage function runs after a regular one with the same order

- An enabled or added stage function is positioned after the stage functions with the same stage and order which are
  already part of the run. A distinct order makes the sequence explicit.
///

## Callbacks and Threads

/// define
A stateful callback produces mixed results

- A callback instance passed to concurrent runs is invoked from several threads. A callback which keeps state of a
  run needs one instance per run. See [Thread Safety](thread-safety.md).

A stage function keeps state in fields

- A stage function registered with the factory is shared by all runs and invoked concurrently. State of a run belongs
  in the data of the run.

`postStageFunctionCallback` does not know the description

- Only `preStageFunctionCallback` receives the description. A callback which needs it in both methods keeps it. See
  [A Timing Callback](callbacks.md#a-timing-callback).

`postStageCallback` is missing for the last stage

- `postStageCallback` is not invoked for a stage in which the run has been aborted or has ended with an exception.

An exception in `addStageFunctionCallback` does not undo the addition

- The callback is invoked after the stage function has been added, and the stage function remains part of the run.
  See [Callback Methods](callbacks.md#callback-methods).
///
