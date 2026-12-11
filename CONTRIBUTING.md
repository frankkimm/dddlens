# Contributing

Thank you for your interest in dddlens.

- **Questions, bugs, ideas:** please open an [issue](https://github.com/frankkimm/dddlens/issues). A small example
  (classes, `dddlens.yaml`, the output you expected) helps most.
- **Pull requests:** welcome for documentation and small fixes. dddlens is developed elsewhere and transferred to
  this repository with each release, so a merged change appears with the next transfer; larger changes are best
  discussed in an issue first.

## Building

JDK 25 and Maven 3.9:

```bash
mvn install                      # all modules with unit, acceptance and plugin tests
mvn -Pui install                 # with the web UI (downloads Node itself)
bash scripts/check-coverage.sh 80
```

`install` rather than `verify`: the acceptance tests build example projects and load the renderers, which take the
parent POMs and modules of this build from the local Maven repository.

The library is a hexagonal multi-module build: `dddlens-domain` (role model, no dependencies), `dddlens-application`
(use cases, services and ports), `dddlens-spi` (extension points), one module per language (`dddlens-java`) and one
for the output formats (`dddlens-output`), further `dddlens-adapter-out-*` modules, `dddlens-bootstrap` as
composition root and the entry points `dddlens-maven-plugin`, `dddlens-cli` and `dddlens-ui`. Every technology and
format is a package and an extension of its own ([docs/extensions.md](docs/extensions.md)). Dependencies point
inwards; ArchUnit tests in `dddlens-acceptance-tests` fail the build otherwise. Outputs are deterministic: two runs
produce byte-identical files.

By contributing you agree that your contribution is licensed under the Apache License 2.0.
