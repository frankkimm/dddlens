// The application exists only as source: the documentation shows its classes only if the build ran first.
assert new File(basedir, 'app/target/classes/com/example/ws/shipping/Shipment.class').isFile()
assert new File(basedir, 'shipping/build.log').isFile()
assert new File(basedir, 'shipping/domain/overview.nomnoml').text.contains('Shipment')
assert new File(basedir, 'shipping/report.md').text.contains('Shipment')
def log = new File(basedir, 'build.log').text
assert log.contains('[shipping] build ok')
assert log.contains('shipping  successful')
