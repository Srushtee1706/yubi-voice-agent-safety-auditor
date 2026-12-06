@echo off
C:\Program Files\Java\jdk-22\bin\java.exe -Dmaven.multiModuleProjectDirectory=%~dp0 -Dmaven.home=%~dp0.mvn\wrapper -classpath %~dp0.mvn\wrapper\maven-wrapper.jar org.apache.maven.wrapper.MavenWrapperMain %*
