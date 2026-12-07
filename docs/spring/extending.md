# Extending the Integration

<!--
Planned content:
- StageFunctionFilter and custom name generators.
- Custom StageFunctionBuilder and StageRunnerProxyBuilder implementations, StageRunnerParameter,
  StageFunctionAnnotation. Replacing both builders removes the need for Byte Buddy (verified: works without the
  byte-buddy jar; replacing only the proxy builder still fails). A custom proxy builder must implement
  FactoryAccessor itself if programmatic registration through the proxy is needed (check in code before writing).
- Subclassing StageRunnerFactoryProcessor: protected methods and accessors.
- Registering additional stage functions programmatically through FactoryAccessor.
-->
