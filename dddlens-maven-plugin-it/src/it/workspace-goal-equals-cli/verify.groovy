// Runs the command line from its distribution on the same applications and compares the outputs byte by byte
// with the goal workspace and with the goal diagram of the applications (without build.log and the entry page).
import java.util.zip.ZipFile

def zip = new File(localRepositoryPath,
    "de/kimmlingen/dddlens/dddlens-cli/${projectVersion}/dddlens-cli-${projectVersion}-bin.zip")
assert zip.isFile() : "no distribution of the command line at ${zip}"
def home = new File(basedir, 'cli-dist')
new ZipFile(zip).withCloseable { archive ->
    archive.entries().each { entry ->
        def target = new File(home, entry.name)
        if (entry.directory) {
            target.mkdirs()
        } else {
            target.parentFile.mkdirs()
            target.bytes = archive.getInputStream(entry).bytes
        }
    }
}
def jar = new File(home, "dddlens-cli-${projectVersion}/dddlens-cli.jar")
def java = new File(System.getProperty('java.home'), 'bin/java').path
def version = new ProcessBuilder(java, '-jar', jar.path, '--version').redirectErrorStream(true).start()
def versionText = version.inputStream.text
version.waitFor()
assert version.exitValue() == 0 : versionText
assert versionText.trim() == "dddlens ${projectVersion}".toString()
def process = new ProcessBuilder(java, '-jar', jar.path, 'run', new File(basedir, 'cli-workspace.yaml').path,
    '--local-repository', localRepositoryPath.path).directory(basedir).redirectErrorStream(true).start()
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
['order-app', 'billing-app'].each { app ->
    def goal = new File(basedir, "goal/${app}")
    def cli = new File(basedir, "cli/${app}")
    def diagram = new File(basedir, "../setup-apps/${app}/target/dddlens")
    assert !files(goal).isEmpty()
    assert files(cli) == files(goal) : "files of ${app}: command line differs from goal workspace"
    assert files(diagram) == files(goal) : "files of ${app}: goal diagram differs from goal workspace"
    files(goal).each { name ->
        def expected = new File(goal, name).bytes
        assert new File(cli, name).bytes == expected : "${app}/${name}: command line differs from goal workspace"
        assert new File(diagram, name).bytes == expected : "${app}/${name}: goal diagram differs from goal workspace"
    }
}
return true
