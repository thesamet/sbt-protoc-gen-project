package sbtprotocgenproject

import sbt.{given, *}

import sbtassembly.AssemblyPlugin
import sbtassembly.AssemblyKeys._
import sbt.Keys._
import sbt.Compile
import java.io.File
import sbtcompat.PluginCompat._
import sbt.addArtifact
import sbt.librarymanagement.Artifact
import sbt.Project
import sbt.ProjectReference
import sbt.CompositeProject
import sbtprotoc.ProtocPlugin.autoImport.PB
import sbt.io.syntax._
import sbt.Def
import sbtassembly.PathList
import sbtassembly.MergeStrategy

final case class ProtocGenProject private (
    projName: String,
    codeGen: ProjectReference,
    commonSettings: Seq[Def.SettingsDefinition],
    aggSettings: Seq[Def.SettingsDefinition],
    private val projectRoot: File = new File(".")
) extends CompositeProject {

  /** Place all three generated projects under this directory. */
  def in(directory: File): ProtocGenProject = copy(projectRoot = directory)

  private def projectDirectory(id: String): File =
    new File(projectRoot, "." + id)

  def projDef(name: String, shebang: Boolean) =
    sbt
      .Project(name, projectDirectory(name))
      .enablePlugins(AssemblyPlugin)
      .dependsOn(codeGen)
      .settings(
        (Seq(
          scalaVersion := (codeGen / scalaVersion).value,
          assembly / assemblyOption := (assembly / assemblyOption).value
            .withPrependShellScript(
              if (shebang) AssemblyPlugin.defaultUniversalScript()
              // Keep cmd.exe prompts out of the binary protobuf response.
              else
                Seq(
                  "@echo off\r\njava %JAVA_OPTS% -jar \"%~f0\" %*\r\nexit /b %errorlevel%\r\n"
                )
            ),
          // PB.targets is a setting, while the final assembly path is a task.
          // Stage the actual output at a predictable executable path.
          assembly := {
            val result = assembly.value
            implicit val converter: xsbti.FileConverter = fileConverter.value
            val source = toFile(result)
            val launcher = launcherPath(target.value, shebang)
            if (source != launcher) IO.copyFile(source, launcher)
            if (shebang && !isWindows && !launcher.setExecutable(true))
              sys.error(s"Cannot make $launcher executable")
            result
          },
          assembly / assemblyMergeStrategy := {
            // Older compiler/runtime pairs both supply the package object.
            // Preserve it when a generator needs it at runtime.
            case PathList("scalapb", "package.class" | "package$.class") =>
              MergeStrategy.first
            // Workaround for https://github.com/scala/a-collection-compat/issues/426
            case PathList(
                  "scala",
                  "annotation",
                  "nowarn.class" | "nowarn$.class"
                ) =>
              MergeStrategy.first
            // compilerplugin and runtime ship with the Java generated Scalapb.proto
            case PathList("scalapb", "options", _*) => MergeStrategy.first
            case x => (assembly / assemblyMergeStrategy).value(x)
          },
          publish / skip := true
        ) ++ commonSettings)*
      )

  def unix = projDef(s"$projName-unix", shebang = true)

  def windows = projDef(s"$projName-windows", shebang = false)

  def agg =
    sbt
      .Project(projName, projectDirectory(projName))
      .settings(
        (Seq(
          name := projName,
          Compile / packageDoc / publishArtifact := false,
          Compile / packageSrc / publishArtifact := false,
          crossPaths := false,
          addArtifact(
            Artifact(projName, "jar", "sh", "unix"),
            unix / Compile / assembly
          ),
          addArtifact(
            Artifact(projName, "jar", "bat", "windows"),
            windows / Compile / assembly
          ),
          autoScalaLibrary := false
        ) ++ aggSettings)*
      )

  override def componentProjects: Seq[Project] = Seq(unix, windows, agg)

  private def isWindows = sys.props("os.name").startsWith("Windows")

  private def jarProject = if (isWindows) windows else unix

  private def launcherPath(dir: File, unix: Boolean): File =
    new File(
      new File(dir, "protoc-launcher"),
      if (unix) s"$projName.sh" else s"$projName.bat"
    )

  /* Adds custom settings to both windows and unix projects */
  def settings(moreSettings: Def.SettingsDefinition*): ProtocGenProject =
    copy(commonSettings = commonSettings ++ moreSettings)

  /* Adds custom settings to the aggregated project */
  def aggregateProjectSettings(
      moreSettings: Def.SettingsDefinition*
  ): ProtocGenProject =
    copy(aggSettings = aggSettings ++ moreSettings)

  /** Run this before PB.generate when using the assembled plugin. */
  def assemblePlugin = Def.task {
    (jarProject / assembly).value
    ()
  }

  /** Use in PB.targets together with assemblePlugin. */
  def plugin = Def.setting(
    PB.gens.plugin(
      "assembled",
      launcherPath((jarProject / target).value, !isWindows).getAbsolutePath
    )
  )
}

object ProtocGenProject {
  def apply(
      projName: String,
      codeGen: ProjectReference
  ): ProtocGenProject = new ProtocGenProject(projName, codeGen, Nil, Nil)
}
