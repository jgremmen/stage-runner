# Stage Function Methods

A stage function of the core API receives only the stage context and reads its data entries by name. A stage function
method of a Spring bean declares the values it needs as parameters instead. The library binds each parameter to a
data entry of the run, or to the stage context, when the stage function is discovered. When the run executes the stage
function, the generated code reads the bound values and invokes the method.

## Writing Stage Function Methods

A stage function method is a public method of a bean, carrying the
[stage function annotation](stage-function-annotation.md). The library places no further requirements on it:

/// define
Parameters

- Any number of parameters, each bound to a data entry or to the stage context as described below. A method without
  parameters is valid.

Return value

- Any return type is allowed. The return value is discarded.

Exceptions

- An exception thrown by the method is passed to the exception handlers of the callback, like an exception of any
  stage function. Unlike `StageFunction.process`, the method may declare checked exceptions. These reach the
  exception handlers as thrown, without being wrapped. See [Error Handling](../core/error-handling.md).

Static methods

- A static method is a stage function as well. It is registered once, even if several beans of its class exist.

Visibility of types

- The method must be public, but its bean class and parameter types may be package-private, as the generated stage
  function is defined in the package of the class declaring the method. See [Setup](setup.md#module-declaration).
///

The method is invoked on the bean as exposed by the application context. If the bean is an AOP proxy, the invocation
passes through the proxy, so its advice applies. How proxied beans are discovered is described in
[Stage Function Discovery](discovery.md).

## Binding Parameters

Each parameter is bound by the first matching rule:

1. A parameter annotated with `@Data` and a name receives the data entry with that name. The data entry must exist,
   and its type must fit the parameter type. No other data entry is considered.
2. A parameter without `@Data` whose type is `StageContext` receives the stage context of the run.
3. Any other parameter receives the data entry named like the parameter. If such a data entry exists but its type
   does not fit, the binding fails. If no data entry has the name of the parameter, the data entry is selected by
   type.

When a data entry is selected by type, the strongest match wins. The strength decreases from an identical type over
an assignable type and a type the conversion service can convert, to a parameter of type `Object`, which accepts any
data entry. Two different data entries with the same strength make the binding ambiguous.

The types involved are the declared types of the parameters of the [stage runner interface](runner-interface.md),
including generic type arguments, not the classes of the values passed at run time. The binding is therefore decided
once, when the stage functions are discovered. A parameter which cannot be bound, a missing data entry for an `@Data`
name, an unsuitable type or an ambiguous match make the startup fail with a `StageRunnerConfigurationException`
naming the parameter and the method. The parameter types of a method inherited from a generic superclass or interface
are resolved against the bean class, so a type variable binds like the type argument the bean class declares for it.

Matching by parameter name requires the bean class to be compiled with `-parameters`. Without it, rule 3 matches by
type only. See [Parameter Names](setup.md#parameter-names).

/// note | Parameters Typed as `Object` or `StageFunctionConfigurer`
Only a parameter of type `StageContext` receives the stage context. A parameter of type `Object` or
`StageFunctionConfigurer` is bound to a data entry like any other parameter. An `Object` parameter without a matching
name accepts every data entry by type. It is therefore ambiguous as soon as the stage runner interface declares more
than one data parameter, unless exactly one of them is declared as `Object` itself.
///

### Opting Out of the Stage Context

`@Data` without a name is allowed only on a parameter whose type the stage context can be assigned to, such as
`StageContext`, `StageFunctionConfigurer` or `Object`. On a `StageContext` parameter, it prevents the parameter from
receiving the stage context, and binds it by rule 3 instead. This is only needed if a data entry itself holds a stage
context. On a `StageFunctionConfigurer` or `Object` parameter, the annotation has no effect, since such a parameter is
bound by rule 3 anyway. On any other parameter, `@Data` without a name is rejected.

### Inherited `@Data` Annotations

A parameter without `@Data` uses the `@Data` annotation of the corresponding parameter of the closest method it
overrides or implements. The interfaces of a class are searched before its superclass. An annotation on the parameter
itself takes precedence. Together with
[inherited stage function annotations](stage-function-annotation.md#inherited-annotations), an interface can define
the complete binding of a stage function for all beans implementing it.

## Type Conversion

A data entry whose type is neither identical nor assignable to the parameter type is converted with a Spring
`ConversionService`, provided the conversion service can convert between the declared types. The conversion happens
each time the stage function is executed, using the class of the actual value as source type. By default, the
integration uses the unique `ConversionService` bean of the application context, or the shared
`DefaultConversionService` if there is none or more than one. A different conversion service is configured with
`setConversionService` of the processor. See [Processor Configuration](configuration.md).

Conversion also applies to `null` values: the conversion service decides what a `null` value becomes. A conversion
to `Optional`, for example, turns `null` into an empty `Optional`.

/// warning | Unintended Conversions
The `DefaultConversionService` converts between many types, including any type with a constructor or a static factory
method accepting the source type. A `String` data entry, for example, can be converted to `Locale` or even to
`Thread`. A parameter whose type does not match its data entry is therefore often converted instead of rejected at
startup. Parameter types should match the types declared by the stage runner interface wherever possible.
///

## Primitive Parameters and `null`

A data entry can have a `null` value, for example because `null` was passed to the stage runner interface. A
parameter of a reference type then receives `null`. A parameter of a primitive type cannot. When the stage function is
executed with a `null` value for a primitive parameter, it throws a `NullPointerException` with the message
`Data value '<name>' must not be null`. A data entry which is [converted](#type-conversion) to the primitive type is
passed to the conversion service instead, which decides how to handle the `null` value. The conversion services of
Spring reject it with a `ConversionFailedException`. Like any exception of a stage function, either exception is
passed to the exception handler of the callback.

## Using the Stage Context

A `StageContext` parameter gives a stage function method access to everything the core API offers: it adds stage
functions for the current run, enables named stage functions, aborts the run or reads data entries which are not
bound to parameters. See [Stage Context](../core/stage-context.md).

The following beans implement two scenarios of the [example project](../example-project.md) this way. `StockService`
adds a `ROAST` stage function for beans missing in stock, and `PaymentService` aborts the run for a customer whose
payment is declined:

```java title="StockService.java"
package com.example.roastery.delivery.steps;

import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryStage;
import com.example.roastery.delivery.DeliveryStep;
import com.example.roastery.delivery.DispatchReport;
import de.sayayi.lib.stagerunner.StageContext;
import org.springframework.stereotype.Service;

import java.util.Map;

import static com.example.roastery.delivery.DeliveryStage.RESERVE;
import static com.example.roastery.delivery.DeliveryStage.ROAST;

// reserves roasted beans; adds a roasting step for missing beans
@Service
public class StockService
{
  private final Map<String,Integer> stock = Map.of("Ethiopia Guji", 1000);


  @DeliveryStep(stage = RESERVE, description = "reserve beans")
  public void reserve(Delivery delivery, DispatchReport report,
                      StageContext<DeliveryStage> context)
  {
    for(var bag: delivery.bags())
      if (stock.getOrDefault(bag.coffee(), 0) < bag.grams())
        context.addStageFunction(ROAST, "roast " + bag.coffee(),
            c -> report.addNote("roasted " + bag.coffee()));
  }
}
```

```java title="PaymentService.java"
package com.example.roastery.delivery.steps;

import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.DeliveryStage;
import com.example.roastery.delivery.DeliveryStep;
import com.example.roastery.delivery.DispatchReport;
import de.sayayi.lib.stagerunner.StageContext;
import org.springframework.stereotype.Service;

import java.util.Set;

import static com.example.roastery.delivery.DeliveryStage.CHARGE;

// charges the customer; aborts the run if the payment is declined
@Service
public class PaymentService
{
  private final Set<String> declinedCustomers = Set.of("C-9");


  @DeliveryStep(stage = CHARGE, description = "charge customer")
  public void charge(Customer customer, DispatchReport report,
                     StageContext<DeliveryStage> context)
  {
    if (declinedCustomers.contains(customer.id()))
    {
      report.addNote("payment declined");
      context.abort();
    }
  }
}
```

The following application dispatches two deliveries with these beans. It uses the configuration class
`DeliveryConfiguration`, which registers the processor, of [Minimal Application](index.md#minimal-application). In this
example, the package `com.example.roastery.delivery.steps` scanned by `DeliveryConfiguration` contains `StockService`,
`PaymentService` and the beans `ShippingService` and `CustomerNotifier` of the same section. The first delivery
requires roasting. The second one is aborted in `CHARGE`, so it is neither shipped nor confirmed.

```java title="StageContextExample.java"
package com.example.roastery;

import com.example.roastery.config.DeliveryConfiguration;
import com.example.roastery.delivery.Bag;
import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;


public class StageContextExample
{
  public static void main(String[] args)
  {
    try(var context = new AnnotationConfigApplicationContext(
        DeliveryConfiguration.class)) {
      var pipeline = context.getBean(DeliveryPipeline.class);
      var bags = List.of(new Bag("Kenya AA", 250));

      for(var customer: List.of(
          new Customer("C-7", "Mila Novak", "mila.novak@example.com",
              false),
          new Customer("C-9", "Jonas Berg", "jonas.berg@example.com",
              false)))
      {
        var report = new DispatchReport();
        var completed = pipeline.dispatch(
            new Delivery("D-1042", bags, false), customer, report, null);

        System.out.println(customer.id() + ": completed=" + completed);
        System.out.println("  notes=" + report.getNotes());
      }
    }
  }
}

// Output:
// C-7: completed=true
//   notes=[roasted Kenya AA, confirmation sent to mila.novak@example.com]
// C-9: completed=false
//   notes=[payment declined]
```
