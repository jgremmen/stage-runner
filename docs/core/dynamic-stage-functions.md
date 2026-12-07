# Adding Stage Functions During a Run

Not every piece of work is known when the factory is configured. Whether Copperleaf Roastery has to roast beans for
a delivery depends on the stock at the moment the delivery is dispatched. Registering a roasting stage function with
the factory would execute it in every run, and checking the stock inside it would spread the decision across stages.
Instead, the stage function which reserves the stock adds a roasting stage function for the current run only.

## Adding a Stage Function

The [stage context](stage-context.md) implements `StageFunctionConfigurer`, so it offers the same `addStageFunction`
methods as the factory, with the same defaults for order and description. See
[Registering Stage Functions](stage-functions.md#registering-stage-functions). A stage function added through the
stage context differs from one registered with the factory in two ways:

- It only belongs to the current run. Other runs, including later runs of the same runner, are not affected.
- It must be positioned after the current stage function, because the run cannot go back. The exact rules follow
  below.

Once added, the stage function takes part in the run like any other stage function. It is executed at its position
given by stage and order, appears in `getFunctions()` and is reported to the callback through
`addStageFunctionCallback`. A stage function can be added to a stage which has no stage functions so far. The run
then visits this stage as well.

The following example implements roasting on demand. The `RESERVE` stage function compares the bags of the delivery
with the stock and adds a `ROAST` stage function for each coffee which is not available. The first run finds all
beans in stock, so `ROAST` remains empty and is skipped. The second run adds a stage function for `ROAST`.

```java title="RoastOnDemandExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.*;


public class RoastOnDemandExample
{
  public static void main(String[] args)
  {
    // roasted beans in stock, in grams
    var stock = Map.of("Ethiopia Guji", 1000);
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(RESERVE, "reserve beans", ctx -> {
      Delivery delivery = ctx.getData("delivery");

      for(var bag: delivery.bags())
        if (stock.getOrDefault(bag.coffee(), 0) < bag.grams())
          ctx.addStageFunction(ROAST, "roast " + bag.coffee(),
              c -> System.out.println("    roasting " + bag.coffee()));
    });
    factory.addStageFunction(PACK, "pack bags", ctx -> {});

    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void preStageFunctionCallback(
          StageContext<DeliveryStage> ctx, String description) {
        System.out.println("  " + ctx.getCurrentStage() + ": " +
            description);
      }

      @Override
      public void addStageFunctionCallback(DeliveryStage stage,
                                           int order,
                                           String description) {
        System.out.println("  added to " + stage + ": " + description);
      }
    };

    var runner = factory.createRunner();

    for(var coffee: List.of("Ethiopia Guji", "Kenya AA"))
    {
      var delivery = new Delivery("D-1042",
          List.of(new Bag(coffee, 250)), false);

      System.out.println("Delivery of " + coffee);
      runner.run(Map.of("delivery", delivery), callback);
    }
  }
}

// Output:
// Delivery of Ethiopia Guji
//   RESERVE: reserve beans
//   PACK: pack bags
// Delivery of Kenya AA
//   RESERVE: reserve beans
//   added to ROAST: roast Kenya AA
//   ROAST: roast Kenya AA
//     roasting Kenya AA
//   PACK: pack bags
```

## Position Rules

A run executes its stage functions in a single pass. A stage function positioned at or before a point the run has
already passed could never be executed, so the stage context rejects it. The position of a stage function is given by
its stage and order. Within the same stage and order, an added stage function is positioned after the existing ones.
The current stage function is the one whose stage function or callback methods are being invoked.

The rules depend on where the stage function is added from:

/// define
Stage function

- The added stage function must be positioned after the current stage function. A stage function with the same stage
  and order as the current one is therefore accepted and executed after it. The same rule applies to
  `preStageFunctionCallback`, `postStageFunctionCallback` and the exception handlers of the callback.

`preStageCallback`

- In addition to the positions after the current stage function, the stage which is about to start accepts stage
  functions positioned in front of its first stage function. Such a stage function becomes the first one of the stage
  to be executed. `preStageCallback` is the latest point at which this is possible.

`postStageCallback`

- The completed stage accepts no further stage functions, even with a higher order. Stage functions can be added to
  all later stages.
///

A stage which has been skipped because it had no stage functions counts as passed. Once the run has moved beyond
`ROAST`, a stage function for `ROAST` is rejected, even from the `preStageCallback` of the next stage. Stage functions
for a stage which may be needed must therefore be added before the run reaches it, as `RESERVE` does in the example
above.

The following example uses `preStageCallback` to add a stage function in front of the first stage function of
`CHARGE`. Added from `preStageFunctionCallback` instead, the same stage function would be rejected, because the stage
function about to be executed cannot be replaced at that point.

```java title="PreStageExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.CHARGE;


public class PreStageExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(CHARGE, "charge customer",
        ctx -> System.out.println("charging customer"));

    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void preStageCallback(StageContext<DeliveryStage> ctx) {
        if (ctx.getCurrentStage() == CHARGE)
          ctx.addStageFunction(CHARGE, 0, "verify payment method",
              c -> System.out.println("verifying payment method"));
      }
    };

    factory.createRunner().run(Map.of(), callback);
  }
}

// Output:
// verifying payment method
// charging customer
```

## Rejected Stage Functions

A stage function which violates the position rules is not added. Instead, the stage context aborts the run and throws
a [`StageRunnerConfigurationException`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/exception/StageRunnerConfigurationException.html)
which names the stage and order. Adding a stage function after the run has ended throws the same exception.

How the exception propagates depends on where it occurs. Thrown out of a stage function, it is passed to the
callback's `stageConfigurationExceptionHandler`. The default implementation rethrows it, so `run` ends with the
`StageRunnerConfigurationException`. A callback which handles the exception lets the run end normally, and `run`
returns `false`, since the run has already been aborted. Thrown out of a callback method, the exception is not passed
to a handler and propagates to the caller of `run`. See [Error Handling](error-handling.md).

/// warning | Catching the Exception does not Resume the Run
The run is aborted before the exception is thrown. A stage function which catches the
`StageRunnerConfigurationException` itself cannot undo this: it continues to its end, but no further stage function
is executed, and `run` returns `false`.
///

The following example adds a `VALIDATE` stage function while the run is in `SHIP`. The first run uses the default
callback and fails. In the second run, the stage function catches the exception, and the run returns `false` without
executing the `NOTIFY` stage function.

```java title="RejectedExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.exception.StageRunnerConfigurationException;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.*;


public class RejectedExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      try {
        ctx.addStageFunction(VALIDATE, c -> {});
      } catch(StageRunnerConfigurationException ex) {
        if (ctx.getData("rethrow") != null)
          throw ex;
        System.out.println("caught: " + ex.getMessage());
      }
    });
    factory.addStageFunction(NOTIFY, "send e-mail",
        ctx -> System.out.println("sending e-mail"));

    var runner = factory.createRunner();

    try {
      runner.run(Map.of("rethrow", true));
    } catch(StageRunnerConfigurationException ex) {
      System.out.println("run failed: " + ex.getMessage());
    }

    System.out.println("completed: " + runner.run(Map.of()));
  }
}

// Output:
// run failed: stage runner has passed beyond stage VALIDATE and order 1000
// caught: stage runner has passed beyond stage VALIDATE and order 1000
// completed: false
```

## Enabling Named Stage Functions

Enabling a [named stage function](named-stage-functions.md) adds it to the current run, so the same position rules
apply. When several named stage functions are enabled with one invocation, all of them are checked first. If one of
them is rejected, none of them is enabled.

An added stage function is reported to `addStageFunctionCallback` after it has become part of the run. If the callback
throws an exception, the exception propagates to the code adding the stage function, but the stage function is not
removed again. See [Callbacks](callbacks.md#callback-methods).
