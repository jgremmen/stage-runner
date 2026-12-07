# Stage Runner Interface

Callers of a stage runner should not need to know the names of data entries or how to start a run. The Spring
integration therefore lets the application describe a run as a method of an interface, the stage runner interface.
The library implements the interface and registers the implementation as a bean. Invoking the method starts a run,
with the arguments of the method as data entries.

## Declaring the Interface

The stage runner interface must be an interface with exactly one abstract method, the functional method of the
interface. The following rules apply:

- Abstract methods inherited from super-interfaces count. The functional method can therefore be declared by a
  super-interface. A method declared with the same signature by several super-interfaces counts once.
- Default, static and private methods are ignored, as are abstract redeclarations of public `Object` methods such as
  `toString()`.
- The functional method must return `boolean` or `void`. A `boolean` method returns the result of the run, which is
  `false` if the run has been aborted. See [Return Value](../core/running.md#return-value).

An interface which violates these rules is rejected with a `StageRunnerConfigurationException` when the
`StageRunnerFactoryProcessor` is created.

Default methods are not part of the run, but they remain available on the implementation. They are a convenient place
for overloads. The following version of the `DeliveryPipeline` from [Minimal Application](index.md#minimal-application)
adds a default method which creates the report and uses the default callback:

```java title="DeliveryPipeline.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageRunnerCallback;

import java.util.Optional;

// implemented by the library; dispatch returns false if aborted
public interface DeliveryPipeline
{
  boolean dispatch(Delivery delivery, Customer customer,
                   DispatchReport report,
                   StageRunnerCallback<DeliveryStage> callback);


  // creates the report; empty result if the run is aborted
  default Optional<DispatchReport> dispatch(Delivery delivery,
                                            Customer customer)
  {
    var report = new DispatchReport();

    return dispatch(delivery, customer, report, null)
        ? Optional.of(report) : Optional.empty();
  }
}
```

## Parameters

Each parameter of the functional method is either a data parameter or the callback parameter:

/// define
Data parameter

- Every parameter whose type is not a `StageRunnerCallback` becomes a data entry of the run. The data entry is named
  by the `@Data` annotation of the parameter, or by the parameter name if there is no annotation. Its declared type,
  including generic type arguments, is the type of the data entry when stage function parameters are bound to it.
  See [Stage Function Methods](stage-function-methods.md).

Callback parameter

- A parameter whose type is `StageRunnerCallback`, or a subtype of it, is not a data entry. Its value is used as
  callback for the run. If the value is `null`, the run uses the default callback. The callback parameter is
  optional. Without it, every run uses the default callback.
///

The parameters are validated when the processor is created. Each of the following is rejected with a
`StageRunnerConfigurationException`:

- `@Data` without a name on a data parameter.
- A data parameter without `@Data` whose name is not available, because the interface has not been compiled with
  `-parameters`. See [Parameter Names](setup.md#parameter-names).
- Two data parameters with the same data entry name.
- `@Data` on the callback parameter.
- More than one callback parameter.
- A callback parameter for a different stage enum than the one of the stage function annotation. A raw or wildcard
  callback type, such as `StageRunnerCallback<?>`, is accepted.

An interface which is not compiled with `-parameters` names every data parameter with `@Data`:

```java title="DeliveryPipeline.java (without -parameters)"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.spring.annotation.Data;

// the same data entries as above, named explicitly
public interface DeliveryPipeline
{
  boolean dispatch(@Data("delivery") Delivery delivery,
                   @Data("customer") Customer customer,
                   @Data("report") DispatchReport report,
                   StageRunnerCallback<DeliveryStage> callback);
}
```

## Invoking the Interface

Each invocation of the functional method starts a new run. The implementation creates a new runner, puts the data
arguments into a new data map and runs it with the callback argument. A `null` data argument is stored as a data
entry with a `null` value. Stage functions therefore receive `null` for such an entry, unless the corresponding
parameter has a primitive type. See [Stage Function Methods](stage-function-methods.md).

The run executes on the calling thread, like any run of the core API. The implementation keeps no state between
invocations and can be used by several threads at once. See [Thread Safety](thread-safety.md).

Runs can only be started after the stage functions have been discovered. Until then, every invocation fails with a
`StageRunnerException`. See [Registering the Processor](processor.md).

The following example uses the convenience method declared above. The configuration class `DeliveryConfiguration`,
which registers the processor, and the beans `ShippingService` and `CustomerNotifier` are those of
[Minimal Application](index.md#minimal-application). No other beans contain stage functions in this example.

```java title="ConvenienceExample.java"
package com.example.roastery;

import com.example.roastery.config.DeliveryConfiguration;
import com.example.roastery.delivery.Bag;
import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;


public class ConvenienceExample
{
  public static void main(String[] args)
  {
    try(var context = new AnnotationConfigApplicationContext(
        DeliveryConfiguration.class)) {
      var pipeline = context.getBean(DeliveryPipeline.class);

      var delivery = new Delivery("D-1042",
          List.of(new Bag("Ethiopia Guji", 250)), false);
      var customer = new Customer("C-7", "Mila Novak",
          "mila.novak@example.com", false);

      System.out.println(pipeline.dispatch(delivery, customer)
          .map(DispatchReport::getTrackingNumber));
    }
  }
}

// Output:
// Optional[CL-D-1042]
```

## The Implementation

The generated implementation of the interface has the following properties:

/// define
`FactoryAccessor`

- The implementation also implements `FactoryAccessor`, which provides the stage runner factory behind it. See
  [Extending the Integration](extending.md).

`toString()`

- Returns a fixed text naming the stage runner interface. `equals` and `hashCode` are inherited from `Object`.

Annotations

- By default, the implementing method carries no annotations. With `setCopyInterfaceMethodAnnotations(true)`, the
  annotations declared on the functional method of the interface are copied to the implementing method. See
  [Processor Configuration](configuration.md).
///

The implementation is registered as a bean by the processor. Its name, scope and lazy creation are described in
[Registering the Processor](processor.md).
