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

import de.sayayi.lib.stagerunner.TestStage;
import de.sayayi.lib.stagerunner.exception.StageRunnerConfigurationException;
import de.sayayi.lib.stagerunner.spring.annotation.Data;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;


/**
 * Tests the resolution of type variables in the stage runner interface and in stage function methods.
 * <p>
 * Covered aspects are a functional method inherited from a generic super-interface, whose parameter types are resolved
 * against the stage runner interface, and a stage function method inherited from a generic superclass, whose parameter
 * types are resolved against the bean class.
 *
 * @author Jeroen Gremmen
 * @since 0.5.0
 */
@DisplayName("Generic type resolution")
class GenericTypeResolutionTest
{
  @Test
  @DisplayName("Data type of a functional method inherited from a generic super-interface is resolved")
  void interfaceDataType()
  {
    final var processor = new StageRunnerFactoryProcessor<>(CustomerRunner.class, StageDef.class);

    assertEquals(Customer.class, processor.getDataNameTypeMap().get("customer").resolve());
  }


  @Test
  @DisplayName("Stage runner with a functional method inherited from a generic super-interface is executed")
  void runGenericInterface()
  {
    try(var context = new AnnotationConfigApplicationContext(CustomerConfiguration.class)) {
      final var customer = new Customer();

      assertTrue(context.getBean(CustomerRunner.class).run(customer));
      assertEquals(List.of(customer), context.getBean(CustomerSteps.class).log);
    }
  }


  @Test
  @DisplayName("Parameter of a stage function inherited from a generic superclass is bound by its resolved type")
  void inheritedGenericParameter()
  {
    try(var context = new AnnotationConfigApplicationContext(TextConfiguration.class)) {
      assertTrue(context.getBean(TextRunner.class).run("hello", 42));
      assertEquals(List.of("hello"), context.getBean(TextHandler.class).log);
    }
  }


  @Test
  @DisplayName("Data entry incompatible with the resolved type of an inherited generic parameter is rejected")
  void incompatibleInheritedGenericParameter()
  {
    final var exception = assertThrows(StageRunnerConfigurationException.class,
        () -> new AnnotationConfigApplicationContext(IncompatibleConfiguration.class).close());

    assertTrue(exception.getMessage().contains("Data 'text' of type java.lang.String cannot be supplied"),
        exception.getMessage());
  }




  public static class Customer {
  }




  public interface BaseRunner<T> {
    boolean run(T customer);
  }




  public interface CustomerRunner extends BaseRunner<Customer> {
  }




  public static class CustomerSteps
  {
    final List<Object> log = new ArrayList<>();


    @StageDef(stage = TestStage.INIT, comment = "Customer")
    public void handle(Customer customer) {
      log.add(customer);
    }
  }




  @FunctionalInterface
  public interface TextRunner {
    boolean run(String text, Integer count);
  }




  public static class BaseHandler<T>
  {
    final List<Object> log = new ArrayList<>();


    // parameter name matches no data entry, so the parameter is bound by type
    @StageDef(stage = TestStage.INIT, comment = "Handle")
    public void handle(T value) {
      log.add(value);
    }
  }




  public static class TextHandler extends BaseHandler<String> {
  }




  public static class NamedBaseHandler<T>
  {
    @StageDef(stage = TestStage.INIT, comment = "Handle")
    public void handle(@Data("text") T value) {
    }
  }




  public static class CustomerHandler extends NamedBaseHandler<Customer> {
  }




  @Configuration(proxyBeanMethods = false)
  static class CustomerConfiguration
  {
    @Bean
    static StageRunnerFactoryProcessor<CustomerRunner> processor() {
      return new StageRunnerFactoryProcessor<>(CustomerRunner.class, StageDef.class);
    }


    @Bean
    CustomerSteps customerSteps() {
      return new CustomerSteps();
    }
  }




  @Configuration(proxyBeanMethods = false)
  static class TextConfiguration
  {
    @Bean
    static StageRunnerFactoryProcessor<TextRunner> processor() {
      return new StageRunnerFactoryProcessor<>(TextRunner.class, StageDef.class);
    }


    @Bean
    TextHandler textHandler() {
      return new TextHandler();
    }
  }




  @Configuration(proxyBeanMethods = false)
  static class IncompatibleConfiguration
  {
    @Bean
    static StageRunnerFactoryProcessor<TextRunner> processor() {
      return new StageRunnerFactoryProcessor<>(TextRunner.class, StageDef.class);
    }


    @Bean
    CustomerHandler customerHandler() {
      return new CustomerHandler();
    }
  }
}
