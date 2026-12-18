# Release notes

## 0.3.0 (unreleased)

- Configure a common parent for the three generated projects with
  `protocGenProject("protoc-gen-example", codeGen).in(file("generators"))`.
  Existing builds keep the same default directories. [#59](https://github.com/thesamet/sbt-protoc-gen-project/issues/59)
- Use `assemblePlugin` before `PB.generate` to run the packaged generator with
  a custom assembly filename or a consumer on a different version.
- Keep Windows batch prompts out of the generator's binary response.
- Preserve the ScalaPB package object when assembling older generators.
- Build and test against sbt 1.13.2 and 2.1.3 on JDK 17.
