# Processor Configuration

The `StageRunnerFactoryProcessor` works without configuration. Its setters adjust which stage functions are
registered, how they are named, how parameter values are converted and how the generated classes are built. This page
lists all settings with their defaults, and describes when each of them may be changed.

## Configuring in the Bean Method

The processor is configured in the static bean method which creates it. At that point, the processor has neither
created its builders nor discovered any stage functions, so every setting can still be changed. The following version
of `DeliveryConfiguration` from [Minimal Application](index.md#minimal-application) adds a switch for a quiet mode, in
which no stage functions of `NOTIFY` are registered:

```java title="DeliveryConfiguration.java"
package com.example.roastery.config;

import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DeliveryStage;
import com.example.roastery.delivery.DeliveryStep;
import de.sayayi.lib.stagerunner.spring.StageRunnerFactoryProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

// registers the DeliveryPipeline bean; quiet mode skips notifications
@Configuration
@ComponentScan("com.example.roastery.delivery.steps")
public class DeliveryConfiguration
{
  @Bean
  static StageRunnerFactoryProcessor<DeliveryPipeline>
      deliveryPipelineProcessor()
  {
    var processor = new StageRunnerFactoryProcessor<>(
        DeliveryPipeline.class, DeliveryStep.class);

    if (Boolean.getBoolean("roastery.quiet"))
    {
      processor.setStageFunctionFilter((bean, stage, order, name) ->
          stage != DeliveryStage.NOTIFY);
    }

    return processor;
  }
}
```

The following application enables the quiet mode. The package `com.example.roastery.delivery.steps` contains the
beans `ShippingService` and `CustomerNotifier` of [Minimal Application](index.md#minimal-application). The
confirmation of `CustomerNotifier` is filtered out, so the report contains no note.

```java title="QuietModeExample.java"
package com.example.roastery;

import com.example.roastery.config.DeliveryConfiguration;
import com.example.roastery.delivery.Bag;
import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;


public class QuietModeExample
{
  public static void main(String[] args)
  {
    System.setProperty("roastery.quiet", "true");

    try(var context = new AnnotationConfigApplicationContext(
        DeliveryConfiguration.class)) {
      var report = new DispatchReport();

      context.getBean(DeliveryPipeline.class).dispatch(
          new Delivery("D-1042",
              List.of(new Bag("Ethiopia Guji", 250)), false),
          new Customer("C-7", "Mila Novak", "mila.novak@example.com",
              false),
          report, null);

      System.out.println("tracking: " + report.getTrackingNumber());
      System.out.println("notes: " + report.getNotes());
    }
  }
}

// Output:
// tracking: CL-D-1042
// notes: []
```

The setters are not thread safe. Since the bean method runs once, during the startup of the application context, this
is not a restriction in practice.

## Settings

/// define
`setStageFunctionFilter(StageFunctionFilter)`

- Decides for each discovered stage function method whether it is registered. The filter receives the bean, the
  stage, the order and the name, which is `null` for a regular stage function. A rejected method is skipped entirely,
  so its parameters are not bound and cannot fail the startup. Default: all stage functions are registered. Can be
  changed until the stage functions have been discovered.

`setStageFunctionNameGenerator(BiFunction<AnnotationAttributes,Method,String>)`

- Determines the name of a stage function from the attributes of its stage function annotation and the method. A
  `null` or empty name registers a regular stage function, any other name a named stage function. Default: the value
  of the property marked with `@StageDefinition.Name`, or no name if the annotation has no such property. Can be
  changed until the stage functions have been discovered.

`setConversionService(ConversionService)`

- The conversion service used to convert data entries to parameter types. See
  [Type Conversion](stage-function-methods.md#type-conversion). Default: the unique `ConversionService` bean of the
  application context, or the shared `DefaultConversionService` if there is none or more than one. The default is
  looked up when the first stage function is registered. The setting is only used by the default stage function
  builder. It can be changed until a stage function builder exists, that is, until `setStageFunctionBuilder` has been
  invoked or discovery has created the default builder.

`setCopyInterfaceMethodAnnotations(boolean)`

- Copies the annotations of the functional method of the stage runner interface to the method of the generated
  implementation. Default: `false`. The setting is only used by the default stage runner proxy builder. It can be
  changed until a stage runner proxy builder exists, that is, until `setStageRunnerProxyBuilder` has been invoked or
  the processor has been initialized. The processor is initialized right after its bean method returns, so the bean
  method is the only place for this setting.

`setCreateLazySingletons(boolean)`

- Creates all lazy-init singletons and factory bean products during discovery, regardless of their declared type.
  Default: `false`, which creates only those whose declared type has stage functions. See
  [Lazy Beans with an Interface Type](discovery.md#lazy-beans-with-an-interface-type). Can be changed until the
  stage functions have been discovered.

`setStageFunctionBuilder(StageFunctionBuilder)`

- Replaces the builder which turns stage function methods into stage functions. Default: a builder which generates a
  class per stage function method with Byte Buddy. Can be changed until the stage functions have been discovered. See
  [Extending the Integration](extending.md).

`setStageRunnerProxyBuilder(StageRunnerProxyBuilder)`

- Replaces the builder which generates the implementation of the stage runner interface. Default: a builder which
  generates the implementation with Byte Buddy. The setter accepts a new builder at any time, but the builder is only
  used when the stage runner bean is created. A builder set after that has no effect. See
  [Extending the Integration](extending.md).
///

The setters with an object parameter reject `null` with a `NullPointerException`. A setting changed too late is
rejected with an `IllegalStateException`, except for `setStageRunnerProxyBuilder`, as described above.

## Dependencies Between Settings

Two pairs of settings depend on each other, because one setting configures the default builder which the other one
replaces:

- `setConversionService` must be invoked before `setStageFunctionBuilder`. A custom stage function builder does not
  use the conversion service of the processor.
- `setCopyInterfaceMethodAnnotations` must be invoked before `setStageRunnerProxyBuilder`. A custom stage runner proxy
  builder does not use this setting.

In both cases, the wrong order throws an `IllegalStateException`.
