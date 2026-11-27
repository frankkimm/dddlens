def config = new File(basedir, 'dddlens.yaml')
assert config.isFile()
assert config.text.contains('class: domain.Order, role: AGGREGATE_ROOT')
def output = new File(basedir, 'target/dddlens')
assert new File(output, 'analysis/analysis-report.md').isFile()
assert new File(output, 'model.json').isFile()
assert new File(output, 'model.json').text.contains('domain.Order')
// The goals compiled the sources into a temporary folder; the project has no compiled classes.
assert !new File(basedir, 'target/classes').exists()
