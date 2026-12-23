// Traceability: every test method has an English Javadoc and an @Covers annotation, and every
// @Covers identifier exists in the requirement documents. Writes build/reports/traceability.md,
// a matrix of requirement -> tests (and tests -> requirements). Part of `check`.
//
//   ./gradlew traceabilityReport                      gaps are reported, not failures
//   ./gradlew traceabilityReport -PstrictCoverage     a requirement with no test (and no entry in
//                                                     specs/001-core-simulation-engine/traceability-exemptions.txt)
//                                                     fails the build; used by the final task (T075)

class TestMethod(val name: String, val doc: String, val ids: List<String>, val internal: String)

val specFile = file("specs/001-core-simulation-engine/spec.md")
val domainFile = file("docs/domain-model.md")
val exemptionsFile = file("specs/001-core-simulation-engine/traceability-exemptions.txt")
val reportFile = layout.buildDirectory.file("reports/traceability.md")

tasks.register("traceabilityReport") {
    group = "verification"
    description = "Checks that every test names the requirements it covers; writes the traceability matrix."
    inputs.files(specFile, domainFile, exemptionsFile)
    inputs.dir("src/test/java")
    outputs.file(reportFile)
    val strict = providers.gradleProperty("strictCoverage").isPresent
    inputs.property("strict", strict)

    doLast {
        // 1. Known requirement identifiers, with a one-line statement of each.
        val known = linkedMapOf<String, String>()
        Regex("""^- \*\*((?:FR|SC)-\d+)\*\*: (.*)$""", RegexOption.MULTILINE)
            .findAll(specFile.readText()).forEach { known[it.groupValues[1]] = it.groupValues[2] }
        Regex("""^- \*\*((?:SIM|AGT|STF|ORD)-\d+)\. ([^*]*)\*\*""", RegexOption.MULTILINE)
            .findAll(domainFile.readText()).forEach { known[it.groupValues[1]] = it.groupValues[2].trim() }
        Regex("""^### (8\.\d+)\. (.*)$""", RegexOption.MULTILINE)
            .findAll(domainFile.readText()).forEach { known["§" + it.groupValues[1]] = it.groupValues[2] }
        check(known.size > 30) { "Requirement lists were not read (found ${known.size} identifiers)" }

        val exemptions = linkedMapOf<String, String>()
        if (exemptionsFile.exists()) {
            exemptionsFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                .forEach { line ->
                    val id = line.substringBefore('|').trim()
                    val reason = line.substringAfter('|', "").trim()
                    check(reason.isNotEmpty()) { "Exemption for $id needs a reason after '|'" }
                    exemptions[id] = reason
                }
        }

        // 2. Test methods: Javadoc, annotations, @Covers.
        val tests = mutableListOf<TestMethod>()
        val problems = mutableListOf<String>()
        val testAnnotations = setOf("@Test", "@ParameterizedTest", "@RepeatedTest", "@Property", "@TestFactory")
        val methodPattern = Regex(
            """(?:/\*\*((?:(?!\*/).)*?)\*/\s*)?((?:@\w+(?:\((?:[^()]|\([^()]*\))*\))?\s*)+)""" +
                """(?:(?:public|protected|private|static|final)\s+)*[\w<>\[\],? ]+?\s+(\w+)\s*\(""",
            RegexOption.DOT_MATCHES_ALL)
        fileTree("src/test/java").matching { include("**/*Test.java", "**/*Tests.java", "**/*IT.java") }
            .forEach { f ->
                val text = f.readText()
                val pkg = Regex("""^package\s+([\w.]+);""", RegexOption.MULTILINE).find(text)?.groupValues?.get(1)
                val cls = pkg + "." + f.nameWithoutExtension
                methodPattern.findAll(text).forEach { m ->
                    val annotations = m.groupValues[2]
                    val names = Regex("""@\w+""").findAll(annotations).map { it.value }.toSet()
                    if (names.none { it in testAnnotations }) return@forEach
                    val where = cls + "." + m.groupValues[3]
                    val doc = m.groupValues[1].lines()
                        .joinToString(" ") { it.trim().removePrefix("*").trim() }
                        .replace(Regex("""<[^>]+>|\{@\w+\s+([^}]*)}"""), "$1").trim()
                    val covers = Regex("""@Covers\s*\((.*?)\)\s*(?=@|\z|public|void|private|protected)""",
                        RegexOption.DOT_MATCHES_ALL).find(annotations)?.groupValues?.get(1)
                    val internal = covers?.let { Regex("""internal\s*=\s*"([^"]*)"""").find(it)?.groupValues?.get(1) } ?: ""
                    val ids = covers?.replace(Regex("""internal\s*=\s*"[^"]*""""), "")
                        ?.let { c -> Regex(""""([^"]+)"""").findAll(c).map { it.groupValues[1] }.toList() } ?: emptyList()
                    if (doc.isEmpty()) problems += "$where: no Javadoc explaining the test in English"
                    if (covers == null) problems += "$where: no @Covers"
                    else if (ids.isEmpty() && internal.isEmpty()) problems += "$where: @Covers names no requirement and gives no 'internal' reason"
                    ids.filter { it !in known }.forEach { problems += "$where: unknown requirement '$it'" }
                    tests += TestMethod(where, doc, ids, internal)
                }
            }
        exemptions.keys.filter { it !in known }.forEach { problems += "traceability-exemptions.txt: unknown requirement '$it'" }

        // 3. Matrix.
        val byReq = known.keys.associateWith { id -> tests.filter { id in it.ids } }
        val gaps = known.keys.filter { id ->
            !id.startsWith("§") && byReq.getValue(id).isEmpty() && id !in exemptions }
        val report = StringBuilder()
        report.append("# Traceability report\n\n")
        report.append("${tests.size} tests, ${known.size} requirement identifiers, ")
        report.append("${gaps.size} requirements with no test (excluding § sections and exemptions).\n\n")
        report.append("## Requirement to tests\n\n| Requirement | Statement | Tests |\n|---|---|---|\n")
        known.forEach { (id, text) ->
            val cell = when {
                byReq.getValue(id).isNotEmpty() -> byReq.getValue(id).joinToString("<br>") { it.name }
                id in exemptions -> "*exempt: ${exemptions[id]}*"
                id.startsWith("§") -> "-"
                else -> "**NO TEST**"
            }
            report.append("| $id | ${text.replace("|", "\\|").take(110)} | $cell |\n")
        }
        report.append("\n## Test to requirements\n\n| Test | What it checks | Requirements |\n|---|---|---|\n")
        tests.forEach { t ->
            val reqs = t.ids.joinToString(", ").ifEmpty { "internal: ${t.internal}" }
            report.append("| ${t.name} | ${t.doc.replace("|", "\\|")} | $reqs |\n")
        }
        val out = reportFile.get().asFile
        out.parentFile.mkdirs()
        out.writeText(report.toString())
        logger.lifecycle("Traceability report: $out (${gaps.size} requirements without a test)")

        if (strict && gaps.isNotEmpty()) problems += "Requirements with no test: ${gaps.joinToString(", ")}"
        if (problems.isNotEmpty()) {
            throw GradleException("Traceability check failed:\n  " + problems.joinToString("\n  "))
        }
    }
}

tasks.named("check") { dependsOn("traceabilityReport") }
