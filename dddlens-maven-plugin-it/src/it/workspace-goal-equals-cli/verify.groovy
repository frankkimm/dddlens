// Runs the command line through the start artifact on the same applications and compares the outputs byte by byte
// with the goal workspace and with the goal diagram of the applications (without build.log and the entry page;
// the goal diagram additionally names the figures of the code). The start artifact resolves the command line from the
// local test repository, where the build installed it with its dependencies.
def jar = new File(localRepositoryPath,
    "de/kimmlingen/dddlens/dddlens/${projectVersion}/dddlens-${projectVersion}.jar")
assert jar.isFile() : "no start artifact at ${jar}"
def java = new File(System.getProperty('java.home'), 'bin/java').path
def start = [java, "-Dmaven.repo.local=${localRepositoryPath.path}".toString(),
    "-Ddddlens.home=${new File(basedir, 'dddlens-home').path}".toString()]
// a build with a Maven repository of its own reads what it lacks from a tail; the command line does the same
def tail = System.getProperty('maven.repo.local.tail')
if (tail) {
    start << "-Dmaven.repo.local.tail=${tail}".toString()
}
start += ['-jar', jar.path]
def version = new ProcessBuilder(start + ['--version']).redirectErrorStream(true).start()
def versionText = version.inputStream.text
version.waitFor()
assert version.exitValue() == 0 : versionText
// first the version, then the extensions found, the shipped ones with the version of dddlens
def versionLines = versionText.readLines()
assert versionLines.first().trim() == "dddlens ${projectVersion}".toString()
assert versionLines.contains('extensions:')
assert versionLines.any { it.trim() == "java (language) ${projectVersion}, built-in".toString() }
def process = new ProcessBuilder(start + ['run', new File(basedir, 'cli-workspace.yaml').path,
    '--local-repository', localRepositoryPath.path]).directory(basedir).redirectErrorStream(true).start()
def output = process.inputStream.text
process.waitFor()
println output
assert process.exitValue() == 0 : output
assert output.contains('Summary')

def files = { File folder ->
    def names = []
    folder.eachFileRecurse(groovy.io.FileType.FILES) { file ->
        def name = folder.toPath().relativize(file.toPath()).toString().replace('\\', '/')
        if (name != 'build.log') {
            names << name
        }
    }
    names.sort()
}
// The goal diagram reads the sources of its project and therefore names the figures of the code; the workspace reads
// the applications from their archives without sources and has none. Only the workspace writes a system overview and
// links it from each application. Apart from these rows, all outputs agree.
def figures = ['Source files', 'Lines of code \\(without blank lines\\)', 'Largest classes \\(lines\\)', 'System']
    .join('|')
def withoutFigures = { String name, byte[] bytes ->
    def text = new String(bytes, 'UTF-8')
    if (name.endsWith('.json')) {
        text = text.replaceAll('(?s),(\\r?\\n)    "code" ?: \\{.*?\\r?\\n    \\}', '')
    } else if (name.endsWith('.md')) {
        text = text.replaceAll("(?m)^\\| (${figures}) \\|.*\\r?\\n", '')
    } else if (name.endsWith('.html')) {
        text = text.replaceAll("(?s)<tr>\\s*<td>(${figures})</td>.*?</tr>\\s*", '')
            .replaceAll('(?s)<p>\\s*<a href="[^"]*system/index\\.html">[^<]*</a>\\s*</p>\\s*', '')
    }
    text
}
['order-app', 'billing-app'].each { app ->
    def goal = new File(basedir, "goal/${app}")
    def cli = new File(basedir, "cli/${app}")
    def diagram = new File(basedir, "../setup-apps/${app}/target/dddlens")
    assert !files(goal).isEmpty()
    assert files(cli) == files(goal) : "files of ${app}: command line differs from goal workspace"
    assert files(diagram) == files(goal) : "files of ${app}: goal diagram differs from goal workspace"
    assert new File(diagram, 'model.json').text.contains('"code"') : "${app}: goal diagram without figures of the code"
    assert !new File(goal, 'model.json').text.contains('"code"') : "${app}: archives without sources have no figures"
    files(goal).each { name ->
        def expected = new File(goal, name).bytes
        assert new File(cli, name).bytes == expected : "${app}/${name}: command line differs from goal workspace"
        assert withoutFigures(name, new File(diagram, name).bytes) == withoutFigures(name, expected) :
            "${app}/${name}: goal diagram differs from goal workspace"
    }
}
return true
