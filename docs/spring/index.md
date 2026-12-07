# Spring Integration

In a Spring application, the work of a stage function usually belongs to a bean. The roastery's shipping service books
parcels, and its notification service sends e-mails. With the [core API](../core/index.md), a configuration class would
have to obtain these beans, wrap their methods in lambdas and register them with a factory. Every caller would build a
data map and interpret the result of the run.

The Spring integration removes this glue code. Beans declare stage functions by annotating their methods, and callers
dispatch a run through an interface defined by the application. The library discovers the annotated methods, binds
their parameters to the data entries of the run and implements the interface.

## How It Works

The application provides four parts:

/// define
Stage enum

- The same enum as for the core API. See [Stages](../core/stage-functions.md#stages).

Stage function annotation

- An annotation defined by the application, which marks a bean method as stage function and declares its stage,
  order, description and name. Its properties are marked with the meta-annotations of `StageDefinition`. See
  [Stage Function Annotation](stage-function-annotation.md).

Stage runner interface

- An interface with a single abstract method. Its parameters become the data entries of the run, except for an
  optional `StageRunnerCallback` parameter, which is used as callback. See
  [Stage Runner Interface](runner-interface.md).

`StageRunnerFactoryProcessor`

- A bean which connects the stage function annotation with the stage runner interface. See
  [Registering the Processor](processor.md).
///

The library contributes the rest. During the startup of the application context, the processor registers a bean which
implements the stage runner interface. Once all non-lazy singletons have been instantiated, the processor scans the
singleton beans for methods carrying the stage function annotation. For each method, it generates a stage function
which obtains the arguments of the method from the stage context and invokes the method on the bean. It registers these
stage functions with an internal `DefaultStageRunnerFactory`, as named stage functions if the annotation provides a
name.

Each invocation of the stage runner interface method then creates a new runner, puts the arguments into a new data
map, and runs it with the given callback or the default callback. The method returns the result of the run, unless it
is declared `void`.

```mermaid
flowchart LR
  subgraph startup [Application context startup]
    P[StageRunnerFactoryProcessor] -->|registers| B[stage runner bean]
    P -->|discovers annotated methods of| S[singleton beans]
    S -->|generated stage functions| F[stage runner factory]
  end
  C[caller] -->|invokes interface method| B
  B -->|runs| F
```

## Minimal Application

The following example dispatches a delivery of the [example project](../example-project.md) through the Spring
integration. It reuses `DeliveryStage`, the domain types and `DispatchReport`. The code must be compiled with
`-parameters`, because the data entries are matched by parameter name. See [Setup](setup.md).

The stage function annotation `@DeliveryStep` declares the four properties the library recognizes:

```java title="DeliveryStep.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageFunctionConfigurer;
import de.sayayi.lib.stagerunner.spring.annotation.StageDefinition;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

// marks a bean method as stage function of a delivery
@Target({ METHOD, ANNOTATION_TYPE })
@Retention(RUNTIME)
public @interface DeliveryStep
{
  @StageDefinition.Stage
  DeliveryStage stage();

  @StageDefinition.Order
  int order() default StageFunctionConfigurer.DEFAULT_ORDER;

  @StageDefinition.Description
  String description() default "";

  @StageDefinition.Name
  String name() default "";
}
```

The stage runner interface `DeliveryPipeline` passes the delivery, the customer and the report as data entries named
like the parameters, and accepts an optional callback:

```java title="DeliveryPipeline.java"
package com.example.roastery.delivery;

import de.sayayi.lib.stagerunner.StageRunnerCallback;

// implemented by the library; returns false if the run is aborted
public interface DeliveryPipeline
{
  boolean dispatch(Delivery delivery, Customer customer,
                   DispatchReport report,
                   StageRunnerCallback<DeliveryStage> callback);
}
```

Two beans declare stage functions. Their parameters are bound to the data entries with the same names:

```java title="ShippingService.java"
package com.example.roastery.delivery.steps;

import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryStep;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.stereotype.Service;

import static com.example.roastery.delivery.DeliveryStage.SHIP;

// books the parcel in stage SHIP
@Service
public class ShippingService
{
  @DeliveryStep(stage = SHIP, description = "book parcel")
  public void bookParcel(Delivery delivery, DispatchReport report) {
    report.setTrackingNumber("CL-" + delivery.id());
  }
}
```

```java title="CustomerNotifier.java"
package com.example.roastery.delivery.steps;

import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.DeliveryStep;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.stereotype.Service;

import static com.example.roastery.delivery.DeliveryStage.NOTIFY;

// sends the confirmation in stage NOTIFY
@Service
public class CustomerNotifier
{
  @DeliveryStep(stage = NOTIFY, description = "send confirmation")
  public void sendConfirmation(Customer customer, DispatchReport report) {
    report.addNote("confirmation sent to " + customer.email());
  }
}
```

The configuration class `DeliveryConfiguration` registers the processor, which connects `DeliveryPipeline` with
`@DeliveryStep`. [Registering the Processor](processor.md) describes this step in detail.

```java title="DeliveryConfiguration.java"
package com.example.roastery.config;

import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DeliveryStep;
import de.sayayi.lib.stagerunner.spring.StageRunnerFactoryProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

// registers the DeliveryPipeline bean and scans for the step beans
@Configuration
@ComponentScan("com.example.roastery.delivery.steps")
public class DeliveryConfiguration
{
  @Bean
  static StageRunnerFactoryProcessor<DeliveryPipeline>
      deliveryPipelineProcessor()
  {
    return new StageRunnerFactoryProcessor<>(
        DeliveryPipeline.class, DeliveryStep.class);
  }
}
```

The `DeliveryPipeline` bean is injected or looked up like any other bean:

```java title="SpringDispatchExample.java"
package com.example.roastery;

import com.example.roastery.config.DeliveryConfiguration;
import com.example.roastery.delivery.Bag;
import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;


public class SpringDispatchExample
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
      var report = new DispatchReport();

      // null selects the default callback
      boolean completed =
          pipeline.dispatch(delivery, customer, report, null);

      System.out.println("completed: " + completed);
      System.out.println("tracking: " + report.getTrackingNumber());
      System.out.println("notes: " + report.getNotes());
    }
  }
}

// Output:
// completed: true
// tracking: CL-D-1042
// notes: [confirmation sent to mila.novak@example.com]
```

## Relationship to the Core API

The Spring integration builds on the core API rather than replacing it. All concepts of the core API remain available:

/// define
Stage context

- A stage function method can declare a `StageContext` parameter. It then reads further data entries, adds stage
  functions, enables named stage functions or aborts the run. See [Stage Function Methods](stage-function-methods.md).

Named stage functions

- A stage function whose annotation provides a non-empty name is registered as named stage function and only executed
  in runs which enable it. See [Named Stage Functions](../core/named-stage-functions.md).

Callbacks and error handling

- The callback parameter of the stage runner interface receives a `StageRunnerCallback`, which behaves exactly as
  described in [Callbacks](../core/callbacks.md) and [Error Handling](../core/error-handling.md).

Programmatic registration

- The generated stage runner bean implements `FactoryAccessor`, which gives access to the factory behind it. Stage
  functions can be registered there in addition to the discovered ones. See
  [Extending the Integration](extending.md).
///

The integration adds its own failure category. Invalid annotations, stage runner interfaces or stage function
parameters are detected while the application context starts and are reported as
`StageRunnerConfigurationException`. The stage runner can only be run once the stage functions have been discovered;
an earlier invocation fails with a `StageRunnerException`. See [Troubleshooting](troubleshooting.md).

## Packages

The Spring integration is located in two packages of the module `de.sayayi.lib.stagerunner`. Both require Spring
Framework at run time, and the default builders require Byte Buddy. See [Setup](setup.md).

/// define
[`de.sayayi.lib.stagerunner.spring`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spring/package-summary.html)

- The processor `StageRunnerFactoryProcessor`, the interface `FactoryAccessor` and the extension points
  `StageFunctionFilter`, `StageFunctionBuilder`, `StageRunnerProxyBuilder`, `StageRunnerParameter` and
  `StageFunctionAnnotation`.

[`de.sayayi.lib.stagerunner.spring.annotation`](https://javadoc.io/doc/de.sayayi.lib/stage-runner/0.4.2/de.sayayi.lib.stagerunner/de/sayayi/lib/stagerunner/spring/annotation/package-summary.html)

- The meta-annotations of `StageDefinition` for building the stage function annotation, and the annotation `@Data`
  for binding parameters to data entries.
///
