dddlens ${project.version} - offline archive

Starts without network access: the start artifact dddlens-${project.version}.jar finds every library it needs in
repository/ next to it, also the renderers of the images and the native libraries of Helm for Linux, Windows and
macOS. Java 25 or newer is needed (JAVA_HOME or java on the PATH).

  bin/dddlens ui [<workspace file>]        the web UI          (bin\dddlens.cmd ui on Windows)
  bin/dddlens run [<workspace file>]       the command line: run, diff, analyze, clean, config, install
  bin/dddlens --help                       all commands

bin/dddlens install writes start scripts into bin/ of the central folder of dddlens (~/.dddlens), which keep using
this archive. What dddlens loads besides (e.g. the projects of a workspace) lands in the local Maven repository.

Documentation: https://github.com/frankkimm/dddlens

Licences: LICENSE and NOTICE of dddlens; THIRD-PARTY.txt lists every library in repository/ with its licence.
