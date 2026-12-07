# Stages and Stage Functions

A workflow consists of steps which always follow the same sequence, while each step may involve several independent
pieces of work. Stage Runner models the steps as stages and the pieces of work as stage functions. This page describes
how stages are defined, how stage functions are registered and in which order a run executes them.

## Stages

The stages of a workflow are the constants of an enum. The declaration order of the constants is the execution order
of the stages. The library compares stages by their natural enum order, so reordering the constants changes the
execution order, and a constant inserted between two others becomes a stage between them. The enum may declare fields
and methods for its own purposes; the library ignores them.

```java title="DeliveryStage.java"
package com.example.roastery.delivery;

// VALIDATE is executed first and NOTIFY last
public enum DeliveryStage {
  VALIDATE, RESERVE, CHARGE, ROAST, PACK, SHIP, NOTIFY
}
```

A stage does not need stage functions. A run only visits the stages which have at least one stage function in that
run. A stage without stage functions is skipped entirely, and callbacks are not notified about it. The stage enum can
therefore describe the complete workflow, including stages which are only populated in some runs. In the
[example project](../example-project.md), `ROAST` only receives a stage function when the stock is insufficient.

## Stage Functions

A stage function implements the functional interface
[`StageFunction`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageFunction.html).
Its single method `process` receives the [stage context](stage-context.md) of the run and returns nothing. The stage
context provides the data entries of the run, information about its progress and methods for controlling it. A stage
function passes results on by modifying an object stored in a data entry, like the `DispatchReport` of the example
project.

Short stage functions are usually written as lambdas. Longer ones are implemented as classes or referenced as
methods:

```java title="CustomerCheck.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageFunction;

// fails the run for a customer without e-mail address
public final class CustomerCheck implements StageFunction<DeliveryStage>
{
  @Override
  public void process(StageContext<DeliveryStage> ctx)
  {
    Customer customer = ctx.getData("customer");
    var email = customer.email();

    if (email == null || email.isBlank())
      throw new IllegalStateException(
          "customer " + customer.id() + " has no e-mail address");
  }
}
```

```java title="DeliveryChecks.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;

// stage functions for VALIDATE, used as method references
public final class DeliveryChecks
{
  private DeliveryChecks() {
  }


  // fails the run for a delivery without bags
  public static void checkBags(StageContext<DeliveryStage> ctx)
  {
    Delivery delivery = ctx.getData("delivery");

    if (delivery.bags().isEmpty())
      throw new IllegalStateException(
          "delivery " + delivery.id() + " has no bags");
  }


  // fails the run for bags other than 250 g and 1000 g
  public static void checkBagSizes(StageContext<DeliveryStage> ctx)
  {
    Delivery delivery = ctx.getData("delivery");

    for(var bag: delivery.bags())
      if (bag.grams() != 250 && bag.grams() != 1000)
        throw new IllegalStateException(
            "unsupported bag size " + bag.grams() + " g");
  }
}
```

An exception thrown by a stage function is passed to the exception handlers of the callback. With the default
callback, it ends the run. [Error Handling](error-handling.md) describes the alternatives.

A stage function registered with a factory is shared by all runs of all runners created by that factory. If runs are
executed concurrently, the same instance is invoked concurrently as well. Stage functions should therefore keep their
state in the data entries of the run rather than in fields. See [Thread Safety](thread-safety.md).

## Registering Stage Functions

Stage functions are registered with the `addStageFunction` methods of
[`StageFunctionConfigurer`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageFunctionConfigurer.html),
which is implemented by the stage runner factory. Four overloads exist, with any combination of the optional order
and description. A registration consists of the following properties:

/// define
`stage`

- The stage the stage function belongs to. Required; `null` is rejected with a `NullPointerException`.

`order`

- The position of the stage function within its stage. Any `int` value is allowed, including negative values.
  Defaults to `StageFunctionConfigurer.DEFAULT_ORDER`, which is `1000`.

`description`

- A text describing the stage function, for logging or monitoring. Defaults to `null`, meaning no description. The
  description is passed on unchanged, so an empty string remains an empty string.

`function`

- The stage function itself. Required; `null` is rejected with a `NullPointerException`.
///

Registrations are not deduplicated. Registering the same stage function instance twice makes each run execute it
twice.

A stage function registered with a factory applies to all runs which start after the registration. Runs in progress
are not affected, because each run works on a snapshot of the stage functions taken at its start. The stage context
implements `StageFunctionConfigurer` as well, but with different rules, since a running run has already passed some
positions. These rules are described in [Adding Stage Functions During a Run](dynamic-stage-functions.md). Stage
functions which are registered under a name and only executed when a run enables them are described in
[Named Stage Functions](named-stage-functions.md).

## Execution Order

A run executes its stage functions in the following order:

1. Stage functions of an earlier stage are executed before those of a later stage.
2. Within a stage, stage functions with a lower order are executed first.
3. Stage functions with the same stage and order are executed in the order they have been registered.

The order value is only compared within a stage. A stage function of `SHIP` with order `0` is still executed after
every stage function of `VALIDATE`. Leaving gaps between order values, as the default of `1000` does, allows
inserting stage functions later without renumbering the existing ones.

The following example registers the stage functions in a deliberately mixed sequence. The customer check is
registered last but uses the order `100`, so it is executed first within `VALIDATE`. The two bag checks share the
default order and keep their registration order. A callback prints the stage and the description of each stage
function before it is executed.

```java title="ExecutionOrderExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.SHIP;
import static com.example.roastery.delivery.DeliveryStage.VALIDATE;


public class ExecutionOrderExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(SHIP, 0, "book parcel", ctx -> {});
    factory.addStageFunction(VALIDATE, "check bags",
        DeliveryChecks::checkBags);
    factory.addStageFunction(VALIDATE, "check bag sizes",
        DeliveryChecks::checkBagSizes);
    factory.addStageFunction(VALIDATE, 100, "check customer",
        new CustomerCheck());

    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void preStageFunctionCallback(
          StageContext<DeliveryStage> ctx, String description) {
        System.out.println(ctx.getCurrentStage() + ": " + description);
      }
    };

    var delivery = new Delivery("D-1042",
        List.of(new Bag("Ethiopia Guji", 250)), false);
    var customer = new Customer("C-7", "Mila Novak",
        "mila.novak@example.com", false);

    factory.createRunner().run(
        Map.of("delivery", delivery, "customer", customer), callback);
  }
}

// Output:
// VALIDATE: check customer
// VALIDATE: check bags
// VALIDATE: check bag sizes
// SHIP: book parcel
```

## Descriptions

A description has no influence on the execution. It identifies a stage function towards observers of a run: the
callback methods `preStageFunctionCallback` and `addStageFunctionCallback` receive it, and the stage context reports
it for each stage function of the run through `getFunctions()`. See [Callbacks](callbacks.md) and
[Stage Context](stage-context.md).

/// note | Empty Descriptions
The core API does not distinguish between an empty description and other descriptions. An empty string is passed to
callbacks as an empty string. The [Spring Integration](../spring/stage-function-annotation.md), in contrast, treats an
empty description of a stage function annotation as no description and passes `null`.
///

## Runs Without Stage Functions

A run whose factory has no regular stage functions at the time the run starts ends immediately and returns `true`. No
callback method is invoked. Named stage functions registered with the factory are not executed either, because only a
running stage function or callback can enable them. A factory which consists solely of named stage functions
therefore needs at least one regular stage function which enables them.
