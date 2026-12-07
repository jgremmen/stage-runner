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

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.process.ExecOperations

import javax.inject.Inject


/**
 * Provides the committer date of the latest commit, formatted as {@code yyyy-MM-dd HH:mm:ss} in the time zone of the
 * commit.
 * <p>
 * The value is absent if the {@code git} command is not available, the build does not run in a git work tree or the
 * repository has no commits. This way the build does not depend on a git client being installed, for example on CI.
 */
abstract class GitCommitDate implements ValueSource<String,Parameters>
{
  interface Parameters extends ValueSourceParameters
  {
    /** Directory inside the git work tree, in which the {@code git} command is run. */
    DirectoryProperty getWorkingDirectory()
  }


  @Inject
  abstract ExecOperations getExecOperations()


  @Override
  String obtain()
  {
    def output = new ByteArrayOutputStream()

    try {
      // the spec is addressed explicitly, as the closure would resolve its methods against this value source first
      def result = execOperations.exec { spec ->
        spec.workingDir = parameters.workingDirectory.get().asFile
        spec.commandLine 'git', 'log', '-1', '--format=%cd', '--date=format:%Y-%m-%d %H:%M:%S'
        spec.standardOutput = output
        spec.errorOutput = OutputStream.nullOutputStream()
        spec.ignoreExitValue = true
      }

      def commitDate = output.toString().trim()

      return result.exitValue == 0 && !commitDate.isEmpty() ? commitDate : null
    } catch(Exception ignored) {
      // git is not installed
      return null
    }
  }
}
