# First Stage Runner

This page builds a first stage runner for the [example project](../example-project.md). Copperleaf Roastery dispatches
coffee deliveries to its subscribers. Each delivery is validated, charged, shipped and announced to the customer. These
steps always happen in the same order, but they are implemented by unrelated parts of the application. Stage Runner
lets each part register its work for a stage, and executes all of it in a well-defined order.

The example uses three building blocks of the core API. A stage enum defines the stages. A
[`DefaultStageRunnerFactory`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spi/DefaultStageRunnerFactory.html)
holds the registered stage functions. A
[`StageRunner`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageRunner.html)
created by the factory executes them.

## Defining the Stages

The stages of a workflow are the constants of an enum. Their declaration order determines the execution order: all
stage functions of `VALIDATE` are executed before those of `RESERVE`, and so on. The enum needs no methods or
annotations.

```java title="DeliveryStage.java"
package com.example.roastery.delivery;

// stages of a delivery, executed in declaration order
public enum DeliveryStage {
  VALIDATE, RESERVE, CHARGE, ROAST, PACK, SHIP, NOTIFY
}
```

A stage is not required to have stage functions. Stages without stage functions are skipped during a run, so the enum
can describe the complete workflow even if some stages are only used occasionally.

## Defining the Data

Stage functions receive their input from the data of the run, a `Map<String,Object>` passed to the runner. Each entry
is a data entry, identified by its name. The example passes the delivery and the customer as data entries named
`delivery` and `customer`.

```java title="Bag.java"
package com.example.roastery.delivery;

// a bag of coffee: the coffee name and the weight in grams
public record Bag(String coffee, int grams) {
}
```

```java title="Delivery.java"
package com.example.roastery.delivery;

import java.util.List;

// a delivery, passed to the run as data entry "delivery"
public record Delivery(String id, List<Bag> bags, boolean giftWrap) {
}
```

```java title="Customer.java"
package com.example.roastery.delivery;

// a customer, passed to the run as data entry "customer"
public record Customer(String id, String name, String email,
                       boolean loyaltyMember) {
}
```

## Registering Stage Functions

A stage function is a
[`StageFunction`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageFunction.html),
a functional interface whose single method receives the
[`StageContext`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageContext.html)
of the run. The stage context gives access to the data entries through `getData(String)`. The method casts the value
to the type expected at the call site without any conversion. A missing data entry results in `null`, and a value of a
different type results in a `ClassCastException` at the call site.

Stage functions are registered with the factory using `addStageFunction`. Each registration names the stage and,
optionally, an order within the stage and a description. The description is passed to callbacks and is useful for
logging. Stage functions registered without an order use the default order 1000, available as
`StageFunctionConfigurer.DEFAULT_ORDER`. Within a stage, stage functions with a lower order are executed first.
Stage functions with the same stage and order are executed in the order they have been registered.

The registration order across stages does not matter. A stage function registered for `SHIP` is executed after one
registered later for `VALIDATE`, because `SHIP` is declared after `VALIDATE`.

## Running the Stage Runner

`createRunner()` returns a new stage runner using the stage functions of the factory. `run(Map)` executes the stage
functions with the given data and returns `true` once all of them have been executed. It returns `false` if a stage
function has [aborted](../core/stage-context.md) the run. The data map must not be `null`; an empty map is valid.

A runner can be run any number of times, and each run uses its own stage context. The factory remains the place where
stage functions are registered. Stage functions registered after a run has started apply to subsequent runs only.

The complete example registers the stage functions deliberately out of stage order:

```java title="DispatchExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageRunner;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.NOTIFY;
import static com.example.roastery.delivery.DeliveryStage.SHIP;
import static com.example.roastery.delivery.DeliveryStage.VALIDATE;


public class DispatchExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      System.out.println("Shipping " + delivery.bags().size() +
          " bag(s) of delivery " + delivery.id());
    });

    factory.addStageFunction(NOTIFY, "send confirmation", ctx -> {
      Customer customer = ctx.getData("customer");
      System.out.println("Notifying " + customer.email());
    });

    factory.addStageFunction(VALIDATE, "check bags", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      if (delivery.bags().isEmpty())
        throw new IllegalStateException("delivery without bags");

      System.out.println("Validated delivery " + delivery.id());
    });

    StageRunner<DeliveryStage> runner = factory.createRunner();

    var delivery = new Delivery("D-1042",
        List.of(new Bag("Ethiopia Guji", 250)), false);
    var customer = new Customer("C-7", "Mila Novak",
        "mila.novak@example.com", false);

    boolean completed = runner.run(
        Map.of("delivery", delivery, "customer", customer));

    System.out.println("Completed: " + completed);
  }
}

// Output:
// Validated delivery D-1042
// Shipping 1 bag(s) of delivery D-1042
// Notifying mila.novak@example.com
// Completed: true
```

The output shows the stage order `VALIDATE`, `SHIP`, `NOTIFY`, although the `VALIDATE` stage function has been
registered last. The stages `RESERVE`, `CHARGE`, `ROAST` and `PACK` have no stage functions and are skipped.

## Failing Stage Functions

If a stage function throws an exception, `run(Map)` ends the run and throws a
[`StageRunnerException`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/exception/StageRunnerException.html)
instead of returning. The original exception is available as its cause. The message names the stage and the cause,
so a delivery without bags in the example above ends the run as follows:

```java title="DispatchExample.java (excerpt)"
var emptyDelivery = new Delivery("D-1043", List.of(), false);

// throws StageRunnerException: stage function failed in stage
// VALIDATE: java.lang.IllegalStateException: delivery without bags
runner.run(Map.of("delivery", emptyDelivery, "customer", customer));
```

The stage functions of the later stages are not executed. A `StageRunnerException` thrown by a stage function is
rethrown as is. This behavior is provided by the default callback and can be changed with a custom callback, as
described in [Error Handling](../core/error-handling.md). An `Error` thrown by a stage function is never passed to an
exception handler of the callback. It always ends the run and is rethrown unchanged.

## Next Steps

The [Core API](../core/index.md) section explains the concepts used on this page in depth:

/// define
[Stages and Stage Functions](../core/stage-functions.md)

- All registration options and the rules for the execution order.

[Stage Context](../core/stage-context.md)

- Data entries, progress information and aborting a run.

[Adding Stage Functions During a Run](../core/dynamic-stage-functions.md)

- Stage functions which are added by a run for this run only.

[Named Stage Functions](../core/named-stage-functions.md)

- Stage functions which are registered with the factory but only executed when a run enables them.

[Callbacks](../core/callbacks.md)

- Observing a run at stage and stage function boundaries.

[Error Handling](../core/error-handling.md)

- Exceptions thrown by the library and by stage functions, and how a run reacts to them.
///
