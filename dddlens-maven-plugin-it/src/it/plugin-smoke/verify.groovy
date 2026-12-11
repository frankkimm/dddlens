def output = new File(basedir, 'target/dddlens')
def acme = new File(output, 'model.acme.txt')
assert acme.isFile()
assert acme.text.contains('endpoint POST /orders/place')
def report = new File(output, 'report.md').text
assert report.contains('`acme-routes`')
assert report.contains('maven-plugin')
assert report.contains('`java-kafka`')
def model = new File(output, 'model.json').text
assert model.contains('"origin": "maven-plugin"')
