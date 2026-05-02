@rem Gradle Wrapper for Windows
@rem Usage: gradlew.bat <task>

@echo off
set APP_BASE_DIR=%~dp0
set CLASSPATH=%APP_BASE_DIR%gradle\wrapper\gradle-wrapper.jar

java -classpath "%CLASSPATH%" org.gradle.wrapper.GradleWrapperMain %*
