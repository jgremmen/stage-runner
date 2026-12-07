# Troubleshooting

Most problems of the Spring integration surface while the application context starts, as a
`StageRunnerConfigurationException` whose message names the cause. This page lists these messages, grouped by the
point at which they occur, followed by problems which produce no message at all: stage functions which are not
executed, or executed more than once. The messages are quoted up to the first variable part.

## Startup Fails When the Processor is Created

The constructor of `StageRunnerFactoryProcessor` validates the stage function annotation and the stage runner
interface. A violation fails the bean method creating the processor:

/// define
`Annotation must have runtime retention`

- The stage function annotation lacks `@Retention(RUNTIME)`. See
  [Requirements](stage-function-annotation.md#requirements).

`Annotation must be applicable to methods or annotation types`

- The `@Target` of the stage function annotation includes neither `METHOD` nor `ANNOTATION_TYPE`.

`No @Stage annotation found`, `Duplicate @... annotation`, `... is not ...`

- No property of the stage function annotation is marked with `@StageDefinition.Stage`, a meta-annotation is used
  twice, or a marked property has the wrong type.

`... is not an interface`, `... is not a functional interface`, `... has no functional method`

- The stage runner type is a class, or has no or more than one abstract method. See
  [Declaring the Interface](runner-interface.md#declaring-the-interface).

`... must return boolean or void`

- The functional method returns another type, including `Boolean`.

`unable to detect data name for parameter`

- A data parameter of the stage runner interface has neither `@Data` with a name nor a parameter name in the class
  file. Compile with `-parameters` or name the data entry with `@Data`. See
  [Parameter Names](setup.md#parameter-names).

`@Data without name is not allowed for parameter`, `duplicate data name`

- A data parameter of the stage runner interface carries `@Data` without a name, or two data parameters use the same
  data entry name.

`@Data is not allowed for callback parameter`, `duplicate callback parameter`, `callback parameter ... must be a`

- The callback parameter carries `@Data`, the method declares more than one callback parameter, or the callback is
  declared for a different stage enum. See [Parameters](runner-interface.md#parameters).
///

## Startup Fails During Discovery

Errors in a stage function method are detected when the processor discovers it. The message starts with
`failed to register stage functions of bean '<name>':`, followed by the actual problem:

/// define
`Unknown data type for parameter`

- The parameter is not annotated with a `@Data` name, and neither its name nor its type matches a data entry. Either
  the stage runner interface lacks the data parameter, or the types do not fit. See
  [Binding Parameters](stage-function-methods.md#binding-parameters).

`Ambiguous type for parameter`

- The parameter is matched by type, and several data entries fit equally well. Name the data entry with `@Data`, or
  compile with `-parameters` so that the parameter name is used. The message mentions `-parameters` if the parameter
  names are missing.

`Unknown @Data name`

- `@Data` names a data entry which the stage runner interface does not declare.

`Data '...' of type ... cannot be supplied to parameter`

- The data entry selected by name has a type which is neither assignable nor convertible to the parameter type.

`@Data without name is only allowed for a parameter which can be assigned the stage context`

- `@Data` without a name is placed on a parameter of another type than `StageContext`, `StageFunctionConfigurer` or
  `Object`. See [Opting Out of the Stage Context](stage-function-methods.md#opting-out-of-the-stage-context).

`name '...' must be unique for this stage runner factory`

- Two stage function methods have the same name, provided by the annotation or by a name generator.

`stage function ... cannot be invoked on proxy`

- The bean is a JDK dynamic proxy, and none of its interfaces declares the stage function method. See
  [Proxied Beans](discovery.md#proxied-beans).

`failed to access package ... the package must be open to`

- On the module path, the package of the class declaring the stage function method is not open to
  `de.sayayi.lib.stagerunner.spring`. See [Module Declaration](setup.md#module-declaration).

`... must be able to load the stage runner library and Spring`

- The class loader of the class declaring the stage function method cannot load the library or Spring. See
  [Class Loaders](setup.md#class-loaders).
///

The last two messages also occur for the package and the class loader of the stage runner interface. They are then
reported when the stage runner bean is created, at its first injection or lookup, without the prefix naming a bean.

The following failures are not reported as `StageRunnerConfigurationException`:

/// define
`NoClassDefFoundError` or `ClassNotFoundException` for a class of `net.bytebuddy`

- Byte Buddy has been excluded from the dependencies. See [Dependencies](setup.md#dependencies).

`IllegalStateException`: `stage runner factory processor for ... must be registered as a bean`

- The processor has been added with `addBeanFactoryPostProcessor` instead of being registered as a bean. See
  [Declaring the Processor](processor.md#declaring-the-processor).

`IllegalStateException` from a setter of the processor

- A setting has been changed after the point up to which it is accepted. See
  [Processor Configuration](configuration.md#settings).
///

## Runs Fail

/// define
`StageRunnerException`: `stage runner ... cannot be run before the stage functions of all singleton beans
have been discovered`

- The stage runner interface has been invoked during the startup of the application context, for example from a
  constructor or an `afterPropertiesSet` method. See [When Runs can Start](processor.md#when-runs-can-start).

`NullPointerException`: `Data value '...' must not be null`

- A data entry with a `null` value is bound to a primitive parameter without conversion. With the default callback,
  the run ends with a `StageRunnerException` whose message contains this text. Declare the parameter with the wrapper
  type, or pass a value. See [Primitive Parameters and null](stage-function-methods.md#primitive-parameters-and-null).

`ConversionFailedException` for a `null` value and a primitive type

- A data entry with a `null` value is converted to a primitive parameter. The conversion service rejects the value.
  The remedies are the same as for the `NullPointerException` above.
///

Exceptions thrown by the stage function methods themselves are handled like those of any stage function. See
[Error Handling](../core/error-handling.md).

## A Stage Function is not Executed

A stage function method which the processor does not find produces no message. The most likely causes are:

/// define
The method is not public

- Only public methods are considered. An annotated method with another visibility is silently ignored.

The bean is lazy and declared with an interface type

- A lazy `@Bean` method whose return type does not declare the stage function hides it. See
  [Lazy Beans with an Interface Type](discovery.md#lazy-beans-with-an-interface-type).

The bean is not inspected

- Beans of a parent context, beans of other scopes without scoped proxy, and beans registered after the refresh of
  the application context are not inspected. See [Which Beans are Inspected](discovery.md#which-beans-are-inspected).

The stage function has been excluded

- A `StageFunctionFilter` has rejected it, or an overridden `isStageFunction` of a processor subclass. See
  [Extending the Integration](extending.md).

The stage function is a named stage function

- The annotation or a name generator provides a name, but no stage function or callback enables it during the run.
  See [Named Stage Functions](../core/named-stage-functions.md).
///

The causes of the core API apply as well, for example an aborted run. See
[Common Pitfalls](../core/pitfalls.md#a-stage-function-is-not-executed).

## A Stage Function is Executed More Than Once

The library registers a stage function once per bean instance. The following situations therefore do not lead to
duplicates: bridge methods, a static method exposed by several beans, the target bean of a scoped proxy, and a bean
instance exposed under several names. Duplicates have one of these causes:

/// define
Several beans of the same class

- Every bean instance contributes its own stage functions. Two `@Bean` methods returning the same class, or a
  component scan combined with a `@Bean` method for the same class, make each stage function of the class run twice.

Annotated and registered programmatically

- A method which carries the stage function annotation and is also registered through `FactoryAccessor` is registered
  twice.

Two processors share an annotation

- Each processor registers its own stage functions for the same methods. This only causes duplicate executions if
  both stage runner interfaces are invoked for the same work. See
  [Several Stage Runner Interfaces](processor.md#several-stage-runner-interfaces).
///

## Finding the Cause

The processor logs each stage function it registers at debug level, with its stage, order, description and, for a
named stage function, its name. It also logs each lazy bean it skips, with its declared type. The logger is named
`de.sayayi.lib.stagerunner.spring.StageRunnerFactoryProcessor`. Comparing this log with the expected stage functions
shows whether a stage function is missing, duplicated or registered with unexpected properties.
