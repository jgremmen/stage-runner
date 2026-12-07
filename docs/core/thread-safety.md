# Thread Safety

A factory is typically configured once and then used by many threads, each dispatching its own deliveries. This page
describes which objects of the core API can be shared between threads and which belong to a single run. The library
itself starts no threads. A run is executed entirely on the thread which invokes `run`, including all stage functions
and callback methods.

## Shared and Run-Bound Objects

The following objects can be shared between threads:

/// define
Stage runner factory

- The configuration methods of `DefaultStageRunnerFactory`, and of every factory based on
  `AbstractStageRunnerFactory`, are thread safe. Stage functions can be registered while other threads create runners
  and execute runs.

Stage runner

- A runner created by `DefaultStageRunnerFactory` keeps no state between runs. A single runner can execute runs on
  several threads at the same time.

Default callback

- The instance returned by `StageRunnerCallback.defaultCallback()` is stateless and shared by all runs.
///

The following objects belong to a single run and must not be used by other threads:

/// define
Stage context

- A stage context is bound to the thread executing its run and is not thread safe. A stage function which starts
  asynchronous work must not pass the context to it, and must not access it from callbacks of that work.

Data of a run

- The library only reads the data map, but it does not copy it. Neither the map nor the objects stored in it may be
  modified by other threads while the run is in progress. A mutable object such as `DispatchReport` belongs to one run.
///

Two kinds of objects are shared or not, depending on how the application uses them:

/// define
Stage functions

- A stage function registered with a factory is shared by all runs of all runners of that factory. Concurrent runs
  invoke the same instance concurrently. Stage functions should keep their state in the data of the run. Shared state
  outside the run must be thread safe.

Callbacks

- A callback is shared if the same instance is passed to concurrent runs. A stateless callback, like the
  `DeliveryLogCallback` of the [Callbacks](callbacks.md#a-logging-callback) page, can be shared. A callback which keeps
  state of a run, like the `TimingCallback`, needs a new instance for each run.
///

Stage functions added through the stage context and enabled named stage functions only exist in the current run.
Registering them is not subject to concurrency, but the stage function instances may still be shared if the code
adding them reuses an instance across runs.

## Concurrent Configuration and Runs

Each run takes a snapshot of the regular stage functions of its factory when it starts. A registration which completes
before a run starts is included in that run. A registration which completes while a run is in progress is not included
in that run, but in all runs started afterwards. A run starting at the same time as a registration on another thread
may or may not include it. Each run sees either all or none of the effects of a registration, never a partially
updated configuration.

Named stage functions are not part of the snapshot. A run looks them up in the factory when it enables them, so a
named stage function becomes available to all runs, including runs in progress, as soon as its registration completes.
See [Changing the Factory While Runs are in Progress](running.md#changing-the-factory-while-runs-are-in-progress).

## Example

The following example dispatches 1000 deliveries on eight threads, using one shared runner and one shared stage
function instance per stage. The `CHARGE` stage function counts the charged deliveries in shared state, so it uses an
`AtomicInteger`. The `SHIP` stage function writes to the `DispatchReport` of its run, which is not shared, and needs no
synchronization.

```java title="ConcurrentDispatchExample.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static com.example.roastery.delivery.DeliveryStage.CHARGE;
import static com.example.roastery.delivery.DeliveryStage.SHIP;


public class ConcurrentDispatchExample
{
  public static void main(String[] args) throws Exception
  {
    var charged = new AtomicInteger();  // shared by all runs
    var factory = new DefaultStageRunnerFactory<>(DeliveryStage.class);

    factory.addStageFunction(CHARGE, "charge customer",
        ctx -> charged.incrementAndGet());
    factory.addStageFunction(SHIP, "book parcel", ctx -> {
      Delivery delivery = ctx.getData("delivery");
      DispatchReport report = ctx.getData("report");  // run-bound
      report.setTrackingNumber("CL-" + delivery.id());
    });

    var runner = factory.createRunner();  // shared by all threads
    var bags = List.of(new Bag("Ethiopia Guji", 250));
    var tasks = new ArrayList<Callable<String>>();

    for(var n = 0; n < 1000; n++)
    {
      var delivery = new Delivery("D-" + n, bags, false);
      tasks.add(() -> {
        var report = new DispatchReport();  // one report per run
        runner.run(Map.of("delivery", delivery, "report", report));
        return report.getTrackingNumber();
      });
    }

    try(var executor = Executors.newFixedThreadPool(8)) {
      var trackingNumbers = new ArrayList<String>();
      for(var future: executor.invokeAll(tasks))
        trackingNumbers.add(future.get());

      System.out.println("charged: " + charged.get());
      System.out.println("distinct tracking numbers: " +
          trackingNumbers.stream().distinct().count());
    }
  }
}

// Output:
// charged: 1000
// distinct tracking numbers: 1000
```

/// warning | Unsafe Stage Function
Replacing the `AtomicInteger` above with an unsynchronized collection is unsafe. The following stage function is
invoked by all eight threads at once and corrupts the list or loses entries:

```java title="ConcurrentDispatchExample.java (unsafe excerpt)"
// UNSAFE: an ArrayList shared by concurrent runs
var charged = new ArrayList<String>();

factory.addStageFunction(CHARGE, "charge customer", ctx -> {
  Delivery delivery = ctx.getData("delivery");
  charged.add(delivery.id());
});
```
///

## Performance Considerations

The factory is optimized for configurations which change rarely and runs which start often. Starting a run and
enabling named stage functions do not lock the factory, so runs on many threads do not block each other. In return,
every registration copies the complete set of stage functions of its kind.

/// tip | Configure Once, Run Often
Registering stage functions with the factory is meant for application startup or for occasional changes. A
registration takes time proportional to the number of stage functions already registered, and registrations are
serialized. Work which differs from run to run is better expressed by
[adding stage functions during the run](dynamic-stage-functions.md) or by enabling
[named stage functions](named-stage-functions.md), which do not modify the factory.
///

Each run also copies the regular stage functions of the factory when it starts, so the cost of starting a run grows
with the number of regular stage functions. For typical workflows with a few dozen stage functions, this cost is
negligible compared to the work done by the stage functions.
