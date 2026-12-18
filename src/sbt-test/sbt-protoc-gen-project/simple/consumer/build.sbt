// Consume only the files published to the fixture's private Maven repository.
val checkLaunchers = taskKey[Unit]("Run both published classifiers")

checkLaunchers := {
  val repo = baseDirectory.value.getParentFile / "repo" / "example" / "protoc-gen-test" / "0.1"
  val prefix = "protoc-gen-test-0.1"
  assert((repo / (prefix + ".pom")).isFile)
  val windows = sys.props("os.name").startsWith("Windows")
  def run(command: String*): Array[Byte] = {
    val process = new ProcessBuilder(command: _*)
      .redirectError(ProcessBuilder.Redirect.INHERIT).start()
    // Empty stdin is a valid CodeGeneratorRequest with no files.
    process.getOutputStream.close()
    val response = process.getInputStream.readAllBytes()
    assert(process.waitFor() == 0, command)
    response
  }

  val unix = (repo / (prefix + "-unix.sh")).getAbsolutePath
  val batch = (repo / (prefix + "-windows.bat")).getAbsolutePath
  val expected = run("java", "-jar", unix)
  assert(new String(expected, "UTF-8").contains("Result.scala"))
  assert(run("java", "-jar", batch).sameElements(expected))
  val response = if (windows) run("cmd", "/c", batch) else run("sh", unix)
  assert(response.sameElements(expected), "Launcher corrupted the protobuf response")
}
