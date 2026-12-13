def output = new File(basedir, 'target/dddlens')
assert new File(output, 'domain/overview.nomnoml').isFile()
assert new File(output, 'domain/overview.puml').isFile()
assert new File(output, 'report.md').isFile()
assert new File(output, 'index.html').isFile()
def order = new File(basedir, 'target/classes/com/example/smoke/Order.class')
def woven = new File(output, 'enhanced-classes/com/example/smoke/Order.class')
assert woven.isFile()
assert order.bytes != woven.bytes
assert new File(output, 'domain/overview.nomnoml').text.contains('Order')
// images by default: the renderers come through the repository system of the running build
assert new File(output, 'domain/overview.svg').isFile()
