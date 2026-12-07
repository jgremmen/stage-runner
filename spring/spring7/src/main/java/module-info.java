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

/**
 * Spring Framework 7 integration for the stage runner library.
 * <p>
 * The integration discovers annotated methods on Spring managed beans and wires them into a stage runner factory, so
 * applications can declare stage functions instead of registering them manually. Stage runner interfaces declared by
 * the application are implemented by generated proxies.
 * <p>
 * The module exports the following packages:
 * <ul>
 *   <li>
 *     {@link de.sayayi.lib.stagerunner.spring}: the bean factory post processor registering the stage functions and
 *     the stage function filter for customizing the registration.
 *   </li>
 *   <li>
 *     {@link de.sayayi.lib.stagerunner.spring.annotation}: the annotations used for declaring stage functions and
 *     their data parameters.
 *   </li>
 * </ul>
 * <p>
 * Stage function classes and stage runner proxies are generated with ByteBuddy. Logging goes through
 * Apache Commons Logging ({@code org.apache.commons.logging}), which is the logging API used by Spring Framework 7.
 *
 * @author Jeroen Gremmen
 * @since 0.4.2
 */
module de.sayayi.lib.stagerunner.spring
{
  requires transitive de.sayayi.lib.stagerunner;

  // Spring Framework 7
  requires spring.aop;
  requires spring.beans;
  requires spring.core;
  requires org.apache.commons.logging;

  requires net.bytebuddy;

  // compile time requirement
  requires static org.jetbrains.annotations;

  // exports
  exports de.sayayi.lib.stagerunner.spring;
  exports de.sayayi.lib.stagerunner.spring.annotation;

  // provide access
  opens de.sayayi.lib.stagerunner.spring to spring.core;
  opens de.sayayi.lib.stagerunner.spring.builder to net.bytebuddy;
}
