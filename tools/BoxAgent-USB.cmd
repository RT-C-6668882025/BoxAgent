@echo off
setlocal
cd /d "%~dp0"
if exist "platform-tools\adb.exe" cd platform-tools
if not exist "adb.exe" (
 echo Place this file next to adb.exe from Google Android SDK Platform Tools.
 goto done
)
adb.exe -d get-state
if errorlevel 1 (
 echo Connect one USB debugging device and approve the PC on the TV.
 goto done
)
adb.exe -d shell getprop ro.product.model
adb.exe -d shell dumpsys package io.boxagent | findstr /C:"versionName=0.2.2" >nul
if errorlevel 1 (
 echo Expected BoxAgent 0.2.2 on the connected USB device. No changes made.
 goto done
)
echo Grant allows BoxAgent to modify secure system settings on this device.
choice /C GRC /M "G Grant, R Revoke, C Cancel"
if errorlevel 3 goto done
if errorlevel 2 goto revoke
adb.exe -d shell pm grant io.boxagent android.permission.WRITE_SECURE_SETTINGS
goto verify
:revoke
adb.exe -d shell pm revoke io.boxagent android.permission.WRITE_SECURE_SETTINGS
:verify
if errorlevel 1 echo Permission operation failed. See device error above.
adb.exe -d shell dumpsys package io.boxagent | findstr WRITE_SECURE_SETTINGS
echo Refresh BoxAgent System Permissions to verify the actual grant.
:done
pause
