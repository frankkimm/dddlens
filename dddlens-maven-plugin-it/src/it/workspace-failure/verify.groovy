// The failing application did not stop the other one; the goal failed after both with a summary.
assert new File(basedir, 'order/domain/overview.puml').isFile()
assert !new File(basedir, 'missing').exists()
def index = new File(basedir, 'index.html').text
assert index.contains('failed – resolution')
assert index.contains('href="order/index.html"')
def log = new File(basedir, 'build.log').text
assert log.contains('com.example.ws:missing-app:jar:1.0')
assert log =~ /missing  failed . resolution: DDDLENS-005/
assert log.contains('order    successful')
assert log.contains('at least one application failed')
assert log.contains('BUILD FAILURE')
