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
package de.sayayi.lib.stagerunner.exception;

import org.jetbrains.annotations.NotNull;

import java.io.Serial;


/**
 * Exception thrown when a stage runner or its stage functions are configured incorrectly.
 * <p>
 * Typical causes are a named stage function with an empty or duplicate name, a stage function added at a position a
 * running execution has already passed, or an invalid stage function annotation in the Spring integration.
 *
 * @author Jeroen Gremmen
 * @since 0.3.0
 */
public class StageRunnerConfigurationException extends StageRunnerException
{
  /**
   * Serialization version identifier of this exception class.
   *
   * @since 0.4.1
   */
  @Serial
  private static final long serialVersionUID = 6572383369734890799L;


  /**
   * Constructs a new stage runner configuration exception with the specified detail message.
   * The cause is not initialized, and may subsequently be initialized by a call to {@link #initCause}.
   *
   * @param message  the detail message, not {@code null}. The detail message is saved for later retrieval by the
   *                 {@link #getMessage()} method.
   */
  public StageRunnerConfigurationException(@NotNull String message) {
    super(message);
  }


  /**
   * Constructs a new stage runner configuration exception with the specified detail message and cause.
   * <p>
   * Note that the detail message associated with {@code cause} is <i>not</i> automatically incorporated in this runtime
   * exception's detail message.
   *
   * @param message  the detail message, not {@code null}. The detail message is saved for later retrieval by the
   *                 {@link #getMessage()} method.
   * @param cause    the cause which is saved for later retrieval by the {@link #getCause()} method. A {@code null}
   *                 value is permitted, and indicates that the cause is nonexistent or unknown.
   */
  public StageRunnerConfigurationException(@NotNull String message, Throwable cause) {
    super(message, cause);
  }
}
