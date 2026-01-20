@echo off
echo Searching for Maven...

REM Check MAVEN_HOME environment variable
if defined MAVEN_HOME (
    if exist "%MAVEN_HOME%\bin\mvn.cmd" (
        echo Found Maven at: %MAVEN_HOME%\bin\mvn.cmd
        call "%MAVEN_HOME%\bin\mvn.cmd" clean package
        goto :end
    )
)

REM Check common installation paths
set MAVEN_PATHS[0]=C:\Program Files\Apache\Maven\bin\mvn.cmd
set MAVEN_PATHS[1]=C:\apache-maven\bin\mvn.cmd
set MAVEN_PATHS[2]=C:\maven\bin\mvn.cmd
set MAVEN_PATHS[3]=%USERPROFILE%\maven\bin\mvn.cmd

for /L %%i in (0,1,3) do (
    call set "MAVEN_PATH=%%MAVEN_PATHS[%%i]%%"
    if exist "!MAVEN_PATH!" (
        echo Found Maven at: !MAVEN_PATH!
        call "!MAVEN_PATH!" clean package
        goto :end
    )
)

REM Check if mvn is in PATH
where mvn >nul 2>&1
if %ERRORLEVEL% == 0 (
    echo Found Maven in PATH
    mvn clean package
    goto :end
)

echo.
echo ERROR: Maven not found!
echo.
echo Please install Maven:
echo 1. Download from https://maven.apache.org/download.cgi
echo 2. Extract to C:\apache-maven
echo 3. Add C:\apache-maven\bin to your PATH environment variable
echo.
echo Or use an IDE like IntelliJ IDEA or Eclipse to build the project.
echo.
pause
exit /b 1

:end
echo.
echo Build complete! JAR file should be in: target\minigame-framework-1.0.0.jar
pause
