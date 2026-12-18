ThisBuild / version := "0.1"
ThisBuild / scalaVersion := (if (sbtVersion.value.startsWith("2.")) "2.13.18" else "2.12.21")

lazy val codeGen = project
  .in(file("codegen"))
  .settings(
    name := "test-codegen",
    libraryDependencies ++= Seq(
      "com.thesamet.scalapb" %% "compilerplugin" % "1.0.0"
    )
  )

lazy val protocGenTest = protocGenProject(
  "protoc-gen-test",
  codeGen
).settings(
  assembly / assemblyJarName := "custom-generator.jar",
  Compile / mainClass := Option("example.CodeGenerator")
).aggregateProjectSettings(
  organization := "example",
  publishTo := Some(Resolver.file("fixture", file("repo").getAbsoluteFile)(Resolver.mavenStylePatterns))
)

lazy val e2e = project
  .in(file("e2e"))
  .enablePlugins(LocalCodeGenPlugin)
  .settings(
    publish / skip := true,
    Compile / codeGenClasspath := (codeGen / Compile / fullClasspath).value,
    Compile / PB.targets := Seq(
      genModule("example.CodeGenerator$") -> (Compile / sourceManaged).value
    )
  )

lazy val packaged = project
  .in(file("packaged"))
  .settings(
    version := "9.9",
    Compile / PB.protoSources := Seq(file("e2e/src/main/protobuf").getAbsoluteFile),
    Compile / PB.targets := Seq(
      protocGenTest.plugin.value -> (Compile / sourceManaged).value
    ),
    Compile / PB.generate := (Compile / PB.generate).dependsOn(protocGenTest.assemblePlugin).value,
    Compile / unmanagedSourceDirectories += file("e2e/src/main/scala").getAbsoluteFile
  )

lazy val consumer = project.in(file("consumer"))
