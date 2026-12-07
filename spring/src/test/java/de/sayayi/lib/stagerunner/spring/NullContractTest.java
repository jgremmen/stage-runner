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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * Tests that the public API of the Spring integration rejects {@code null} for parameters which must not be
 * {@code null}, with a {@link NullPointerException} naming the parameter.
 *
 * @author Jeroen Gremmen
 * @since 0.5.0
 */
@DisplayName("Null contract of the Spring integration")
@SuppressWarnings("DataFlowIssue")
class NullContractTest
{
  static Stream<Arguments> nullArgumentCases()
  {
    return Stream.of(
        arguments("StageRunnerFactoryProcessor", "stageRunnerInterfaceType",
            (Executable)() -> new StageRunnerFactoryProcessor<>(null, StageDef.class)),
        arguments("StageRunnerFactoryProcessor", "stageFunctionAnnotationType",
            (Executable)() -> new StageRunnerFactoryProcessor<>(MyRunnerInterface.class, null)),
        arguments("buildFrom", "stageFunctionAnnotation",
            (Executable)() -> StageFunctionAnnotation.buildFrom(null)),
        arguments("setConversionService", "conversionService",
            (Executable)() -> processor().setConversionService(null)),
        arguments("setStageFunctionFilter", "stageFunctionFilter",
            (Executable)() -> processor().setStageFunctionFilter(null)),
        arguments("setStageFunctionNameGenerator", "stageFunctionNameGenerator",
            (Executable)() -> processor().setStageFunctionNameGenerator(null)),
        arguments("getStageRunnerFactory", "stageType",
            (Executable)() -> processor().getStageRunnerFactory(null)),
        arguments("createStageFunction", "stageType",
            (Executable)() -> processor().createStageFunction(null, Object.class.getMethod("toString"), new Object())));
  }


  @ParameterizedTest(name = "{0}: {1}")
  @MethodSource("nullArgumentCases")
  @DisplayName("Null argument is rejected with a NullPointerException naming the parameter")
  void nullArgument(@SuppressWarnings("unused") String method, String parameterName, Executable executable)
  {
    assertEquals(parameterName + " must not be null",
        assertThrows(NullPointerException.class, executable).getMessage());
  }


  private static StageRunnerFactoryProcessor<MyRunnerInterface> processor() {
    return new StageRunnerFactoryProcessor<>(MyRunnerInterface.class, StageDef.class);
  }
}
