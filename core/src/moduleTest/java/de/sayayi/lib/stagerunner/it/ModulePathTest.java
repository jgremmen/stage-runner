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
package de.sayayi.lib.stagerunner.it;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.spi.DefaultStageRunnerFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * Tests the stage runner library with both the library and the application running as named modules on the module path.
 * <p>
 * Covered aspects are verifying that both run as named modules and running the core stage runner.
 *
 * @author Jeroen Gremmen
 * @since 0.4.0
 */
@DisplayName("Module path")
class ModulePathTest
{
  @Test
  @DisplayName("Library and application are named modules")
  void namedModules()
  {
    assertEquals("de.sayayi.lib.stagerunner", StageContext.class.getModule().getName());
    assertEquals("de.sayayi.lib.stagerunner.it", ModulePathTest.class.getModule().getName());
  }


  @Test
  @DisplayName("Core stage runner")
  void coreStageRunner()
  {
    final var factory = new DefaultStageRunnerFactory<>(ItStage.class);
    final var log = new ArrayList<String>();

    factory.addStageFunction(ItStage.INIT, ctx -> log.add("init"));
    factory.addStageFunction(ItStage.PROCESS, ctx -> log.add("process:" + ctx.getData("task")));

    assertTrue(factory.createRunner().run(Map.of("task", "core")));
    assertEquals(List.of("init", "process:core"), log);
  }




  public enum ItStage {
    INIT, PROCESS
  }
}
