# Custom Factories and Runners

`DefaultStageRunnerFactory` creates runners which offer only the generic `run(Map, StageRunnerCallback)`. Every caller
has to know the names and types of the data entries, and every factory accepts any registration. An application can
replace both with its own types. A custom runner offers a typed API for the workflow, and a custom factory enforces
rules for its registrations. The package
[`de.sayayi.lib.stagerunner.spi`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/package-summary.html)
provides the base classes for this.

## Extension Points

/// define
[`AbstractStageRunnerFactory`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/AbstractStageRunnerFactory.html)

- The base class of all factories. It stores the registered stage functions and implements `StageFunctionConfigurer`
  and `StageFunctionConfigurer.Named`. A subclass passes the stage enum class to the protected constructor and
  implements `createRunner()`. The protected method `getStageEnumType()` returns the stage enum class.

[`AbstractStageRunner`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/AbstractStageRunner.html)

- The base class of all runners which execute the stage functions of an `AbstractStageRunnerFactory`. Its protected
  constructor takes the factory. It implements `run(Map, StageRunnerCallback)`, which creates a new stage context and
  executes the run. A subclass adds its own API on top and may override `run`.

[`DefaultStageRunnerFactory`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/DefaultStageRunnerFactory.html)

- The minimal subclass of `AbstractStageRunnerFactory`. Its `createRunner()` returns a plain `AbstractStageRunner`.
///

A runner which executes stage functions must extend `AbstractStageRunner`, since only the library can create the stage
context of a run. The registered stage functions themselves are not accessible to subclasses. A factory cannot list or
remove them.

The following methods can be overridden:

/// define
`addStageFunction(S, int, String, StageFunction)` of the factory

- All other `addStageFunction` overloads delegate to this method, so overriding it intercepts every registration of a
  regular stage function. The override registers the stage function by invoking the superclass method.

`namedStageFunction(String, S, int, String, StageFunction)` of the factory

- The same for named stage functions.

`createRunner()` of the factory

- Returns the runner. Java allows narrowing the return type to the custom runner class, so callers of the custom
  factory receive the custom runner without a cast.

`run(Map, StageRunnerCallback)` of the runner

- `run(Map)` delegates to this method, so overriding it intercepts every run. The override executes the run by
  invoking the superclass method.
///

Registrations through the stage context during a run are not affected by an overridden `addStageFunction` of the
factory. They are handled by the stage context and follow the
[position rules](dynamic-stage-functions.md#position-rules).

## A Delivery Runner

The following factory and runner tailor the core API to the [example project](../example-project.md).
`DeliveryRunnerFactory` reserves the stage `ROAST` for roasting on demand: it rejects regular stage functions for this
stage, while stage functions added during a run remain possible. Its `createRunner()` returns a `DeliveryRunner`.

```java title="DeliveryRunnerFactory.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageFunction;
import de.sayayi.lib.stagerunner.spi.AbstractStageRunnerFactory;

// creates delivery runners; ROAST only accepts stage functions of a run
public class DeliveryRunnerFactory
    extends AbstractStageRunnerFactory<DeliveryStage>
{
  public DeliveryRunnerFactory() {
    super(DeliveryStage.class);
  }


  @Override
  public void addStageFunction(DeliveryStage stage, int order,
                               String description,
                               StageFunction<DeliveryStage> function)
  {
    if (stage == DeliveryStage.ROAST)
      throw new IllegalArgumentException(
          "ROAST stage functions can only be added during a run");

    super.addStageFunction(stage, order, description, function);
  }


  @Override
  public DeliveryRunner createRunner() {
    return new DeliveryRunner(this);
  }
}
```

`DeliveryRunner` adds a typed `dispatch` method, which builds the data entries and interprets the result of the run.
It also overrides `run` to reject data without the data entries the stage functions rely on. Because `run(Map)` and
`dispatch` both end up in the overridden method, the check applies to every run.

```java title="DeliveryRunner.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.AbstractStageRunner;

import java.util.List;
import java.util.Map;
import java.util.Optional;

// typed API for dispatching deliveries; empty result if aborted
public class DeliveryRunner extends AbstractStageRunner<DeliveryStage>
{
  private static final List<String> REQUIRED_DATA =
      List.of("delivery", "customer", "report");


  DeliveryRunner(DeliveryRunnerFactory factory) {
    super(factory);
  }


  public Optional<DispatchReport> dispatch(Delivery delivery,
                                           Customer customer)
  {
    var report = new DispatchReport();
    var completed = run(Map.of(
        "delivery", delivery,
        "customer", customer,
        "report", report));

    return completed ? Optional.of(report) : Optional.empty();
  }


  @Override
  public boolean run(Map<String,Object> data,
                     StageRunnerCallback<DeliveryStage> callback)
  {
    for(var name: REQUIRED_DATA)
      if (!data.containsKey(name))
        throw new IllegalArgumentException("missing data entry " + name);

    return super.run(data, callback);
  }
}
```

The application registers its stage functions with the custom factory as before and dispatches deliveries through
the typed method:

```java title="DeliveryRunnerExample.java"
package com.example.roastery.delivery;

import java.util.List;
import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.ROAST;
import static com.example.roastery.delivery.DeliveryStage.SHIP;


public class DeliveryRunnerExample
{
  public static void main(String[] args)
  {
    var factory = new DeliveryRunnerFactory();

    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      DispatchReport report = ctx.getData("report");
      report.setTrackingNumber("CL-" + delivery.id());
    });

    try {
      factory.addStageFunction(ROAST, "roast beans", ctx -> {});
    } catch(IllegalArgumentException ex) {
      System.out.println("rejected: " + ex.getMessage());
    }

    DeliveryRunner runner = factory.createRunner();
    var delivery = new Delivery("D-1042",
        List.of(new Bag("Ethiopia Guji", 250)), false);
    var customer = new Customer("C-7", "Mila Novak",
        "mila.novak@example.com", false);

    System.out.println("tracking: " + runner.dispatch(delivery, customer)
        .map(DispatchReport::getTrackingNumber).orElse("none"));

    try {
      runner.run(Map.of("delivery", delivery));
    } catch(IllegalArgumentException ex) {
      System.out.println("rejected: " + ex.getMessage());
    }
  }
}

// Output:
// rejected: ROAST stage functions can only be added during a run
// tracking: CL-D-1042
// rejected: missing data entry customer
```

## Rules for Subclasses

A custom factory or runner keeps the guarantees of the base classes only if it follows a few rules:

- An overridden registration method must invoke the superclass method to register the stage function. The base class
  provides the thread safety of the configuration. State which the subclass adds must be thread safe as well, because
  registrations and runs may happen on different threads. See [Thread Safety](thread-safety.md).
- An overridden `run` must invoke the superclass method to execute the run. Every invocation creates a new run with
  its own stage context, so the override must not cache or reuse results of earlier runs.
- A runner shared between threads must not keep state of a run in fields. The `DeliveryRunner` above keeps the report
  of a run in a local variable for this reason.

An application which only needs a different API, without access to the base classes, can also wrap a runner instead
of extending it. `StageRunner` and `StageRunnerFactory` are functional interfaces, so a wrapper like the
`DeliveryDispatcher` on the [Factories and Runners](running.md#a-dispatcher-service) page works with any runner.
