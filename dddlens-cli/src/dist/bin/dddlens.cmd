@echo off
rem Starts the dddlens command line. Needs Java 25 or newer: JAVA_HOME or java on the PATH.
rem Further JVM options can be passed in DDDLENS_OPTS, e.g. set DDDLENS_OPTS=-Xmx2g.
setlocal
set "DDDLENS_HOME=%~dp0.."
if defined JAVA_HOME (set "JAVA=%JAVA_HOME%\bin\java") else (set "JAVA=java")
"%JAVA%" %DDDLENS_OPTS% -jar "%DDDLENS_HOME%\dddlens-cli.jar" %*
exit /b %ERRORLEVEL%
