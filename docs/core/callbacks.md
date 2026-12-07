# Callbacks

Logging, monitoring and failure handling concern every stage function of a run, but belong to none of them. Placing
such code in the stage functions would repeat it in each one. A
[`StageRunnerCallback`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageRunnerCallback.html)
observes a run from the outside instead. The run notifies it at the boundaries of stages and stage functions, and
passes the exceptions thrown by stage functions to it.

## Passing a Callback to a Run

A callback is passed to `run(Map, StageRunnerCallback)` and applies to this run only. Different runs of the same
runner can therefore use different callbacks. `run(Map)` uses the default callback, returned by
`StageRunnerCallback.defaultCallback()`. The default callback ignores all notifications and ends the run on the first
exception thrown by a stage function. It is stateless, and the same instance is returned for every stage type.

All methods of `StageRunnerCallback` are default methods, which implement the behavior of the default callback. A
callback only overrides the methods it needs.

## Callback Methods

/// define
`preStageCallback(StageContext)`

- Invoked when a stage begins, before its first stage function. The stage context reports the stage which is about to
  begin as current stage. This method may add stage functions in front of the first stage function of the stage. See
  [Position Rules](dynamic-stage-functions.md#position-rules).

`preStageFunctionCallback(StageContext, String)`

- Invoked before each stage function, with the description of the stage function or `null`. The stage function is
  already in state `EXECUTING`. If this method throws an exception, the stage function is not executed, its state is
  reset to `WAITING`, and the exception propagates to the caller of `run`.

`postStageFunctionCallback(StageContext)`

- Invoked after each stage function, whether it has succeeded or failed. In case of a failure, the exception handler
  has already been invoked, unless the failure is an `Error`, which is never passed to an exception handler. The
  method receives no description, so a callback which needs it keeps it from
  `preStageFunctionCallback`. It is not invoked if `preStageFunctionCallback` has thrown an exception.

`postStageCallback(StageContext, S)`

- Invoked after the last stage function of a stage, with the completed stage. The stage context reports this stage as
  current stage and includes it in the processed stages. Stage functions can be added to later stages, even from the
  `postStageCallback` of the last stage, in which case the run continues with them. The method is invoked neither
  after an abort nor after an exception which ends the run.

`addStageFunctionCallback(S, int, String)`

- Invoked whenever a stage function is added to the run, either through `addStageFunction` of the stage context or by
  enabling a named stage function. It receives the stage, order and description of the added stage function, but no
  stage context. The method is invoked after the stage function has been added. An exception thrown by it propagates
  to the code which has added or enabled the stage function, but the stage function remains part of the run and is
  executed. When several named stage functions are enabled with one invocation, the method is invoked once per stage
  function. An exception then stops the enabling: the stage functions enabled up to this point remain enabled, the
  remaining ones are not enabled.

`stageExceptionHandler(StageContext, Throwable)`

- Invoked when a stage function throws an exception, except for an `Error` or a `StageRunnerConfigurationException`.
  The default implementation ends the run with a `StageRunnerException`. See [Error Handling](error-handling.md).

`stageConfigurationExceptionHandler(StageContext, StageRunnerConfigurationException)`

- Invoked when a stage function throws a `StageRunnerConfigurationException`. The default implementation rethrows it.
  See [Error Handling](error-handling.md).
///

## Invocation Order

For each stage function, the callback methods are invoked in a fixed sequence. `preStageCallback` and
`postStageCallback` frame the stage functions of a stage. `preStageFunctionCallback` and `postStageFunctionCallback`
frame each stage function, and an exception handler is invoked in between if the stage function fails.

```mermaid
flowchart TD
  A{First stage function<br/>of its stage?} -- yes --> B[preStageCallback]
  A -- no --> C[preStageFunctionCallback]
  B --> C
  C --> D[stage function]
  D -- exception --> E[exception handler]
  D --> F[postStageFunctionCallback]
  E --> F
  F --> G{Last stage function of its<br/>stage and not aborted?}
  G -- yes --> H[postStageCallback]
```

An abort or an exception shortens this sequence. A run aborted in a stage function still invokes
`postStageFunctionCallback` for it, but no `postStageCallback`. The exact effect of aborting in each callback method
is described in [Aborting a Run](stage-context.md#aborting-a-run). An exception thrown by a callback method is not
passed to an exception handler. It ends the run and propagates to the caller of `run`. The only exception to this rule
is `addStageFunctionCallback`, whose exception propagates to the code adding the stage function. If that code is a
stage function, the exception reaches the exception handler like any other exception of the stage function. An
exception thrown by `postStageFunctionCallback` while the run is already ending with another exception does not
replace that exception, but is added to it as a suppressed exception.

## A Logging Callback

The `DeliveryLogCallback` of the [example project](../example-project.md) logs the stage boundaries, the descriptions
of the stage functions and the stage functions added during a run. It keeps no state, so a single instance can be
shared by all runs.

```java title="DeliveryLogCallback.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;

// prints the stage boundaries and the stage functions of a run
public final class DeliveryLogCallback
    implements StageRunnerCallback<DeliveryStage>
{
  @Override
  public void preStageCallback(StageContext<DeliveryStage> ctx) {
    System.out.println("begin " + ctx.getCurrentStage());
  }


  @Override
  public void preStageFunctionCallback(StageContext<DeliveryStage> ctx,
                                       String description) {
    System.out.println("  " + (description == null ? "-" : description));
  }


  @Override
  public void postStageCallback(StageContext<DeliveryStage> ctx,
                                DeliveryStage stage) {
    System.out.println("end " + stage);
  }


  @Override
  public void addStageFunctionCallback(DeliveryStage stage, int order,
                                       String description) {
    System.out.println("  added to " + stage + ": " + description);
  }
}
```

```java title="LogCallbackExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.*;


public class LogCallbackExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(VALIDATE, "check bags", ctx -> {});
    factory.addStageFunction(VALIDATE, ctx -> {});
    factory.addStageFunction(SHIP, "book parcel", ctx ->
        ctx.addStageFunction(NOTIFY, "send tracking e-mail", c -> {}));

    factory.createRunner().run(Map.of(), new DeliveryLogCallback());
  }
}

// Output:
// begin VALIDATE
//   check bags
//   -
// end VALIDATE
// begin SHIP
//   book parcel
//   added to NOTIFY: send tracking e-mail
// end SHIP
// begin NOTIFY
//   send tracking e-mail
// end NOTIFY
```

## A Timing Callback

A callback which keeps state must not be shared by runs executed concurrently, since the methods of a shared instance
would be invoked from several threads at once. The following timing callback stores the start time and the
description of the current stage function, so a new instance is created for every run. It identifies the slowest stage
function of the run.

```java title="TimingCallback.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;

// measures the stage functions of one run; not to be shared by runs
public final class TimingCallback
    implements StageRunnerCallback<DeliveryStage>
{
  private long start;
  private String description;
  private String slowest;
  private long slowestNanos = -1;


  @Override
  public void preStageFunctionCallback(StageContext<DeliveryStage> ctx,
                                       String description)
  {
    this.description = description;
    start = System.nanoTime();
  }


  @Override
  public void postStageFunctionCallback(StageContext<DeliveryStage> ctx)
  {
    var nanos = System.nanoTime() - start;
    if (nanos > slowestNanos)
    {
      slowestNanos = nanos;
      slowest = description;
    }
  }


  public String getSlowest() {
    return slowest;
  }
}
```

```java title="TimingCallbackExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.*;


public class TimingCallbackExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(VALIDATE, "check bags", ctx -> {});
    factory.addStageFunction(ROAST, "roast beans", ctx -> {
      try {
        Thread.sleep(50);  // roasting takes a while
      } catch(InterruptedException ex) {
        Thread.currentThread().interrupt();
      }
    });
    factory.addStageFunction(SHIP, "book parcel", ctx -> {});

    var timing = new TimingCallback();
    factory.createRunner().run(Map.of(), timing);

    System.out.println("slowest: " + timing.getSlowest());
  }
}

// Output:
// slowest: roast beans
```

/// tip | Keep Callbacks Cheap
`preStageFunctionCallback` and `postStageFunctionCallback` are invoked for every stage function of every run. Work
done in them adds to the duration of each stage function. Expensive processing, like writing measurements to a
remote system, is better collected during the run and performed after `run` has returned.
///
