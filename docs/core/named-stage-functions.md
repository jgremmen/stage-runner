# Named Stage Functions

Some stage functions only apply to certain runs. Copperleaf Roastery wraps bags only for deliveries marked as gifts,
and credits loyalty points only to members of its loyalty program. A regular stage function would have to check these
conditions itself, in every run. Adding the stage function during the run, as described in
[Adding Stage Functions During a Run](dynamic-stage-functions.md), moves its definition into the stage function which
decides about it. Named stage functions combine both approaches. They are defined once, with the factory, and a run
only executes them if it enables them.

## Registering Named Stage Functions

Named stage functions are registered with the `namedStageFunction` methods of
[`StageFunctionConfigurer.Named`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.5.0/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/StageFunctionConfigurer.Named.html),
which `DefaultStageRunnerFactory` implements. The overloads mirror those of `addStageFunction`, with an additional
name as first argument:

/// define
`name`

- Identifies the stage function when a run enables it. Required; `null` is rejected with a `NullPointerException`.
  The name must not be empty and must be unique within the factory. Otherwise, the registration is rejected with a
  `StageRunnerConfigurationException`.

`stage`, `order`, `description`, `function`

- The same as for regular stage functions, including the default order `1000` and the default description `null`.
  See [Registering Stage Functions](stage-functions.md#registering-stage-functions).
///

The library imposes no structure on names. Grouping related stage functions by a common prefix, such as
`loyalty.points` and `loyalty.survey`, allows enabling them together with a name predicate.

A registered named stage function cannot be removed or replaced. A new registration under the same name is rejected
as a duplicate. A named stage function is available to runs as soon as it has been registered, including runs which
are already in progress. See
[Changing the Factory While Runs are in Progress](running.md#changing-the-factory-while-runs-are-in-progress).

## Enabling Named Stage Functions

A run enables named stage functions through its [stage context](stage-context.md), from a stage function or a
callback method. An enabled named stage function is added to the current run at the position given by its stage and
order. It then behaves like a stage function added during the run: it appears in `getFunctions()`, is reported to
`addStageFunctionCallback` and is subject to the same
[position rules](dynamic-stage-functions.md#position-rules). Enabling only affects the current run. Each run starts
with no named stage functions enabled.

The stage context offers two methods:

/// define
`enableNamedStageFunction(String)`

- Enables the named stage function with exactly this name. Returns `true` if it has been enabled by this invocation,
  and `false` if no named stage function with this name exists or it has already been enabled in this run.

`enableNamedStageFunctions(Predicate<String>)`

- Enables all named stage functions whose name the predicate accepts. Stage functions which are already enabled in
  this run are not passed to the predicate. Returns the names of the stage functions enabled by this invocation, as an
  unordered set.
///

Both methods throw a `NullPointerException` for a `null` argument, and a `StageRunnerConfigurationException` if the
run has ended or a stage function cannot be added at its position. The predicate variant checks the positions of all
accepted stage functions first, so a position violation enables none of them. It adds them in the order in which they
have been registered with the factory. Named stage functions with the same stage and order are therefore executed in
registration order.

`addStageFunctionCallback` is invoked for each enabled stage function, after it has been added. If the callback throws
an exception, the exception propagates to the code which has invoked the enabling method. The stage functions enabled
up to this point remain enabled and are executed, while the remaining accepted stage functions are not enabled.

## Example

The following example registers the named stage functions of the [example project](../example-project.md). A
`VALIDATE` stage function enables `gift-wrap` for gift deliveries and both loyalty stage functions for loyalty
members, using a prefix predicate. The two runs differ only in the delivery and the customer.

```java title="NamedStageFunctionExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static com.example.roastery.delivery.DeliveryStage.*;


public class NamedStageFunctionExample
{
  public static void main(String[] args)
  {
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.namedStageFunction("gift-wrap", PACK, "wrap bags",
        ctx -> System.out.println("  wrapping bags"));
    factory.namedStageFunction("loyalty.points", NOTIFY, 1100,
        "credit points", ctx -> System.out.println("  crediting points"));
    factory.namedStageFunction("loyalty.survey", NOTIFY, 1200,
        "send survey", ctx -> System.out.println("  sending survey"));

    factory.addStageFunction(VALIDATE, "select extras", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      Customer customer = ctx.getData("customer");

      if (delivery.giftWrap())
        ctx.enableNamedStageFunction("gift-wrap");

      if (customer.loyaltyMember())
      {
        var enabled = ctx.enableNamedStageFunctions(
            name -> name.startsWith("loyalty."));
        System.out.println("  enabled " + new TreeSet<>(enabled));
      }
    });
    factory.addStageFunction(PACK, "pack bags",
        ctx -> System.out.println("  packing bags"));
    factory.addStageFunction(NOTIFY, "send confirmation",
        ctx -> System.out.println("  sending confirmation"));

    var runner = factory.createRunner();
    var bags = List.of(new Bag("Ethiopia Guji", 250));

    System.out.println("Regular delivery, regular customer");
    runner.run(Map.of(
        "delivery", new Delivery("D-1043", bags, false),
        "customer", new Customer("C-9", "Jonas Berg",
            "jonas.berg@example.com", false)));

    System.out.println("Gift delivery, loyalty member");
    runner.run(Map.of(
        "delivery", new Delivery("D-1042", bags, true),
        "customer", new Customer("C-7", "Mila Novak",
            "mila.novak@example.com", true)));
  }
}

// Output:
// Regular delivery, regular customer
//   packing bags
//   sending confirmation
// Gift delivery, loyalty member
//   enabled [loyalty.points, loyalty.survey]
//   packing bags
//   wrapping bags
//   sending confirmation
//   crediting points
//   sending survey
```

`gift-wrap` and `pack bags` share the stage `PACK` and the default order. The regular stage function comes first,
because `gift-wrap` is added to the run only when it is enabled, after the regular stage functions of the factory have
been positioned. The loyalty stage functions use the orders `1100` and `1200` to run after the confirmation.

/// tip | Unknown Names are not an Error
`enableNamedStageFunction` returns `false` for a name which is not registered, so a misspelled name silently enables
nothing. Where a named stage function is required, the result should be checked:

```java title="NamedStageFunctionExample.java (excerpt)"
// fails the run if gift-wrap is not registered with the factory
if (!ctx.enableNamedStageFunction("gift-wrap"))
  throw new IllegalStateException("gift-wrap is not available");
```

This check also fails if the stage function has already been enabled earlier in the same run.
///

## Choosing Between Named and Added Stage Functions

Both named stage functions and stage functions added during a run only apply to the runs which ask for them. They
differ in where the stage function is defined.

A named stage function is defined with the factory, independently of the code which enables it. This suits optional
behavior with a fixed implementation, such as gift wrapping, and allows several unrelated parts of an application to
enable the same stage function. A callback can enable named stage functions as well, for example to switch a feature
on for all runs which use that callback.

A stage function added during a run is created by the code which decides about it. It can capture values computed in
the run, like the coffee to roast in the roasting on demand example, and needs no registration with the factory.
