# Stage Context

Stage functions are registered independently of each other, yet they take part in the same run. They need access to
the input of the run, sometimes need to know how far the run has progressed, and must be able to stop it. The
[`StageContext`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageContext.html)
provides all of this. A new stage context is created for every run and passed to every stage function and callback
method of that run.

The stage context is also the stage function configurer of the run. Adding stage functions and enabling named stage
functions through the context are described in [Adding Stage Functions During a Run](dynamic-stage-functions.md) and
[Named Stage Functions](named-stage-functions.md).

## Reading Data Entries

`getData(String)` returns the value of the data entry with the given name, as passed to `run`. The method is generic
and casts the value to the type expected at the call site, without any conversion. A value of a different type
results in a `ClassCastException` at the call site, not inside the library. `getData` returns `null` if the data
entry does not exist or its value is `null`, and throws a `NullPointerException` if the name is `null`.

```java title="ShippingStep.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageFunction;

// records the tracking number of the delivery in the report
public final class ShippingStep implements StageFunction<DeliveryStage>
{
  @Override
  public void process(StageContext<DeliveryStage> ctx)
  {
    Delivery delivery = ctx.getData("delivery");  // (1)!
    var report = ctx.<DispatchReport>getData("report");  // (2)!

    report.setTrackingNumber("CL-" + delivery.id());
  }
}
```

1.  The declared type of the variable determines the cast. The declaration `Customer customer =
    ctx.getData("delivery")` compiles as well, but throws a `ClassCastException`, because the data entry holds a
    `Delivery`.
2.  A variable declared with `var` provides no target type, so the type argument is given explicitly. Without it, the
    variable has the type `Object`.

## Progress of a Run

The stage context reports the progress of the run from the perspective of the stage function or callback currently
being invoked:

/// define
`getCurrentStage()`

- The stage of the stage function currently being executed. Within `preStageCallback`, it is the stage about to
  start. Within `postStageCallback`, it is the stage which has just completed. Invoked outside a run, it throws a
  `StageRunnerException`.

`getProcessedStages()`

- The stages whose stage functions have all been executed. The current stage is only included within
  `postStageCallback`, once it has completed. A stage is not added if the run has been aborted in it.

`getRemainingStages()`

- The stages which have at least one stage function waiting for execution. The current stage is never included. A
  stage receives stage functions in a run only if they are registered, added or enabled for it, so stages without
  stage functions are not included either.
///

Both sets are snapshots in the form of a new `EnumSet`. Changing them does not affect the run.

The following example prints the progress at the beginning of each stage. `CHARGE`, `ROAST` and `NOTIFY` have no
stage functions in this run and therefore appear neither as remaining nor as processed stages.

```java title="ProgressExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.*;


public class ProgressExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    for(var stage: new DeliveryStage[] { VALIDATE, RESERVE, PACK, SHIP })
      factory.addStageFunction(stage, ctx -> {});

    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void preStageCallback(StageContext<DeliveryStage> ctx) {
        System.out.printf("%-8s processed=%s remaining=%s%n",
            ctx.getCurrentStage(), ctx.getProcessedStages(),
            ctx.getRemainingStages());
      }
    };

    factory.createRunner().run(Map.of(), callback);
  }
}

// Output:
// VALIDATE processed=[] remaining=[RESERVE, PACK, SHIP]
// RESERVE  processed=[VALIDATE] remaining=[PACK, SHIP]
// PACK     processed=[VALIDATE, RESERVE] remaining=[SHIP]
// SHIP     processed=[VALIDATE, RESERVE, PACK] remaining=[]
```

## Stage Functions of a Run

`getFunctions()` returns the stage functions of the run in execution order. The list contains the regular stage
functions of the factory, the stage functions added during the run and the named stage functions enabled in it. Named
stage functions which have not been enabled are not included. Each element reports the stage, order and description
of a stage function, and its state:

/// define
`WAITING`

- The stage function has not been executed yet. A stage function also remains in this state if the run has been
  aborted before it could be executed, or if `preStageFunctionCallback` has aborted the run or thrown an exception.

`EXECUTING`

- The stage function is currently being executed. Within a stage function, this is the state of the function itself.

`PROCESSED`

- The stage function has been executed without throwing an exception.

`FAILED`

- The stage function has thrown an exception. The state remains `FAILED` even if the callback has handled the
  exception and the run has continued.
///

The list is an unmodifiable snapshot. The states of its elements do not change while the run continues, so a new
list must be obtained to see later states.

Because the run reports `true` even if a callback has handled a failure, `getFunctions()` is the way to find out
which stage functions have failed. In the following example, the callback handles all exceptions so that the run
continues. The printing of the invoice fails, and a `NOTIFY` stage function lists all stage functions with their
states.

```java title="FunctionStateExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.*;


public class FunctionStateExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(VALIDATE, "check bags", ctx -> {});
    factory.addStageFunction(PACK, "print invoice", ctx -> {
      throw new IllegalStateException("printer offline");
    });
    factory.addStageFunction(NOTIFY, "list functions", ctx -> {
      for(var function: ctx.getFunctions())
        System.out.printf("%-8s %4d %-14s %s%n",
            function.getStage(), function.getOrder(),
            function.getDescription(), function.getFunctionState());
    });
    factory.addStageFunction(NOTIFY, 2000, "send e-mail", ctx -> {});

    // handles every exception, so the run continues
    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void stageExceptionHandler(StageContext<DeliveryStage> ctx,
                                        Throwable exception) {
      }
    };

    boolean completed = factory.createRunner().run(Map.of(), callback);
    System.out.println("completed: " + completed);
  }
}

// Output:
// VALIDATE 1000 check bags     PROCESSED
// PACK     1000 print invoice  FAILED
// NOTIFY   1000 list functions EXECUTING
// NOTIFY   2000 send e-mail    WAITING
// completed: true
```

## Aborting a Run

`abort()` stops a run without an exception. Aborting is the regular way to end a run early, for example when the
payment of a delivery has been declined. The run then executes no further stage functions, and `run` returns `false`.
`isAborted()` tells whether the run has been aborted.

`abort()` does not interrupt the code which invokes it. A stage function continues until it returns, and its state
becomes `PROCESSED`. If it throws an exception after aborting, the exception is still passed to the callback. The
effect on the remaining callback methods depends on where the run is aborted:

/// define
Stage function

- `postStageFunctionCallback` is invoked for the aborting stage function. `postStageCallback` is not invoked for its
  stage, and the stage is not added to the processed stages.

`preStageCallback`

- No stage function of the stage is executed and no further callback method is invoked.

`preStageFunctionCallback`

- The stage function is not executed and remains `WAITING`. `postStageFunctionCallback` is still invoked for it.

`postStageFunctionCallback`

- `postStageCallback` is not invoked for the current stage.

`postStageCallback`

- The run ends after the callback returns.
///

The following example aborts the run in `CHARGE`. The callback shows that `postStageFunctionCallback` is invoked for
the aborting stage function, but `postStageCallback` is not invoked for `CHARGE`, and the `SHIP` stage function is
not executed.

```java title="AbortExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.*;


public class AbortExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(VALIDATE, "check customer", ctx -> {});
    factory.addStageFunction(CHARGE, "charge customer", ctx -> {
      System.out.println("  payment declined");
      ctx.abort();
    });
    factory.addStageFunction(SHIP, "book parcel", ctx -> {});

    var callback = new StageRunnerCallback<DeliveryStage>() {
      @Override
      public void preStageFunctionCallback(
          StageContext<DeliveryStage> ctx, String description) {
        System.out.println("start " + description);
      }

      @Override
      public void postStageFunctionCallback(
          StageContext<DeliveryStage> ctx) {
        System.out.println("end, aborted=" + ctx.isAborted());
      }

      @Override
      public void postStageCallback(StageContext<DeliveryStage> ctx,
                                    DeliveryStage stage) {
        System.out.println("stage " + stage + " completed");
      }
    };

    boolean completed = factory.createRunner().run(Map.of(), callback);
    System.out.println("completed: " + completed);
  }
}

// Output:
// start check customer
// end, aborted=false
// stage VALIDATE completed
// start charge customer
//   payment declined
// end, aborted=true
// completed: false
```

## Lifetime and Threading

A stage context belongs to a single run. It is created when the run starts and is passed to the stage functions and
callback methods of that run only. The context is bound to the thread executing the run and is not thread safe. A
stage function which starts asynchronous work must not pass the context to other threads.

A stage context should not be retained after its run has ended. Its methods then behave as follows:
`getCurrentStage()` throws a `StageRunnerException`, `getRemainingStages()` returns an empty set, and adding or
enabling stage functions throws a `StageRunnerConfigurationException`. `abort()` has no effect, so `isAborted()` keeps
reporting whether the run itself has been aborted. `getData`, `getProcessedStages()` and `getFunctions()` continue to
report the final state of the run.
