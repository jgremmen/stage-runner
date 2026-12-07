# Factories and Runners

Stage functions are registered once, but executed many times, often for different input and from different parts of
an application. The core API therefore separates the configuration from the execution. A stage runner factory holds
the registered stage functions. A stage runner executes them, once per invocation of `run`, using the data and the
callback passed to it.

## Stage Runner Factories

[`StageRunnerFactory`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageRunnerFactory.html)
declares a single method, `createRunner()`. The ready-to-use implementation is
[`DefaultStageRunnerFactory`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/DefaultStageRunnerFactory.html).
Its constructor takes the class of the stage enum and rejects `null` with a `NullPointerException`. Besides creating
runners, it implements `StageFunctionConfigurer` and `StageFunctionConfigurer.Named`, so stage functions and named
stage functions are registered directly with the factory.

A factory represents one workflow. It is usually created and configured during application startup and kept for the
lifetime of the application. Factories are independent of each other, even if they use the same stage enum. Two
factories for `DeliveryStage` can model a standard and an express dispatch with different stage functions.

## Creating Runners

Each invocation of `createRunner()` returns a new stage runner. A runner created by `DefaultStageRunnerFactory` keeps
no state between runs. It only refers to its factory and creates a new stage context for every run. A single runner
can therefore be used for any number of runs, also concurrently from several threads. Creating a runner per run is
possible, but has no benefit.

## Running

[`StageRunner`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageRunner.html)
offers two methods. `run(Map, StageRunnerCallback)` starts a run with the given data and callback. `run(Map)` is a
shortcut using the default callback, `StageRunnerCallback.defaultCallback()`. Both execute the run on the calling
thread and return once it has ended. Passing `null` as data or callback throws a `NullPointerException`.

### Data

The data of a run is a `Map<String,Object>`. Each entry is a data entry, which stage functions read through
`StageContext.getData(String)`. The library uses the map as is, without copying it, and only ever reads from it. As a
consequence:

- Any map implementation can be used, including immutable maps like those returned by `Map.of`.
- A data entry with a `null` value is allowed if the map supports `null` values. `getData` returns `null` for such an
  entry, as it does for a missing entry, so stage functions cannot tell the two apart.
- The stage context offers no method for adding or replacing data entries. Results are passed on by modifying an
  object stored in a data entry, such as the `DispatchReport` of the [example project](../example-project.md).

### Return Value

The result of `run` tells the caller how the run has ended:

/// define
`true`

- The run has not been aborted. All stage functions of the run have been executed. A callback which handles an
  exception and lets the run continue does not change this result, so `true` does not imply that every stage
  function has succeeded. [Stage Functions of a Run](stage-context.md#stage-functions-of-a-run) shows how to detect
  failed stage functions.

`false`

- The run has been aborted by `StageContext.abort()`. This also applies if `abort()` has been invoked by the last stage
  function of the run. A stage function added at a position the run has already passed aborts the run as well. In
  that case, `run` returns `false` if the resulting `StageRunnerConfigurationException` is caught by the code which
  has added the stage function, or handled by the callback. Otherwise, `run` throws it, which is the behavior of the
  default callback. See
  [Rejected Stage Functions](dynamic-stage-functions.md#rejected-stage-functions).

Exception

- An exception which the callback did not handle has ended the run. With the default callback, an exception thrown by
  a stage function ends the run with a `StageRunnerException`. See [Error Handling](error-handling.md).
///

## A Dispatcher Service

Applications usually wrap the runner in a service which builds the data of a run and interprets its result. The
service only depends on the `StageRunner` interface:

```java title="DeliveryDispatcher.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageRunner;

import java.util.Map;
import java.util.Optional;

// dispatches deliveries; empty result if the run has been aborted
public final class DeliveryDispatcher
{
  private final StageRunner<DeliveryStage> runner;


  public DeliveryDispatcher(StageRunner<DeliveryStage> runner) {
    this.runner = runner;
  }


  public Optional<DispatchReport> dispatch(Delivery delivery,
                                           Customer customer)
  {
    var report = new DispatchReport();
    Map<String,Object> data = Map.of(
        "delivery", delivery,
        "customer", customer,
        "report", report);

    return runner.run(data) ? Optional.of(report) : Optional.empty();
  }
}
```

The factory is configured where the application is assembled. In the following example, the `CHARGE` stage function
aborts the run if the payment of the customer is declined. The run for Mila Novak completes and returns the report,
while the run for a customer whose payment is declined is aborted before the parcel is booked.

```java title="DispatcherExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Set;

import static com.example.roastery.delivery.DeliveryStage.CHARGE;
import static com.example.roastery.delivery.DeliveryStage.SHIP;


public class DispatcherExample
{
  public static void main(String[] args)
  {
    var declinedCustomers = Set.of("C-9");
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(CHARGE, "charge customer", ctx -> {
      Customer customer = ctx.getData("customer");
      if (declinedCustomers.contains(customer.id()))
        ctx.abort();
    });

    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      DispatchReport report = ctx.getData("report");
      report.setTrackingNumber("CL-" + delivery.id());
    });

    var dispatcher = new DeliveryDispatcher(factory.createRunner());
    var bags = List.of(new Bag("Ethiopia Guji", 250));

    System.out.println(dispatcher
        .dispatch(new Delivery("D-1042", bags, false),
            new Customer("C-7", "Mila Novak",
                "mila.novak@example.com", false))
        .map(DispatchReport::getTrackingNumber));

    System.out.println(dispatcher
        .dispatch(new Delivery("D-1043", bags, false),
            new Customer("C-9", "Jonas Berg",
                "jonas.berg@example.com", false))
        .map(DispatchReport::getTrackingNumber));
  }
}

// Output:
// Optional[CL-D-1042]
// Optional.empty
```

`StageRunner` and `StageRunnerFactory` are functional interfaces. Code which depends on them can be tested with a
lambda instead of a configured factory. Building on the dispatcher above, a runner which aborts every run verifies how
the dispatcher handles an aborted run:

```java title="DeliveryDispatcherTest.java (excerpt)"
// a runner which aborts every run, without executing stage functions
StageRunner<DeliveryStage> abortingRunner = (data, callback) -> false;
var dispatcher = new DeliveryDispatcher(abortingRunner);

// dispatch returns Optional.empty()
var result = dispatcher.dispatch(delivery, customer);
```

## Changing the Factory While Runs are in Progress

A factory can be configured at any time, also while runs are executed. The changes take effect as follows:

- A regular stage function registered with the factory applies to runs which start after the registration. Each run
  takes a snapshot of the regular stage functions when it starts, so runs in progress are not affected.
- A named stage function is looked up in the factory at the moment a run enables it. It is therefore available to
  runs in progress immediately after its registration.

The following example demonstrates the difference. During the first run, a stage function registers a regular and a
named stage function for `NOTIFY` with the factory, and enables the named one. The first run executes only the named
stage function, while the second run executes both.

```java title="FactoryChangeExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.example.roastery.delivery.DeliveryStage.NOTIFY;
import static com.example.roastery.delivery.DeliveryStage.VALIDATE;


public class FactoryChangeExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);
    var runner = factory.createRunner();
    var registered = new AtomicBoolean();

    factory.addStageFunction(VALIDATE, ctx -> {
      if (registered.compareAndSet(false, true))
      {
        factory.addStageFunction(NOTIFY, "send e-mail",
            c -> System.out.println("  regular: send e-mail"));
        factory.namedStageFunction("loyalty.points", NOTIFY,
            c -> System.out.println("  named: credit points"));
      }

      ctx.enableNamedStageFunction("loyalty.points");
    });

    for(var n = 1; n <= 2; n++)
    {
      System.out.println("Run " + n);
      runner.run(Map.of());
    }
  }
}

// Output:
// Run 1
//   named: credit points
// Run 2
//   regular: send e-mail
//   named: credit points
```

The example registers from within a stage function to keep it short. Registrations from other threads behave the same
way. [Thread Safety](thread-safety.md) describes the guarantees for concurrent configuration and execution.
