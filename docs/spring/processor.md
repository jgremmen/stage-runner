# Registering the Processor

The stage function annotation and the stage runner interface are plain Java types. The
[`StageRunnerFactoryProcessor`](https://javadoc.io/doc/de.sayayi.lib/stage-runner-spring7/0.5.0/de.sayayi.lib.stagerunner.spring/de/sayayi/lib/stagerunner/spring/StageRunnerFactoryProcessor.html)
connects them and makes the integration work. It registers the bean implementing the stage runner interface, discovers
the stage functions of the application context and registers them with the stage runner factory behind that bean.

## Declaring the Processor

The processor is declared as a bean. The configuration class `DeliveryConfiguration` of
[Minimal Application](index.md#minimal-application) shows the complete declaration:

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

The constructor takes the [stage runner interface](runner-interface.md) and the
[stage function annotation](stage-function-annotation.md). It validates both immediately. An annotation or an
interface which violates the rules described on these pages makes the constructor throw a
`StageRunnerConfigurationException`, which fails the startup of the application context.

The processor is a `BeanDefinitionRegistryPostProcessor`, so its bean method is declared `static`. The bean method is
also the place for configuring the processor with its setters, before the application context is refreshed. The
settings are described in [Processor Configuration](configuration.md).

The processor must be registered as a bean. It relies on the bean lifecycle for accessing the bean factory and for
discovering the stage functions. A processor added with `addBeanFactoryPostProcessor` of the application context is
not registered as a bean, and the refresh fails with an `IllegalStateException`.

The component scan in the example registers the beans which declare the stage functions. The processor does not
depend on it. It discovers stage functions in every singleton bean of the application context, however the bean has
been registered. See [Stage Function Discovery](discovery.md).

## The Stage Runner Bean

The processor registers a bean definition for the stage runner interface. The bean has the following properties:

/// define
Name

- The fully qualified name of the stage runner interface, `com.example.roastery.delivery.DeliveryPipeline` in the
  example. The name of the processor bean, `deliveryPipelineProcessor`, is unrelated.

Scope

- Singleton. The bean keeps no state between invocations and can be shared by all threads. See
  [Thread Safety](thread-safety.md).

Primary

- The bean definition is marked as primary. If the application context contains other beans of the stage runner
  interface type, the generated bean is injected wherever that type is requested.

Lazy creation

- The bean is created on first access. Creating it generates the implementation of the stage runner interface.

Type

- The bean implements the stage runner interface and `FactoryAccessor`. See
  [Extending the Integration](extending.md).
///

The bean is injected like any other bean, by its interface type:

```java title="DeliveryScheduler.java"
package com.example.roastery.schedule;

import com.example.roastery.delivery.Bag;
import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.stereotype.Component;

import java.util.List;

// dispatches the due deliveries once the application context is ready
@Component
public class DeliveryScheduler
    implements ApplicationListener<ContextRefreshedEvent>
{
  private final DeliveryPipeline pipeline;


  public DeliveryScheduler(DeliveryPipeline pipeline) {
    this.pipeline = pipeline;
  }


  @Override
  public void onApplicationEvent(ContextRefreshedEvent event) {
    dispatchDueDeliveries();
  }


  public void dispatchDueDeliveries()
  {
    var delivery = new Delivery("D-1042",
        List.of(new Bag("Ethiopia Guji", 250)), false);
    var customer = new Customer("C-7", "Mila Novak",
        "mila.novak@example.com", false);
    var report = new DispatchReport();

    var completed = pipeline.dispatch(delivery, customer, report, null);

    System.out.println("dispatched " + delivery.id() + ": " +
        completed + ", tracking " + report.getTrackingNumber());
  }
}
```

The following application starts an application context with `DeliveryConfiguration` and `DeliveryScheduler`. The
package `com.example.roastery.delivery.steps` contains the beans `ShippingService` and `CustomerNotifier` of
[Minimal Application](index.md#minimal-application).

```java title="SchedulerExample.java"
package com.example.roastery;

import com.example.roastery.config.DeliveryConfiguration;
import com.example.roastery.schedule.DeliveryScheduler;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;


public class SchedulerExample
{
  public static void main(String[] args)
  {
    // the scheduler dispatches during the refresh of the context
    try(var context = new AnnotationConfigApplicationContext(
        DeliveryConfiguration.class, DeliveryScheduler.class)) {
      System.out.println("context ready");
    }
  }
}

// Output:
// dispatched D-1042: true, tracking CL-D-1042
// context ready
```

## When Runs can Start

The processor discovers the stage functions once all non-lazy singletons of the application context have been
instantiated. Only then is the set of stage functions complete. Until discovery has completed, every invocation of
the stage runner interface fails with a `StageRunnerException`. Its message states that the stage runner cannot be run
before the stage functions of all singleton beans have been discovered.

Injecting the stage runner bean is possible at any time. Only invoking it is restricted. Code which runs while the
singletons are being created must therefore not start runs. This applies to constructors, `@PostConstruct` methods and
`InitializingBean.afterPropertiesSet`. Runs started in reaction to `ContextRefreshedEvent`, as in the example above,
or from a Spring Boot `ApplicationRunner`, take place after discovery.

/// warning | Running Too Early
The following variant of the scheduler also implements `InitializingBean` and dispatches in `afterPropertiesSet`. The
application context fails to start with the `StageRunnerException` described above:

```java title="DeliveryScheduler.java (wrong excerpt)"
// WRONG: invoked before the stage functions have been discovered
@Override
public void afterPropertiesSet() {
  dispatchDueDeliveries();
}
```
///

## Several Stage Runner Interfaces

Each processor connects exactly one stage runner interface with one stage function annotation. An application with
several workflows declares one processor per stage runner interface. Each processor registers its own stage runner
bean and uses its own stage runner factory with its own stage functions.

Workflows with different stages use different stage enums and, therefore, different stage function annotations. Two
processors can also share a stage function annotation. Both then discover the same annotated methods, and each
registers its own stage functions for them. Two stage runner interfaces offering different methods for the same
workflow can thereby share their stage functions.
