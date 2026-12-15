@echo off
rem Starts dddlens from the offline archive: dddlens ^<command^> the command line (run, diff, analyze, clean, config,
rem install), dddlens ui the web UI. Needs Java 25 or newer: JAVA_HOME or java on the PATH. Further JVM options in
rem DDDLENS_OPTS, e.g. set DDDLENS_OPTS=-Xmx2g. The libraries come from repository\ next to bin\, without network.
setlocal
for %%a in ("%~dp0..") do set "DDDLENS_APP=%%~fa"
if defined JAVA_HOME (set "JAVA=%JAVA_HOME%\bin\java") else (set "JAVA=java")
set "DDDLENS_JAR="
for %%j in ("%DDDLENS_APP%\dddlens*.jar") do set "DDDLENS_JAR=%%~fj"
if not defined DDDLENS_JAR (
    echo dddlens: no start artifact dddlens-^<version^>.jar in %DDDLENS_APP% 1>&2
    exit /b 1
)
rem GraalJS reads TypeScript in this process; it loads native code and uses sun.misc.Unsafe
if exist "%DDDLENS_APP%\repository\" (
    "%JAVA%" --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow "-Ddddlens.repository.bundled=%DDDLENS_APP%\repository" %DDDLENS_OPTS% -jar "%DDDLENS_JAR%" %*
) else (
    "%JAVA%" --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow %DDDLENS_OPTS% -jar "%DDDLENS_JAR%" %*
)
exit /b %ERRORLEVEL%
