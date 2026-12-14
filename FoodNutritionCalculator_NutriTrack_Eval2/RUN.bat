@echo off
cd /d "%~dp0"

if not exist out mkdir out
if not exist lib mkdir lib

echo ================================
echo       NutriTrack Starting
echo ================================

rem ---- JDBC driver (H2 database) ----
dir /b lib\*.jar >nul 2>nul
if errorlevel 1 (
    echo Downloading the H2 JDBC driver into lib ...
    powershell -NoProfile -Command "[Net.ServicePointManager]::SecurityProtocol=[Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri 'https://repo1.maven.org/maven2/com/h2database/h2/2.2.224/h2-2.2.224.jar' -OutFile 'lib\h2.jar'"
)
dir /b lib\*.jar >nul 2>nul
if errorlevel 1 (
    echo.
    echo Could not download the driver. Read lib\README.txt and put h2.jar in the lib folder.
    pause
    exit /b 1
)

echo Compiling Java files...

dir /s /b src\*.java > sources.txt
javac --release 17 --add-modules jdk.httpserver -d out @sources.txt
del sources.txt

if errorlevel 1 (
    echo.
    echo Compilation failed! Check the errors above.
    pause
    exit /b 1
)

echo.
echo Compilation successful!
echo Starting NutriTrack...
echo Open http://localhost:8080 in your browser.
echo.

java --add-modules jdk.httpserver -cp "out;lib\*" main.Main

pause
