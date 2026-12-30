@echo off
setlocal
cd /d "%~dp0"
title Sill
set "LOG=%~dp0setup-log.txt"
set "ADB=%~dp0platform-tools\adb.exe"
if exist "%ADB%" goto address
set "ADB=%~dp0..\Home Test\platform-tools\adb.exe"
if exist "%ADB%" goto address
set "ADB=%~dp0platform-tools\adb.exe"
echo Downloading Google's Android tools...
curl -fLo tools.zip https://dl.google.com/android/repository/platform-tools-latest-windows.zip
if errorlevel 1 goto nodl
tar -xf tools.zip
del tools.zip
if not exist "%ADB%" goto nodl
:address
set "T="
if exist tv-address.txt set /p T=<tv-address.txt
if defined T goto connect
:ask
set "IP="
set /p "IP=Address on the TV (like 192.168.1.50 or 192.168.1.50:40887): "
if not defined IP goto ask
set "T=%IP%:5555"
echo %IP%| findstr ":" >nul
if not errorlevel 1 set "T=%IP%"
:connect
echo Connecting to %T%...
"%ADB%" connect %T%
"%ADB%" -s %T% get-state 2>nul | findstr /b /c:"device" >nul
if not errorlevel 1 goto ready
echo.
echo Not connected yet.
echo   1  Pair with a code (first time using Wireless debugging)
echo   2  Try again (if the TV asked, choose Always allow first)
echo   3  Type a different address
echo   4  Close
choice /c 1234 /n /m "Press a number: "
if errorlevel 4 exit /b
if errorlevel 3 goto ask
if errorlevel 2 goto connect
echo.
echo On the TV: Developer options, Wireless debugging, Pair device with pairing code.
echo Keep that screen open. Its address ends in a different number from the main one.
set /p "PA=Address shown with the code: "
set /p "CODE=Pairing code: "
"%ADB%" pair %PA% %CODE%
goto connect
:ready
>tv-address.txt echo %T%
:menu
echo.
echo   1  Install or update
echo   2  Get the log
echo   3  Remove it
echo   4  Reconnect (after the TV restarts)
echo   5  Delete the older versions (Home Test and the first Clean Launcher)
echo   6  Close
choice /c 123456 /n /m "Press a number: "
if errorlevel 6 exit /b
if errorlevel 5 goto old
if errorlevel 4 goto connect
if errorlevel 3 goto remove
if errorlevel 2 goto results
"%ADB%" -s %T% install -r clean-launcher.apk > "%LOG%" 2>&1
if errorlevel 1 goto noinst
"%ADB%" -s %T% push tv-setup.sh /data/local/tmp/tv-setup.sh >> "%LOG%" 2>&1
"%ADB%" -s %T% shell sh /data/local/tmp/tv-setup.sh >> "%LOG%" 2>&1
type "%LOG%"
echo.
echo Installed. Play something on the TV and press Home.
goto menu
:results
> log.txt echo Sill log %DATE% %TIME%
"%ADB%" -s %T% shell dumpsys activity service dev.cleanlauncher.bar/.Bar >> log.txt 2>&1
"%ADB%" -s %T% shell dumpsys media_session >> log.txt 2>&1
"%ADB%" -s %T% logcat -d -t 300 AndroidRuntime:E chromium:W *:S >> log.txt 2>&1
echo Saved log.txt in this folder. Tell Claude it is there.
goto menu
:old
"%ADB%" -s %T% push tv-setup.sh /data/local/tmp/tv-setup.sh >nul 2>&1
"%ADB%" -s %T% shell sh /data/local/tmp/tv-setup.sh old
goto menu
:remove
"%ADB%" -s %T% push tv-setup.sh /data/local/tmp/tv-setup.sh >nul 2>&1
"%ADB%" -s %T% shell sh /data/local/tmp/tv-setup.sh remove
goto menu
:nodl
echo The download failed. Check your internet connection and run this again.
goto end
:noinst
type "%LOG%"
echo The install failed. The reason is above and in setup-log.txt.
:end
pause
