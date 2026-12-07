# Stage Function Annotation

The library cannot ship a ready-made annotation for stage functions, because the type of the `stage` property depends
on the stage enum of the application. Instead, the application defines its own annotation and marks its properties
with the meta-annotations of
[`StageDefinition`](https://javadoc.io/doc/de.sayayi.lib/stage-runner-spring7/0.5.0/de.sayayi.lib.stagerunner.spring/de/sayayi/lib/stagerunner/spring/annotation/StageDefinition.html).
The library reads the annotation through these meta-annotations, so the names of the properties are up to the
application.

## Defining the Annotation

The annotation of the [example project](../example-project.md) declares all four properties the library recognizes:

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

The meta-annotations map the properties to the registration of a stage function:

/// define
`@StageDefinition.Stage`

- Marks the property providing the stage. Required. The property type must be an enum, which becomes the stage enum
  of the stage runner.

`@StageDefinition.Order`

- Marks the property providing the order within the stage. Optional; the property type must be `int`. Without such
  a property, all stage functions use the default order `1000`.

`@StageDefinition.Description`

- Marks the property providing the description. Optional; the property type must be `String`. An empty description
  is treated as no description, so callbacks receive `null`. Without such a property, stage functions have no
  description.

`@StageDefinition.Name`

- Marks the property providing the name of a named stage function. Optional; the property type must be `String`. A
  method whose annotation provides a non-empty name is registered as named stage function. An empty name, or a
  missing property, registers a regular stage function.
///

The default values of the properties are a matter of the application. Declaring `""` as default for description and
name, and `StageFunctionConfigurer.DEFAULT_ORDER` for the order, gives the annotation the same defaults as the core
API. The empty description differs from the core API, where an empty description is passed to callbacks unchanged.

## Requirements

The annotation is validated when the `StageRunnerFactoryProcessor` is created. A violation of the following rules
makes the creation fail with a `StageRunnerConfigurationException`:

- The annotation must have runtime retention.
- If the annotation declares `@Target`, the targets must include `METHOD` or `ANNOTATION_TYPE`.
- Exactly one property must be marked with `@StageDefinition.Stage`, and its type must be an enum.
- Each of the other meta-annotations may mark at most one property, which must have the type stated above.

The `ANNOTATION_TYPE` target is only needed for composed annotations, described below.

## Using the Annotation

The annotation is placed on public methods of Spring beans. Methods with other visibility are not considered, even if
they carry the annotation. How the parameters of these methods are bound to data entries is described in
[Stage Function Methods](stage-function-methods.md), and which beans are scanned in
[Stage Function Discovery](discovery.md).

The following bean of the packing department declares three stage functions. `wrapBags` provides a name and is
therefore a named stage function, which `selectExtras` enables for gift deliveries.

```java title="PackingService.java"
package com.example.roastery.delivery.steps;

import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryStage;
import com.example.roastery.delivery.DeliveryStep;
import com.example.roastery.delivery.DispatchReport;
import de.sayayi.lib.stagerunner.StageContext;
import org.springframework.stereotype.Service;

import static com.example.roastery.delivery.DeliveryStage.PACK;
import static com.example.roastery.delivery.DeliveryStage.VALIDATE;

// regular and named stage functions of the packing department
@Service
public class PackingService
{
  @DeliveryStep(stage = VALIDATE, description = "select extras")
  public void selectExtras(Delivery delivery,
                           StageContext<DeliveryStage> context)
  {
    if (delivery.giftWrap())
      context.enableNamedStageFunction("gift-wrap");
  }


  @DeliveryStep(stage = PACK, order = 900, description = "pack bags")
  public void packBags(DispatchReport report) {
    report.addNote("bags packed");
  }


  @DeliveryStep(stage = PACK, name = "gift-wrap",
                description = "wrap bags")
  public void wrapBags(DispatchReport report) {
    report.addNote("bags wrapped");
  }
}
```

## Composed Annotations

Stage functions of the same stage often repeat the same annotation properties. A composed annotation captures them.
It is meta-annotated with the stage function annotation, which requires the `ANNOTATION_TYPE` target on the stage
function annotation. A method carrying the composed annotation is a stage function with the properties of the
meta-annotation.

Discovery uses the merged annotation semantics of Spring. A composed annotation can therefore expose properties of
the stage function annotation with `@AliasFor`, so that each method still provides its own value. The composed
annotation `@Notification` of the example project fixes the stage to `NOTIFY`, and lets methods provide a description
and a name:

```java title="Notification.java"
package com.example.roastery.delivery;

import org.springframework.core.annotation.AliasFor;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

// a stage function of stage NOTIFY
@Target(METHOD)
@Retention(RUNTIME)
@DeliveryStep(stage = DeliveryStage.NOTIFY)
public @interface Notification
{
  @AliasFor(annotation = DeliveryStep.class)
  String description() default "";

  @AliasFor(annotation = DeliveryStep.class)
  String name() default "";
}
```

## Inherited Annotations

A method is also a stage function if it overrides or implements a method which carries the stage function annotation,
directly or through a composed annotation. An interface can thereby define a stage function for every bean which
implements it. The following interface declares the notification of a customer. Each bean implementing it contributes
a stage function to `NOTIFY`, without carrying an annotation itself.

```java title="NotificationChannel.java"
package com.example.roastery.delivery.steps;

import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.DispatchReport;
import com.example.roastery.delivery.Notification;

// every bean implementing this interface notifies the customer
public interface NotificationChannel
{
  @Notification(description = "notify customer")
  void notify(Customer customer, DispatchReport report);
}
```

```java title="EmailChannel.java"
package com.example.roastery.delivery.steps;

import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.DispatchReport;
import org.springframework.stereotype.Service;

// inherits the stage function annotation from NotificationChannel
@Service
public class EmailChannel implements NotificationChannel
{
  @Override
  public void notify(Customer customer, DispatchReport report) {
    report.addNote("e-mail sent to " + customer.email());
  }
}
```

The `@Data` annotations of the parameters are inherited the same way. See
[Stage Function Methods](stage-function-methods.md).

## Example

The following application uses the stage runner interface `DeliveryPipeline` and the configuration class
`DeliveryConfiguration`, which registers the processor, of [Minimal Application](index.md#minimal-application). In
this example, the package `com.example.roastery.delivery.steps` scanned by `DeliveryConfiguration` contains only
`PackingService`, `NotificationChannel` and `EmailChannel`. A callback prints each stage function before it is
executed. The two runs differ only in the gift wrapping of the delivery.

```java title="AnnotationExample.java"
package com.example.roastery;

import com.example.roastery.config.DeliveryConfiguration;
import com.example.roastery.delivery.Bag;
import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DeliveryStage;
import com.example.roastery.delivery.DispatchReport;
import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;


public class AnnotationExample
{
  public static void main(String[] args)
  {
    try(var context = new AnnotationConfigApplicationContext(
        DeliveryConfiguration.class)) {
      var pipeline = context.getBean(DeliveryPipeline.class);
      var bags = List.of(new Bag("Ethiopia Guji", 250));
      var customer = new Customer("C-7", "Mila Novak",
          "mila.novak@example.com", false);

      var log = new StageRunnerCallback<DeliveryStage>() {
        @Override
        public void preStageFunctionCallback(
            StageContext<DeliveryStage> ctx, String description) {
          System.out.println("  " + ctx.getCurrentStage() + ": " +
              description);
        }
      };

      for(var giftWrap: List.of(false, true))
      {
        var report = new DispatchReport();
        System.out.println("gift wrap: " + giftWrap);
        pipeline.dispatch(new Delivery("D-1042", bags, giftWrap),
            customer, report, log);
        System.out.println("  notes: " + report.getNotes());
      }
    }
  }
}

// Output:
// gift wrap: false
//   VALIDATE: select extras
//   PACK: pack bags
//   NOTIFY: notify customer
//   notes: [bags packed, e-mail sent to mila.novak@example.com]
// gift wrap: true
//   VALIDATE: select extras
//   PACK: pack bags
//   PACK: wrap bags
//   NOTIFY: notify customer
//   notes: [bags packed, bags wrapped, e-mail sent to mila.novak@example.com]
```

The output shows each feature of this page. `wrapBags` is a named stage function and only runs for the gift delivery.
`packBags` runs before it because of its order `900`. The description `notify customer` comes from the
`@Notification` annotation of the interface method, which `EmailChannel` inherits.
