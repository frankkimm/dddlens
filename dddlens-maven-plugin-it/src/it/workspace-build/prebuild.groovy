// Writes the workspace file: the build command installs the application into the repository of this test.
def windows = System.getProperty('os.name').toLowerCase().startsWith('windows')
def mvn = new File(System.getProperty('maven.home'), windows ? 'bin/mvn.cmd' : 'bin/mvn').path
def quote = { String text -> text.contains(' ') ? '"' + text + '"' : text }
// Offline: the plugins of the lifecycle are in the repository of the test since setup-apps; they came from its own
// repository local.central, which Maven accepts for other repositories only without the file that records the origin
def command = "${quote(mvn)} -o -Daether.enhancedLocalRepository.trackingFilename=workspace-build.origin -q -B install -DskipTests -Dmaven.repo.local=${quote(localRepositoryPath.path)}"
new File(basedir, 'dddlens-workspace.yaml').text = """\
version: 1
applications:
  - name: shipping
    analysis: com.example.ws:shipping-app:1.0
    config: app/dddlens.yaml
    build:
      directory: app
      command: '${command.replace("'", "''")}'
      timeout: 10m
"""
return true
