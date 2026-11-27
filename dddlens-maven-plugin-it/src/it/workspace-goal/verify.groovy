// The goal documented both applications from the test repository and wrote the entry page.
['order', 'generated/billing'].each { folder ->
    def output = new File(basedir, folder)
    assert new File(output, 'domain/overview.puml').isFile()
    assert new File(output, 'report.md').isFile()
    assert new File(output, 'index.html').isFile()
}
assert new File(basedir, 'order/domain/overview.nomnoml').text.contains('Order')
assert new File(basedir, 'generated/billing/domain/overview.nomnoml').text.contains('Invoice')
def index = new File(basedir, 'index.html').text
assert index.contains('href="order/index.html"')
assert index.contains('href="generated/billing/index.html"')
def log = new File(basedir, 'build.log').text
assert log.contains('[order] ')
assert log.contains('Summary')
assert log.contains('BUILD SUCCESS')
