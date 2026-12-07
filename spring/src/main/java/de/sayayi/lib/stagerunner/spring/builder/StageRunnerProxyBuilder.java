/*
 * Copyright 2024 Jeroen Gremmen
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package de.sayayi.lib.stagerunner.spring.builder;

import de.sayayi.lib.stagerunner.StageRunner;
import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.StageRunnerFactory;
import de.sayayi.lib.stagerunner.exception.StageRunnerConfigurationException;
import de.sayayi.lib.stagerunner.spring.FactoryAccessor;
import de.sayayi.lib.stagerunner.spring.builder.StageRunnerParameter.CallbackParameter;
import de.sayayi.lib.stagerunner.spring.builder.StageRunnerParameter.DataParameter;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.MethodDescription.SignatureToken;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.FieldAccessor;
import net.bytebuddy.implementation.FixedValue;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.implementation.bytecode.*;
import net.bytebuddy.implementation.bytecode.assign.Assigner;
import net.bytebuddy.implementation.bytecode.assign.TypeCasting;
import net.bytebuddy.implementation.bytecode.assign.primitive.PrimitiveBoxingDelegate;
import net.bytebuddy.implementation.bytecode.constant.TextConstant;
import net.bytebuddy.implementation.bytecode.member.FieldAccess;
import net.bytebuddy.implementation.bytecode.member.MethodInvocation;
import net.bytebuddy.implementation.bytecode.member.MethodReturn;
import net.bytebuddy.implementation.bytecode.member.MethodVariableAccess;
import org.jetbrains.annotations.ApiStatus.Internal;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;
import java.util.*;

import static net.bytebuddy.description.method.MethodDescription.CONSTRUCTOR_INTERNAL_NAME;
import static net.bytebuddy.description.modifier.FieldManifestation.FINAL;
import static net.bytebuddy.description.modifier.Visibility.PRIVATE;
import static net.bytebuddy.description.modifier.Visibility.PUBLIC;
import static net.bytebuddy.dynamic.scaffold.subclass.ConstructorStrategy.Default.NO_CONSTRUCTORS;
import static net.bytebuddy.matcher.ElementMatchers.*;


/**
 * Builder that generates the proxy implementing a user defined stage runner interface at runtime using ByteBuddy.
 * <p>
 * The generated proxy subclasses the user defined stage runner interface, keeps a reference to a
 * {@link StageRunnerFactory} and implements {@link FactoryAccessor} to expose it. Each invocation of the interface
 * method obtains a new runner from the factory, collects the method arguments into a data map and runs it, optionally
 * forwarding a {@link StageRunnerCallback} parameter when present.
 * <p>
 * Instances are immutable and thread safe.
 *
 * @author Jeroen Gremmen
 * @since 0.3.0
 */
@Internal
public final class StageRunnerProxyBuilder extends AbstractBuilder
{
  /**
   * Name of the generated proxy field holding the stage runner factory.
   *
   * @since 0.3.2
   */
  private static final String FACTORY_FIELD_NAME = "factory";

  /** Whether interface method annotations are copied to the proxy method. */
  private final boolean copyInterfaceMethodAnnotations;


  /**
   * Creates a new proxy builder.
   *
   * @param copyInterfaceMethodAnnotations  if {@code true}, the annotations declared on the stage runner interface
   *                                        method are copied onto the generated proxy method
   */
  public StageRunnerProxyBuilder(boolean copyInterfaceMethodAnnotations) {
    this.copyInterfaceMethodAnnotations = copyInterfaceMethodAnnotations;
  }


  /**
   * Creates and initializes a stage runner proxy. The generated proxy implements {@code stageRunnerInterfaceType} and
   * uses {@code stageRunnerFactory} for creating new stage runner instances.
   * <p>
   * The {@code parameters} list contains one entry for each parameter of {@code stageRunnerInterfaceMethod}, in
   * declaration order. A {@link DataParameter} is stored in the data map under its name. A {@link CallbackParameter} is
   * not stored in the data map but used as callback for the execution. At most one entry is a
   * {@code CallbackParameter}, and only for a parameter whose type is assignable to {@link StageRunnerCallback}.
   * <p>
   * The proxy class is defined through a private lookup on {@code stageRunnerInterfaceType}, in the package and class
   * loader of the interface. This way package-private stage runner interfaces are supported as well. The class loader
   * of the interface must therefore be able to load the stage runner library and Spring.
   *
   * @param stageType                   stage enum type, not {@code null}
   * @param stageRunnerInterfaceType    stage runner interface type, not {@code null}
   * @param stageRunnerInterfaceMethod  functional interface method of {@code stageRunnerInterfaceType}, not
   *                                    {@code null}
   * @param parameters                  how each parameter of {@code stageRunnerInterfaceMethod} is passed to the stage
   *                                    runner, not {@code null}
   * @param stageRunnerFactory          stage runner factory instance, not {@code null}
   *
   * @return  stage runner proxy instance, never {@code null}
   *
   * @param <R>  stage runner interface type
   * @param <S>  stage enum type
   *
   * @throws StageRunnerConfigurationException  if the package of {@code stageRunnerInterfaceType} is not open to this
   *                                            library, {@code parameters} does not match the parameters of
   *                                            {@code stageRunnerInterfaceMethod} or the proxy cannot be created
   */
  public @NotNull <R,S extends Enum<S>> R createProxy(@NotNull Class<S> stageType,
                                                      @NotNull Class<R> stageRunnerInterfaceType,
                                                      @NotNull Method stageRunnerInterfaceMethod,
                                                      @NotNull List<StageRunnerParameter> parameters,
                                                      @NotNull StageRunnerFactory<S> stageRunnerFactory)
  {
    final var callbackParameterIndex = findCallbackParameterIndex(stageRunnerInterfaceMethod, parameters);
    final var stageRunnerFactoryType = parameterizedType(StageRunnerFactory.class, stageType);
    final var method = new MethodDescription.ForLoadedMethod(stageRunnerInterfaceMethod);
    final var proxyClassName = stageRunnerInterfaceType.getName() +
        '$' + stageType.getSimpleName() +
        '$' + randomString.nextString();
    final var hostLookup = hostLookup(stageRunnerInterfaceType);

    try {
      //noinspection resource
      return new ByteBuddy()
          .subclass(stageRunnerInterfaceType, NO_CONSTRUCTORS)
          .implement(parameterizedType(FactoryAccessor.class, stageType))
          .name(proxyClassName)
          .defineField(FACTORY_FIELD_NAME, stageRunnerFactoryType, PRIVATE, FINAL)
          .defineConstructor(PUBLIC)
              .withParameters(stageRunnerFactoryType)
              .intercept(new ProxyConstructorImplementation())
          .method(is(stageRunnerInterfaceMethod))
              .intercept(new ProxyMethodImplementation(method, List.copyOf(parameters), callbackParameterIndex))
              .annotateMethod(copyInterfaceMethodAnnotations ? method.getDeclaredAnnotations() : List.of())
          .method(named("getStageRunnerFactory"))
              .intercept(FieldAccessor.ofField(FACTORY_FIELD_NAME))
          .method(isToString())
              .intercept(FixedValue.value("Proxy implementation for interface " + stageRunnerInterfaceType.getName()))
          .make()
          .load(stageRunnerInterfaceType.getClassLoader(), ClassLoadingStrategy.UsingLookup.of(hostLookup))
          .getLoaded()
          .getDeclaredConstructor(StageRunnerFactory.class)
          .newInstance(stageRunnerFactory);
    } catch(StageRunnerConfigurationException ex) {
      throw ex;
    } catch(Exception ex) {
      throw new StageRunnerConfigurationException("failed to create proxy for stage runner interface " +
          stageRunnerInterfaceType, ex);
    } catch(LinkageError ex) {
      throw linkageFailure("failed to create proxy for stage runner interface " + stageRunnerInterfaceType,
          stageRunnerInterfaceType, ex);
    }
  }


  /**
   * Returns the index of the callback parameter, which is described by a {@link CallbackParameter} entry in
   * {@code parameters}.
   *
   * @param stageRunnerInterfaceMethod  stage runner interface method, not {@code null}
   * @param parameters                  parameter descriptions indexed by parameter position, not {@code null}
   *
   * @return  index of the callback parameter or {@code -1} if the method has no callback parameter
   *
   * @throws StageRunnerConfigurationException  if the number of parameter descriptions does not match the number of
   *                                            parameters, or a {@code CallbackParameter} entry does not belong to a
   *                                            single {@link StageRunnerCallback} parameter
   *
   * @since 0.4.0
   */
  @Contract(pure = true)
  private static int findCallbackParameterIndex(@NotNull Method stageRunnerInterfaceMethod,
                                                @NotNull List<StageRunnerParameter> parameters)
  {
    final var parameterTypes = stageRunnerInterfaceMethod.getParameterTypes();

    if (parameters.size() != parameterTypes.length)
    {
      throw new StageRunnerConfigurationException("expected " + parameterTypes.length + " parameter descriptions for " +
          stageRunnerInterfaceMethod + " but got " + parameters.size());
    }

    var callbackParameterIndex = -1;

    for(var p = 0; p < parameterTypes.length; p++)
      if (parameters.get(p) instanceof CallbackParameter)
      {
        if (!StageRunnerCallback.class.isAssignableFrom(parameterTypes[p]))
        {
          throw new StageRunnerConfigurationException("callback parameter " + (p + 1) + " of " +
              stageRunnerInterfaceMethod + " is not a " + StageRunnerCallback.class.getSimpleName());
        }

        if (callbackParameterIndex != -1)
        {
          throw new StageRunnerConfigurationException("duplicate callback parameter " + (p + 1) + " in " +
              stageRunnerInterfaceMethod);
        }

        callbackParameterIndex = p;
      }

    return callbackParameterIndex;
  }




  /**
   * ByteBuddy {@link Implementation} for the generated proxy constructor. It calls the super constructor and stores the
   * {@link StageRunnerFactory} parameter into the private {@code factory} field.
   */
  private static final class ProxyConstructorImplementation extends AbstractImplementation
  {
    /**
     * {@inheritDoc}
     */
    @Override
    public @NotNull ByteCodeAppender appender(@NotNull Target target)
    {
      return new ByteCodeAppender.Simple(
          // super.<init>();
          MethodVariableAccess.loadThis(),
          target.invokeSuper(new SignatureToken(CONSTRUCTOR_INTERNAL_NAME, typeDescription(void.class))),
          // this.factory = factory(param 1)
          MethodVariableAccess.loadThis(),
          MethodVariableAccess.REFERENCE.loadFrom(1),
          FieldAccess
              .forField(target
                  .getInstrumentedType()
                  .getDeclaredFields()
                  .filter(named(FACTORY_FIELD_NAME))
                  .getOnly())
              .write(),
          // return
          MethodReturn.VOID);
    }
  }




  /**
   * ByteBuddy {@link Implementation} for the generated stage runner interface method. It creates a new stage runner via
   * the factory, assembles the data map from the method parameters and invokes {@link StageRunner#run run} on it. A
   * {@link StageRunnerCallback} parameter, if declared on the interface method, is forwarded to the runner; if its
   * value is {@code null}, the {@link StageRunnerCallback#defaultCallback() default callback} is used instead. The
   * result of the run is returned if the interface method returns {@code boolean}.
   */
  private static final class ProxyMethodImplementation extends AbstractImplementation
  {
    /** Stage runner interface method. */
    private final MethodDescription method;

    /** Parameter descriptions indexed by parameter position. */
    private final List<StageRunnerParameter> parameters;

    /** Index of the callback parameter or {@code -1} if there is none. */
    private final int callbackParameterIndex;


    /**
     * Creates a new implementation for the given interface method.
     *
     * @param method                  stage runner interface method, not {@code null}
     * @param parameters              parameter descriptions indexed by parameter position, not {@code null}
     * @param callbackParameterIndex  index of the callback parameter or {@code -1} if there is none
     */
    private ProxyMethodImplementation(@NotNull MethodDescription method,
                                      @NotNull List<StageRunnerParameter> parameters, int callbackParameterIndex)
    {
      this.method = method;
      this.parameters = parameters;
      this.callbackParameterIndex = callbackParameterIndex;
    }


    /**
     * {@inheritDoc}
     */
    @Override
    public @NotNull ByteCodeAppender appender(@NotNull Target target)
    {
      final var stackManipulations = new ArrayList<StackManipulation>();

      // this.factory.createRunner() -> stack
      stackManipulations.add(MethodVariableAccess.loadThis());
      stackManipulations.add(FieldAccess
          .forField(target
              .getInstrumentedType()
              .getDeclaredFields()
              .filter(named(FACTORY_FIELD_NAME))
              .getOnly())
          .read());
      stackManipulations.add(MethodInvocation.invoke(
          typeDescription(StageRunnerFactory.class)
              .getDeclaredMethods()
              .filter(named("createRunner"))
              .getOnly()));

      // param1 = data map
      stackManipulations.addAll(
          parameters.stream().anyMatch(DataParameter.class::isInstance)
              ? buildMapWithDataNames()
              : buildMapNoDataNames());

      // param2 = callback (optional), Objects.requireNonNullElse(callback, StageRunnerCallback.defaultCallback())
      if (callbackParameterIndex != -1)
      {
        final var stageRunnerCallbackType = typeDescription(StageRunnerCallback.class);

        stackManipulations.add(MethodVariableAccess.load(method.getParameters().get(callbackParameterIndex)));
        stackManipulations.add(MethodInvocation.invoke(stageRunnerCallbackType
            .getDeclaredMethods()
            .filter(named("defaultCallback"))
            .getOnly()));
        stackManipulations.add(MethodInvocation.invoke(typeDescription(Objects.class)
            .getDeclaredMethods()
            .filter(named("requireNonNullElse"))
            .getOnly()));
        stackManipulations.add(TypeCasting.to(stageRunnerCallbackType));
      }

      stackManipulations.add(MethodInvocation.invoke(
          typeDescription(StageRunner.class)
              .getDeclaredMethods()
              .filter(named("run").and(takesArguments(callbackParameterIndex == -1 ? 1 : 2)))
              .getOnly()));

      if (method.getReturnType().represents(void.class))
      {
        stackManipulations.add(Removal.SINGLE);
        stackManipulations.add(MethodReturn.VOID);
      }
      else
        stackManipulations.add(MethodReturn.INTEGER);

      return new ByteCodeAppender.Simple(stackManipulations);
    }


    /**
     * Builds a data map instance from the interface method parameters which are passed as data. Parameters
     * with primitive types are boxed. The resulting map is unmodifiable.
     *
     * @return  the stack manipulations that leave the data map on the operand stack, never {@code null}
     */
    @Contract(pure = true)
    private @NotNull List<StackManipulation> buildMapWithDataNames()
    {
      var stackManipulations = new ArrayList<StackManipulation>();
      var hashMapType = typeDescription(HashMap.class);

      // new HashMap() -> stack
      stackManipulations.add(TypeCreation.of(hashMapType));
      stackManipulations.add(Duplication.SINGLE);
      stackManipulations.add(MethodInvocation.invoke(hashMapType
          .getDeclaredMethods()
          .filter(isDefaultConstructor())
          .getOnly()));

      var mapPutMethod = typeDescription(Map.class)
          .getDeclaredMethods()
          .filter(named("put").and(takesArguments(2)))
          .getOnly();

      for(var parameter: method.getParameters())
        if (parameters.get(parameter.getIndex()) instanceof DataParameter(var dataName))
        {
          stackManipulations.add(Duplication.SINGLE);
          stackManipulations.add(new TextConstant(dataName));
          stackManipulations.add(MethodVariableAccess.load(parameter));

          var parameterType = parameter.getType().asErasure();
          if (parameterType.isPrimitive())
          {
            stackManipulations.add(PrimitiveBoxingDelegate
                .forPrimitive(parameterType)
                .assignBoxedTo(
                    TypeDescription.Generic.OfNonGenericType.ForLoadedType.of(Object.class),
                    Assigner.DEFAULT, Assigner.Typing.STATIC));
          }

          stackManipulations.add(MethodInvocation.invoke(mapPutMethod));
          stackManipulations.add(Removal.SINGLE);
        }

      stackManipulations.add(MethodInvocation.invoke(
          typeDescription(Collections.class)
              .getDeclaredMethods()
              .filter(named("unmodifiableMap"))
              .getOnly()));

      return stackManipulations;
    }


    /**
     * Returns the stack manipulations that push an empty data map onto the operand stack. Used when none of the
     * interface method parameters is passed as data.
     *
     * @return  the stack manipulations that push an empty map, never {@code null}
     */
    @Contract(pure = true)
    private @NotNull List<StackManipulation> buildMapNoDataNames()
    {
      return List.of(MethodInvocation.invoke(
          typeDescription(Map.class)
              .getDeclaredMethods()
              .filter(named("of").and(takesNoArguments()))
              .getOnly()));
    }
  }
}
