/*
 * Copyright 2026 Jeroen Gremmen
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
package de.sayayi.lib.stagerunner.spring;

import de.sayayi.lib.stagerunner.StageRunnerCallback;
import de.sayayi.lib.stagerunner.TestStage;
import de.sayayi.lib.stagerunner.exception.StageRunnerConfigurationException;
import de.sayayi.lib.stagerunner.spring.annotation.Data;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * Tests the detection of the functional method of a stage runner interface.
 * <p>
 * Covered aspects are ignoring default, static, private and redeclared {@link Object} methods, detecting a method
 * inherited from one or more super-interfaces, rejecting interfaces without exactly one functional method, and
 * validating the {@link de.sayayi.lib.stagerunner.spring.annotation.Data @Data} annotations and data names of the
 * interface method parameters.
 *
 * @author Jeroen Gremmen
 * @since 0.4.0
 */
@DisplayName("Stage runner functional interface")
class FunctionalInterfaceTest
{
  static Stream<Arguments> functionalMethodCases()
  {
    return Stream.of(
        arguments(named("Default methods containing lambdas are ignored", RunnerWithLambda.class),
            RunnerWithLambda.class),
        arguments(named("Static and private methods are ignored", RunnerWithStatic.class), RunnerWithStatic.class),
        arguments(named("Redeclared Object methods are ignored", RunnerWithObjectMethods.class),
            RunnerWithObjectMethods.class),
        arguments(named("Abstract method inherited from a super-interface is detected", InheritingRunner.class),
            BaseRunner.class));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("functionalMethodCases")
  @DisplayName("Functional method run(String) is detected")
  void functionalMethod(Class<?> interfaceType, Class<?> declaringType) throws NoSuchMethodException
  {
    assertEquals(declaringType.getMethod("run", String.class),
        processor(interfaceType).getStageRunnerInterfaceMethod());
  }


  @Test
  @DisplayName("Abstract method inherited from multiple super-interfaces is counted once")
  void diamondMethod()
  {
    final var method = processor(DiamondRunner.class).getStageRunnerInterfaceMethod();

    assertEquals("run", method.getName());
    assertArrayEquals(new Class<?>[] { String.class }, method.getParameterTypes());
  }


  static Stream<Arguments> invalidInterfaceCases()
  {
    return Stream.of(
        arguments(named("Interface with more than one abstract method", TwoMethodRunner.class),
            " is not a functional interface"),
        arguments(named("Interface with a static method only", StaticOnlyRunner.class), " has no functional method"));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidInterfaceCases")
  @DisplayName("Interface without exactly one functional method is rejected")
  void invalidInterface(Class<?> interfaceType, String messageSuffix)
  {
    final var exception = assertThrows(StageRunnerConfigurationException.class, () -> processor(interfaceType));

    assertEquals(interfaceType.getName() + messageSuffix, exception.getMessage());
  }


  @Test
  @DisplayName("@Data without name on a stage runner interface parameter is rejected")
  void unnamedDataParameter()
  {
    var exception = assertThrows(StageRunnerConfigurationException.class, () -> processor(UnnamedDataRunner.class));

    assertTrue(exception.getMessage().startsWith(
        "@Data without name is not allowed for parameter 1 in stage runner function "), exception.getMessage());
  }


  @Test
  @DisplayName("@Data on the callback parameter of a stage runner interface is rejected")
  void dataOnCallbackParameter()
  {
    var exception = assertThrows(
        StageRunnerConfigurationException.class,
        () -> processor(DataCallbackRunner.class));

    assertTrue(exception.getMessage().startsWith(
        "@Data is not allowed for callback parameter 2 in stage runner function "), exception.getMessage());
  }


  @Test
  @DisplayName("Duplicate data name in a stage runner interface is rejected")
  void duplicateDataName()
  {
    var exception = assertThrows(
        StageRunnerConfigurationException.class,
        () -> processor(DuplicateDataRunner.class));

    assertTrue(exception.getMessage().startsWith(
        "duplicate data name 'foo' for parameter #2 in stage runner function "), exception.getMessage());
  }


  @Test
  @DisplayName("Stage runner with an inherited functional method is executed")
  void runInheritedMethod()
  {
    try(var context = new AnnotationConfigApplicationContext(InheritingConfiguration.class)) {
      assertTrue(context.getBean(InheritingRunner.class).run("bar"));
      assertEquals(List.of("bar"), context.getBean(InheritingBean.class).log);
    }
  }


  private static <R> StageRunnerFactoryProcessor<R> processor(Class<R> interfaceType) {
    return new StageRunnerFactoryProcessor<>(interfaceType, StageDef.class);
  }




  @SuppressWarnings("unused")
  interface RunnerWithLambda
  {
    boolean run(String foo);

    default Supplier<String> supplier() {
      return () -> "x";
    }
  }




  @SuppressWarnings("unused")
  interface RunnerWithStatic
  {
    boolean run(String foo);

    static void helper() {
      privateHelper();
    }

    private static void privateHelper() {
    }
  }




  interface RunnerWithObjectMethods
  {
    boolean run(String foo);

    boolean equals(Object o);

    int hashCode();

    String toString();
  }




  interface BaseRunner {
    boolean run(String foo);
  }




  interface InheritingRunner extends BaseRunner {
  }




  interface OtherBaseRunner {
    boolean run(String foo);
  }




  interface DiamondRunner extends BaseRunner, OtherBaseRunner {
  }




  @SuppressWarnings("unused")
  interface TwoMethodRunner
  {
    boolean run(String foo);

    void stop();
  }




  interface UnnamedDataRunner {
    boolean run(@Data String foo);
  }




  interface DataCallbackRunner {
    boolean run(String foo, @Data("callback") StageRunnerCallback<TestStage> callback);
  }




  interface DuplicateDataRunner {
    boolean run(String foo, @Data("foo") String bar);
  }




  interface StaticOnlyRunner
  {
    @SuppressWarnings("unused")
    static boolean run(String foo) {
      return true;
    }
  }




  @SuppressWarnings("unused")
  static class InheritingBean
  {
    final List<Object> log = new ArrayList<>();


    @StageDef(stage = TestStage.INIT, comment = "Inherited")
    public void inherited(String foo) {
      log.add(foo);
    }
  }




  @Configuration(proxyBeanMethods = false)
  static class InheritingConfiguration
  {
    @Bean
    static StageRunnerFactoryProcessor<InheritingRunner> processor() {
      return new StageRunnerFactoryProcessor<>(InheritingRunner.class, StageDef.class);
    }


    @Bean
    InheritingBean inheritingBean() {
      return new InheritingBean();
    }
  }
}
