@echo off
setlocal EnableExtensions

set "PROJECT_DIR=%~dp0"
set "FX_MODULES=javafx.controls,javafx.fxml,javafx.media"

call :findJdk
call :findJavaFx

if not exist "%GAME_JDK%\bin\java.exe" (
	echo Cannot find a JDK. Set GAME_JDK or JAVA_HOME to your JDK folder.
	echo Current GAME_JDK="%GAME_JDK%"
	pause
	exit /b 1
)

if not exist "%GAME_JDK%\bin\javac.exe" (
	echo Cannot find javac at "%GAME_JDK%\bin\javac.exe".
	pause
	exit /b 1
)

if not exist "%FX_LIB%\javafx.controls.jar" (
	echo Cannot find JavaFX SDK lib folder. Set JAVAFX_HOME to the JavaFX SDK folder
	echo or PATH_TO_FX to the JavaFX lib folder.
	echo Current FX_LIB="%FX_LIB%"
	pause
	exit /b 1
)

pushd "%PROJECT_DIR%"

if not exist bin mkdir bin

"%GAME_JDK%\bin\javac.exe" --module-path "%FX_LIB%" --add-modules %FX_MODULES% -d bin src\module-info.java src\application\*.java
if errorlevel 1 (
	echo.
	echo Compile failed.
	pause
	popd
	exit /b 1
)

if not exist bin\pictures mkdir bin\pictures
if not exist bin\Image mkdir bin\Image
if not exist bin\sounds mkdir bin\sounds
if not exist bin\application mkdir bin\application

xcopy /E /I /Y src\pictures bin\pictures >nul
xcopy /E /I /Y src\Image bin\Image >nul
xcopy /E /I /Y src\sounds bin\sounds >nul
copy /Y src\application\application.css bin\application\application.css >nul

echo Starting Crossy Road with:
echo   JDK:    %GAME_JDK%
echo   JavaFX: %FX_LIB%
echo.

"%GAME_JDK%\bin\java.exe" --module-path "bin;%FX_LIB%" --add-modules %FX_MODULES% --enable-native-access=javafx.graphics,javafx.media -m CrossyRoad/application.Main
set "GAME_EXIT=%ERRORLEVEL%"

popd
endlocal & exit /b %GAME_EXIT%

:findJdk
if defined GAME_JDK exit /b 0
if exist "D:\edge_download\openjdk-26.0.1_windows-x64_bin\jdk-26.0.1\bin\javac.exe" set "GAME_JDK=D:\edge_download\openjdk-26.0.1_windows-x64_bin\jdk-26.0.1"
if defined GAME_JDK exit /b 0
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "GAME_JDK=%JAVA_HOME%"
if defined GAME_JDK exit /b 0
if exist "D:\Software\JDK\bin\javac.exe" set "GAME_JDK=D:\Software\JDK"
if defined GAME_JDK exit /b 0
for /d %%D in ("C:\Program Files\Java\jdk-*" "D:\Software\JDK*" "D:\Software\Java\jdk-*") do (
	if not defined GAME_JDK if exist "%%~fD\bin\javac.exe" set "GAME_JDK=%%~fD"
)
for /d %%D in ("D:\edge_download\openjdk-*_windows-x64_bin\jdk-*" "D:\edge_download\jdk-*") do (
	if not defined GAME_JDK if exist "%%~fD\bin\javac.exe" set "GAME_JDK=%%~fD"
)
if defined GAME_JDK exit /b 0
for /f "delims=" %%J in ('where javac 2^>nul') do (
	if not defined GAME_JDK for %%D in ("%%~dpJ..") do set "GAME_JDK=%%~fD"
)
exit /b 0

:findJavaFx
if defined FX_LIB exit /b 0
if defined JAVAFX_HOME if exist "%JAVAFX_HOME%\lib\javafx.controls.jar" set "FX_LIB=%JAVAFX_HOME%\lib"
if defined FX_LIB exit /b 0
if defined PATH_TO_FX if exist "%PATH_TO_FX%\javafx.controls.jar" set "FX_LIB=%PATH_TO_FX%"
if defined FX_LIB exit /b 0
if exist "D:\Software\JavaFX\javafx-sdk-25.0.3\lib\javafx.controls.jar" set "FX_LIB=D:\Software\JavaFX\javafx-sdk-25.0.3\lib"
if defined FX_LIB exit /b 0
if exist "D:\edge_download\javafx-sdk-26.0.1\lib\javafx.controls.jar" set "FX_LIB=D:\edge_download\javafx-sdk-26.0.1\lib"
if defined FX_LIB exit /b 0
for /d %%D in ("D:\Software\JavaFX\javafx-sdk-*" "D:\Software\openjfx-*\javafx-sdk-*" "C:\Program Files\JavaFX\javafx-sdk-*" "%PROJECT_DIR%javafx-sdk-*") do (
	if not defined FX_LIB if exist "%%~fD\lib\javafx.controls.jar" set "FX_LIB=%%~fD\lib"
)
for /d %%D in ("D:\edge_download\javafx-sdk-*" "D:\edge_download\openjfx-*\javafx-sdk-*") do (
	if not defined FX_LIB if exist "%%~fD\lib\javafx.controls.jar" set "FX_LIB=%%~fD\lib"
)
exit /b 0
