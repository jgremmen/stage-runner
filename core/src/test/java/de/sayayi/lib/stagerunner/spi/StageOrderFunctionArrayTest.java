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
package de.sayayi.lib.stagerunner.spi;

import de.sayayi.lib.stagerunner.StageContext;
import de.sayayi.lib.stagerunner.TestStage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.sayayi.lib.stagerunner.StageFunctionConfigurer.DEFAULT_ORDER;
import static de.sayayi.lib.stagerunner.TestStage.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


/**
 * Tests the ordering of {@link StageOrderFunctionArray}.
 * <p>
 * Covered aspects are the insertion position of stage functions sorted by stage, by default order and by explicit
 * order, including insertion into a copied array, the calculation of an insertion index without modifying the array,
 * and keeping a large number of functions sorted while the array grows.
 *
 * @author Jeroen Gremmen
 * @since 0.3.0
 */
@DisplayName("Stage order function array")
class StageOrderFunctionArrayTest
{
  @Test
  @DisplayName("Sort by stage type")
  void sortByStageType()
  {
    final var array = new StageOrderFunctionArray<>(new StageOrderFunctionArray<TestStage>());

    assertEquals(0, array.add(function(START)));
    assertEquals(1, array.add(function(CLEANUP)));
    assertEquals(0, array.add(function(INIT)));
    assertEquals(2, array.add(function(PROCESS)));
    assertEquals(4, array.add(function(END)));
  }


  @Test
  @DisplayName("Sort by default order")
  void sortByDefaultOrder()
  {
    final var array = new StageOrderFunctionArray<TestStage>();

    // prepare
    assertEquals(0, array.add(function(START)));
    assertEquals(0, array.add(function(INIT)));
    assertEquals(2, array.add(function(CLEANUP)));

    final var arrayCopy = new StageOrderFunctionArray<>(array);

    // add existing stage types
    assertEquals(2, arrayCopy.add(function(START)));
    assertEquals(3, arrayCopy.add(function(START)));
    assertEquals(5, arrayCopy.add(function(CLEANUP)));
  }


  @Test
  @DisplayName("Sort by order")
  void sortByOrder()
  {
    final var array = new StageOrderFunctionArray<TestStage>();

    // prepare
    assertEquals(0, array.add(new StageOrderFunction<>(PROCESS, null, 100, ctx -> {})));

    // vary order
    assertEquals(0, array.add(new StageOrderFunction<>(PROCESS, null, 90, ctx -> {})));
    assertEquals(1, array.add(new StageOrderFunction<>(PROCESS, null, 95, ctx -> {})));
    assertEquals(2, array.add(new StageOrderFunction<>(PROCESS, null, 95, ctx -> {})));
    assertEquals(4, array.add(new StageOrderFunction<>(PROCESS, null, 100, ctx -> {})));
    assertEquals(5, array.add(new StageOrderFunction<>(PROCESS, null, 200, ctx -> {})));
  }


  @Test
  @DisplayName("Insertion index does not modify the array")
  void insertionIndex()
  {
    final var array = new StageOrderFunctionArray<TestStage>();

    assertEquals(0, array.insertionIndex(function(START)));
    assertEquals(0, array.size);

    array.add(function(START));
    array.add(function(END));

    assertEquals(0, array.insertionIndex(function(INIT)));
    assertEquals(1, array.insertionIndex(function(START)));
    assertEquals(2, array.insertionIndex(function(END)));
    assertEquals(2, array.size);
  }


  @Test
  @DisplayName("Many functions are kept sorted while the array grows")
  void growth()
  {
    final var array = new StageOrderFunctionArray<TestStage>();
    final var stages = TestStage.values();
    final var count = 1000;

    for(var n = 0; n < count; n++)
      array.add(new StageOrderFunction<>(stages[(n * 7) % stages.length], String.valueOf(n), n % 3, ctx -> {}));

    assertEquals(count, array.size);

    for(var n = 1; n < count; n++)
    {
      final var previous = array.functions[n - 1];
      final var current = array.functions[n];
      final var cmp = previous.stage != current.stage
          ? previous.stage.compareTo(current.stage)
          : Integer.compare(previous.order, current.order);

      // sorted by stage and order; equal stage and order in insertion order
      assertTrue(cmp < 0 || cmp == 0 &&
          Integer.parseInt(previous.description) < Integer.parseInt(current.description));
      assertEquals(StageContext.FunctionState.WAITING, array.executionState[n]);
    }
  }


  private static StageOrderFunction<TestStage> function(TestStage stage) {
    return new StageOrderFunction<>(stage, null, DEFAULT_ORDER, ctx -> {});
  }
}
