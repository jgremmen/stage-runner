# Error Handling

Two kinds of failures occur when working with the core API. The library itself rejects invalid use, such as a
missing argument or a stage function added at a position the run has already passed. Stage functions fail while doing
their work, for example when a carrier does not respond. The first kind indicates a programming error and is reported
immediately. The second kind is part of normal operation, and the [callback](callbacks.md) of the run decides how the
run reacts to it.

## Exceptions Thrown by the Library

All exceptions specific to the library are unchecked and located in the package `de.sayayi.lib.stagerunner.exception`:

/// define
[`StageRunnerException`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/exception/StageRunnerException.html)

- The base class of the library's exceptions. The default callback throws it when a stage function fails, with the
  original exception as cause. The stage context throws it when `getCurrentStage()` is invoked after the run has
  ended.

[`StageRunnerConfigurationException`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/exception/StageRunnerConfigurationException.html)

- A subclass of `StageRunnerException`, signaling an invalid configuration. The factory throws it for a named stage
  function with an empty or duplicate name. The stage context throws it for a stage function which cannot be added or
  enabled at its position, and for any attempt to add or enable a stage function after the run has ended.
///

Besides these, the library throws a `NullPointerException` for every `null` argument where a value is required. This
applies to the stage enum class of the factory, the stage, function and name of a registration, the data and callback
passed to `run`, and the arguments of `getData` and the enabling methods of the stage context. A
`ClassCastException` occurs at the call site of `getData` if the data entry has a different type than expected.

## Exceptions Thrown by Stage Functions

`StageFunction.process` declares no checked exceptions. A stage function which calls code throwing a checked
exception wraps it in an unchecked exception, and the callback receives the wrapping exception.

When a stage function throws an exception, the run marks the stage function as `FAILED` and passes the exception to
an exception handler of the callback:

/// define
`stageExceptionHandler(StageContext, Throwable)`

- Receives every exception except a `StageRunnerConfigurationException` and an `Error`. The default implementation
  rethrows a `StageRunnerException` as is and wraps any other exception in a `StageRunnerException`.

`stageConfigurationExceptionHandler(StageContext, StageRunnerConfigurationException)`

- Receives a `StageRunnerConfigurationException`, typically caused by a stage function added at an invalid position.
  The default implementation rethrows it.
///

While a handler is invoked, the stage context still reports the stage of the failed stage function as current stage,
and `getFunctions()` reports the stage function as `FAILED`. The handler decides how the run continues:

/// define
Handler returns normally

- The exception is considered handled. The run continues with the next stage function, unless the run has been
  aborted. A handler can therefore end the run without an exception by invoking `abort()` before it returns. A
  `StageRunnerConfigurationException` caused by a rejected stage function always comes with an aborted run.

Handler throws an exception

- The run ends. `postStageFunctionCallback` is invoked for the failed stage function, `postStageCallback` is not, and
  `run` throws the exception of the handler.
///

An `Error`, such as an `AssertionError` or an `OutOfMemoryError`, is never passed to a handler. The stage function is
marked as `FAILED`, `postStageFunctionCallback` is invoked, and `run` rethrows the error unchanged. If
`postStageFunctionCallback` throws an exception while the run is ending with an error or with an exception from a
handler, the original failure is propagated, and the exception from `postStageFunctionCallback` is added to it as a
suppressed exception.

Exceptions thrown by the callback methods themselves, such as `preStageCallback`, are not passed to the exception
handlers. They end the run and propagate to the caller of `run`. An exception thrown by `addStageFunctionCallback` is
different: it propagates to the code which has added or enabled a stage function. If that code is a stage function, the
exception is handled like any other exception of that stage function. See [Callbacks](callbacks.md#callback-methods).

## Handling Failures with the Default Callback

With the default callback, the first failing stage function ends the run with a `StageRunnerException`. The original
exception is available through `getCause()`. The message of the `StageRunnerException` names the stage and the cause,
for example `stage function failed in stage SHIP: com.example.roastery.delivery.CarrierTimeoutException: ...`. The
message is meant for logs. Code which reacts to specific failures evaluates the cause instead.

The following examples use an exception for a carrier which does not respond in time:

```java title="CarrierTimeoutException.java"
package com.example.roastery.delivery;

// thrown by the SHIP stage when the carrier does not respond in time
public class CarrierTimeoutException extends RuntimeException
{
  public CarrierTimeoutException(String message) {
    super(message);
  }
}
```

The caller distinguishes a carrier timeout, which justifies a later retry, from other failures:

```java title="DefaultCallbackExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.exception.StageRunnerException;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.NOTIFY;
import static com.example.roastery.delivery.DeliveryStage.SHIP;


public class DefaultCallbackExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      throw new CarrierTimeoutException("no response within 30 s");
    });
    factory.addStageFunction(NOTIFY, "send confirmation",
        ctx -> System.out.println("sending confirmation"));

    var delivery = new Delivery("D-1042",
        List.of(new Bag("Ethiopia Guji", 250)), false);

    try {
      factory.createRunner().run(Map.of("delivery", delivery));
    } catch(StageRunnerException ex) {
      if (ex.getCause() instanceof CarrierTimeoutException timeout)
        System.out.println("retry later: " + timeout.getMessage());
      else
        throw ex;
    }
  }
}

// Output:
// retry later: no response within 30 s
```

The `NOTIFY` stage function is not executed, because the run ends at the first failure.

## Custom Exception Handlers

A callback which overrides `stageExceptionHandler` turns failures into regular outcomes of a run. The following
callback treats a failure in `NOTIFY` as non-critical: it records a note in the `DispatchReport` and lets the run
continue. A failure in any other stage is recorded as well, but aborts the run, so `run` returns `false` instead of
throwing. Since the callback keeps no state, a single instance can serve all runs.

```java title="DispatchErrorPolicy.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;

// notes every failure; failures outside NOTIFY abort the run
public final class DispatchErrorPolicy
    implements StageRunnerCallback<DeliveryStage>
{
  @Override
  public void stageExceptionHandler(StageContext<DeliveryStage> ctx,
                                    Throwable exception)
  {
    var stage = ctx.getCurrentStage();
    DispatchReport report = ctx.getData("report");

    report.addNote(stage + " failed: " + exception.getMessage());

    if (stage != DeliveryStage.NOTIFY)
      ctx.abort();
  }
}
```

```java title="ErrorPolicyExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.NOTIFY;
import static com.example.roastery.delivery.DeliveryStage.SHIP;


public class ErrorPolicyExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      if (delivery.id().equals("D-1043"))
        throw new CarrierTimeoutException("no response within 30 s");

      DispatchReport report = ctx.getData("report");
      report.setTrackingNumber("CL-" + delivery.id());
    });
    factory.addStageFunction(NOTIFY, "send confirmation", ctx -> {
      throw new IllegalStateException("mail server unavailable");
    });

    var runner = factory.createRunner();
    var policy = new DispatchErrorPolicy();
    var bags = List.of(new Bag("Ethiopia Guji", 250));

    for(var id: List.of("D-1042", "D-1043"))
    {
      var report = new DispatchReport();
      var delivery = new Delivery(id, bags, false);
      var completed = runner.run(
          Map.of("delivery", delivery, "report", report), policy);

      System.out.println(id + ": completed=" + completed +
          ", tracking=" + report.getTrackingNumber());
      System.out.println("  notes=" + report.getNotes());
    }
  }
}

// Output:
// D-1042: completed=true, tracking=CL-D-1042
//   notes=[NOTIFY failed: mail server unavailable]
// D-1043: completed=false, tracking=null
//   notes=[SHIP failed: no response within 30 s]
```

The first run completes, although its `NOTIFY` stage function has failed. The second run is aborted in `SHIP`, so its
`NOTIFY` stage function is not executed. In both cases, the caller receives the outcome through the return value and
the report instead of an exception.

/// warning | Swallowing Exceptions
A handler which returns normally without aborting hides the failure from the caller: `run` returns `true`. Such a
handler should at least record the failure, as the example does. A handler which only needs to treat some exceptions
differently can delegate all other ones to the default behavior with
`StageRunnerCallback.super.stageExceptionHandler(ctx, exception)`.
///

A `StageRunnerConfigurationException` passed to `stageConfigurationExceptionHandler` usually indicates a programming
error in the position of an added stage function. Handling it hides that error. The default implementation, which
rethrows it, is therefore the appropriate choice in most applications.

## Reacting to Exceptions

The caller of `run` can react to the possible outcomes as follows:

/// define
`StageRunnerException` from the default callback

- A stage function has failed. The cause identifies the failure and determines whether the run can be retried. The
  stage functions which were executed before the failure have taken effect. The library does not undo them.

`StageRunnerConfigurationException`

- The stage functions of the factory or the code adding stage functions during a run violate the rules of the library.
  The configuration has to be fixed; retrying the run does not help.

`NullPointerException` from the library

- A required argument was `null`. This is a programming error in the calling code.

`Error`

- A stage function has thrown an error, which the library propagates unchanged. Applications handle it like any other
  error.

`false` returned by `run`

- The run has been aborted. This is a regular outcome, not an exception. See
  [Return Value](running.md#return-value).
///
