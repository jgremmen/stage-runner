# Stage Function Discovery

The processor finds the stage functions by inspecting the beans of the application context. Which beans it inspects,
and when, determines which stage functions a run executes. A stage function method on a bean which is not inspected
is silently ignored. This page describes the rules of the discovery.

## When Discovery Happens

The processor discovers the stage functions once, after all non-lazy singletons of the application context have been
instantiated. At that point, the beans contributing stage functions exist, regardless of the order in which they were
created. Discovery completes before the application context finishes its refresh. Until then, the stage runner
cannot be run. See [When Runs can Start](processor.md#when-runs-can-start).

Discovery does not repeat. A bean registered after the refresh of the application context, for example with
`registerSingleton`, is not inspected. Stage functions can still be added to the factory later, through
`FactoryAccessor`. See [Extending the Integration](extending.md).

## Which Beans are Inspected

The processor goes through the bean names of all singletons of its application context and decides for each one:

```mermaid
flowchart TD
  A{Target bean of a<br/>scoped proxy?} -- yes --> X[skipped]
  A -- no --> B{Singleton already<br/>created and not<br/>a factory bean?}
  B -- yes --> I[inspected]
  C{createLazySingletons<br/>set, or declared type<br/>has stage functions?}
  B -- no --> C
  C -- yes --> D[created if needed<br/>and inspected]
  C -- no --> X
```

/// define
Created singletons

- Every singleton which exists when discovery starts is inspected, except for objects created by a factory bean. This
  includes all non-lazy singletons.

Lazy-init singletons and factory bean products

- A singleton which has not been created yet, and every object created by a factory bean, is judged by its declared
  type: the return type of its `@Bean` method, its bean class, or the object type of its factory bean. If the declared
  type has stage function methods, the bean is created if necessary and inspected. Otherwise, it is skipped, and a
  bean which has not been created yet remains uncreated.

Scoped proxies

- The hidden target bean of a scoped proxy, named `scopedTarget.<name>`, is skipped. Its stage functions are
  discovered through the scoped proxy, whose type is determined from the target bean definition. The stage functions
  are then invoked through the proxy, which resolves the target of the current scope. This works for singleton and
  other scopes alike.

Other scopes

- Beans of other scopes, such as prototype beans, are not inspected unless they are exposed through a scoped proxy.

Parent contexts

- Only beans of the application context the processor belongs to are inspected. Beans of a parent context, such as
  the root context of a Spring MVC application, are not.
///

A bean instance exposed under several bean names is inspected only once. JDK types and other classes which cannot
carry the stage function annotation are skipped without inspecting their methods.

## Lazy Beans with an Interface Type

The rule for lazy-init singletons has one consequence which is easy to miss. If a lazy `@Bean` method declares an
interface as return type, only that interface is checked for stage functions. Stage function methods declared by the
implementation class are not found, and the bean is never created by the processor.

In the following example, `SmsNotifier` implements the interface `Notifier`, which declares no stage functions. The
SMS notifier contributes a stage function of its own to `NOTIFY`:

```java title="Notifier.java"
package com.example.roastery.sms;

// a channel for short messages, without stage functions
public interface Notifier
{
  void send(String phoneNumber, String text);
}
```

```java title="SmsNotifier.java"
package com.example.roastery.sms;

import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.DeliveryStep;
import com.example.roastery.delivery.DispatchReport;

import static com.example.roastery.delivery.DeliveryStage.NOTIFY;

// sends short messages; declares a stage function of its own
public class SmsNotifier implements Notifier
{
  @Override
  public void send(String phoneNumber, String text) {
    // hands the message to the SMS gateway
  }


  @DeliveryStep(stage = NOTIFY, description = "send SMS")
  public void notifyCustomer(Customer customer, DispatchReport report) {
    report.addNote("SMS sent to " + customer.name());
  }
}
```

A configuration class declares the notifier as lazy bean, with the interface as return type:

```java title="SmsConfiguration.java"
package com.example.roastery.sms;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

// declares the SMS notifier as lazy bean
@Configuration
public class SmsConfiguration
{
  @Bean
  @Lazy
  public Notifier smsNotifier() {
    return new SmsNotifier();
  }
}
```

The following application combines it with `DeliveryConfiguration` of
[Minimal Application](index.md#minimal-application), whose package `com.example.roastery.delivery.steps` contains
`ShippingService` and `CustomerNotifier`:

```java title="LazyBeanExample.java"
package com.example.roastery;

import com.example.roastery.config.DeliveryConfiguration;
import com.example.roastery.delivery.Bag;
import com.example.roastery.delivery.Customer;
import com.example.roastery.delivery.Delivery;
import com.example.roastery.delivery.DeliveryPipeline;
import com.example.roastery.delivery.DispatchReport;
import com.example.roastery.sms.SmsConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.List;


public class LazyBeanExample
{
  public static void main(String[] args)
  {
    try(var context = new AnnotationConfigApplicationContext(
        DeliveryConfiguration.class, SmsConfiguration.class)) {
      var report = new DispatchReport();

      context.getBean(DeliveryPipeline.class).dispatch(
          new Delivery("D-1042",
              List.of(new Bag("Ethiopia Guji", 250)), false),
          new Customer("C-7", "Mila Novak", "mila.novak@example.com",
              false),
          report, null);

      report.getNotes().forEach(note -> System.out.println("note: " + note));
    }
  }
}

// Output:
// note: confirmation sent to mila.novak@example.com
```

The SMS stage function is missing. Either of two changes fixes this. The `@Bean` method can declare the implementation
class as return type:

```java title="SmsConfiguration.java (excerpt)"
// SmsNotifier declares a stage function, so the bean is created
@Bean
@Lazy
public SmsNotifier smsNotifier() {
  return new SmsNotifier();
}

// output of LazyBeanExample:
// note: confirmation sent to mila.novak@example.com
// note: SMS sent to Mila Novak
```

Alternatively, the processor creates all lazy-init singletons and factory bean products during discovery, regardless of
their declared type, by enabling `setCreateLazySingletons`. This defeats the purpose of lazy initialization for every
bean of the application context, so declaring the implementation class is the preferred fix. See
[Processor Configuration](configuration.md).

/// tip | Finding Skipped Beans
The processor logs each lazy bean it skips at debug level, naming the bean and its declared type. The logger is named
`de.sayayi.lib.stagerunner.spring.StageRunnerFactoryProcessor`.
///

## Which Methods are Stage Functions

Within an inspected bean, the processor considers the public methods of the bean class, including inherited ones. The
bean class is the class of the bean itself, not of a proxy: for a proxied bean, the processor inspects the target
class. A method is a stage function if it carries the stage function annotation, either directly, through a
[composed annotation](stage-function-annotation.md#composed-annotations), or by
[inheritance](stage-function-annotation.md#inherited-annotations) from a method it overrides or implements.

Bridge methods and other synthetic methods are excluded. The compiler generates a bridge method when a method
overrides a generic method, and copies the annotations to it. Without the exclusion, such a stage function would be
registered twice.

A static stage function method is registered only once, for the first inspected bean whose class declares or inherits
it.

/// warning | Order of Equal Stage Functions
Discovered stage functions with the same stage and order are executed in the order in which they were registered,
like all stage functions. During discovery, this order depends on the order in which beans and their methods are
found. Java does not define the order in which a class reports its methods. Stage functions whose sequence matters
must therefore use different orders.
///

## Proxied Beans

Stage functions of beans proxied by Spring AOP are invoked through the proxy, so the advice of the proxy applies to
them. How the method is invoked depends on the kind of proxy:

/// define
Class-based (CGLIB) proxies

- The proxy is a subclass of the bean class, so the stage function method is invoked on it directly.

JDK dynamic proxies

- The proxy only implements interfaces. The stage function method is invoked through the corresponding method of one
  of these interfaces. If no interface of the proxy declares the method, startup fails with a
  `StageRunnerConfigurationException`. Declaring the method in an interface of the bean, or switching to class-based
  proxies, resolves this.
///

## Failures During Discovery

A stage function which cannot be registered, for example because a parameter cannot be bound or a named stage
function uses a name twice, fails the discovery with a `StageRunnerConfigurationException`. Its message names the
bean and contains the original problem. The application context does not start. See
[Troubleshooting](troubleshooting.md).
