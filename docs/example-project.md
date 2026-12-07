# Example Project

<!--
Authoring conventions for examples on all pages (not rendered):
- The word "order" is reserved for the order of a stage function and is never used for a business entity.
- Sample values: delivery "D-1042" with bag "Ethiopia Guji" (250 g), customer "C-7" "Mila Novak"
  <mila.novak@example.com>. Customer "C-9" "Jonas Berg" <jonas.berg@example.com> is the customer whose payment is
  declined (delivery "D-1043"). Customer "C-12" "Lena Hart" has no e-mail address (empty string). Use example.com for
  all e-mail addresses.
- Core examples use package com.example.roastery.delivery, Spring beans com.example.roastery.delivery.steps,
  Spring configuration com.example.roastery.config, scheduler com.example.roastery.schedule, SMS channel
  com.example.roastery.sms, processor extensions com.example.roastery.extension, module com.example.roastery.
- Callbacks used in examples: DeliveryLogCallback (logs stage boundaries and descriptions), a timing callback for
  performance-related examples.
-->

The examples in this manual build on a single fictional application, so that each page can extend what earlier pages
have shown. Copperleaf Roastery is a specialty coffee roaster that sends regular coffee deliveries to its subscribers.
Every delivery is dispatched by a stage runner. This page introduces the stages, the domain types, the data entries
and the scenarios the examples use.

## The Delivery Workflow

Dispatching a delivery always takes the same steps in the same order. The steps are implemented by unrelated parts of
the application: stock management, payment, roasting, packing, shipping and customer communication. Each part
registers stage functions for the stages it is responsible for, and the stage runner executes them in stage order.

```mermaid
flowchart LR
  VALIDATE --> RESERVE --> CHARGE --> ROAST --> PACK --> SHIP --> NOTIFY
  style ROAST stroke-dasharray: 5 5
```

The stages are the constants of the enum `DeliveryStage`:

/// define
`VALIDATE`

- Checks the delivery and the customer data before anything is reserved or charged.

`RESERVE`

- Reserves roasted beans in stock for every bag of the delivery.

`CHARGE`

- Charges the customer. A declined payment aborts the run.

`ROAST`

- Roasts beans which are missing in stock. The stage has no stage functions of its own. A `RESERVE` stage function
  adds one during the run if the stock is insufficient, otherwise the stage is skipped.

`PACK`

- Packs the coffee bags, including gift wrapping if requested.

`SHIP`

- Books the parcel with the carrier and records the tracking number.

`NOTIFY`

- Informs the customer about the shipped delivery.
///

```java title="DeliveryStage.java"
package com.example.roastery.delivery;

// stages of a delivery, executed in declaration order
public enum DeliveryStage {
  VALIDATE, RESERVE, CHARGE, ROAST, PACK, SHIP, NOTIFY
}
```

## Domain Types

A delivery consists of one or more bags of coffee and belongs to a customer. Delivery, bag and customer are immutable
records.

```java title="Bag.java"
package com.example.roastery.delivery;

// a bag of coffee: the coffee name and the weight in grams
public record Bag(String coffee, int grams) {
}
```

```java title="Delivery.java"
package com.example.roastery.delivery;

import java.util.List;

// a delivery; giftWrap requests the gift-wrap stage function
public record Delivery(String id, List<Bag> bags, boolean giftWrap) {
}
```

```java title="Customer.java"
package com.example.roastery.delivery;

// a customer; loyalty members receive the loyalty stage functions
public record Customer(String id, String name, String email,
                       boolean loyaltyMember) {
}
```

The results of a run are collected in a `DispatchReport`. Unlike the other types, it is mutable. The stage context
provides read access to the data entries only, and the data map passed to the runner is used as is. A stage function
therefore passes results on by modifying an object stored in the data map. The caller creates the report, passes it
to the run and reads it afterwards.

```java title="DispatchReport.java"
package com.example.roastery.delivery;

import java.util.ArrayList;
import java.util.List;

// collects the results of a single run: tracking number and notes
public final class DispatchReport
{
  private final List<String> notes = new ArrayList<>();
  private String trackingNumber;


  public String getTrackingNumber() {
    return trackingNumber;
  }


  public void setTrackingNumber(String trackingNumber) {
    this.trackingNumber = trackingNumber;
  }


  public List<String> getNotes() {
    return List.copyOf(notes);
  }


  public void addNote(String note) {
    notes.add(note);
  }
}
```

A report belongs to a single run. Runs executed concurrently each receive their own report.

## Data Entries

Each run receives the following data entries:

/// define
`delivery`

- The `Delivery` to dispatch.

`customer`

- The `Customer` receiving the delivery.

`report`

- The `DispatchReport` of this run. The `SHIP` stage stores the tracking number, other stages add notes.
///

The [First Stage Runner](getting-started/first-stage-runner.md) uses only `delivery` and `customer`. Later examples
add the report where a run produces a result.

## Named Stage Functions

Some stage functions only apply to specific deliveries. They are registered as named stage functions and enabled by
a stage function of an earlier stage:

/// define
`gift-wrap`

- Wraps the bags in the `PACK` stage. It is enabled if `Delivery.giftWrap()` is `true`.

`loyalty.points`

- Credits loyalty points in the `NOTIFY` stage.

`loyalty.survey`

- Sends a satisfaction survey in the `NOTIFY` stage.
///

Both loyalty stage functions are enabled for loyalty members. They share the prefix `loyalty.`, so a single call with
a name predicate enables both of them. [Named Stage Functions](core/named-stage-functions.md) shows how.

## Scenarios

Several pages use the example to demonstrate a specific feature:

/// define
Ordering within a stage

- `VALIDATE` checks the customer before the bags of the delivery, using stage functions with different orders. See
  [Stages and Stage Functions](core/stage-functions.md).

Declined payment

- A `CHARGE` stage function aborts the run if the payment is declined, so the runner returns `false`. See
  [Stage Context](core/stage-context.md).

Roasting on demand

- A `RESERVE` stage function adds a `ROAST` stage function for beans missing in stock. See
  [Adding Stage Functions During a Run](core/dynamic-stage-functions.md).

Carrier timeout

- A `SHIP` stage function fails because the carrier does not respond in time. See
  [Error Handling](core/error-handling.md).

Logging and timing

- A callback logs the stage boundaries and the descriptions of the stage functions, another one measures their
  duration. See [Callbacks](core/callbacks.md).
///

## Spring Variant

The [Spring Integration](spring/index.md) part of the manual dispatches the same deliveries, but declares the stage
functions as annotated methods of Spring beans. It uses the following types:

/// define
`@DeliveryStep`

- The stage function annotation, with the properties `stage`, `order`, `description` and `name`.

`@Notification`

- A composed annotation, meta-annotated with `@DeliveryStep(stage = DeliveryStage.NOTIFY)`. It passes its
  `description` and `name` on to `@DeliveryStep`.

`DeliveryPipeline`

- The stage runner interface. Its method `boolean dispatch(Delivery delivery, Customer customer,
  DispatchReport report, StageRunnerCallback<DeliveryStage> callback)` passes the data entries `delivery`,
  `customer` and `report`, and the callback for the run.

`StockService`, `PaymentService`, `PackingService`, `ShippingService`, `CustomerNotifier`

- The beans declaring the stage functions, one for each part of the application. `StockService` adds the `ROAST`
  stage function during the run, so no bean declares one.

`NotificationChannel`, `EmailChannel`

- An interface declaring the stage function for notifying the customer, and a bean implementing it. The bean inherits
  the stage function annotation from the interface method.

`DeliveryConfiguration`

- The configuration class registering the `StageRunnerFactoryProcessor`.

`DeliveryScheduler`

- A bean which dispatches due deliveries once the application context has been refreshed.

`LabelPrinter`, `ThreadScopeConfiguration`

- A label printer which is not thread safe, declared in a thread scope, and the configuration registering that scope.

`Notifier`, `SmsNotifier`, `SmsConfiguration`

- An SMS channel declared as lazy bean, used to show how the declared type of a lazy bean affects discovery.

`NotificationSelector`, `ReportArchiver`, `LegacyNotifier`

- Beans used to show the extension points: enabling generated named stage functions, registering a stage function
  programmatically, and a deprecated stage function which a processor subclass ignores.

`DeliveryProcessor`, `JdkProxyBuilder`

- A processor subclass and a stage runner proxy builder based on JDK dynamic proxies.
///

The domain types and the stage enum are shared by both variants.

## Packages

The core examples are located in the package `com.example.roastery.delivery`. The Spring variant declares its
annotations and the stage runner interface in the same package. It adds the beans in
`com.example.roastery.delivery.steps`, the configuration in `com.example.roastery.config`, the scheduler in
`com.example.roastery.schedule`, the SMS channel in `com.example.roastery.sms` and the processor extensions in
`com.example.roastery.extension`. Its example applications are located in `com.example.roastery`. Examples for the
Java module system use the module name `com.example.roastery`.
